package com.newstorage;

import com.google.common.io.ByteArrayDataInput;
import com.google.common.io.ByteStreams;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;

@SideOnly(Side.CLIENT)
public final class ClientSettingsStateHandler {
    private ClientSettingsStateHandler() {
    }

    public static void handle(byte[] data) {
        ByteArrayDataInput input = ByteStreams.newDataInput(data);
        input.readUnsignedByte();
        int windowId = input.readInt();
        int category = input.readInt();
        int page = input.readInt();
        int totalPages = input.readInt();
        boolean pickupOnlyExisting = input.readBoolean();
        int pickupListMode = input.readInt();
        int depositMode = input.readInt();
        int restockSelected = input.readInt();
        int restockSelMin = input.readInt();
        int restockSelTarget = input.readInt();
        int storageMode = input.readInt();
        int pickupCount = input.readInt();
        int restockCount = input.readInt();
        int depositCount = input.readInt();

        boolean autoFeed = false;
        boolean autoHeal = false;
        boolean autoTrash = false;
        int feedThreshold = 10;
        float healThreshold = 0.3F;
        int trashMode = 0;
        int feedCount = 0;
        int healCount = 0;
        int trashCount = 0;
        try {
            autoFeed = input.readBoolean();
            autoHeal = input.readBoolean();
            autoTrash = input.readBoolean();
            feedThreshold = input.readInt();
            healThreshold = input.readFloat();
            trashMode = input.readInt();
            feedCount = input.readInt();
            healCount = input.readInt();
            trashCount = input.readInt();
        } catch (Throwable ignored) {
            // 旧服务端不会发送这些字段，保持默认值
        }

        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.thePlayer == null) {
            return;
        }
        if (!(minecraft.currentScreen instanceof GuiStorageSettings)) {
            return;
        }
        if (minecraft.thePlayer.openContainer == null
                || minecraft.thePlayer.openContainer.windowId != windowId) {
            return;
        }
        if (minecraft.thePlayer.openContainer instanceof ContainerStorageClient) {
            ((ContainerStorageClient) minecraft.thePlayer.openContainer).setSettingsMode(true, category, page);
        }
        ((GuiStorageSettings) minecraft.currentScreen).applyState(category, page, totalPages,
                pickupOnlyExisting, pickupListMode, depositMode, restockSelected, restockSelMin, restockSelTarget,
                storageMode, pickupCount, restockCount, depositCount,
                autoFeed, autoHeal, autoTrash, feedThreshold, healThreshold, trashMode,
                feedCount, healCount, trashCount);
    }
}
