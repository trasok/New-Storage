package com.newstorage;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

@SideOnly(Side.CLIENT)
public class GuiStorage extends GuiContainer {
    private static final ResourceLocation TEXTURE = new ResourceLocation("newstorage", "textures/gui/storage.png");

    private static final int BTN_SORT = 0;
    private static final int BTN_PREV = 1;
    private static final int BTN_NEXT = 2;
    private static final int BTN_DEPOSIT = 3;
    private static final int BTN_PICKUP = 4;
    private static final int BTN_RESTOCK = 5;
    private static final int BTN_RANGE_MINUS = 6;
    private static final int BTN_RANGE_PLUS = 7;
    private static final int BTN_SETTINGS = 8;

    private static final int[][] BUTTONS = new int[][] {
            { 140, 5, 56, 16 },   // sort
            { 8, 140, 18, 14 },   // prev
            { 30, 140, 18, 14 },  // next
            { 100, 140, 70, 14 }, // deposit
            { 176, 28, 72, 16 },  // pickup
            { 176, 48, 72, 16 },  // restock
            { 176, 68, 16, 14 },  // range -
            { 232, 68, 16, 14 },  // range +
            { 200, 5, 48, 16 }    // settings
    };

    private final ContainerStorageClient container;

    private GuiTextField searchField;
    private boolean searchDirty;
    private int searchDelay;

    private int page;
    private int totalPages = 1;
    private int sortMode;
    private boolean autoPickup;
    private boolean autoRestock;
    private double pickupRange;
    private int usedSlots;
    private int capacity = StorageData.PAGE_SIZE;
    private String search = "";
    private final int[] counts = new int[ContainerStorageClient.STORAGE_SLOTS];

    public GuiStorage(ContainerStorageClient container) {
        super(container);
        this.container = container;
        container.setSettingsMode(false, 0, 0);
        this.xSize = 256;
        this.ySize = 236;
    }

    @Override
    public void initGui() {
        super.initGui();
        this.searchField = new GuiTextField(this.fontRenderer, 9, 6, 128, 14);
        this.searchField.setMaxStringLength(40);
        this.searchField.setText(this.search);
        this.searchField.setFocused(false);
    }

    public void applyState(int page, int totalPages, int sortMode, boolean autoPickup, boolean autoRestock,
            double pickupRange, int usedSlots, int capacity, String search, int[] counts) {
        this.page = page;
        this.totalPages = Math.max(1, totalPages);
        this.sortMode = sortMode;
        this.autoPickup = autoPickup;
        this.autoRestock = autoRestock;
        this.pickupRange = pickupRange;
        this.usedSlots = usedSlots;
        this.capacity = capacity;
        this.search = search == null ? "" : search;
        if (counts != null) {
            for (int i = 0; i < this.counts.length && i < counts.length; i++) {
                this.counts[i] = counts[i];
            }
        }
        if (this.searchField != null && !this.searchField.isFocused()
                && !this.searchField.getText().equals(this.search)) {
            this.searchField.setText(this.search);
        }
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        this.mc.getTextureManager().bindTexture(TEXTURE);
        drawTexturedModalRect(this.guiLeft, this.guiTop, 0, 0, this.xSize, this.ySize);
        drawButtons(mouseX, mouseY);
    }

    private void drawButtons(int mouseX, int mouseY) {
        int localX = mouseX - this.guiLeft;
        int localY = mouseY - this.guiTop;
        for (int i = 0; i < BUTTONS.length; i++) {
            int[] rect = BUTTONS[i];
            boolean hover = localX >= rect[0] && localX < rect[0] + rect[2]
                    && localY >= rect[1] && localY < rect[1] + rect[3];
            int color = hover ? 0xFF4E6E8E : 0xFF333333;
            if (i == BTN_PICKUP && this.autoPickup) {
                color = hover ? 0xFF4E8E5E : 0xFF2E5E3E;
            } else if (i == BTN_RESTOCK && this.autoRestock) {
                color = hover ? 0xFF4E8E5E : 0xFF2E5E3E;
            }
            drawRect(this.guiLeft + rect[0], this.guiTop + rect[1],
                    this.guiLeft + rect[0] + rect[2], this.guiTop + rect[1] + rect[3], color);
            drawRect(this.guiLeft + rect[0], this.guiTop + rect[1],
                    this.guiLeft + rect[0] + rect[2], this.guiTop + rect[1] + 1, 0xFF666666);
        }
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        this.fontRenderer.drawString((this.page + 1) + "/" + this.totalPages, 52, 143, 0xFFFFFF);
        this.fontRenderer.drawString("格数 " + this.usedSlots + "/" + this.capacity, 176, 162, 0x9A9A9A);

        drawButtonLabel(BTN_SORT, "排序 " + sortName(), 0xFFFFFF);
        drawButtonLabel(BTN_PREV, "<", 0xFFFFFF);
        drawButtonLabel(BTN_NEXT, ">", 0xFFFFFF);
        drawButtonLabel(BTN_DEPOSIT, "存储", 0xFFFFFF);
        drawButtonLabel(BTN_SETTINGS, "设置", 0xFFFFFF);

        drawButtonLabel(BTN_PICKUP, "自动拾取 " + onOff(this.autoPickup), this.autoPickup ? 0x7CFC9A : 0xDDDDDD);
        drawButtonLabel(BTN_RESTOCK, "自动补给 " + onOff(this.autoRestock), this.autoRestock ? 0x7CFC9A : 0xDDDDDD);

        drawButtonLabel(BTN_RANGE_MINUS, "-", 0xFFFFFF);
        drawButtonLabel(BTN_RANGE_PLUS, "+", 0xFFFFFF);
        drawTextCentered("范围 " + oneDecimal((int) Math.round(this.pickupRange * 10.0D), 10.0D), 212, 72, 0xFFFFFF);

        if (this.searchField != null) {
            this.searchField.drawTextBox();
            if (this.searchField.getText().length() == 0 && !this.searchField.isFocused()) {
                this.fontRenderer.drawString("点击搜索 (支持拼音)", 12, 9, 0x777777);
            }
        }
        drawCounts();
    }

    private void drawCounts() {
        // GuiContainer re-enables depth testing before the foreground layer,
        // so text drawn here can end up behind the item icons. Draw the counts
        // with depth testing off so they are always on top.
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        for (int i = 0; i < this.counts.length; i++) {
            int count = this.counts[i];
            if (count <= 1) {
                continue;
            }
            String text = compactCount(count);
            int x = 8 + (i % 9) * 18;
            int y = 28 + (i / 9) * 18;
            int width = this.fontRenderer.getStringWidth(text);
            this.fontRenderer.drawStringWithShadow(text, x + 17 - width, y + 9, 0xFFFFFF);
        }
        GL11.glEnable(GL11.GL_DEPTH_TEST);
    }

    private static String compactCount(int count) {
        if (count < 1000) {
            return Integer.toString(count);
        }
        if (count < 1000000) {
            return (count / 1000) + "k";
        }
        if (count < 1000000000) {
            return (count / 1000000) + "M";
        }
        return oneDecimal(count, 1000000000.0D) + "B";
    }

    private static String oneDecimal(int count, double unit) {
        double value = count / unit;
        int whole = (int) value;
        int decimal = (int) ((value - whole) * 10.0D);
        return whole + "." + decimal;
    }

    private void drawTextCentered(String text, int centerX, int y, int color) {
        this.fontRenderer.drawString(text, centerX - this.fontRenderer.getStringWidth(text) / 2, y, color);
    }

    private void drawButtonLabel(int id, String text, int color) {
        int[] rect = BUTTONS[id];
        int width = this.fontRenderer.getStringWidth(text);
        this.fontRenderer.drawString(text, rect[0] + (rect[2] - width) / 2, rect[1] + 3, color);
    }

    private static String onOff(boolean value) {
        return value ? "开" : "关";
    }

    private String sortName() {
        if (this.sortMode == StorageData.SORT_NAME) {
            return "名称";
        }
        if (this.sortMode == StorageData.SORT_COUNT) {
            return "数量";
        }
        return "ID";
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        int localX = mouseX - this.guiLeft;
        int localY = mouseY - this.guiTop;

        if (localX >= 9 && localX < 137 && localY >= 6 && localY < 20) {
            this.searchField.setFocused(true);
            this.searchField.mouseClicked(localX, localY, button);
            return;
        }
        this.searchField.setFocused(false);

        if (button == 0) {
            int id = buttonAt(localX, localY);
            if (id >= 0) {
                clickButton(id);
                return;
            }
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    private int buttonAt(int x, int y) {
        for (int i = 0; i < BUTTONS.length; i++) {
            int[] rect = BUTTONS[i];
            if (x >= rect[0] && x < rect[0] + rect[2] && y >= rect[1] && y < rect[1] + rect[3]) {
                return i;
            }
        }
        return -1;
    }

    private void clickButton(int id) {
        switch (id) {
            case BTN_SORT:
                StoragePackets.sendAction(StoragePackets.ACTION_SORT);
                break;
            case BTN_PREV:
                StoragePackets.sendAction(StoragePackets.ACTION_PAGE_PREV);
                break;
            case BTN_NEXT:
                StoragePackets.sendAction(StoragePackets.ACTION_PAGE_NEXT);
                break;
            case BTN_DEPOSIT:
                StoragePackets.sendAction(StoragePackets.ACTION_DEPOSIT_ALL);
                break;
            case BTN_PICKUP:
                StoragePackets.sendAction(StoragePackets.ACTION_TOGGLE_PICKUP);
                break;
            case BTN_RESTOCK:
                StoragePackets.sendAction(StoragePackets.ACTION_TOGGLE_RESTOCK);
                break;
            case BTN_RANGE_MINUS:
                StoragePackets.sendAction(StoragePackets.ACTION_PICKUP_RANGE, -5);
                break;
            case BTN_RANGE_PLUS:
                StoragePackets.sendAction(StoragePackets.ACTION_PICKUP_RANGE, 5);
                break;
            case BTN_SETTINGS:
                StorageClientState.switchingGui = true;
                this.mc.displayGuiScreen(new GuiStorageSettings(this.container));
                StoragePackets.sendAction(StoragePackets.ACTION_ENTER_SETTINGS);
                break;
            default:
                break;
        }
    }

    @Override
    protected void keyTyped(char character, int keyCode) {
        if (this.searchField.isFocused() && this.searchField.textboxKeyTyped(character, keyCode)) {
            this.searchDirty = true;
            this.searchDelay = 3;
            return;
        }
        if (keyCode == 1 || keyCode == this.mc.gameSettings.keyBindInventory.keyCode) {
            this.mc.displayGuiScreen(null);
            return;
        }
        super.keyTyped(character, keyCode);
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (this.searchField != null) {
            this.searchField.updateCursorCounter();
        }
        if (this.searchDirty) {
            this.searchDelay--;
            if (this.searchDelay <= 0) {
                this.searchDirty = false;
                StoragePackets.sendAction(StoragePackets.ACTION_SEARCH, this.searchField.getText());
            }
        }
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
