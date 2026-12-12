package com.newstorage;

import com.google.common.io.ByteArrayDataOutput;
import com.google.common.io.ByteStreams;

import cpw.mods.fml.common.network.PacketDispatcher;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.packet.Packet250CustomPayload;

/**
 * Packet layout used by the mod. All packets are carried by the
 * "newstorage" channel.
 */
public final class StoragePackets {
    public static final String CHANNEL = "newstorage";

    public static final int OPEN = 1;
    public static final int STATE = 2;
    public static final int ACTION = 3;
    public static final int SETTINGS_STATE = 4;

    public static final int ACTION_PAGE_NEXT = 0;
    public static final int ACTION_PAGE_PREV = 1;
    public static final int ACTION_SEARCH = 2;
    public static final int ACTION_SORT = 3;
    public static final int ACTION_TOGGLE_PICKUP = 4;
    public static final int ACTION_TOGGLE_RESTOCK = 5;
    public static final int ACTION_MIN = 6;
    public static final int ACTION_TARGET = 7;
    public static final int ACTION_DEPOSIT_ALL = 8;
    public static final int ACTION_PICKUP_ONLY = 9;
    public static final int ACTION_PICKUP_MODE = 10;
    public static final int ACTION_DEPOSIT_MODE = 11;
    public static final int ACTION_STORAGE_MODE = 12;
    public static final int ACTION_ENTER_SETTINGS = 13;
    public static final int ACTION_EXIT_SETTINGS = 14;
    public static final int ACTION_SETTINGS_TAB = 15;
    public static final int ACTION_SETTINGS_PAGE = 16;
    public static final int ACTION_SET_PAGE = 17;
    public static final int ACTION_PICKUP_RANGE = 18;
    public static final int ACTION_RESTOCK_SELECT = 19;
    public static final int ACTION_RESTOCK_MIN = 20;
    public static final int ACTION_RESTOCK_TARGET = 21;
    public static final int ACTION_TOGGLE_FEED = 22;
    public static final int ACTION_TOGGLE_HEAL = 23;
    public static final int ACTION_TOGGLE_TRASH = 24;
    public static final int ACTION_FEED_THRESHOLD = 25;
    public static final int ACTION_HEAL_THRESHOLD = 26;
    public static final int ACTION_TRASH_MODE = 27;

    private StoragePackets() {
    }

    public static void sendOpen() {
        ByteArrayDataOutput out = ByteStreams.newDataOutput();
        out.writeByte(OPEN);
        PacketDispatcher.sendPacketToServer(PacketDispatcher.getPacket(CHANNEL, out.toByteArray()));
    }

    public static void sendAction(int action) {
        ByteArrayDataOutput out = ByteStreams.newDataOutput();
        out.writeByte(ACTION);
        out.writeByte(action);
        PacketDispatcher.sendPacketToServer(PacketDispatcher.getPacket(CHANNEL, out.toByteArray()));
    }

    public static void sendAction(int action, int value) {
        ByteArrayDataOutput out = ByteStreams.newDataOutput();
        out.writeByte(ACTION);
        out.writeByte(action);
        out.writeInt(value);
        PacketDispatcher.sendPacketToServer(PacketDispatcher.getPacket(CHANNEL, out.toByteArray()));
    }

    public static void sendAction(int action, String value) {
        ByteArrayDataOutput out = ByteStreams.newDataOutput();
        out.writeByte(ACTION);
        out.writeByte(action);
        out.writeUTF(value == null ? "" : value);
        PacketDispatcher.sendPacketToServer(PacketDispatcher.getPacket(CHANNEL, out.toByteArray()));
    }

    /** State for the normal storage screen. */
    public static void sendState(EntityPlayerMP player, ContainerStorage container) {
        StorageData data = container.getData();
        ByteArrayDataOutput out = ByteStreams.newDataOutput();
        out.writeByte(STATE);
        out.writeInt(container.windowId);
        out.writeInt(container.getPage());
        out.writeInt(container.getTotalPages());
        out.writeInt(data.getSortMode());
        out.writeBoolean(data.isAutoPickup());
        out.writeBoolean(data.isAutoRestock());
        out.writeDouble(data.getPickupRange());
        out.writeInt(data.usedSlots());
        out.writeInt(data.size());
        out.writeUTF(container.getSearch());
        int[] counts = container.getVisibleCounts();
        for (int i = 0; i < counts.length; i++) {
            out.writeInt(counts[i]);
        }
        player.playerNetServerHandler.sendPacketToPlayer(PacketDispatcher.getPacket(CHANNEL, out.toByteArray()));
    }

    /** State for the settings screen (same window id, different UI mode). */
    public static void sendSettingsState(EntityPlayerMP player, ContainerStorage container) {
        StorageData data = container.getData();
        ByteArrayDataOutput out = ByteStreams.newDataOutput();
        out.writeByte(SETTINGS_STATE);
        out.writeInt(container.windowId);
        out.writeInt(container.getSettingsCategory());
        out.writeInt(container.getSettingsPage());
        out.writeInt(container.getSettingsTotalPages());
        out.writeBoolean(data.isPickupOnlyExisting());
        out.writeInt(data.getPickupListMode());
        out.writeInt(data.getDepositMode());
        int selected = container.getRestockSelected();
        ItemKey selectedKey = container.getSelectedRestockKey();
        out.writeInt(selected);
        out.writeInt(selectedKey == null ? 0 : data.getRestockMin(selectedKey));
        out.writeInt(selectedKey == null ? 0 : data.getRestockTarget(selectedKey));
        out.writeInt(StorageConfig.storageMode);
        out.writeInt(container.getSettingsCount(ContainerStorage.SETTINGS_PICKUP));
        out.writeInt(container.getSettingsCount(ContainerStorage.SETTINGS_RESTOCK));
        out.writeInt(container.getSettingsCount(ContainerStorage.SETTINGS_DEPOSIT));
        out.writeBoolean(data.isAutoFeed());
        out.writeBoolean(data.isAutoHeal());
        out.writeBoolean(data.isAutoTrash());
        out.writeInt(data.getFeedThreshold());
        out.writeFloat(data.getHealThreshold());
        out.writeInt(data.getTrashMode());
        out.writeInt(container.getSettingsCount(ContainerStorage.SETTINGS_FEED));
        out.writeInt(container.getSettingsCount(ContainerStorage.SETTINGS_HEAL));
        out.writeInt(container.getSettingsCount(ContainerStorage.SETTINGS_TRASH));
        player.playerNetServerHandler.sendPacketToPlayer(PacketDispatcher.getPacket(CHANNEL, out.toByteArray()));
    }
}
