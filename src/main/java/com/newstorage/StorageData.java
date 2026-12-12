package com.newstorage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;

/**
 * Server side storage of one player (or one shared storage). Slots grow
 * automatically in pages of 9 x 6 whenever an insertion does not fit.
 */
public class StorageData {
    public static final int PAGE_SIZE = 54;
    public static final int VERSION = 3;
    public static final int MAX_STACK = Integer.MAX_VALUE;
    private static final int MAX_SAVED_SLOTS = 4096 * PAGE_SIZE;

    public static final int SORT_NAME = 0;
    public static final int SORT_ID = 1;
    public static final int SORT_COUNT = 2;

    public static final int LIST_OFF = 0;
    public static final int LIST_WHITE = 1;
    public static final int LIST_BLACK = 2;

    public static final int DEPOSIT_ALL = 0;
    public static final int DEPOSIT_EXISTING = 1;
    public static final int DEPOSIT_WHITE = 2;
    public static final int DEPOSIT_BLACK = 3;

    private final List<ItemStack> slots = new ArrayList<ItemStack>();
    private final List<ItemKey> pickupList = new ArrayList<ItemKey>();
    private final List<ItemKey> restockList = new ArrayList<ItemKey>();
    private final Map<ItemKey, Integer> restockMins = new HashMap<ItemKey, Integer>();
    private final Map<ItemKey, Integer> restockTargets = new HashMap<ItemKey, Integer>();
    private final List<ItemKey> depositList = new ArrayList<ItemKey>();
    private final List<ItemKey> feedList = new ArrayList<ItemKey>();
    private final List<ItemKey> healList = new ArrayList<ItemKey>();
    private final List<ItemKey> trashList = new ArrayList<ItemKey>();

    private boolean autoPickup;
    private boolean autoRestock;
    private boolean autoFeed;
    private boolean autoHeal;
    private boolean autoTrash;
    private boolean pickupOnlyExisting = true;
    private int pickupListMode;
    private int depositMode;
    private int trashMode;
    private int restockMin;
    private int restockTarget;
    private double pickupRange;
    private int sortMode;
    private int feedThreshold = 10;
    private float healThreshold = 0.3F;
    private boolean dirty;
    private boolean readOnly;

    public StorageData() {
        this(StorageConfig.initialSlots());
    }

    public StorageData(int capacity) {
        this.autoPickup = StorageConfig.autoPickupDefault;
        this.autoRestock = StorageConfig.autoRestockDefault;
        this.restockMin = StorageConfig.restockMin;
        this.restockTarget = StorageConfig.restockTarget;
        this.pickupRange = StorageConfig.pickupRadius;
        this.sortMode = SORT_ID;
        this.pickupListMode = LIST_OFF;
        this.depositMode = DEPOSIT_EXISTING;
        ensureSize(Math.max(PAGE_SIZE, Math.min(capacity, StorageConfig.maxSlots())));
    }

    // ------------------------------------------------------------------
    // slot access
    // ------------------------------------------------------------------

    public int size() {
        return this.slots.size();
    }

    public int usedSlots() {
        int used = 0;
        for (int i = 0; i < this.slots.size(); i++) {
            if (this.slots.get(i) != null) {
                used++;
            }
        }
        return used;
    }

    public ItemStack get(int index) {
        if (index < 0 || index >= this.slots.size()) {
            return null;
        }
        return this.slots.get(index);
    }

    public void set(int index, ItemStack stack) {
        if (this.readOnly || index < 0 || index >= this.slots.size()) {
            return;
        }
        this.slots.set(index, stack);
        markDirty();
    }

    public boolean isReadOnly() {
        return this.readOnly;
    }

    public void setReadOnly(boolean value) {
        this.readOnly = value;
    }

    private void ensureSize(int size) {
        while (this.slots.size() < size) {
            this.slots.add(null);
        }
    }

    public boolean canGrow() {
        return this.slots.size() + PAGE_SIZE <= StorageConfig.maxSlots();
    }

    private void grow() {
        ensureSize(this.slots.size() + PAGE_SIZE);
    }

    // ------------------------------------------------------------------
    // insertion / extraction
    // ------------------------------------------------------------------

    public ItemStack insert(ItemStack input) {
        if (input == null || input.stackSize <= 0) {
            return null;
        }
        if (this.readOnly) {
            return input.copy();
        }
        int originalSize = input.stackSize;
        ItemStack remainder = input.copy();
        mergeIntoExisting(remainder);
        putIntoEmpty(remainder);
        while (remainder.stackSize > 0 && canGrow()) {
            grow();
            putIntoEmpty(remainder);
        }
        if (originalSize != remainder.stackSize) {
            sort(this.sortMode);
        }
        if (remainder.stackSize <= 0) {
            return null;
        }
        return remainder;
    }

    private void mergeIntoExisting(ItemStack stack) {
        for (int i = 0; i < this.slots.size() && stack.stackSize > 0; i++) {
            ItemStack existing = this.slots.get(i);
            if (existing == null || !compatible(existing, stack)) {
                continue;
            }
            long limit = maxStored(existing);
            long space = limit - existing.stackSize;
            if (space <= 0) {
                continue;
            }
            int move = (int) Math.min(space, stack.stackSize);
            existing.stackSize += move;
            stack.stackSize -= move;
            markDirty();
        }
    }

    private void putIntoEmpty(ItemStack stack) {
        for (int i = 0; i < this.slots.size() && stack.stackSize > 0; i++) {
            if (this.slots.get(i) != null) {
                continue;
            }
            int move = (int) Math.min(maxStored(stack), stack.stackSize);
            ItemStack copy = stack.copy();
            copy.stackSize = move;
            this.slots.set(i, copy);
            stack.stackSize -= move;
            markDirty();
        }
    }

    /**
     * How many items one stored slot may hold. Stackable items may grow to
     * Integer.MAX_VALUE; damageable/non-stackable items keep their normal
     * limit.
     */
    public static int maxStored(ItemStack stack) {
        if (stack == null) {
            return 64;
        }
        try {
            if (stack.getMaxStackSize() > 1 && !stack.isItemStackDamageable()) {
                return MAX_STACK;
            }
            return Math.max(1, stack.getMaxStackSize());
        } catch (Throwable t) {
            return 64;
        }
    }

    public static boolean compatible(ItemStack a, ItemStack b) {
        return a != null && b != null && a.itemID == b.itemID && a.getItemDamage() == b.getItemDamage()
                && ItemStack.areItemStackTagsEqual(a, b);
    }

    public int count(ItemKey key) {
        long total = 0L;
        for (int i = 0; i < this.slots.size(); i++) {
            ItemStack stack = this.slots.get(i);
            if (stack != null && key.matches(stack)) {
                total += stack.stackSize;
                if (total >= Integer.MAX_VALUE) {
                    return Integer.MAX_VALUE;
                }
            }
        }
        return (int) total;
    }

    public boolean hasItem(ItemKey key) {
        for (int i = 0; i < this.slots.size(); i++) {
            ItemStack stack = this.slots.get(i);
            if (stack != null && stack.stackSize > 0 && key.matches(stack)) {
                return true;
            }
        }
        return false;
    }

    public List<ItemStack> extract(ItemKey key, int amount) {
        List<ItemStack> result = new ArrayList<ItemStack>();
        if (this.readOnly) {
            return result;
        }
        int remaining = amount;
        for (int i = 0; i < this.slots.size() && remaining > 0; i++) {
            ItemStack stack = this.slots.get(i);
            if (stack == null || !key.matches(stack)) {
                continue;
            }
            int perStack = Math.min(64, Math.max(1, stack.getMaxStackSize()));
            while (remaining > 0 && stack.stackSize > 0) {
                int take = Math.min(remaining, Math.min(stack.stackSize, perStack));
                ItemStack out = stack.copy();
                out.stackSize = take;
                stack.stackSize -= take;
                result.add(out);
                remaining -= take;
                markDirty();
            }
            if (stack.stackSize <= 0) {
                this.slots.set(i, null);
            }
        }
        return result;
    }

    // ------------------------------------------------------------------
    // sorting
    // ------------------------------------------------------------------

    public void sort(int mode) {
        if (this.readOnly) {
            return;
        }
        this.sortMode = mode;
        List<ItemStack> sorted = new ArrayList<ItemStack>();
        for (int i = 0; i < this.slots.size(); i++) {
            ItemStack stack = this.slots.get(i);
            if (stack != null && stack.stackSize > 0) {
                addMerged(sorted, stack);
            }
        }
        Collections.sort(sorted, comparator(mode));
        for (int i = 0; i < this.slots.size(); i++) {
            this.slots.set(i, i < sorted.size() ? sorted.get(i) : null);
        }
        ensureSize(StorageConfig.initialSlots());
        markDirty();
    }

    private static void addMerged(List<ItemStack> target, ItemStack stack) {
        ItemStack source = stack.copy();
        for (int i = 0; i < target.size() && source.stackSize > 0; i++) {
            ItemStack existing = target.get(i);
            if (!compatible(existing, source)) {
                continue;
            }
            long limit = maxStored(existing);
            long space = limit - existing.stackSize;
            if (space <= 0) {
                continue;
            }
            int move = (int) Math.min(space, source.stackSize);
            existing.stackSize += move;
            source.stackSize -= move;
        }
        if (source.stackSize > 0) {
            target.add(source);
        }
    }

    private static Comparator<ItemStack> comparator(final int mode) {
        return new Comparator<ItemStack>() {
            public int compare(ItemStack a, ItemStack b) {
                if (mode == SORT_COUNT) {
                    if (a.stackSize != b.stackSize) {
                        return a.stackSize < b.stackSize ? 1 : -1;
                    }
                } else if (mode == SORT_NAME) {
                    int cmp = name(a).compareToIgnoreCase(name(b));
                    if (cmp != 0) {
                        return cmp;
                    }
                }
                if (a.itemID != b.itemID) {
                    return a.itemID - b.itemID;
                }
                return a.getItemDamage() - b.getItemDamage();
            }
        };
    }

    private static String name(ItemStack stack) {
        String name = stack.getDisplayName();
        return name == null ? "" : name;
    }

    // ------------------------------------------------------------------
    // pickup / deposit / restock rules
    // ------------------------------------------------------------------

    public boolean isPickupAllowed(ItemStack stack) {
        if (stack == null) {
            return false;
        }
        ItemKey key = ItemKey.of(stack);
        if (this.pickupListMode == LIST_WHITE && !this.pickupList.contains(key)) {
            return false;
        }
        if (this.pickupListMode == LIST_BLACK && this.pickupList.contains(key)) {
            return false;
        }
        // LIST_OFF 时扩展容器当作黑名单：仓库里有但扩展容器里也有，则不自动拾取
        if (this.pickupListMode == LIST_OFF && this.pickupList.contains(key)) {
            return false;
        }
        if (this.pickupOnlyExisting && !hasItem(key)) {
            return false;
        }
        return true;
    }

    public boolean isDepositAllowed(ItemStack stack) {
        if (stack == null) {
            return false;
        }
        ItemKey key = ItemKey.of(stack);
        if (this.depositMode == DEPOSIT_EXISTING) {
            // 仓库已有，但扩展容器里放了的当作黑名单排除
            return hasItem(key) && !this.depositList.contains(key);
        }
        if (this.depositMode == DEPOSIT_WHITE) {
            return this.depositList.contains(key);
        }
        if (this.depositMode == DEPOSIT_BLACK) {
            return !this.depositList.contains(key);
        }
        return true;
    }

    public boolean isRestockWatched(ItemKey key) {
        return this.restockList.contains(key);
    }

    // ------------------------------------------------------------------
    // lists
    // ------------------------------------------------------------------

    public List<ItemKey> getPickupList() {
        return this.pickupList;
    }

    public List<ItemKey> getRestockList() {
        return this.restockList;
    }

    public List<ItemKey> getDepositList() {
        return this.depositList;
    }

    public boolean addPickup(ItemKey key) {
        return addToList(this.pickupList, key);
    }

    public boolean removePickup(ItemKey key) {
        return removeFromList(this.pickupList, key);
    }

    public void clearPickup() {
        clearList(this.pickupList);
    }

    public boolean addRestock(ItemKey key) {
        if (key == null || this.restockList.contains(key) || this.restockList.size() >= StorageConfig.maxSlots()) {
            return false;
        }
        this.restockList.add(key);
        this.restockMins.put(key, this.restockMin);
        this.restockTargets.put(key, this.restockTarget);
        markDirty();
        return true;
    }

    public boolean removeRestock(ItemKey key) {
        this.restockMins.remove(key);
        this.restockTargets.remove(key);
        return removeFromList(this.restockList, key);
    }

    public void clearRestock() {
        clearList(this.restockList);
        this.restockMins.clear();
        this.restockTargets.clear();
    }

    /** Minimum kept in the inventory for this specific item. */
    public int getRestockMin(ItemKey key) {
        Integer value = key == null ? null : this.restockMins.get(key);
        return value == null ? this.restockMin : value.intValue();
    }

    public int getRestockTarget(ItemKey key) {
        Integer value = key == null ? null : this.restockTargets.get(key);
        return value == null ? this.restockTarget : value.intValue();
    }

    public void setRestockMin(ItemKey key, int value) {
        if (key == null) {
            return;
        }
        int min = clamp(value, 1, 1024);
        int target = Math.max(min, getRestockTarget(key));
        this.restockMins.put(key, min);
        this.restockTargets.put(key, clamp(target, 1, 4096));
        markDirty();
    }

    public void setRestockTarget(ItemKey key, int value) {
        if (key == null) {
            return;
        }
        int min = getRestockMin(key);
        this.restockTargets.put(key, clamp(value, min, 4096));
        markDirty();
    }

    private static final int[] RESTOCK_STEPS = new int[] {
            1, 2, 4, 8, 16, 32, 64, 128, 256, 512, 1024, 2048, 4096
    };

    /**
     * Moves one step through 1, 2, 4, 8, 16, 32, ... instead of adding a
     * fixed amount.
     */
    public static int stepRestockValue(int current, int direction, int max) {
        if (max < 1) {
            max = 1;
        }
        if (direction > 0) {
            for (int i = 0; i < RESTOCK_STEPS.length; i++) {
                if (RESTOCK_STEPS[i] > current) {
                    return Math.min(RESTOCK_STEPS[i], max);
                }
            }
            return max;
        }
        int result = 1;
        for (int i = 0; i < RESTOCK_STEPS.length; i++) {
            if (RESTOCK_STEPS[i] < current) {
                result = RESTOCK_STEPS[i];
            } else {
                break;
            }
        }
        return Math.min(result, max);
    }

    public boolean addDeposit(ItemKey key) {
        return addToList(this.depositList, key);
    }

    public boolean removeDeposit(ItemKey key) {
        return removeFromList(this.depositList, key);
    }

    public void clearDeposit() {
        clearList(this.depositList);
    }

    public List<ItemKey> getFeedList() {
        return this.feedList;
    }

    public List<ItemKey> getHealList() {
        return this.healList;
    }

    public List<ItemKey> getTrashList() {
        return this.trashList;
    }

    public boolean addFeed(ItemKey key) {
        return addToList(this.feedList, key);
    }

    public boolean removeFeed(ItemKey key) {
        return removeFromList(this.feedList, key);
    }

    public void clearFeed() {
        clearList(this.feedList);
    }

    public boolean addHeal(ItemKey key) {
        return addToList(this.healList, key);
    }

    public boolean removeHeal(ItemKey key) {
        return removeFromList(this.healList, key);
    }

    public void clearHeal() {
        clearList(this.healList);
    }

    public boolean addTrash(ItemKey key) {
        return addToList(this.trashList, key);
    }

    public boolean removeTrash(ItemKey key) {
        return removeFromList(this.trashList, key);
    }

    public void clearTrash() {
        clearList(this.trashList);
    }

    /** 垃圾桶匹配：根据 trashMode 和 trashList 判断。 */
    public boolean isTrashAllowed(ItemStack stack) {
        if (stack == null) {
            return false;
        }
        ItemKey key = ItemKey.of(stack);
        if (this.trashMode == LIST_BLACK && this.trashList.contains(key)) {
            return true;
        }
        if (this.trashMode == LIST_WHITE && this.trashList.contains(key)) {
            return true;
        }
        return false;
    }

    private boolean addToList(List<ItemKey> list, ItemKey key) {
        if (key == null || list.contains(key)) {
            return false;
        }
        list.add(key);
        markDirty();
        return true;
    }

    private boolean removeFromList(List<ItemKey> list, ItemKey key) {
        boolean removed = key != null && list.remove(key);
        if (removed) {
            markDirty();
        }
        return removed;
    }

    private void clearList(List<ItemKey> list) {
        if (!list.isEmpty()) {
            list.clear();
            markDirty();
        }
    }

    // ------------------------------------------------------------------
    // options
    // ------------------------------------------------------------------

    public boolean isAutoPickup() {
        return this.autoPickup;
    }

    public void setAutoPickup(boolean value) {
        this.autoPickup = value;
        markDirty();
    }

    public boolean isAutoRestock() {
        return this.autoRestock;
    }

    public void setAutoRestock(boolean value) {
        this.autoRestock = value;
        markDirty();
    }

    public boolean isPickupOnlyExisting() {
        return this.pickupOnlyExisting;
    }

    public void setPickupOnlyExisting(boolean value) {
        this.pickupOnlyExisting = value;
        markDirty();
    }

    public int getPickupListMode() {
        return this.pickupListMode;
    }

    public void setPickupListMode(int mode) {
        this.pickupListMode = clamp(mode, 0, 2);
        markDirty();
    }

    public int getDepositMode() {
        return this.depositMode;
    }

    public void setDepositMode(int mode) {
        this.depositMode = clamp(mode, 0, 3);
        markDirty();
    }

    public boolean isAutoFeed() {
        return this.autoFeed;
    }

    public void setAutoFeed(boolean value) {
        this.autoFeed = value;
        markDirty();
    }

    public boolean isAutoHeal() {
        return this.autoHeal;
    }

    public void setAutoHeal(boolean value) {
        this.autoHeal = value;
        markDirty();
    }

    public boolean isAutoTrash() {
        return this.autoTrash;
    }

    public void setAutoTrash(boolean value) {
        this.autoTrash = value;
        markDirty();
    }

    public int getFeedThreshold() {
        return this.feedThreshold;
    }

    public void setFeedThreshold(int value) {
        this.feedThreshold = clamp(value, 1, 20);
        markDirty();
    }

    public float getHealThreshold() {
        return this.healThreshold;
    }

    public void setHealThreshold(float value) {
        if (value < 0.05F) {
            value = 0.05F;
        }
        if (value > 1.0F) {
            value = 1.0F;
        }
        this.healThreshold = value;
        markDirty();
    }

    public int getTrashMode() {
        return this.trashMode;
    }

    public void setTrashMode(int mode) {
        this.trashMode = clamp(mode, 0, 2);
        markDirty();
    }

    public int getRestockMin() {
        return this.restockMin;
    }

    public int getRestockTarget() {
        return this.restockTarget;
    }

    public void setRestockMin(int value) {
        this.restockMin = clamp(value, 1, 1024);
        if (this.restockTarget < this.restockMin) {
            this.restockTarget = this.restockMin;
        }
        markDirty();
    }

    public void setRestockTarget(int value) {
        this.restockTarget = clamp(value, this.restockMin, 4096);
        markDirty();
    }

    public double getPickupRange() {
        return this.pickupRange;
    }

    public void setPickupRange(double value) {
        if (value < 0.0D) {
            value = 0.0D;
        }
        if (value > 8.0D) {
            value = 8.0D;
        }
        this.pickupRange = value;
        markDirty();
    }

    public int getSortMode() {
        return this.sortMode;
    }

    public void setSortMode(int mode) {
        this.sortMode = ((mode % 3) + 3) % 3;
        markDirty();
    }

    public boolean isDirty() {
        return this.dirty;
    }

    public void markDirty() {
        this.dirty = true;
    }

    public void clearDirty() {
        this.dirty = false;
    }

    private static int clamp(int value, int min, int max) {
        return value < min ? min : (value > max ? max : value);
    }

    // ------------------------------------------------------------------
    // persistence
    // ------------------------------------------------------------------

    public NBTTagCompound writeToNBT() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("Version", VERSION);
        tag.setInteger("Capacity", this.slots.size());

        NBTTagList items = new NBTTagList();
        for (int i = 0; i < this.slots.size(); i++) {
            ItemStack stack = this.slots.get(i);
            if (stack == null || stack.stackSize <= 0) {
                continue;
            }
            NBTTagCompound entry = new NBTTagCompound();
            entry.setInteger("Slot", i);
            int realCount = stack.stackSize;
            // ItemStack NBT stores Count as a byte. Write a count of 1 into the
            // item NBT (so the item's own tag compound is untouched) and keep
            // the real int count in the entry wrapper.
            ItemStack copy = stack.copy();
            copy.stackSize = 1;
            copy.writeToNBT(entry);
            entry.setInteger("BigCount", realCount);
            items.appendTag(entry);
        }
        tag.setTag("Items", items);

        tag.setTag("PickupList", writeList(this.pickupList));
        tag.setTag("RestockList", writeList(this.restockList));
        tag.setTag("RestockSettings", writeRestockSettings());
        tag.setTag("DepositList", writeList(this.depositList));
        tag.setTag("FeedList", writeList(this.feedList));
        tag.setTag("HealList", writeList(this.healList));
        tag.setTag("TrashList", writeList(this.trashList));

        tag.setBoolean("AutoPickup", this.autoPickup);
        tag.setBoolean("AutoRestock", this.autoRestock);
        tag.setBoolean("AutoFeed", this.autoFeed);
        tag.setBoolean("AutoHeal", this.autoHeal);
        tag.setBoolean("AutoTrash", this.autoTrash);
        tag.setBoolean("PickupOnlyExisting", this.pickupOnlyExisting);
        tag.setInteger("PickupListMode", this.pickupListMode);
        tag.setInteger("DepositMode", this.depositMode);
        tag.setInteger("TrashMode", this.trashMode);
        tag.setInteger("RestockMin", this.restockMin);
        tag.setInteger("RestockTarget", this.restockTarget);
        tag.setDouble("PickupRange", this.pickupRange);
        tag.setInteger("SortMode", this.sortMode);
        tag.setInteger("FeedThreshold", this.feedThreshold);
        tag.setFloat("HealThreshold", this.healThreshold);
        return tag;
    }

    private NBTTagList writeRestockSettings() {
        NBTTagList tag = new NBTTagList();
        for (int i = 0; i < this.restockList.size(); i++) {
            ItemKey key = this.restockList.get(i);
            NBTTagCompound entry = new NBTTagCompound();
            entry.setString("Key", key.serialize());
            entry.setInteger("Min", getRestockMin(key));
            entry.setInteger("Target", getRestockTarget(key));
            tag.appendTag(entry);
        }
        return tag;
    }

    private static NBTTagList writeList(List<ItemKey> list) {
        NBTTagList tag = new NBTTagList();
        for (int i = 0; i < list.size(); i++) {
            tag.appendTag(new NBTTagString("", list.get(i).serialize()));
        }
        return tag;
    }

    public void readFromNBT(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        int capacity = tag.getInteger("Capacity");
        if (capacity <= 0) {
            capacity = StorageConfig.initialSlots();
        }
        capacity = Math.max(PAGE_SIZE, Math.min(capacity, MAX_SAVED_SLOTS));
        this.slots.clear();
        ensureSize(capacity);

        NBTTagList items = tag.getTagList("Items");
        for (int i = 0; i < items.tagCount(); i++) {
            NBTTagCompound entry = (NBTTagCompound) items.tagAt(i);
            NBTBase slotTag = entry.getTag("Slot");
            int slot = slotTag instanceof NBTTagInt
                    ? ((NBTTagInt) slotTag).data : entry.getShort("Slot") & 0xFFFF;
            if (slot < 0 || slot >= MAX_SAVED_SLOTS) {
                continue;
            }
            ItemStack stack = ItemStack.loadItemStackFromNBT(entry);
            if (stack == null || stack.stackSize <= 0) {
                continue;
            }
            int realCount = entry.hasKey("BigCount") ? entry.getInteger("BigCount") : stack.stackSize;
            if (realCount <= 0) {
                continue;
            }
            stack.stackSize = Math.min(realCount, maxStored(stack));
            if (slot >= this.slots.size()) {
                ensureSize(Math.min(slot + 1, MAX_SAVED_SLOTS));
            }
            if (slot < this.slots.size()) {
                this.slots.set(slot, stack);
            }
        }

        this.pickupList.clear();
        this.restockList.clear();
        this.restockMins.clear();
        this.restockTargets.clear();
        this.depositList.clear();
        this.feedList.clear();
        this.healList.clear();
        this.trashList.clear();
        readList(tag.getTagList("PickupList"), this.pickupList);
        readList(tag.getTagList("RestockList"), this.restockList);
        readList(tag.getTagList("DepositList"), this.depositList);
        readList(tag.getTagList("FeedList"), this.feedList);
        readList(tag.getTagList("HealList"), this.healList);
        readList(tag.getTagList("TrashList"), this.trashList);

        this.restockMin = clamp(tag.hasKey("RestockMin") ? tag.getInteger("RestockMin") : StorageConfig.restockMin, 1, 1024);
        this.restockTarget = clamp(tag.hasKey("RestockTarget") ? tag.getInteger("RestockTarget") : StorageConfig.restockTarget,
                this.restockMin, 4096);
        this.pickupRange = tag.hasKey("PickupRange") ? tag.getDouble("PickupRange") : StorageConfig.pickupRadius;
        if (this.pickupRange < 0.0D) {
            this.pickupRange = 0.0D;
        }
        if (this.pickupRange > 8.0D) {
            this.pickupRange = 8.0D;
        }

        NBTTagList settings = tag.getTagList("RestockSettings");
        for (int i = 0; i < settings.tagCount(); i++) {
            NBTTagCompound entry = (NBTTagCompound) settings.tagAt(i);
            ItemKey key = ItemKey.parse(entry.getString("Key"));
            if (key != null) {
                int min = clamp(entry.getInteger("Min"), 1, 1024);
                int target = clamp(entry.getInteger("Target"), min, 4096);
                this.restockMins.put(key, min);
                this.restockTargets.put(key, target);
            }
        }

        // Migrate the old single whitelist to both new lists.
        NBTTagList legacy = tag.getTagList("Whitelist");
        boolean hadLegacy = legacy.tagCount() > 0;
        if (hadLegacy) {
            List<ItemKey> old = new ArrayList<ItemKey>();
            readList(legacy, old);
            for (int i = 0; i < old.size(); i++) {
                if (!this.pickupList.contains(old.get(i))) {
                    this.pickupList.add(old.get(i));
                }
                if (!this.restockList.contains(old.get(i))) {
                    this.restockList.add(old.get(i));
                }
            }
        }

        // Every restock entry has its own values; old saves get the defaults.
        for (int i = 0; i < this.restockList.size(); i++) {
            ItemKey key = this.restockList.get(i);
            if (!this.restockMins.containsKey(key)) {
                this.restockMins.put(key, this.restockMin);
            }
            if (!this.restockTargets.containsKey(key)) {
                this.restockTargets.put(key, this.restockTarget);
            }
        }

        this.autoPickup = !tag.hasKey("AutoPickup") || tag.getBoolean("AutoPickup");
        this.autoRestock = !tag.hasKey("AutoRestock") || tag.getBoolean("AutoRestock");
        this.autoFeed = tag.hasKey("AutoFeed") && tag.getBoolean("AutoFeed");
        this.autoHeal = tag.hasKey("AutoHeal") && tag.getBoolean("AutoHeal");
        this.autoTrash = tag.hasKey("AutoTrash") && tag.getBoolean("AutoTrash");
        this.pickupOnlyExisting = !tag.hasKey("PickupOnlyExisting") || tag.getBoolean("PickupOnlyExisting");
        this.pickupListMode = (!tag.hasKey("PickupListMode") && hadLegacy)
                ? LIST_WHITE : clamp(tag.getInteger("PickupListMode"), 0, 2);
        this.depositMode = clamp(tag.hasKey("DepositMode") ? tag.getInteger("DepositMode") : DEPOSIT_EXISTING, 0, 3);
        this.trashMode = clamp(tag.hasKey("TrashMode") ? tag.getInteger("TrashMode") : LIST_OFF, 0, 2);
        this.sortMode = tag.getInteger("SortMode");
        this.feedThreshold = clamp(tag.hasKey("FeedThreshold") ? tag.getInteger("FeedThreshold") : 10, 1, 20);
        this.healThreshold = clampFloat(tag.hasKey("HealThreshold") ? tag.getFloat("HealThreshold") : 0.3F, 0.05F, 1.0F);
        this.dirty = false;
    }

    private static float clampFloat(float value, float min, float max) {
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return value;
    }

    private static void readList(NBTTagList tag, List<ItemKey> out) {
        for (int i = 0; i < tag.tagCount(); i++) {
            NBTTagString entry = (NBTTagString) tag.tagAt(i);
            ItemKey key = ItemKey.parse(entry.data);
            if (key != null && !out.contains(key)) {
                out.add(key);
            }
        }
    }
}
