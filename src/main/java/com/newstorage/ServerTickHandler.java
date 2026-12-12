package com.newstorage;

import java.util.EnumSet;
import java.util.List;

import cpw.mods.fml.common.FMLLog;
import cpw.mods.fml.common.ITickHandler;
import cpw.mods.fml.common.TickType;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionEffect;
import net.minecraft.server.MinecraftServer;

/**
 * Server tick work: automatic pickup, automatic restock and periodic saves.
 */
public class ServerTickHandler implements ITickHandler {
    private int tick;

    @Override
    public void tickStart(EnumSet<TickType> types, Object... data) {
    }

    @Override
    public void tickEnd(EnumSet<TickType> types, Object... data) {
        if (!types.contains(TickType.SERVER)) {
            return;
        }
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null || server.getConfigurationManager() == null) {
            return;
        }

        this.tick++;
        List<?> players = server.getConfigurationManager().playerEntityList;
        if (players == null || players.isEmpty()) {
            return;
        }

        if (this.tick % 5 == 0) {
            for (int i = 0; i < players.size(); i++) {
                pickup((EntityPlayerMP) players.get(i));
            }
        }
        if (this.tick % 40 == 0) {
            for (int i = 0; i < players.size(); i++) {
                restock((EntityPlayerMP) players.get(i));
            }
        }
        if (this.tick % 10 == 0) {
            for (int i = 0; i < players.size(); i++) {
                EntityPlayerMP player = (EntityPlayerMP) players.get(i);
                feed(player);
                heal(player);
            }
        }
        if (this.tick % 20 == 0) {
            for (int i = 0; i < players.size(); i++) {
                EntityPlayerMP player = (EntityPlayerMP) players.get(i);
                if (player.openContainer instanceof ContainerStorage
                        && !((ContainerStorage) player.openContainer).isSettingsMode()) {
                    ContainerStorage container = (ContainerStorage) player.openContainer;
                    container.refresh();
                    StoragePackets.sendState(player, container);
                }
            }
        }
        if (this.tick % 100 == 0) {
            for (int i = 0; i < players.size(); i++) {
                StorageManager.saveIfDirty((EntityPlayerMP) players.get(i));
            }
        }
    }

    private void pickup(EntityPlayerMP player) {
        if (!player.isEntityAlive() || player.worldObj == null) {
            return;
        }
        StorageData data = StorageManager.get(player);
        if (!data.isAutoPickup()) {
            return;
        }
        double radius = data.getPickupRange();
        if (radius <= 0.0D) {
            return;
        }
        List<?> entities = player.worldObj.getEntitiesWithinAABB(EntityItem.class,
                player.boundingBox.expand(radius, 1.0D, radius));
        for (int i = 0; i < entities.size(); i++) {
            EntityItem item = (EntityItem) entities.get(i);
            if (item.isDead || item.delayBeforeCanPickup > 0) {
                continue;
            }
            ItemStack stack = item.getEntityItem();
            if (stack == null || stack.stackSize <= 0) {
                continue;
            }
            if (!data.isPickupAllowed(stack)) {
                continue;
            }
            ItemStack rest = data.insert(stack.copy());
            int moved = stack.stackSize - (rest == null ? 0 : rest.stackSize);
            if (moved <= 0) {
                continue;
            }
            if (rest == null) {
                item.setDead();
            } else {
                item.setEntityItemStack(rest);
            }
            player.worldObj.playSoundAtEntity(player, "random.pop", 0.2F, 1.0F);
            data.markDirty();
        }
    }

    private void restock(EntityPlayerMP player) {
        if (!player.isEntityAlive()) {
            return;
        }
        StorageData data = StorageManager.get(player);
        if (!data.isAutoRestock() || data.getRestockList().isEmpty()) {
            return;
        }
        for (int i = 0; i < data.getRestockList().size(); i++) {
            ItemKey key = data.getRestockList().get(i);
            int minimum = data.getRestockMin(key);
            int target = data.getRestockTarget(key);
            int have = count(player, key);
            if (have >= minimum) {
                continue;
            }
            int missing = target - have;
            if (missing <= 0) {
                continue;
            }
            List<ItemStack> taken = data.extract(key, missing);
            for (int j = 0; j < taken.size(); j++) {
                ItemStack stack = taken.get(j);
                ItemStack copy = stack.copy();
                player.inventory.addItemStackToInventory(copy);
                if (copy.stackSize > 0) {
                    ItemStack rest = data.insert(copy);
                    if (rest != null && rest.stackSize > 0) {
                        player.inventory.addItemStackToInventory(rest);
                        if (rest.stackSize > 0) {
                            player.dropPlayerItem(rest);
                        }
                    }
                }
            }
        }
        if (data.isDirty()) {
            StorageManager.save(player);
        }
    }

    private static int count(EntityPlayerMP player, ItemKey key) {
        int total = 0;
        ItemStack[] inventory = player.inventory.mainInventory;
        for (int i = 0; i < inventory.length; i++) {
            ItemStack stack = inventory[i];
            if (stack != null && key.matches(stack)) {
                total += stack.stackSize;
            }
        }
        return total;
    }

    /** 自动吃食物：从仓库按白名单顺序找食物，直接恢复饥饿值，不需要进玩家背包。 */
    private static void feed(EntityPlayerMP player) {
        if (!player.isEntityAlive() || player.worldObj == null) {
            return;
        }
        StorageData data = StorageManager.get(player);
        if (!data.isAutoFeed() || data.getFeedList().isEmpty()) {
            return;
        }
        int level = player.getFoodStats().getFoodLevel();
        if (level >= data.getFeedThreshold()) {
            return;
        }
        FMLLog.info("[NewStorage] feed trigger level=" + level + "<" + data.getFeedThreshold()
                + " listSize=" + data.getFeedList().size());
        for (int i = 0; i < data.getFeedList().size(); i++) {
            ItemKey key = data.getFeedList().get(i);
            List<ItemStack> taken = data.extract(key, 1);
            if (taken.isEmpty()) {
                continue;
            }
            ItemStack consumed = taken.get(0);
            Item item = consumed.getItem();
            if (item instanceof ItemFood) {
                ItemFood food = (ItemFood) item;
                player.getFoodStats().addStats(food.getHealAmount(), food.getSaturationModifier());
                FMLLog.info("[NewStorage] feed consumed " + consumed.getDisplayName()
                        + " heal=" + food.getHealAmount());
            } else {
                FMLLog.warning("[NewStorage] feed list entry is not ItemFood: " + consumed);
            }
            if (data.isDirty()) {
                StorageManager.save(player);
            }
            return;
        }
        FMLLog.info("[NewStorage] feed triggered but none of " + data.getFeedList().size()
                + " white-list items were found in storage");
    }

    /** 自动用药剂：从仓库按白名单顺序找药剂，直接给玩家加效果，不进背包。 */
    private static void heal(EntityPlayerMP player) {
        if (!player.isEntityAlive() || player.worldObj == null) {
            return;
        }
        StorageData data = StorageManager.get(player);
        if (!data.isAutoHeal() || data.getHealList().isEmpty()) {
            return;
        }
        float pct = player.getHealth() / Math.max(1.0F, player.getMaxHealth());
        if (pct > data.getHealThreshold()) {
            return;
        }
        FMLLog.info("[NewStorage] heal trigger pct=" + String.format("%.2f", pct)
                + "<=" + String.format("%.2f", data.getHealThreshold())
                + " listSize=" + data.getHealList().size());
        for (int i = 0; i < data.getHealList().size(); i++) {
            ItemKey key = data.getHealList().get(i);
            List<ItemStack> taken = data.extract(key, 1);
            if (taken.isEmpty()) {
                continue;
            }
            ItemStack consumed = taken.get(0);
            Item item = consumed.getItem();
            if (item instanceof ItemPotion) {
                List<?> effects = ((ItemPotion) item).getEffects(consumed);
                if (effects != null) {
                    for (Object obj : effects) {
                        player.addPotionEffect((PotionEffect) obj);
                    }
                }
                FMLLog.info("[NewStorage] heal consumed " + consumed.getDisplayName());
            } else {
                FMLLog.warning("[NewStorage] heal list entry is not ItemPotion: " + consumed);
            }
            if (data.isDirty()) {
                StorageManager.save(player);
            }
            return;
        }
        FMLLog.info("[NewStorage] heal triggered but none of " + data.getHealList().size()
                + " white-list items were found in storage");
    }

    @Override
    public EnumSet<TickType> ticks() {
        return EnumSet.of(TickType.SERVER);
    }

    @Override
    public String getLabel() {
        return "NewStorage";
    }
}
