package com.newstorage;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

/**
 * 设置视图。服务器端 54 格在主仓库页、list 条目之间切换，玩家背包始终在下方。
 * Tab 布局：顶部一行 4 个（拾取/补给/存入/存储位置），右侧竖排 3 个（食物/药剂/垃圾桶）。
 */
@SideOnly(Side.CLIENT)
public class GuiStorageSettings extends GuiContainer {
    private static final ResourceLocation TEXTURE = new ResourceLocation("newstorage", "textures/gui/storage.png");

    // 顶部 4 个 tab 加 Done 按钮均匀铺满 256 宽
    // 每个 tab 宽 48，间距 2，起始 x=4；Done 放最右侧
    private static final int[] TAB_TOP_X = new int[] { 4, 54, 104, 154 };
    private static final int TAB_TOP_W = 48;
    private static final int TAB_TOP_H = 14;
    private static final int TAB_TOP_Y = 5;

    // 右侧 3 个 tab 从上往下排列：食物/药剂/垃圾桶
    private static final int TAB_BOTTOM_X = 204;
    private static final int TAB_BOTTOM_W = 48;
    private static final int TAB_BOTTOM_H = 18;
    private static final int[] TAB_BOTTOM_Y = new int[] { 165, 187, 209 };

    private static final int DONE_X = 204;
    private static final int DONE_Y = 5;
    private static final int DONE_W = 48;
    private static final int DONE_H = 16;

    private static final int[] TAB_TOP_CATEGORY = new int[] {
            ContainerStorage.SETTINGS_PICKUP,
            ContainerStorage.SETTINGS_RESTOCK,
            ContainerStorage.SETTINGS_DEPOSIT,
            ContainerStorage.SETTINGS_STORAGE
    };
    private static final int[] TAB_BOTTOM_CATEGORY = new int[] {
            ContainerStorage.SETTINGS_FEED,
            ContainerStorage.SETTINGS_HEAL,
            ContainerStorage.SETTINGS_TRASH
    };

    private final ContainerStorageClient container;

    private int category;
    private int page;
    private int totalPages = 1;
    private boolean pickupOnlyExisting;
    private int pickupListMode;
    private int depositMode;
    private int restockSelected = -1;
    private int restockSelMin;
    private int restockSelTarget;
    private int storageMode;

    private boolean autoFeed;
    private boolean autoHeal;
    private boolean autoTrash;
    private int feedThreshold;
    private float healThreshold;
    private int trashMode;

    private int pickupCount;
    private int restockCount;
    private int depositCount;
    private int feedCount;
    private int healCount;
    private int trashCount;

    public GuiStorageSettings(ContainerStorageClient container) {
        super(container);
        this.container = container;
        container.setSettingsMode(true, ContainerStorage.SETTINGS_PICKUP, 0);
        this.xSize = 256;
        this.ySize = 236;
    }

    public void applyState(int category, int page, int totalPages, boolean pickupOnlyExisting, int pickupListMode,
            int depositMode, int restockSelected, int restockSelMin, int restockSelTarget, int storageMode,
            int pickupCount, int restockCount, int depositCount) {
        applyState(category, page, totalPages, pickupOnlyExisting, pickupListMode, depositMode,
                restockSelected, restockSelMin, restockSelTarget, storageMode,
                pickupCount, restockCount, depositCount, false, false, false, 10, 0.3F, 0, 0, 0, 0);
    }

    public void applyState(int category, int page, int totalPages, boolean pickupOnlyExisting, int pickupListMode,
            int depositMode, int restockSelected, int restockSelMin, int restockSelTarget, int storageMode,
            int pickupCount, int restockCount, int depositCount,
            boolean autoFeed, boolean autoHeal, boolean autoTrash, int feedThreshold, float healThreshold,
            int trashMode, int feedCount, int healCount, int trashCount) {
        this.category = category;
        this.page = page;
        this.totalPages = Math.max(1, totalPages);
        this.pickupOnlyExisting = pickupOnlyExisting;
        this.pickupListMode = pickupListMode;
        this.depositMode = depositMode;
        this.restockSelected = restockSelected;
        this.restockSelMin = restockSelMin;
        this.restockSelTarget = restockSelTarget;
        this.storageMode = storageMode;

        this.autoFeed = autoFeed;
        this.autoHeal = autoHeal;
        this.autoTrash = autoTrash;
        this.feedThreshold = feedThreshold;
        this.healThreshold = healThreshold;
        this.trashMode = trashMode;

        this.pickupCount = pickupCount;
        this.restockCount = restockCount;
        this.depositCount = depositCount;
        this.feedCount = feedCount;
        this.healCount = healCount;
        this.trashCount = trashCount;
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        this.mc.getTextureManager().bindTexture(TEXTURE);
        drawTexturedModalRect(this.guiLeft, this.guiTop, 0, 0, this.xSize, this.ySize);
        drawTabs(mouseX, mouseY);
    }

    private void drawTabs(int mouseX, int mouseY) {
        int localX = mouseX - this.guiLeft;
        int localY = mouseY - this.guiTop;
        // 顶部 4 个 tab
        String[] topNames = new String[] { "拾取", "补给", "存入", "位置" };
        for (int i = 0; i < 4; i++) {
            int cat = TAB_TOP_CATEGORY[i];
            boolean hover = isHover(localX, localY, TAB_TOP_X[i], TAB_TOP_Y, TAB_TOP_W, TAB_TOP_H + 2);
            int color = this.category == cat ? 0xFF3E6E4E
                    : (hover ? 0xFF4E6E8E : 0xFF333333);
            drawRect(this.guiLeft + TAB_TOP_X[i], this.guiTop + TAB_TOP_Y,
                    this.guiLeft + TAB_TOP_X[i] + TAB_TOP_W, this.guiTop + TAB_TOP_Y + TAB_TOP_H + 2, color);
            drawRect(this.guiLeft + TAB_TOP_X[i], this.guiTop + TAB_TOP_Y,
                    this.guiLeft + TAB_TOP_X[i] + TAB_TOP_W, this.guiTop + TAB_TOP_Y + 1, 0xFF666666);
            this.fontRenderer.drawString(topNames[i],
                    TAB_TOP_X[i] + (TAB_TOP_W - this.fontRenderer.getStringWidth(topNames[i])) / 2 + this.guiLeft,
                    TAB_TOP_Y + 4 + this.guiTop, 0xFFFFFF);
        }
        // 底部 3 个 tab（右侧竖排）
        String[] botNames = new String[] { "食物", "药剂", "垃圾桶" };
        for (int i = 0; i < 3; i++) {
            int cat = TAB_BOTTOM_CATEGORY[i];
            boolean hover = isHover(localX, localY, TAB_BOTTOM_X, TAB_BOTTOM_Y[i], TAB_BOTTOM_W, TAB_BOTTOM_H);
            int color = this.category == cat ? 0xFF3E6E4E : (hover ? 0xFF4E6E8E : 0xFF333333);
            drawRect(this.guiLeft + TAB_BOTTOM_X, this.guiTop + TAB_BOTTOM_Y[i],
                    this.guiLeft + TAB_BOTTOM_X + TAB_BOTTOM_W, this.guiTop + TAB_BOTTOM_Y[i] + TAB_BOTTOM_H, color);
            drawRect(this.guiLeft + TAB_BOTTOM_X, this.guiTop + TAB_BOTTOM_Y[i],
                    this.guiLeft + TAB_BOTTOM_X + TAB_BOTTOM_W, this.guiTop + TAB_BOTTOM_Y[i] + 1, 0xFF666666);
            this.fontRenderer.drawString(botNames[i],
                    TAB_BOTTOM_X + (TAB_BOTTOM_W - this.fontRenderer.getStringWidth(botNames[i])) / 2 + this.guiLeft,
                    TAB_BOTTOM_Y[i] + 4 + this.guiTop, 0xFFFFFF);
        }
        // Done 按钮
        int doneColor = isHover(localX, localY, DONE_X, DONE_Y, DONE_W, DONE_H) ? 0xFF4E6E8E : 0xFF333333;
        drawRect(this.guiLeft + DONE_X, this.guiTop + DONE_Y,
                this.guiLeft + DONE_X + DONE_W, this.guiTop + DONE_Y + DONE_H, doneColor);
        drawRect(this.guiLeft + DONE_X, this.guiTop + DONE_Y,
                this.guiLeft + DONE_X + DONE_W, this.guiTop + DONE_Y + 1, 0xFF666666);
        this.fontRenderer.drawString("完成",
                this.guiLeft + DONE_X + (DONE_W - this.fontRenderer.getStringWidth("完成")) / 2,
                this.guiTop + DONE_Y + 4, 0xFFFFFF);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        if (this.category == ContainerStorage.SETTINGS_STORAGE) {
            drawRect(7, 27, 171, 137, 0xFF141414);
            this.fontRenderer.drawString("存储位置", 12, 34, 0xFFFFFF);
            this.fontRenderer.drawString("单人: 玩家NBT，随存档", 12, 54, 0xCCCCCC);
            this.fontRenderer.drawString("世界: 同一存档共享", 12, 68, 0xCCCCCC);
            this.fontRenderer.drawString("全局: 存档外，全部共享", 12, 82, 0xCCCCCC);
            this.fontRenderer.drawString("切换模式不会丢失旧数据。", 12, 104, 0x999999);
            this.fontRenderer.drawString("当前: " + StorageConfig.modeName(this.storageMode), 12, 122, 0x7CFC9A);
            drawSettingsButton(mouseX, mouseY, 176, 28, 72, 14, "切换: " + modeShort(this.storageMode));
            return;
        }

        this.fontRenderer.drawString((this.page + 1) + "/" + this.totalPages, 52, 143, 0xFFFFFF);
        this.fontRenderer.drawString("条目: " + countForCategory(), 100, 143, 0xAAAAAA);
        drawSettingsButton(mouseX, mouseY, 8, 140, 18, 14, "<");
        drawSettingsButton(mouseX, mouseY, 30, 140, 18, 14, ">");

        if (this.category == ContainerStorage.SETTINGS_PICKUP) {
            drawSettingsButton(mouseX, mouseY, 176, 28, 72, 14, "仅限已有: " + onOff(this.pickupOnlyExisting));
            drawSettingsButton(mouseX, mouseY, 176, 44, 72, 14, "列表: " + listModeName(this.pickupListMode));
        } else if (this.category == ContainerStorage.SETTINGS_RESTOCK) {
            drawSettingsButton(mouseX, mouseY, 176, 28, 18, 14, "<");
            drawSettingsButton(mouseX, mouseY, 230, 28, 18, 14, ">");
            String selectedText = this.restockCount <= 0 ? "0/0" : (this.restockSelected + 1) + "/" + this.restockCount;
            this.fontRenderer.drawString(selectedText, 212 - this.fontRenderer.getStringWidth(selectedText) / 2, 31, 0xFFFFFF);
            drawSettingsButton(mouseX, mouseY, 176, 46, 16, 14, "-");
            drawSettingsButton(mouseX, mouseY, 232, 46, 16, 14, "+");
            this.fontRenderer.drawString("下限 " + this.restockSelMin, 194, 50, 0xFFFFFF);
            drawSettingsButton(mouseX, mouseY, 176, 64, 16, 14, "-");
            drawSettingsButton(mouseX, mouseY, 232, 64, 16, 14, "+");
            this.fontRenderer.drawString("目标 " + this.restockSelTarget, 194, 68, 0xFFFFFF);
            String selectedName = selectedRestockName();
            this.fontRenderer.drawString(selectedName, 176, 84, 0x7CFC9A);
            drawRestockHighlight();
        } else if (this.category == ContainerStorage.SETTINGS_DEPOSIT) {
            drawSettingsButton(mouseX, mouseY, 176, 28, 72, 14, "模式: " + depositShort(this.depositMode));
        } else if (this.category == ContainerStorage.SETTINGS_FEED) {
            drawSettingsButton(mouseX, mouseY, 176, 28, 72, 14, "自动吃食物: " + onOff(this.autoFeed));
            drawSettingsButton(mouseX, mouseY, 176, 44, 16, 14, "-");
            drawSettingsButton(mouseX, mouseY, 232, 44, 16, 14, "+");
            this.fontRenderer.drawString("低于 " + this.feedThreshold, 195, 48, 0xFFFFFF);
            this.fontRenderer.drawString("扩展容器内按白名单", 176, 62, 0x999999);
            this.fontRenderer.drawString("顺序从仓库取出并自", 176, 74, 0x999999);
            this.fontRenderer.drawString("动食用回复饱食", 176, 86, 0x999999);
        } else if (this.category == ContainerStorage.SETTINGS_HEAL) {
            drawSettingsButton(mouseX, mouseY, 176, 28, 72, 14, "自动用药剂: " + onOff(this.autoHeal));
            drawSettingsButton(mouseX, mouseY, 176, 44, 16, 14, "-");
            drawSettingsButton(mouseX, mouseY, 232, 44, 16, 14, "+");
            this.fontRenderer.drawString("低于" + oneDecimalPct(this.healThreshold) + "%", 195, 48, 0xFFFFFF);
            this.fontRenderer.drawString("扩展容器内按白名单", 176, 62, 0x999999);
            this.fontRenderer.drawString("顺序从仓库取出并自", 176, 74, 0x999999);
            this.fontRenderer.drawString("动使用回复生命", 176, 86, 0x999999);
        } else if (this.category == ContainerStorage.SETTINGS_TRASH) {
            drawSettingsButton(mouseX, mouseY, 176, 28, 72, 14, "自动垃圾桶: " + onOff(this.autoTrash));
            drawSettingsButton(mouseX, mouseY, 176, 44, 72, 14, "列表: " + listModeName(this.trashMode));
            this.fontRenderer.drawString("拾取到匹配物品时自", 176, 62, 0x999999);
            this.fontRenderer.drawString("动删除", 176, 74, 0x999999);
        }
    }

    private static String oneDecimalPct(float value) {
        int pct = (int) (value * 100.0F + 0.5F);
        return Integer.toString(Math.max(1, Math.min(100, pct)));
    }

    private int countForCategory() {
        if (this.category == ContainerStorage.SETTINGS_RESTOCK) {
            return this.restockCount;
        }
        if (this.category == ContainerStorage.SETTINGS_DEPOSIT) {
            return this.depositCount;
        }
        if (this.category == ContainerStorage.SETTINGS_FEED) {
            return this.feedCount;
        }
        if (this.category == ContainerStorage.SETTINGS_HEAL) {
            return this.healCount;
        }
        if (this.category == ContainerStorage.SETTINGS_TRASH) {
            return this.trashCount;
        }
        return this.pickupCount;
    }

    private String selectedRestockName() {
        if (this.restockSelected < 0) {
            return "未选择";
        }
        int slot = this.restockSelected - this.page * ContainerStorageClient.STORAGE_SLOTS;
        if (slot < 0 || slot >= ContainerStorageClient.STORAGE_SLOTS) {
            return "未选择";
        }
        ItemStack stack = this.container.getSlot(slot).getStack();
        if (stack == null) {
            return "未选择";
        }
        return trim(stack.getDisplayName(), 72);
    }

    private void drawRestockHighlight() {
        if (this.restockSelected < 0) {
            return;
        }
        int slot = this.restockSelected - this.page * ContainerStorageClient.STORAGE_SLOTS;
        if (slot < 0 || slot >= ContainerStorageClient.STORAGE_SLOTS) {
            return;
        }
        int x = 8 + (slot % 9) * 18;
        int y = 28 + (slot / 9) * 18;
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        drawRect(x, y, x + 17, y + 1, 0xFFFFFF00);
        drawRect(x, y + 16, x + 17, y + 17, 0xFFFFFF00);
        drawRect(x, y, x + 1, y + 17, 0xFFFFFF00);
        drawRect(x + 16, y, x + 17, y + 17, 0xFFFFFF00);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
    }

    private static String trim(String text, int maxWidth) {
        if (text == null) {
            return "";
        }
        if (text.length() > 12) {
            return text.substring(0, 11) + ".";
        }
        return text;
    }

    private void drawSettingsButton(int mouseX, int mouseY, int x, int y, int w, int h, String text) {
        int localX = mouseX - this.guiLeft;
        int localY = mouseY - this.guiTop;
        int color = isHover(localX, localY, x, y, w, h) ? 0xFF4E6E8E : 0xFF333333;
        drawRect(x, y, x + w, y + h, color);
        drawRect(x, y, x + w, y + 1, 0xFF666666);
        this.fontRenderer.drawString(text, x + (w - this.fontRenderer.getStringWidth(text)) / 2, y + 4, 0xFFFFFF);
    }

    private static boolean isHover(int mouseX, int mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    private static String onOff(boolean value) {
        return value ? "开" : "关";
    }

    private static String listModeName(int mode) {
        if (mode == StorageData.LIST_WHITE) {
            return "白名单";
        }
        if (mode == StorageData.LIST_BLACK) {
            return "黑名单";
        }
        return "关闭";
    }

    private static String depositShort(int mode) {
        if (mode == StorageData.DEPOSIT_EXISTING) {
            return "已有";
        }
        if (mode == StorageData.DEPOSIT_WHITE) {
            return "白名单";
        }
        if (mode == StorageData.DEPOSIT_BLACK) {
            return "黑名单";
        }
        return "全部";
    }

    private static String modeShort(int mode) {
        if (mode == StorageConfig.MODE_PER_WORLD) {
            return "世界";
        }
        if (mode == StorageConfig.MODE_GLOBAL) {
            return "全局";
        }
        return "单人";
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        int localX = mouseX - this.guiLeft;
        int localY = mouseY - this.guiTop;

        if (button == 0) {
            if (isHover(localX, localY, DONE_X, DONE_Y, DONE_W, DONE_H)) {
                StorageClientState.switchingGui = true;
                this.mc.displayGuiScreen(new GuiStorage(this.container));
                StoragePackets.sendAction(StoragePackets.ACTION_EXIT_SETTINGS);
                return;
            }
            for (int i = 0; i < 4; i++) {
                if (isHover(localX, localY, TAB_TOP_X[i], TAB_TOP_Y, TAB_TOP_W, TAB_TOP_H + 2)) {
                    changeTab(TAB_TOP_CATEGORY[i]);
                    return;
                }
            }
            for (int i = 0; i < 3; i++) {
                if (isHover(localX, localY, TAB_BOTTOM_X, TAB_BOTTOM_Y[i], TAB_BOTTOM_W, TAB_BOTTOM_H)) {
                    changeTab(TAB_BOTTOM_CATEGORY[i]);
                    return;
                }
            }
            if (this.category == ContainerStorage.SETTINGS_STORAGE) {
                if (isHover(localX, localY, 176, 28, 72, 14)) {
                    StoragePackets.sendAction(StoragePackets.ACTION_STORAGE_MODE);
                }
                return;
            }
            if (isHover(localX, localY, 8, 140, 18, 14)) {
                StoragePackets.sendAction(StoragePackets.ACTION_SETTINGS_PAGE, -1);
                return;
            }
            if (isHover(localX, localY, 30, 140, 18, 14)) {
                StoragePackets.sendAction(StoragePackets.ACTION_SETTINGS_PAGE, 1);
                return;
            }
            if (this.category == ContainerStorage.SETTINGS_PICKUP) {
                if (isHover(localX, localY, 176, 28, 72, 14)) {
                    StoragePackets.sendAction(StoragePackets.ACTION_PICKUP_ONLY);
                    return;
                }
                if (isHover(localX, localY, 176, 44, 72, 14)) {
                    StoragePackets.sendAction(StoragePackets.ACTION_PICKUP_MODE);
                    return;
                }
            } else if (this.category == ContainerStorage.SETTINGS_RESTOCK) {
                if (isHover(localX, localY, 176, 28, 18, 14)) {
                    StoragePackets.sendAction(StoragePackets.ACTION_RESTOCK_SELECT, -1);
                    return;
                }
                if (isHover(localX, localY, 230, 28, 18, 14)) {
                    StoragePackets.sendAction(StoragePackets.ACTION_RESTOCK_SELECT, 1);
                    return;
                }
                if (isHover(localX, localY, 176, 46, 16, 14)) {
                    StoragePackets.sendAction(StoragePackets.ACTION_RESTOCK_MIN, -1);
                    return;
                }
                if (isHover(localX, localY, 232, 46, 16, 14)) {
                    StoragePackets.sendAction(StoragePackets.ACTION_RESTOCK_MIN, 1);
                    return;
                }
                if (isHover(localX, localY, 176, 64, 16, 14)) {
                    StoragePackets.sendAction(StoragePackets.ACTION_RESTOCK_TARGET, -1);
                    return;
                }
                if (isHover(localX, localY, 232, 64, 16, 14)) {
                    StoragePackets.sendAction(StoragePackets.ACTION_RESTOCK_TARGET, 1);
                    return;
                }
            } else if (this.category == ContainerStorage.SETTINGS_DEPOSIT) {
                if (isHover(localX, localY, 176, 28, 72, 14)) {
                    StoragePackets.sendAction(StoragePackets.ACTION_DEPOSIT_MODE);
                    return;
                }
            } else if (this.category == ContainerStorage.SETTINGS_FEED) {
                if (isHover(localX, localY, 176, 28, 72, 14)) {
                    StoragePackets.sendAction(StoragePackets.ACTION_TOGGLE_FEED);
                    return;
                }
                if (isHover(localX, localY, 176, 44, 16, 14)) {
                    StoragePackets.sendAction(StoragePackets.ACTION_FEED_THRESHOLD, -1);
                    return;
                }
                if (isHover(localX, localY, 232, 44, 16, 14)) {
                    StoragePackets.sendAction(StoragePackets.ACTION_FEED_THRESHOLD, 1);
                    return;
                }
            } else if (this.category == ContainerStorage.SETTINGS_HEAL) {
                if (isHover(localX, localY, 176, 28, 72, 14)) {
                    StoragePackets.sendAction(StoragePackets.ACTION_TOGGLE_HEAL);
                    return;
                }
                if (isHover(localX, localY, 176, 44, 16, 14)) {
                    StoragePackets.sendAction(StoragePackets.ACTION_HEAL_THRESHOLD, -1);
                    return;
                }
                if (isHover(localX, localY, 232, 44, 16, 14)) {
                    StoragePackets.sendAction(StoragePackets.ACTION_HEAL_THRESHOLD, 1);
                    return;
                }
            } else if (this.category == ContainerStorage.SETTINGS_TRASH) {
                if (isHover(localX, localY, 176, 28, 72, 14)) {
                    StoragePackets.sendAction(StoragePackets.ACTION_TOGGLE_TRASH);
                    return;
                }
                if (isHover(localX, localY, 176, 44, 72, 14)) {
                    StoragePackets.sendAction(StoragePackets.ACTION_TRASH_MODE);
                    return;
                }
            }
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    private void changeTab(int category) {
        if (this.category != category) {
            this.category = category;
            this.page = 0;
            this.container.setSettingsMode(true, category, 0);
            StoragePackets.sendAction(StoragePackets.ACTION_SETTINGS_TAB, category);
        }
    }

    @Override
    protected void keyTyped(char character, int keyCode) {
        if (keyCode == 1 || keyCode == this.mc.gameSettings.keyBindInventory.keyCode) {
            this.mc.displayGuiScreen(null);
            return;
        }
        super.keyTyped(character, keyCode);
    }

    @Override
    public void onGuiClosed() {
        if (StorageClientState.switchingGui) {
            StorageClientState.switchingGui = false;
            return;
        }
        super.onGuiClosed();
        if (this.mc.thePlayer != null && this.mc.thePlayer.openContainer == this.inventorySlots) {
            this.mc.thePlayer.closeScreen();
        }
    }
}
