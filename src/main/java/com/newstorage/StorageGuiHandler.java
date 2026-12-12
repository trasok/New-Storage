package com.newstorage;

import cpw.mods.fml.common.network.IGuiHandler;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

/**
 * Standard 1.6.4 FML GUI handler. Using FML's openGui flow means the client
 * container is installed by GuiContainer.initGui() and the window id is
 * assigned and synchronized by FML, instead of doing that by hand.
 */
public class StorageGuiHandler implements IGuiHandler {
    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        return new ContainerStorage(player, StorageManager.get(player));
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        return StorageMod.proxy.createClientGui(player);
    }
}
