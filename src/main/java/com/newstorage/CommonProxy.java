package com.newstorage;

import net.minecraft.entity.player.EntityPlayer;

/**
 * Common side proxy. Client only functionality lives in ClientProxy so this
 * class can safely be loaded on a dedicated server.
 */
public class CommonProxy {
    public void init() {
    }

    /** Returns the client GUI object, or null on a dedicated server. */
    public Object createClientGui(EntityPlayer player) {
        return null;
    }

    public void handleState(byte[] data) {
    }

    public void handleSettingsState(byte[] data) {
    }
}
