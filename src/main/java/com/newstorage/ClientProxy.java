package com.newstorage;

import cpw.mods.fml.client.registry.KeyBindingRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.player.EntityPlayer;

@SideOnly(Side.CLIENT)
public class ClientProxy extends CommonProxy {
    @Override
    public void init() {
        KeyBindingRegistry.registerKeyBinding(new KeyHandler());
        cpw.mods.fml.common.FMLLog.info("[NewStorage] client proxy init, R key registered");
    }

    @Override
    public Object createClientGui(EntityPlayer player) {
        cpw.mods.fml.common.FMLLog.info("[NewStorage] creating client GUI");
        return new GuiStorage(new ContainerStorageClient(player));
    }

    @Override
    public void handleState(byte[] data) {
        ClientStateHandler.handle(data);
    }

    @Override
    public void handleSettingsState(byte[] data) {
        ClientSettingsStateHandler.handle(data);
    }
}
