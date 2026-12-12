package com.newstorage;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;

import cpw.mods.fml.common.FMLLog;
import net.minecraftforge.common.Configuration;
import net.minecraftforge.common.Property;

/**
 * Global, file based configuration. Per player options live in StorageData.
 */
public final class StorageConfig {
    public static final int MODE_PER_PLAYER = 0;
    public static final int MODE_PER_WORLD = 1;
    public static final int MODE_GLOBAL = 2;

    public static int initialPages = 6;
    public static int maxPages = 200;
    public static int restockMin = 16;
    public static int restockTarget = 64;
    public static boolean autoPickupDefault = true;
    public static boolean autoRestockDefault = true;
    public static double pickupRadius = 0.0D;
    public static int storageMode = MODE_PER_PLAYER;

    private static Configuration config;
    private static File modeFile;

    private StorageConfig() {
    }

    public static int initialSlots() {
        return initialPages * StorageData.PAGE_SIZE;
    }

    public static int maxSlots() {
        return maxPages * StorageData.PAGE_SIZE;
    }

    public static void load(File file) {
        config = new Configuration(file);
        config.load();

        Property initial = config.get(Configuration.CATEGORY_GENERAL, "initialPages", 6,
                "Number of 9x6 pages a new storage starts with.");
        initialPages = clamp(initial.getInt(6), 1, 512);

        Property maximum = config.get(Configuration.CATEGORY_GENERAL, "maxPages", 200,
                "Maximum number of pages the storage may grow to.");
        maxPages = clamp(maximum.getInt(200), initialPages, 4096);

        Property pickup = config.get(Configuration.CATEGORY_GENERAL, "pickupEnabledByDefault", true,
                "New players start with automatic pickup enabled.");
        autoPickupDefault = pickup.getBoolean(true);

        Property restock = config.get(Configuration.CATEGORY_GENERAL, "restockEnabledByDefault", true,
                "New players start with automatic restock enabled.");
        autoRestockDefault = restock.getBoolean(true);

        Property min = config.get(Configuration.CATEGORY_GENERAL, "restockMin", 16,
                "When a watched item drops below this amount it gets restocked.");
        restockMin = clamp(min.getInt(16), 1, 1024);

        Property target = config.get(Configuration.CATEGORY_GENERAL, "restockTarget", 64,
                "Amount to restock a watched item up to.");
        restockTarget = clamp(target.getInt(64), restockMin, 4096);

        Property radius = config.get(Configuration.CATEGORY_GENERAL, "pickupRadius", 0.0D,
                "Extra magnet radius (in blocks). 0 disables it; the pickup event still handles normal pickup range.");
        pickupRadius = Math.max(0.0D, Math.min(8.0D, radius.getDouble(0.0D)));

        Property mode = config.get(Configuration.CATEGORY_GENERAL, "storageMode", MODE_PER_PLAYER,
                "0 = per player (player NBT, per save), 1 = per save world file, 2 = global file outside saves.");
        storageMode = clamp(mode.getInt(MODE_PER_PLAYER), 0, 2);

        // The in-game setting is kept in a tiny side file because
        // Configuration has no public setter for an existing property.
        File parent = file.getParentFile();
        modeFile = new File(parent == null ? new File(".") : parent, "newstorage-mode.txt");
        File modeBackup = modeBackupFile();
        File modeTemp = new File(modeFile.getPath() + ".tmp");
        if (modeFile.exists() || modeBackup.exists() || modeTemp.exists()) {
            Integer savedMode = readMode(modeFile);
            if (savedMode == null) {
                savedMode = readMode(modeBackup);
            }
            if (savedMode == null) {
                savedMode = readMode(modeTemp);
            }
            if (savedMode != null) {
                storageMode = clamp(savedMode.intValue(), 0, 2);
            } else {
                FMLLog.warning("[NewStorage] could not read the storage mode file or its backup; using the main configuration");
            }
        }

        config.save();
    }

    public static boolean save() {
        boolean saved = true;
        if (modeFile != null) {
            saved = saveMode();
        }
        if (config != null) {
            try {
                config.save();
            } catch (Throwable t) {
                saved = false;
                FMLLog.warning("[NewStorage] failed to save the main configuration: " + t);
            }
        }
        return saved;
    }

    private static boolean saveMode() {
        File temp = new File(modeFile.getPath() + ".tmp");
        File backup = modeBackupFile();
        File backupTemp = new File(backup.getPath() + ".tmp");
        try {
            writeMode(temp, storageMode);
            Integer check = readMode(temp);
            if (check == null || check.intValue() != storageMode) {
                throw new IOException("could not verify " + temp);
            }

            Integer previous = readMode(modeFile);
            if (previous != null) {
                writeMode(backupTemp, previous.intValue());
                replaceFile(backupTemp, backup);
            }
            replaceFile(temp, modeFile);
            return true;
        } catch (Throwable t) {
            FMLLog.warning("[NewStorage] failed to save " + modeFile + ": " + t);
            return false;
        }
    }

    private static void writeMode(File file, int mode) throws IOException {
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("could not create " + parent);
        }
        FileWriter writer = null;
        try {
            writer = new FileWriter(file);
            writer.write(Integer.toString(mode));
            writer.flush();
        } finally {
            if (writer != null) {
                writer.close();
            }
        }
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

    private static File modeBackupFile() {
        return new File(modeFile.getPath() + ".bak");
    }

    private static Integer readMode(File file) {
        if (file == null || !file.exists()) {
            return null;
        }
        BufferedReader reader = null;
        try {
            reader = new BufferedReader(new FileReader(file));
            String line = reader.readLine();
            if (line != null) {
                return Integer.valueOf(line.trim());
            }
        } catch (Throwable ignored) {
        } finally {
            try {
                if (reader != null) {
                    reader.close();
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    public static String modeName(int mode) {
        if (mode == MODE_PER_WORLD) {
            return "世界";
        }
        if (mode == MODE_GLOBAL) {
            return "全局";
        }
        return "单人";
    }

    private static int clamp(int value, int min, int max) {
        return value < min ? min : (value > max ? max : value);
    }
}
