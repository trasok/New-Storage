package com.newstorage;

import com.google.common.io.ByteArrayDataInput;
import com.google.common.io.ByteStreams;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.FMLLog;
import cpw.mods.fml.common.network.IPacketHandler;
import cpw.mods.fml.common.network.Player;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.INetworkManager;
import net.minecraft.network.packet.Packet250CustomPayload;

public class PacketHandler implements IPacketHandler {
    @Override
    public void onPacketData(INetworkManager manager, Packet250CustomPayload packet, Player player) {
        if (!StoragePackets.CHANNEL.equals(packet.channel) || packet.data == null || packet.data.length == 0) {
            return;
        }
        ByteArrayDataInput input = ByteStreams.newDataInput(packet.data);
        int type = input.readUnsignedByte();
        if (type == StoragePackets.OPEN) {
            if (player instanceof EntityPlayerMP) {
                FMLLog.info("[NewStorage] server received open request from "
                        + ((EntityPlayerMP) player).getCommandSenderName());
                ServerActions.open((EntityPlayerMP) player);
            }
        } else if (type == StoragePackets.ACTION) {
            if (player instanceof EntityPlayerMP) {
                ServerActions.action((EntityPlayerMP) player, input);
            }
        } else if (type == StoragePackets.STATE) {
            if (FMLCommonHandler.instance().getSide().isClient()) {
                StorageMod.proxy.handleState(packet.data);
            }
        } else if (type == StoragePackets.SETTINGS_STATE) {
            if (FMLCommonHandler.instance().getSide().isClient()) {
                StorageMod.proxy.handleSettingsState(packet.data);
            }
        }
    }
}
