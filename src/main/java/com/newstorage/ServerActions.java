package com.newstorage;

import com.google.common.io.ByteArrayDataInput;

import cpw.mods.fml.common.FMLLog;
import cpw.mods.fml.common.network.FMLNetworkHandler;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;

/**
 * All server side reactions to client packets.
 */
public final class ServerActions {
    private ServerActions() {
    }

    public static void open(EntityPlayerMP player) {
        FMLNetworkHandler.openGui(player, StorageMod.instance, 0, player.worldObj, 0, 0, 0);
        Container open = player.openContainer;
        if (open instanceof ContainerStorage) {
            ContainerStorage container = (ContainerStorage) open;
            StoragePackets.sendState(player, container);
            FMLLog.info("[NewStorage] opened storage, window " + container.windowId);
        } else {
            FMLLog.warning("[NewStorage] openGui did not install a ContainerStorage");
        }
    }

    public static void action(EntityPlayerMP player, ByteArrayDataInput input) {
        Container open = player.openContainer;
        if (!(open instanceof ContainerStorage)) {
            return;
        }
        ContainerStorage container = (ContainerStorage) open;
        StorageData data = container.getData();
        int action = input.readUnsignedByte();

        if (action == StoragePackets.ACTION_ENTER_SETTINGS) {
            container.setSettingsMode(true);
            container.refresh();
            return;
        }
        if (action == StoragePackets.ACTION_EXIT_SETTINGS) {
            container.setSettingsMode(false);
            container.rebuildView();
            container.detectAndSendChanges();
            StoragePackets.sendState(player, container);
            StorageManager.save(player);
            return;
        }

        if (container.isSettingsMode()) {
            settingsAction(player, container, data, action, input);
            container.refresh();
            StorageManager.save(player);
            return;
        }

        storageAction(player, container, data, action, input);
        container.refresh();
        StoragePackets.sendState(player, container);
        StorageManager.save(player);
    }

    private static void storageAction(EntityPlayerMP player, ContainerStorage container, StorageData data,
            int action, ByteArrayDataInput input) {
        switch (action) {
            case StoragePackets.ACTION_PAGE_NEXT:
                container.setPage(container.getPage() + 1);
                break;
            case StoragePackets.ACTION_PAGE_PREV:
                container.setPage(container.getPage() - 1);
                break;
            case StoragePackets.ACTION_SET_PAGE:
                container.setPage(input.readInt());
                break;
            case StoragePackets.ACTION_SEARCH:
                container.setSearch(input.readUTF());
                break;
            case StoragePackets.ACTION_SORT:
                data.sort((data.getSortMode() + 1) % 3);
                container.rebuildView();
                break;
            case StoragePackets.ACTION_TOGGLE_PICKUP:
                data.setAutoPickup(!data.isAutoPickup());
                break;
            case StoragePackets.ACTION_TOGGLE_RESTOCK:
                data.setAutoRestock(!data.isAutoRestock());
                break;
            case StoragePackets.ACTION_MIN:
                data.setRestockMin(data.getRestockMin() + input.readInt());
                break;
            case StoragePackets.ACTION_TARGET:
                data.setRestockTarget(data.getRestockTarget() + input.readInt());
                break;
            case StoragePackets.ACTION_PICKUP_RANGE:
                data.setPickupRange(data.getPickupRange() + input.readInt() / 10.0D);
                break;
            case StoragePackets.ACTION_DEPOSIT_ALL:
                depositInventory(player, data);
                break;
            default:
                break;
        }
    }

    private static void settingsAction(EntityPlayerMP player, ContainerStorage container, StorageData data,
            int action, ByteArrayDataInput input) {
        switch (action) {
            case StoragePackets.ACTION_SETTINGS_TAB:
                container.setSettingsCategory(input.readInt());
                break;
            case StoragePackets.ACTION_SETTINGS_PAGE:
                container.setSettingsPage(container.getSettingsPage() + input.readInt());
                break;
            case StoragePackets.ACTION_PICKUP_ONLY:
                data.setPickupOnlyExisting(!data.isPickupOnlyExisting());
                break;
            case StoragePackets.ACTION_PICKUP_MODE:
                data.setPickupListMode((data.getPickupListMode() + 1) % 3);
                break;
            case StoragePackets.ACTION_DEPOSIT_MODE:
                data.setDepositMode((data.getDepositMode() + 1) % 4);
                break;
            case StoragePackets.ACTION_MIN:
                data.setRestockMin(data.getRestockMin() + input.readInt());
                break;
            case StoragePackets.ACTION_TARGET:
                data.setRestockTarget(data.getRestockTarget() + input.readInt());
                break;
            case StoragePackets.ACTION_STORAGE_MODE:
                if (StorageManager.switchMode((StorageConfig.storageMode + 1) % 3)) {
                    container.setData(StorageManager.get(player));
                    StoragePackets.sendSettingsState(player, container);
                }
                break;
            case StoragePackets.ACTION_RESTOCK_SELECT:
                container.cycleRestockSelected(input.readInt());
                break;
            case StoragePackets.ACTION_RESTOCK_MIN: {
                ItemKey key = container.getSelectedRestockKey();
                if (key != null) {
                    int direction = input.readInt();
                    data.setRestockMin(key,
                            StorageData.stepRestockValue(data.getRestockMin(key), direction, 1024));
                }
                break;
            }
            case StoragePackets.ACTION_RESTOCK_TARGET: {
                ItemKey key = container.getSelectedRestockKey();
                if (key != null) {
                    int direction = input.readInt();
                    data.setRestockTarget(key,
                            StorageData.stepRestockValue(data.getRestockTarget(key), direction, 4096));
                }
                break;
            }
            case StoragePackets.ACTION_TOGGLE_FEED:
                data.setAutoFeed(!data.isAutoFeed());
                break;
            case StoragePackets.ACTION_TOGGLE_HEAL:
                data.setAutoHeal(!data.isAutoHeal());
                break;
            case StoragePackets.ACTION_TOGGLE_TRASH:
                data.setAutoTrash(!data.isAutoTrash());
                break;
            case StoragePackets.ACTION_FEED_THRESHOLD:
                data.setFeedThreshold(data.getFeedThreshold() + input.readInt());
                break;
            case StoragePackets.ACTION_HEAL_THRESHOLD:
                data.setHealThreshold(data.getHealThreshold() + input.readInt() * 0.05F);
                break;
            case StoragePackets.ACTION_TRASH_MODE:
                data.setTrashMode((data.getTrashMode() + 1) % 3);
                break;
            default:
                break;
        }
    }

    private static void depositInventory(EntityPlayerMP player, StorageData data) {
        ItemStack[] inventory = player.inventory.mainInventory;
        for (int i = 0; i < inventory.length; i++) {
            ItemStack stack = inventory[i];
            if (stack == null || stack.stackSize <= 0) {
                continue;
            }
            if (!data.isDepositAllowed(stack)) {
                continue;
            }
            ItemStack rest = data.insert(stack.copy());
            if (rest == null) {
                inventory[i] = null;
            } else {
                stack.stackSize = rest.stackSize;
            }
        }
        player.inventory.onInventoryChanged();
    }
}
