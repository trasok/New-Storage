package com.newstorage;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStoppingEvent;
import cpw.mods.fml.common.network.NetworkMod;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.common.registry.TickRegistry;
import cpw.mods.fml.relauncher.Side;
import net.minecraftforge.common.MinecraftForge;

@Mod(modid = StorageMod.MODID, name = "New Storage", version = StorageMod.VERSION)
@NetworkMod(channels = { StoragePackets.CHANNEL }, packetHandler = PacketHandler.class,
        clientSideRequired = true, serverSideRequired = false)
public class StorageMod {
    public static final String MODID = "newstorage";
    public static final String VERSION = "1.0.0";

    public static StorageMod instance;

    @SidedProxy(clientSide = "com.newstorage.ClientProxy", serverSide = "com.newstorage.CommonProxy")
    public static CommonProxy proxy;

    public StorageMod() {
        instance = this;
    }

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        StorageConfig.load(event.getSuggestedConfigurationFile());
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        cpw.mods.fml.common.FMLLog.info("[NewStorage] mod init, side "
                + cpw.mods.fml.common.FMLCommonHandler.instance().getSide());
        TickRegistry.registerTickHandler(new ServerTickHandler(), Side.SERVER);
        GameRegistry.registerPlayerTracker(new PlayerTracker());
        NetworkRegistry.instance().registerGuiHandler(this, new StorageGuiHandler());
        MinecraftForge.EVENT_BUS.register(new PickupHandler());
        proxy.init();
    }

    @Mod.EventHandler
    public void serverStopping(FMLServerStoppingEvent event) {
        StorageManager.onServerStopping();
    }

    public static StorageMod instance() {
        return instance;
    }
}
