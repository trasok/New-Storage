package com.newstorage;

import java.util.EnumSet;

import org.lwjgl.input.Keyboard;

import cpw.mods.fml.client.registry.KeyBindingRegistry;
import cpw.mods.fml.common.FMLLog;
import cpw.mods.fml.common.TickType;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;

@SideOnly(Side.CLIENT)
public class KeyHandler extends KeyBindingRegistry.KeyHandler {
    public static final KeyBinding OPEN = new KeyBinding("key.newstorage.open", Keyboard.KEY_R);

    public KeyHandler() {
        super(new KeyBinding[] { OPEN }, new boolean[] { false });
    }

    @Override
    public void keyDown(EnumSet<TickType> types, KeyBinding keyBinding, boolean tickEnd, boolean isRepeat) {
        // FML 1.6.4 passes isRepeat == true for the first press (it is really
        // the "key state changed" flag), so only filter on tickEnd.
        if (!tickEnd) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.thePlayer == null) {
            return;
        }
        if (minecraft.currentScreen instanceof GuiStorage
                || minecraft.currentScreen instanceof GuiStorageSettings) {
            minecraft.thePlayer.closeScreen();
            minecraft.displayGuiScreen(null);
            FMLLog.info("[NewStorage] open key pressed, GUI closed");
            return;
        }
        if (minecraft.currentScreen != null) {
            return;
        }
        StoragePackets.sendOpen();
        FMLLog.info("[NewStorage] open key pressed, request sent");
    }

    @Override
    public void keyUp(EnumSet<TickType> types, KeyBinding keyBinding, boolean tickEnd) {
    }

    @Override
    public EnumSet<TickType> ticks() {
        return EnumSet.of(TickType.CLIENT);
    }

    @Override
    public String getLabel() {
        return "NewStorageKeys";
    }
}
