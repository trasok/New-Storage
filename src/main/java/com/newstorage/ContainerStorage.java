package com.newstorage;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.Packet103SetSlot;

/**
 * Server side container: 54 visible slots plus the player inventory. In normal
 * mode the visible slots show a page of the storage; in settings mode they
 * show the entries of one of the three lists (pickup/restock/deposit).
 */
public class ContainerStorage extends Container {
    public static final int STORAGE_SLOTS = StorageData.PAGE_SIZE;
    public static final int PLAYER_SLOTS = 36;
    public static final int FIRST_PLAYER_SLOT = STORAGE_SLOTS;

    public static final int SETTINGS_PICKUP = 0;
    public static final int SETTINGS_RESTOCK = 1;
    public static final int SETTINGS_DEPOSIT = 2;
    public static final int SETTINGS_FEED = 3;
    public static final int SETTINGS_HEAL = 4;
    public static final int SETTINGS_TRASH = 5;
    public static final int SETTINGS_STORAGE = 6;

    private final EntityPlayer player;
    private StorageData data;
    private final int[] view = new int[STORAGE_SLOTS];

    private int page;
    private String search = "";
    private int totalPages = 1;

    private boolean settingsMode;
    private int settingsCategory;
    private int settingsPage;
    private int restockSelected = -1;

    public ContainerStorage(EntityPlayer player, StorageData data) {
        this.player = player;
        this.data = data;

        for (int i = 0; i < STORAGE_SLOTS; i++) {
            addSlotToContainer(new SlotStorage(this, i, 8 + (i % 9) * 18, 28 + (i / 9) * 18));
        }

        InventoryPlayer inventory = player.inventory;
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlotToContainer(new Slot(inventory, 9 + row * 9 + column, 8 + column * 18, 158 + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlotToContainer(new Slot(inventory, column, 8 + column * 18, 214));
        }

        rebuildView();
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return true;
    }

    public EntityPlayer getPlayer() {
        return this.player;
    }

    public StorageData getData() {
        return this.data;
    }

    public void setData(StorageData data) {
        this.data = data;
        rebuildView();
        if (this.settingsMode) {
            clampSettingsPage();
        }
    }

    public int getPage() {
        return this.page;
    }

    public int getTotalPages() {
        return this.totalPages;
    }

    public String getSearch() {
        return this.search;
    }

    public void setPage(int page) {
        int clamped = Math.max(0, Math.min(page, this.totalPages - 1));
        if (clamped != this.page) {
            this.page = clamped;
            rebuildView();
        }
    }

    public void setSearch(String search) {
        String value = search == null ? "" : search.trim();
        if (!value.equals(this.search)) {
            this.search = value;
            this.page = 0;
            rebuildView();
        }
    }

    public void refresh() {
        if (this.settingsMode) {
            refreshSettings();
            return;
        }
        rebuildView();
        detectAndSendChanges();
    }

    public void rebuildView() {
        List<Integer> visible = new ArrayList<Integer>();
        if (this.search.length() == 0) {
            for (int i = 0; i < this.data.size(); i++) {
                visible.add(Integer.valueOf(i));
            }
        } else {
            String query = this.search.toLowerCase(Locale.ROOT);
            for (int i = 0; i < this.data.size(); i++) {
                ItemStack stack = this.data.get(i);
                if (stack != null && matches(stack, query)) {
                    visible.add(Integer.valueOf(i));
                }
            }
            // Allow deposits while a search is active by exposing empty slots.
            for (int i = 0; i < this.data.size(); i++) {
                if (this.data.get(i) == null) {
                    visible.add(Integer.valueOf(i));
                }
            }
        }

        this.totalPages = Math.max(1, (visible.size() + STORAGE_SLOTS - 1) / STORAGE_SLOTS);
        if (this.page >= this.totalPages) {
            this.page = this.totalPages - 1;
        }
        if (this.page < 0) {
            this.page = 0;
        }

        for (int i = 0; i < STORAGE_SLOTS; i++) {
            int index = this.page * STORAGE_SLOTS + i;
            this.view[i] = index < visible.size() ? visible.get(index).intValue() : -1;
        }
    }

    private static boolean matches(ItemStack stack, String query) {
        String display = stack.getDisplayName();
        if (display != null && display.toLowerCase(Locale.ROOT).contains(query)) {
            return true;
        }
        String unlocalized = stack.getUnlocalizedName();
        if (unlocalized != null && unlocalized.toLowerCase(Locale.ROOT).contains(query)) {
            return true;
        }
        String id = String.valueOf(stack.itemID);
        if (id.equals(query) || (id + ":" + stack.getItemDamage()).contains(query)) {
            return true;
        }
        if (PinyinHelper.matches(display, query)) {
            return true;
        }
        return PinyinHelper.matches(unlocalized, query);
    }

    public ItemStack getViewStack(int index) {
        if (this.settingsMode) {
            return getSettingsStack(index);
        }
        int mapped = this.view[index];
        if (mapped < 0) {
            return null;
        }
        return this.data.get(mapped);
    }

    /** Real item counts for the 54 visible slots, sent outside the byte-sized ItemStack packet. */
    public int[] getVisibleCounts() {
        int[] counts = new int[STORAGE_SLOTS];
        for (int i = 0; i < STORAGE_SLOTS; i++) {
            ItemStack stack = getViewStack(i);
            counts[i] = stack == null ? 0 : stack.stackSize;
        }
        return counts;
    }

    public void setViewStack(int index, ItemStack stack) {
        if (this.settingsMode) {
            if (stack != null) {
                addSettingsEntry(ItemKey.of(stack));
                returnStackToPlayer(stack);
            }
            return;
        }
        int mapped = this.view[index];
        if (mapped >= 0) {
            this.data.set(mapped, stack);
            return;
        }
        if (stack != null) {
            ItemStack rest = this.data.insert(stack);
            if (rest != null) {
                returnStackToPlayer(rest);
            }
        }
    }

    public ItemStack decrViewStack(int index, int amount) {
        if (this.data.isReadOnly()) {
            return null;
        }
        if (this.settingsMode) {
            removeSettingsEntry(this.settingsPage * STORAGE_SLOTS + index);
            return null;
        }
        int mapped = this.view[index];
        if (mapped < 0) {
            return null;
        }
        ItemStack stack = this.data.get(mapped);
        if (stack == null) {
            return null;
        }
        ItemStack result;
        if (stack.stackSize <= amount) {
            this.data.set(mapped, null);
            result = stack;
        } else {
            result = stack.copy();
            result.stackSize = amount;
            stack.stackSize -= amount;
            this.data.markDirty();
        }
        return result;
    }

    // ------------------------------------------------------------------
    // settings mode: 54 slots become one page of the active list
    // ------------------------------------------------------------------

    public boolean isSettingsMode() {
        return this.settingsMode;
    }

    public void setSettingsMode(boolean value) {
        this.settingsMode = value;
        if (value) {
            this.settingsCategory = SETTINGS_PICKUP;
            this.settingsPage = 0;
            this.restockSelected = -1;
        }
    }

    public int getSettingsCategory() {
        return this.settingsCategory;
    }

    public void setSettingsCategory(int category) {
        this.settingsCategory = Math.max(0, Math.min(category, SETTINGS_STORAGE));
        this.settingsPage = 0;
        if (this.settingsCategory == SETTINGS_RESTOCK) {
            this.restockSelected = this.data.getRestockList().isEmpty() ? -1 : 0;
        }
    }

    public int getSettingsPage() {
        return this.settingsPage;
    }

    public void setSettingsPage(int page) {
        this.settingsPage = Math.max(0, Math.min(page, getSettingsTotalPages() - 1));
    }

    public int getRestockSelected() {
        List<ItemKey> list = this.data.getRestockList();
        if (list.isEmpty()) {
            return -1;
        }
        if (this.restockSelected < 0 || this.restockSelected >= list.size()) {
            this.restockSelected = 0;
        }
        return this.restockSelected;
    }

    public ItemKey getSelectedRestockKey() {
        List<ItemKey> list = this.data.getRestockList();
        int selected = getRestockSelected();
        return selected < 0 ? null : list.get(selected);
    }

    /** Cycle only through non-empty restock entries, wrapping around. */
    public void cycleRestockSelected(int delta) {
        List<ItemKey> list = this.data.getRestockList();
        if (list.isEmpty()) {
            this.restockSelected = -1;
            return;
        }
        int size = list.size();
        int selected = getRestockSelected();
        selected = ((selected + delta) % size + size) % size;
        this.restockSelected = selected;
        this.settingsPage = selected / STORAGE_SLOTS;
    }

    public int getSettingsTotalPages() {
        List<ItemKey> list = getSettingsList();
        if (list == null) {
            return 1;
        }
        return Math.max(1, (list.size() + STORAGE_SLOTS - 1) / STORAGE_SLOTS);
    }

    public int getSettingsCount(int category) {
        if (category == SETTINGS_PICKUP) {
            return this.data.getPickupList().size();
        }
        if (category == SETTINGS_RESTOCK) {
            return this.data.getRestockList().size();
        }
        if (category == SETTINGS_DEPOSIT) {
            return this.data.getDepositList().size();
        }
        if (category == SETTINGS_FEED) {
            return this.data.getFeedList().size();
        }
        if (category == SETTINGS_HEAL) {
            return this.data.getHealList().size();
        }
        if (category == SETTINGS_TRASH) {
            return this.data.getTrashList().size();
        }
        return 0;
    }

    private List<ItemKey> getSettingsList() {
        if (this.settingsCategory == SETTINGS_PICKUP) {
            return this.data.getPickupList();
        }
        if (this.settingsCategory == SETTINGS_RESTOCK) {
            return this.data.getRestockList();
        }
        if (this.settingsCategory == SETTINGS_DEPOSIT) {
            return this.data.getDepositList();
        }
        if (this.settingsCategory == SETTINGS_FEED) {
            return this.data.getFeedList();
        }
        if (this.settingsCategory == SETTINGS_HEAL) {
            return this.data.getHealList();
        }
        if (this.settingsCategory == SETTINGS_TRASH) {
            return this.data.getTrashList();
        }
        return null;
    }

    private ItemStack getSettingsStack(int slot) {
        List<ItemKey> list = getSettingsList();
        if (list == null) {
            return null;
        }
        int index = this.settingsPage * STORAGE_SLOTS + slot;
        if (index < 0 || index >= list.size()) {
            return null;
        }
        ItemKey key = list.get(index);
        try {
            return new ItemStack(key.itemId, 1, key.damage < 0 ? 0 : key.damage);
        } catch (Throwable t) {
            return null;
        }
    }

    private void addSettingsEntry(ItemKey key) {
        if (key == null || this.settingsCategory == SETTINGS_STORAGE) {
            return;
        }
        List<ItemKey> list = getSettingsList();
        if (list == null || list.contains(key) || list.size() >= StorageConfig.maxSlots()) {
            return;
        }
        if (this.settingsCategory == SETTINGS_RESTOCK) {
            if (!this.data.addRestock(key)) {
                return;
            }
            this.restockSelected = this.data.getRestockList().size() - 1;
        } else {
            list.add(key);
            this.data.markDirty();
        }
        this.settingsPage = (list.size() - 1) / STORAGE_SLOTS;
        if (this.settingsPage < 0) {
            this.settingsPage = 0;
        }
    }

    private void removeSettingsEntry(int index) {
        List<ItemKey> list = getSettingsList();
        if (list == null || index < 0 || index >= list.size()) {
            return;
        }
        if (this.settingsCategory == SETTINGS_RESTOCK) {
            ItemKey key = list.get(index);
            this.data.removeRestock(key);
            if (this.restockSelected == index) {
                this.restockSelected = Math.min(index, this.data.getRestockList().size() - 1);
            } else if (this.restockSelected > index) {
                this.restockSelected--;
            }
            if (this.data.getRestockList().isEmpty()) {
                this.restockSelected = -1;
            } else if (this.restockSelected >= 0) {
                this.settingsPage = this.restockSelected / STORAGE_SLOTS;
            }
        } else {
            list.remove(index);
            this.data.markDirty();
        }
        clampSettingsPage();
    }

    private void clampSettingsPage() {
        int pages = getSettingsTotalPages();
        if (this.settingsPage >= pages) {
            this.settingsPage = pages - 1;
        }
        if (this.settingsPage < 0) {
            this.settingsPage = 0;
        }
    }

    private void refreshSettings() {
        clampSettingsPage();
        if (this.settingsCategory == SETTINGS_RESTOCK) {
            int count = this.data.getRestockList().size();
            if (count <= 0) {
                this.restockSelected = -1;
            } else if (this.restockSelected < 0 || this.restockSelected >= count) {
                this.restockSelected = Math.max(0, Math.min(this.restockSelected, count - 1));
            }
        }
        detectAndSendChanges();
        if (this.player instanceof EntityPlayerMP) {
            StoragePackets.sendSettingsState((EntityPlayerMP) this.player, this);
        }
    }

    private void addSettingsFromCursor(EntityPlayer player) {
        if (this.settingsCategory == SETTINGS_STORAGE) {
            return;
        }
        ItemStack cursor = player.inventory.getItemStack();
        if (cursor == null || cursor.stackSize <= 0) {
            return;
        }
        addSettingsEntry(ItemKey.of(cursor));
        returnStackToPlayer(player, cursor);
        player.inventory.setItemStack(null);
    }

    private void returnStackToPlayer(ItemStack stack) {
        returnStackToPlayer(this.player, stack);
    }

    private void returnStackToPlayer(EntityPlayer player, ItemStack stack) {
        ItemStack copy = stack.copy();
        player.inventory.addItemStackToInventory(copy);
        if (copy.stackSize > 0) {
            player.dropPlayerItem(copy);
        }
    }

    @Override
    public ItemStack slotClick(int slotId, int button, int shift, EntityPlayer player) {
        if (this.settingsMode) {
            if (slotId >= 0 && slotId < STORAGE_SLOTS) {
                if (this.settingsCategory != SETTINGS_STORAGE) {
                    int index = this.settingsPage * STORAGE_SLOTS + slotId;
                    List<ItemKey> list = getSettingsList();
                    if (list != null && index >= 0 && index < list.size()) {
                        removeSettingsEntry(index);
                    } else {
                        addSettingsFromCursor(player);
                    }
                    refreshSettings();
                }
                return null;
            }
            return super.slotClick(slotId, button, shift, player);
        }
        if (slotId >= 0 && slotId < STORAGE_SLOTS) {
            ItemStack result = storageSlotClick(slotId, button, shift, player);
            refresh();
            if (this.player instanceof EntityPlayerMP) {
                StoragePackets.sendState((EntityPlayerMP) this.player, this);
            }
            return result;
        }
        return super.slotClick(slotId, button, shift, player);
    }

    /**
     * Storage slots can hold Integer.MAX_VALUE items, so they cannot use the
     * vanilla click logic. Withdrawals are always capped at one normal stack
     * (64, or the item's own max stack size).
     */
    private ItemStack storageSlotClick(int slotId, int button, int shift, EntityPlayer player) {
        InventoryPlayer inventory = player.inventory;
        ItemStack internal = getViewStack(slotId);
        ItemStack cursor = inventory.getItemStack();

        if (shift == 1) {
            if (internal == null) {
                return null;
            }
            int take = Math.min(internal.stackSize, withdrawLimit(internal));
            ItemStack taken = decrViewStack(slotId, take);
            if (taken != null) {
                ItemStack rest = taken.copy();
                mergeItemStack(rest, FIRST_PLAYER_SLOT, FIRST_PLAYER_SLOT + PLAYER_SLOTS, false);
                if (rest.stackSize > 0) {
                    ItemStack leftover = this.data.insert(rest);
                    if (leftover != null && leftover.stackSize > 0) {
                        player.dropPlayerItem(leftover);
                    }
                }
            }
            detectAndSendChanges();
            return null;
        }
        if (shift == 4) {
            if (internal != null) {
                ItemStack taken = decrViewStack(slotId, 1);
                if (taken != null) {
                    player.dropPlayerItem(taken);
                }
                detectAndSendChanges();
            }
            return null;
        }
        if (shift == 2 || shift == 3 || shift == 5) {
            return null;
        }

        if (cursor == null) {
            if (internal == null) {
                return null;
            }
            int take = button == 0 ? Math.min(internal.stackSize, withdrawLimit(internal)) : 1;
            ItemStack taken = decrViewStack(slotId, take);
            inventory.setItemStack(taken);
            detectAndSendChanges();
            return taken;
        }

        if (internal != null && !StorageData.compatible(internal, cursor)) {
            return cursor;
        }

        if (button == 0) {
            ItemStack rest = this.data.insert(cursor.copy());
            inventory.setItemStack(rest);
        } else {
            ItemStack one = cursor.copy();
            one.stackSize = 1;
            ItemStack rest = this.data.insert(one);
            if (rest == null) {
                cursor.stackSize--;
                inventory.setItemStack(cursor.stackSize <= 0 ? null : cursor);
            }
        }
        detectAndSendChanges();
        return null;
    }

    private static int withdrawLimit(ItemStack stack) {
        try {
            return Math.min(64, Math.max(1, stack.getMaxStackSize()));
        } catch (Throwable t) {
            return 64;
        }
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (this.settingsMode) {
            if (index < STORAGE_SLOTS) {
                removeSettingsEntry(this.settingsPage * STORAGE_SLOTS + index);
            } else if (this.settingsCategory != SETTINGS_STORAGE) {
                Slot slot = (Slot) this.inventorySlots.get(index);
                if (slot != null && slot.getHasStack()) {
                    addSettingsEntry(ItemKey.of(slot.getStack()));
                }
            }
            refreshSettings();
            return null;
        }

        Slot slot = (Slot) this.inventorySlots.get(index);
        if (slot == null || !slot.getHasStack()) {
            return null;
        }
        ItemStack stack = slot.getStack();

        if (index < STORAGE_SLOTS) {
            if (!mergeItemStack(stack, FIRST_PLAYER_SLOT, FIRST_PLAYER_SLOT + PLAYER_SLOTS, false)) {
                return null;
            }
        } else {
            ItemStack rest = this.data.insert(stack.copy());
            int moved = stack.stackSize - (rest == null ? 0 : rest.stackSize);
            if (moved <= 0) {
                // The client predicts this shift-click locally; if the server
                // could not move anything, send the slot back explicitly.
                if (this.player instanceof EntityPlayerMP) {
                    ((EntityPlayerMP) this.player).playerNetServerHandler.sendPacketToPlayer(
                            new Packet103SetSlot(this.windowId, index, slot.getStack()));
                }
                return null;
            }
            stack.stackSize -= moved;
        }

        if (stack.stackSize <= 0) {
            slot.putStack(null);
        } else {
            slot.onSlotChanged();
        }
        // Return null: the transfer is already done, and a non-null return
        // would make Container.slotClick retry when the source still has the
        // same item (partial merge), which can loop forever for virtual slots.
        rebuildView();
        detectAndSendChanges();
        if (this.player instanceof EntityPlayerMP) {
            StoragePackets.sendState((EntityPlayerMP) this.player, this);
        }
        return null;
    }

    @Override
    public void onContainerClosed(EntityPlayer player) {
        super.onContainerClosed(player);
        StorageManager.save(player);
    }
}
