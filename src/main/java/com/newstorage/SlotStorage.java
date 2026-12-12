package com.newstorage;

import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/**
 * A slot whose contents live in the backing StorageData through the current
 * page view of ContainerStorage.
 */
public class SlotStorage extends Slot {
    private final ContainerStorage container;
    private final int index;

    public SlotStorage(ContainerStorage container, int index, int x, int y) {
        super(DummyInventory.INSTANCE, index, x, y);
        this.container = container;
        this.index = index;
    }

    @Override
    public ItemStack getStack() {
        ItemStack stack = this.container.getViewStack(this.index);
        if (stack == null) {
            return null;
        }
        // Display a single item so vanilla never tries to draw or move a huge
        // count through the byte-sized item stack packets. The real count is
        // sent separately and drawn by GuiStorage.
        ItemStack display = stack.copy();
        display.stackSize = 1;
        return display;
    }

    @Override
    public void putStack(ItemStack stack) {
        this.container.setViewStack(this.index, stack);
        onSlotChanged();
    }

    @Override
    public ItemStack decrStackSize(int amount) {
        return this.container.decrViewStack(this.index, amount);
    }

    @Override
    public boolean getHasStack() {
        return getStack() != null;
    }

    @Override
    public boolean isItemValid(ItemStack stack) {
        return stack != null;
    }

    @Override
    public int getSlotStackLimit() {
        return 64;
    }

    @Override
    public void onSlotChanged() {
    }

    /** Placeholder inventory, never actually used because all accessors are overridden. */
    public static final class DummyInventory implements IInventory {
        public static final DummyInventory INSTANCE = new DummyInventory();
        private final ItemStack[] stacks = new ItemStack[StorageData.PAGE_SIZE];

        private DummyInventory() {
        }

        public int getSizeInventory() {
            return this.stacks.length;
        }

        public ItemStack getStackInSlot(int slot) {
            return this.stacks[slot];
        }

        public ItemStack decrStackSize(int slot, int amount) {
            return null;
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
