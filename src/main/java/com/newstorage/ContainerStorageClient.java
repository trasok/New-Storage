package com.newstorage;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/**
 * Client side mirror of ContainerStorage. The 54 storage slots are plain
 * display slots which are filled by the vanilla window item packets.
 */
public class ContainerStorageClient extends Container {
    public static final int STORAGE_SLOTS = StorageData.PAGE_SIZE;
    public static final int PLAYER_SLOTS = 36;

    private final DisplayInventory display = new DisplayInventory();
    private boolean settingsMode;
    private int settingsCategory;
    private int settingsPage;
    private final int[] counts = new int[STORAGE_SLOTS];

    public ContainerStorageClient(EntityPlayer player) {
        for (int i = 0; i < STORAGE_SLOTS; i++) {
            addSlotToContainer(new Slot(this.display, i, 8 + (i % 9) * 18, 28 + (i / 9) * 18));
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
    }

    public void setSettingsMode(boolean mode, int category, int page) {
        this.settingsMode = mode;
        this.settingsCategory = category;
        this.settingsPage = page;
    }

    public void setCounts(int[] values) {
        for (int i = 0; i < this.counts.length && i < values.length; i++) {
            this.counts[i] = values[i];
        }
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return true;
    }

    /**
     * The client normally runs slotClick locally and sends the resulting
     * cursor stack to the server. List slots only contain ghost stacks, so the
     * default handling would put a real item on the cursor. Mirror the server
     * rules instead: clicking a ghost removes it, dropping an item on an empty
     * slot puts the item back into the inventory and only tells the server to
     * add the entry.
     */
    @Override
    public ItemStack slotClick(int slotId, int button, int shift, EntityPlayer player) {
        if (!this.settingsMode && slotId >= 0 && slotId < STORAGE_SLOTS) {
            return storageSlotClickClient(slotId, button, shift, player);
        }
        if (!this.settingsMode && shift == 1) {
            // Client side prediction for shift-click so the item visibly
            // moves immediately; the server remains authoritative.
            if (slotId >= STORAGE_SLOTS && slotId < this.inventorySlots.size()) {
                Slot slot = getSlot(slotId);
                if (slot != null && slot.getHasStack()) {
                    slot.putStack(null);
                }
                return null;
            }
        }
        if (this.settingsMode && slotId >= 0 && slotId < STORAGE_SLOTS
                && this.settingsCategory != ContainerStorage.SETTINGS_STORAGE) {
            Slot slot = getSlot(slotId);
            ItemStack display = slot.getStack();
            if (display != null) {
                slot.putStack(null);
                return null;
            }
            ItemStack cursor = player.inventory.getItemStack();
            if (cursor != null && cursor.stackSize > 0) {
                ItemStack copy = cursor.copy();
                player.inventory.setItemStack(null);
                player.inventory.addItemStackToInventory(copy);
                // If it does not fit, the server will drop it; the next window
                // sync restores the authoritative state.
            }
            return null;
        }
        return super.slotClick(slotId, button, shift, player);
    }

    private ItemStack storageSlotClickClient(int slotId, int button, int shift, EntityPlayer player) {
        Slot slot = getSlot(slotId);
        ItemStack display = slot.getStack();
        InventoryPlayer inventory = player.inventory;
        ItemStack cursor = inventory.getItemStack();

        if (shift == 1) {
            if (display == null) {
                return null;
            }
            int available = available(slotId, display);
            int take = Math.min(available, withdrawLimit(display));
            ItemStack moving = display.copy();
            moving.stackSize = take;
            if (mergeItemStack(moving, STORAGE_SLOTS, STORAGE_SLOTS + PLAYER_SLOTS, false)) {
                int moved = take - moving.stackSize;
                this.counts[slotId] = Math.max(0, available - moved);
                if (this.counts[slotId] <= 0) {
                    slot.putStack(null);
                }
            }
            return null;
        }
        if (shift == 2 || shift == 3 || shift == 4 || shift == 5) {
            return null;
        }

        if (cursor == null) {
            if (display == null) {
                return null;
            }
            int available = available(slotId, display);
            int take = button == 0 ? Math.min(available, withdrawLimit(display)) : 1;
            ItemStack taken = display.copy();
            taken.stackSize = take;
            this.counts[slotId] = Math.max(0, available - take);
            if (this.counts[slotId] <= 0) {
                slot.putStack(null);
            }
            inventory.setItemStack(taken);
            return taken;
        }

        if (display != null && !StorageData.compatible(display, cursor)) {
            return cursor;
        }
        // The server inserts the cursor stack (or one item for right click)
        // and syncs back the remainder/cursor and the new counts.
        inventory.setItemStack(null);
        return null;
    }

    private int available(int slotId, ItemStack display) {
        int count = this.counts[slotId];
        return count > 0 ? count : display.stackSize;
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
        // The server performs the actual transfer. Returning null avoids
        // Container.slotClick's retry loop on the client (which would recurse
        // forever because the client does not move the stack locally).
        return null;
    }

    private static final class DisplayInventory implements net.minecraft.inventory.IInventory {
        private final ItemStack[] stacks = new ItemStack[STORAGE_SLOTS];

        public int getSizeInventory() {
            return this.stacks.length;
        }

        public ItemStack getStackInSlot(int slot) {
            return this.stacks[slot];
        }

        public ItemStack decrStackSize(int slot, int amount) {
            ItemStack stack = this.stacks[slot];
            if (stack == null) {
                return null;
            }
            if (stack.stackSize <= amount) {
                this.stacks[slot] = null;
                return stack;
            }
            ItemStack result = stack.splitStack(amount);
            if (stack.stackSize == 0) {
                this.stacks[slot] = null;
            }
            return result;
        }

        public ItemStack getStackInSlotOnClosing(int slot) {
            return null;
        }

        public void setInventorySlotContents(int slot, ItemStack stack) {
            this.stacks[slot] = stack;
        }

        public String getInvName() {
            return "newstorage";
        }

        public boolean isInvNameLocalized() {
            return true;
        }

        public int getInventoryStackLimit() {
            return 64;
        }

        public void onInventoryChanged() {
        }

        public boolean isUseableByPlayer(net.minecraft.entity.player.EntityPlayer player) {
            return true;
        }

        public void openChest() {
        }

        public void closeChest() {
        }

        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return true;
        }
    }
}
