package com.newstorage;

import cpw.mods.fml.common.IPlayerTracker;
import net.minecraft.entity.player.EntityPlayer;

public class PlayerTracker implements IPlayerTracker {
    @Override
    public void onPlayerLogin(EntityPlayer player) {
    }

    @Override
    public void onPlayerLogout(EntityPlayer player) {
        StorageManager.onLogout(player);
    }

    @Override
    public void onPlayerChangedDimension(EntityPlayer player) {
        StorageManager.save(player);
    }

    @Override
    public void onPlayerRespawn(EntityPlayer player) {
        StorageManager.save(player);
    }
}
