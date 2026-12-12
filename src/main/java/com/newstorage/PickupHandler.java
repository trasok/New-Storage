package com.newstorage;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.event.ForgeSubscribe;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;

/**
 * Intercepts the vanilla pickup event, before the item is added to the
 * player inventory, and moves it into the storage when the rules allow it.
 */
public class PickupHandler {
    @ForgeSubscribe
    public void onPickup(EntityItemPickupEvent event) {
        EntityPlayer player = event.entityPlayer;
        if (player == null || player.worldObj == null || player.worldObj.isRemote) {
            return;
        }
        EntityItem entity = event.item;
        if (entity == null || entity.isDead || entity.delayBeforeCanPickup > 0) {
            return;
        }
        ItemStack stack = entity.getEntityItem();
        if (stack == null || stack.stackSize <= 0) {
            return;
        }
        StorageData data = StorageManager.get(player);

        // 自动垃圾桶优先：匹配则直接删除
        if (data.isAutoTrash() && data.isTrashAllowed(stack)) {
            event.setCanceled(true);
            entity.setDead();
            return;
        }

        if (!data.isAutoPickup() || !data.isPickupAllowed(stack)) {
            return;
        }
        ItemStack rest = data.insert(stack.copy());
        int moved = stack.stackSize - (rest == null ? 0 : rest.stackSize);
        if (moved <= 0) {
            return;
        }
        event.setCanceled(true);
        if (rest == null) {
            entity.setDead();
        } else {
            entity.setEntityItemStack(rest);
        }
        data.markDirty();
        player.worldObj.playSoundAtEntity(player, "random.pop", 0.2F, 1.0F);
    }
}
