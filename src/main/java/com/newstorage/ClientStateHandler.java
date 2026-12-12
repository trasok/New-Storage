package com.newstorage;

import com.google.common.io.ByteArrayDataInput;
import com.google.common.io.ByteStreams;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;

@SideOnly(Side.CLIENT)
public final class ClientStateHandler {
    private ClientStateHandler() {
    }

    public static void handle(byte[] data) {
        ByteArrayDataInput input = ByteStreams.newDataInput(data);
        input.readUnsignedByte();
        int windowId = input.readInt();
        int page = input.readInt();
        int totalPages = input.readInt();
        int sortMode = input.readInt();
        boolean autoPickup = input.readBoolean();
        boolean autoRestock = input.readBoolean();
        double pickupRange = input.readDouble();
        int used = input.readInt();
        int capacity = input.readInt();
        String search = input.readUTF();
        int[] counts = new int[ContainerStorageClient.STORAGE_SLOTS];
        for (int i = 0; i < counts.length; i++) {
            counts[i] = input.readInt();
        }

        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.thePlayer == null) {
            return;
        }
        if (!(minecraft.currentScreen instanceof GuiStorage)) {
            return;
        }
        if (minecraft.thePlayer.openContainer == null
                || minecraft.thePlayer.openContainer.windowId != windowId) {
            return;
        }
        if (minecraft.thePlayer.openContainer instanceof ContainerStorageClient) {
            ContainerStorageClient container = (ContainerStorageClient) minecraft.thePlayer.openContainer;
            container.setSettingsMode(false, 0, 0);
            container.setCounts(counts);
        }
        ((GuiStorage) minecraft.currentScreen).applyState(page, totalPages, sortMode, autoPickup, autoRestock,
                pickupRange, used, capacity, search, counts);
    }
}
