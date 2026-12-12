package com.newstorage;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Client only flag used while swapping between the storage and settings views. */
@SideOnly(Side.CLIENT)
public final class StorageClientState {
    public static boolean switchingGui;

    private StorageClientState() {
    }
}
