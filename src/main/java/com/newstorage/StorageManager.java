package com.newstorage;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

import cpw.mods.fml.common.FMLLog;
import cpw.mods.fml.common.Loader;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;

/**
 * Keeps one StorageData per player or one shared StorageData, depending on
 * the configured storage mode. Data is persisted either in the player's
 * Forge persistent NBT compound, in the world save directory, or in a file
 * outside saves (shared by every world).
 */
public final class StorageManager {
    private static final String PERSISTED_TAG = "PlayerPersisted";
    private static final String ROOT_TAG = "NewStorage";
    private static final String WORLD_FILE = "newstorage.dat";
    private static final String GLOBAL_FILE = "newstorage-global.dat";

    private static final Map<String, StorageData> CACHE = new HashMap<String, StorageData>();
    private static StorageData sharedData;
    private static int sharedMode = -1;
    private static File sharedFile;

    private static Method getEntityData;
    private static boolean reflectionBroken;

    static {
        try {
            getEntityData = Entity.class.getMethod("getEntityData");
        } catch (Throwable t) {
            reflectionBroken = true;
        }
    }

    private StorageManager() {
    }

    public static StorageData get(EntityPlayer player) {
        int mode = StorageConfig.storageMode;
        if (mode == StorageConfig.MODE_PER_WORLD || mode == StorageConfig.MODE_GLOBAL) {
            File expectedFile = sharedFileFor(mode);
            if (sharedData == null || sharedMode != mode || !sameFile(expectedFile, sharedFile)) {
                SharedLoad loaded = loadShared(mode);
                sharedData = loaded.data;
                sharedFile = loaded.file;
                sharedMode = mode;
            }
            return sharedData;
        }

        String name = player.getCommandSenderName();
        StorageData data = CACHE.get(name);
        if (data == null) {
            data = new StorageData();
            NBTTagCompound storage = storageTag(player, false);
            if (storage != null && storage.hasKey(ROOT_TAG)) {
                data.readFromNBT(storage.getCompoundTag(ROOT_TAG));
            }
            CACHE.put(name, data);
        }
        return data;
    }

    public static void save(EntityPlayer player) {
        if (StorageConfig.storageMode != StorageConfig.MODE_PER_PLAYER) {
            saveShared();
            return;
        }
        StorageData data = CACHE.get(player.getCommandSenderName());
        if (data == null) {
            return;
        }
        NBTTagCompound storage = storageTag(player, true);
        if (storage != null) {
            storage.setCompoundTag(ROOT_TAG, data.writeToNBT());
        }
        data.clearDirty();
    }

    public static void saveIfDirty(EntityPlayer player) {
        if (StorageConfig.storageMode != StorageConfig.MODE_PER_PLAYER) {
            if (sharedData != null && sharedData.isDirty()) {
                saveShared();
            }
            return;
        }
        StorageData data = CACHE.get(player.getCommandSenderName());
        if (data != null && data.isDirty()) {
            save(player);
        }
    }

    public static void onLogout(EntityPlayer player) {
        if (StorageConfig.storageMode != StorageConfig.MODE_PER_PLAYER) {
            saveShared();
            return;
        }
        save(player);
        CACHE.remove(player.getCommandSenderName());
    }

    /** Saves the shared storage if one is active, or all online players otherwise. */
    public static void flush() {
        if (StorageConfig.storageMode != StorageConfig.MODE_PER_PLAYER) {
            saveShared();
            return;
        }
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null || server.getConfigurationManager() == null) {
            return;
        }
        java.util.List<?> players = server.getConfigurationManager().playerEntityList;
        for (int i = 0; i < players.size(); i++) {
            saveIfDirty((EntityPlayer) players.get(i));
        }
    }

    public static void onServerStopping() {
        flush();
        CACHE.clear();
        sharedData = null;
        sharedMode = -1;
        sharedFile = null;
    }

    public static boolean switchMode(int newMode) {
        if (newMode == StorageConfig.storageMode) {
            return true;
        }
        flush();
        if (StorageConfig.storageMode != StorageConfig.MODE_PER_PLAYER
                && sharedData != null && sharedData.isDirty()) {
            FMLLog.warning("[NewStorage] storage mode switch aborted because the current storage could not be saved");
            return false;
        }

        SharedLoad target = null;
        if (newMode == StorageConfig.MODE_PER_WORLD || newMode == StorageConfig.MODE_GLOBAL) {
            target = loadShared(newMode);
            if (target.data.isReadOnly()) {
                FMLLog.warning("[NewStorage] storage mode switch aborted because the target storage could not be loaded");
                return false;
            }
        }

        int oldMode = StorageConfig.storageMode;
        StorageConfig.storageMode = newMode;
        if (!StorageConfig.save()) {
            StorageConfig.storageMode = oldMode;
            StorageConfig.save();
            FMLLog.warning("[NewStorage] storage mode switch aborted because the configuration could not be saved");
            return false;
        }

        if (target == null) {
            sharedData = null;
            sharedMode = -1;
            sharedFile = null;
        } else {
            sharedData = target.data;
            sharedMode = newMode;
            sharedFile = target.file;
        }
        MinecraftServer server = MinecraftServer.getServer();
        if (server != null && server.getConfigurationManager() != null) {
            java.util.List<?> players = server.getConfigurationManager().playerEntityList;
            for (int i = 0; i < players.size(); i++) {
                EntityPlayer player = (EntityPlayer) players.get(i);
                if (player.openContainer instanceof ContainerStorage) {
                    ((ContainerStorage) player.openContainer).setData(get(player));
                }
            }
        }
        FMLLog.info("[NewStorage] storage mode switched to " + StorageConfig.modeName(newMode));
        return true;
    }

    private static SharedLoad loadShared(int mode) {
        File file = sharedFileFor(mode);
        StorageData data = null;
        boolean recovered = false;
        if (file == null) {
            data = new StorageData();
            data.setReadOnly(true);
            FMLLog.warning("[NewStorage] shared storage is unavailable because its save file could not be resolved");
            return new SharedLoad(data, null);
        }

        File backup = backupFor(file);
        File temp = new File(file.getPath() + ".tmp");
        if (file.exists()) {
            try {
                data = readShared(file);
            } catch (Throwable t) {
                FMLLog.warning("[NewStorage] failed to read " + file + ": " + t);
            }
        }
        if (data == null && backup.exists()) {
            try {
                data = readShared(backup);
                recovered = true;
                FMLLog.warning("[NewStorage] recovered shared storage from " + backup);
            } catch (Throwable t) {
                FMLLog.warning("[NewStorage] failed to read backup " + backup + ": " + t);
            }
        }
        if (data == null && temp.exists()) {
            try {
                data = readShared(temp);
                recovered = true;
                FMLLog.warning("[NewStorage] recovered shared storage from temporary file " + temp);
            } catch (Throwable t) {
                FMLLog.warning("[NewStorage] failed to read temporary file " + temp + ": " + t);
            }
        }
        if (data == null) {
            data = new StorageData();
            if (file.exists() || backup.exists() || temp.exists()) {
                data.setReadOnly(true);
                FMLLog.warning("[NewStorage] shared storage is read-only; no items will be moved or saved until valid data is loaded");
            }
        } else if (recovered) {
            data.markDirty();
        }
        return new SharedLoad(data, file);
    }

    private static StorageData readShared(File file) throws Exception {
        NBTTagCompound tag = net.minecraft.nbt.CompressedStreamTools.read(file);
        if (tag == null) {
            throw new IOException("empty NBT data");
        }
        StorageData data = new StorageData();
        data.readFromNBT(tag);
        return data;
    }

    private static void saveShared() {
        if (sharedData == null || sharedFile == null || sharedData.isReadOnly()) {
            return;
        }
        try {
            writeShared(sharedData, sharedFile);
            sharedData.clearDirty();
        } catch (Throwable t) {
            FMLLog.warning("[NewStorage] failed to write " + sharedFile + ": " + t);
        }
    }

    private static void writeShared(StorageData data, File target) throws Exception {
        File parent = target.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("could not create " + parent);
        }
        File temp = new File(target.getPath() + ".tmp");
        File backup = backupFor(target);
        File backupTemp = new File(backup.getPath() + ".tmp");

        net.minecraft.nbt.CompressedStreamTools.write(data.writeToNBT(), temp);
        readShared(temp);

        if (target.exists()) {
            boolean readable = true;
            try {
                readShared(target);
            } catch (Throwable t) {
                readable = false;
                FMLLog.warning("[NewStorage] not backing up unreadable file " + target);
            }
            if (readable) {
                copyFile(target, backupTemp);
                replaceFile(backupTemp, backup);
            }
        }
        try {
            replaceFile(temp, target);
        } catch (IOException e) {
            if (!target.exists() && backup.exists()) {
                try {
                    copyFile(backup, target);
                } catch (IOException restoreError) {
                    FMLLog.warning("[NewStorage] failed to restore " + target + ": " + restoreError);
                }
            }
            throw e;
        }
    }

    private static File backupFor(File file) {
        return new File(file.getPath() + ".bak");
    }

    private static boolean sameFile(File a, File b) {
        return a == null ? b == null : a.equals(b);
    }

    private static void replaceFile(File source, File target) throws IOException {
        if (source.renameTo(target)) {
            return;
        }
        if (target.exists() && !target.delete()) {
            throw new IOException("could not replace " + target);
        }
        if (!source.renameTo(target)) {
            throw new IOException("could not move " + source + " to " + target);
        }
    }

    private static void copyFile(File source, File target) throws IOException {
        InputStream input = null;
        OutputStream output = null;
        try {
            input = new BufferedInputStream(new FileInputStream(source));
            output = new BufferedOutputStream(new FileOutputStream(target));
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) >= 0) {
                output.write(buffer, 0, count);
            }
            output.flush();
        } finally {
            if (input != null) {
                try {
                    input.close();
                } catch (IOException ignored) {
                }
            }
            if (output != null) {
                output.close();
            }
        }
    }

    private static final class SharedLoad {
        private final StorageData data;
        private final File file;

        private SharedLoad(StorageData data, File file) {
            this.data = data;
            this.file = file;
        }
    }

    private static File sharedFileFor(int mode) {
        if (mode == StorageConfig.MODE_PER_WORLD) {
            MinecraftServer server = MinecraftServer.getServer();
            if (server == null || server.worldServers == null || server.worldServers.length == 0) {
                return null;
            }
            String worldName = server.worldServers[0].getSaveHandler().getWorldDirectoryName();
            File base = server.getFile("");
            File saves = server.isDedicatedServer() ? base : new File(base, "saves");
            return new File(new File(saves, worldName), WORLD_FILE);
        }
        if (mode == StorageConfig.MODE_GLOBAL) {
            return new File(Loader.instance().getConfigDir(), GLOBAL_FILE);
        }
        return null;
    }

    private static NBTTagCompound storageTag(EntityPlayer player, boolean create) {
        NBTTagCompound root = persistedTag(player);
        if (root == null) {
            return null;
        }
        if (!root.hasKey(PERSISTED_TAG)) {
            if (!create) {
                return null;
            }
            root.setCompoundTag(PERSISTED_TAG, new NBTTagCompound());
        }
        return root.getCompoundTag(PERSISTED_TAG);
    }

    private static NBTTagCompound persistedTag(EntityPlayer player) {
        if (reflectionBroken || getEntityData == null) {
            return null;
        }
        try {
            return (NBTTagCompound) getEntityData.invoke(player);
        } catch (Throwable t) {
            reflectionBroken = true;
            return null;
        }
    }
}
