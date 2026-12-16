package mrchair1.skinchanger.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

public class SettingsScreen extends Screen {
    private final Screen parent;

    // Layout
    private static final int TOP_MARGIN = 10;
    private static final int TITLE_TO_VIEWPORT_GAP = 14;
    private static final int FOOTER_HEIGHT = 36;
    private static final int MAX_ROW_WIDTH = 236;
    private static final int ROW_HEIGHT = 26;
    private static final int ROW_GAP = 6;
    private static final int ACCENT_BAR_WIDTH = 3;
    private static final int SCROLLBAR_WIDTH = 4;
    private static final int SCROLLBAR_GAP = 6;
    private static final int INFO_BTN_SIZE = 20;
    private static final int INFO_BTN_RIGHT_MARGIN = 10;
    private static final double SCROLL_STEP_PX = 24.0;

    // Flat, sodium-ish palette — no borders, no 9-slice buttons
    private static final int COLOR_ROW_BG = 0xFF232329;
    private static final int COLOR_ROW_BG_HOVER = 0xFF2E2E36;
    private static final int COLOR_ACCENT = 0xFF88C0FF;
    private static final int COLOR_ACCENT_DIM = 0xFF3A3A42;
    private static final int COLOR_BOOL_TRUE = 0xFF3FB950;
    private static final int COLOR_BOOL_TRUE_HOVER = 0xFF5CE070;
    private static final int COLOR_BOOL_FALSE = 0xFFD94A4A;
    private static final int COLOR_BOOL_FALSE_HOVER = 0xFFFF6B6B;
    private static final int COLOR_TEXT = 0xFFE8E8EC;
    private static final int COLOR_SCROLL_TRACK = 0x6618181E;
    private static final int COLOR_SCROLL_THUMB = 0xFF5A5A68;
    private static final int COLOR_SCROLL_THUMB_ACTIVE = 0xFF88C0FF;
    private static final int COLOR_EDGE_DIVIDER = 0xFF3A3A44;

    private record SettingRow(
            Supplier<String> label,
            Runnable onClick,
            String tooltip,
            @Nullable BooleanSupplier booleanState
    ) {}

    private final List<SettingRow> rows = new ArrayList<>();

    // Viewport and scroll state (scrollOffset preserved & clamped across window resizes)
    private int rowWidth;
    private int rowX;
    private int viewportTop;
    private int viewportBottom;
    private int contentStartY;
    private int totalContentHeight;
    private double scrollOffset = 0.0;
    private double maxScroll = 0.0;
    private boolean draggingScrollbar = false;
    private double scrollbarDragGrabOffset = 0.0;

    private int hoveredRow = -1;
    private Button infoButton;

    public SettingsScreen(Screen parent) {
        super(Component.literal("Settings"));
        this.parent = parent;

        // Add settings here — each entry is one row, viewport auto-centers or scrolls cleanly.
        rows.add(new SettingRow(
                this::getSoundLabel,
                () -> { SkinManager.clickSoundState = (SkinManager.clickSoundState + 1) % 3; SkinManager.saveConfig(); },
                "Sound played when selecting a skin or cape",
                null
        ));
        rows.add(new SettingRow(
                this::getApplyCloseLabel,
                () -> { SkinManager.applyAndCloseEnabled = !SkinManager.applyAndCloseEnabled; SkinManager.saveConfig(); },
                "Automatically close the menu after hitting Apply",
                () -> SkinManager.applyAndCloseEnabled
        ));
        rows.add(new SettingRow(
                this::getListNumbersLabel,
                () -> { SkinManager.showSkinIndexNumbers = !SkinManager.showSkinIndexNumbers; SkinManager.saveConfig(); },
                "Show the numbered index next to each entry in the list",
                () -> SkinManager.showSkinIndexNumbers
        ));
        rows.add(new SettingRow(
                this::getDoubleClickApplyLabel,
                () -> { SkinManager.doubleClickToApply = !SkinManager.doubleClickToApply; SkinManager.saveConfig(); },
                "Double-click a skin or cape in the list to apply it immediately",
                () -> SkinManager.doubleClickToApply
        ));
        rows.add(new SettingRow(
                this::getConfirmOverwriteLabel,
                () -> { SkinManager.confirmLoadoutOverwrite = !SkinManager.confirmLoadoutOverwrite; SkinManager.saveConfig(); },
                "Ask for confirmation before overwriting a saved loadout slot",
                () -> SkinManager.confirmLoadoutOverwrite
        ));
        rows.add(new SettingRow(
                this::getNotificationsLabel,
                () -> { SkinManager.notificationsEnabled = !SkinManager.notificationsEnabled; SkinManager.saveConfig(); },
                "Show slide-in status notifications",
                () -> SkinManager.notificationsEnabled
        ));
        rows.add(new SettingRow(
                this::getShowModelTagsLabel,
                () -> { SkinManager.showModelTags = !SkinManager.showModelTags; SkinManager.saveConfig(); },
                "Show Wide/Slim model tags on skin list rows",
                () -> SkinManager.showModelTags
        ));
        rows.add(new SettingRow(
                this::getRealSkinVisionIncludeSelfLabel,
                () -> { SkinManager.realSkinVisionIncludeSelf = !SkinManager.realSkinVisionIncludeSelf; SkinManager.saveConfig(); },
                "Also show your own real vanilla skin and cape while Real Skin Vision is On",
                () -> SkinManager.realSkinVisionIncludeSelf
        ));
    }

    @Override
    protected void init() {
        this.rowWidth = Math.min(MAX_ROW_WIDTH, Math.max(190, this.width - 36));
        this.rowX = (this.width - this.rowWidth) / 2;
        this.viewportTop = TOP_MARGIN + this.font.lineHeight + TITLE_TO_VIEWPORT_GAP;
        this.viewportBottom = Math.max(this.viewportTop + ROW_HEIGHT, this.height - FOOTER_HEIGHT);

        int viewportHeight = this.viewportBottom - this.viewportTop;
        this.totalContentHeight = rows.isEmpty()
                ? 0
                : rows.size() * ROW_HEIGHT + (rows.size() - 1) * ROW_GAP;

        if (this.totalContentHeight > viewportHeight) {
            this.maxScroll = this.totalContentHeight - viewportHeight;
            this.contentStartY = this.viewportTop;
            this.scrollOffset = Math.clamp(this.scrollOffset, 0.0, this.maxScroll);
        } else {
            this.maxScroll = 0.0;
            this.scrollOffset = 0.0;
            this.contentStartY = this.viewportTop + (viewportHeight - this.totalContentHeight) / 2;
        }
        this.draggingScrollbar = false;

        int footerBtnY = this.height - 26;
        int infoBtnX = this.width - INFO_BTN_SIZE - INFO_BTN_RIGHT_MARGIN;

        int rightReserved = this.width - infoBtnX + 6;
        int doneBtnWidth = Math.min(200, Math.max(96, Math.min(this.width - 40, this.width - rightReserved * 2)));
        this.addRenderableWidget(Button.builder(Component.literal("Done"), _ -> this.onClose())
                .bounds((this.width - doneBtnWidth) / 2, footerBtnY, doneBtnWidth, 20).build());

        this.infoButton = new InfoIconButton(
                infoBtnX,
                footerBtnY,
                INFO_BTN_SIZE,
                INFO_BTN_SIZE,
                _ -> Objects.requireNonNull(this.minecraft).gui.setScreen(new AboutModalScreen(this))
        );
        this.infoButton.setTooltip(Tooltip.create(Component.literal("About & Links")));
        this.addRenderableWidget(this.infoButton);
    }

    private String getSoundLabel() {
        return "Click Sound: " + switch (SkinManager.clickSoundState) {
            case 0 -> "XP Orb";
            case 1 -> "Classic";
            default -> "Muted";
        };
    }

    private String getApplyCloseLabel() {
        return "Apply & Close: " + (SkinManager.applyAndCloseEnabled ? "On" : "Off");
    }

    private String getListNumbersLabel() {
        return "Show List Numbers: " + (SkinManager.showSkinIndexNumbers ? "On" : "Off");
    }

    private String getDoubleClickApplyLabel() {
        return "Double-Click to Apply: " + (SkinManager.doubleClickToApply ? "On" : "Off");
    }

    private String getConfirmOverwriteLabel() {
        return "Confirm Loadout Overwrite: " + (SkinManager.confirmLoadoutOverwrite ? "On" : "Off");
    }

    private String getNotificationsLabel() {
        return "Notifications: " + (SkinManager.notificationsEnabled ? "On" : "Off");
    }

    private String getShowModelTagsLabel() {
        return "Show Model Tags: " + (SkinManager.showModelTags ? "On" : "Off");
    }

    private String getRealSkinVisionIncludeSelfLabel() {
        return "Real Vision: Include Self: " + (SkinManager.realSkinVisionIncludeSelf ? "On" : "Off");
    }

    private int resolveStripColor(SettingRow row, boolean hovering) {
        if (row.booleanState() != null) {
            if (row.booleanState().getAsBoolean()) {
                return hovering ? COLOR_BOOL_TRUE_HOVER : COLOR_BOOL_TRUE;
            }
            return hovering ? COLOR_BOOL_FALSE_HOVER : COLOR_BOOL_FALSE;
        }
        return hovering ? COLOR_ACCENT : COLOR_ACCENT_DIM;
    }

    private int getRowY(int index) {
        return this.contentStartY + index * (ROW_HEIGHT + ROW_GAP) - (int) Math.round(this.scrollOffset);
    }

    private boolean isScrollable() {
        return this.maxScroll > 0.0;
    }

    private int getScrollbarX() {
        return this.rowX + this.rowWidth + SCROLLBAR_GAP;
    }

    private int getScrollThumbHeight() {
        int viewportHeight = this.viewportBottom - this.viewportTop;
        if (this.totalContentHeight <= 0) {
            return viewportHeight;
        }
        return Math.clamp((int) Math.round((viewportHeight * (double) viewportHeight) / this.totalContentHeight), 20, viewportHeight);
    }

    private int getScrollThumbY() {
        if (!isScrollable()) {
            return this.viewportTop;
        }
        int viewportHeight = this.viewportBottom - this.viewportTop;
        int thumbH = getScrollThumbHeight();
        int trackSpan = Math.max(1, viewportHeight - thumbH);
        double ratio = this.scrollOffset / this.maxScroll;
        return this.viewportTop + (int) Math.round(ratio * trackSpan);
    }

    private boolean isOverScrollbar(double mouseX, double mouseY) {
        if (!isScrollable()) {
            return false;
        }
        int sx = getScrollbarX();
        return mouseX >= sx - 2 && mouseX <= sx + SCROLLBAR_WIDTH + 2
                && mouseY >= this.viewportTop && mouseY <= this.viewportBottom;
    }

    private int findRowAt(double mouseX, double mouseY) {
        if (mouseY < this.viewportTop || mouseY > this.viewportBottom) {
            return -1;
        }
        if (mouseX < this.rowX - ACCENT_BAR_WIDTH || mouseX > this.rowX + this.rowWidth) {
            return -1;
        }
        for (int i = 0; i < rows.size(); i++) {
            int ry = getRowY(i);
            if (mouseY >= ry && mouseY <= ry + ROW_HEIGHT) {
                return i;
            }
        }
        return -1;
    }

    @Override
    //? if >=26.4 {
    /*public void extractRenderState(@NonNull GuiGraphicsExtractor gfx) {
        int mouseX = gfx.mouseX();
        int mouseY = gfx.mouseY();
        super.extractRenderState(gfx);
    *///?} else {
    public void extractRenderState(@NonNull GuiGraphicsExtractor gfx, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(gfx, mouseX, mouseY, partialTick);
    //?}

        // Centered title
        gfx.centeredText(this.font, this.title, this.width / 2, TOP_MARGIN, 0xFFFFFFFF);

        // Rows — clipped cleanly to viewport between title and Done button
        hoveredRow = this.draggingScrollbar ? -1 : findRowAt(mouseX, mouseY);
        int clipTop = Math.clamp(this.viewportTop, 0, gfx.guiHeight());
        int clipBottom = Math.clamp(this.viewportBottom, clipTop, gfx.guiHeight());

        gfx.enableScissor(0, clipTop, gfx.guiWidth(), clipBottom);
        for (int i = 0; i < rows.size(); i++) {
            int ry = getRowY(i);
            if (ry + ROW_HEIGHT < this.viewportTop || ry > this.viewportBottom) {
                continue;
            }

            SettingRow row = rows.get(i);
            boolean hovering = (i == hoveredRow);

            gfx.fill(this.rowX, ry, this.rowX + this.rowWidth, ry + ROW_HEIGHT, hovering ? COLOR_ROW_BG_HOVER : COLOR_ROW_BG);

            int barX = this.rowX - ACCENT_BAR_WIDTH;
            gfx.fill(barX, ry, barX + ACCENT_BAR_WIDTH, ry + ROW_HEIGHT, resolveStripColor(row, hovering));

            String label = row.label().get();
            gfx.text(this.font, label, this.rowX + 10, ry + (ROW_HEIGHT - 8) / 2, COLOR_TEXT);
        }
        gfx.disableScissor();

        // Subtle overflow indicators + sleek scrollbar when rows exceed viewport height
        if (isScrollable()) {
            int dividerLeft = this.rowX - ACCENT_BAR_WIDTH;
            int dividerRight = this.rowX + this.rowWidth;
            if (this.scrollOffset > 0.5) {
                gfx.fill(dividerLeft, this.viewportTop, dividerRight, this.viewportTop + 1, COLOR_EDGE_DIVIDER);
            }
            if (this.scrollOffset < this.maxScroll - 0.5) {
                gfx.fill(dividerLeft, this.viewportBottom - 1, dividerRight, this.viewportBottom, COLOR_EDGE_DIVIDER);
            }

            int sx = getScrollbarX();
            int thumbY = getScrollThumbY();
            int thumbH = getScrollThumbHeight();
            boolean hoverBar = this.draggingScrollbar || isOverScrollbar(mouseX, mouseY);

            gfx.fill(sx, this.viewportTop, sx + SCROLLBAR_WIDTH, this.viewportBottom, COLOR_SCROLL_TRACK);
            gfx.fill(sx, thumbY, sx + SCROLLBAR_WIDTH, thumbY + thumbH, hoverBar ? COLOR_SCROLL_THUMB_ACTIVE : COLOR_SCROLL_THUMB);
        }

        if (hoveredRow >= 0) {
            String tooltip = rows.get(hoveredRow).tooltip();
            if (tooltip != null) {
                gfx.setTooltipForNextFrame(this.font, Component.literal(tooltip), mouseX, Math.max(16, mouseY - 12));
            }
        }
    }

    @Override
    public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && isOverScrollbar(event.x(), event.y())) {
            int thumbY = getScrollThumbY();
            int thumbH = getScrollThumbHeight();
            if (event.y() >= thumbY && event.y() <= thumbY + thumbH) {
                this.scrollbarDragGrabOffset = event.y() - thumbY;
            } else {
                this.scrollbarDragGrabOffset = thumbH / 2.0;
                updateScrollFromMouseY(event.y());
            }
            this.draggingScrollbar = true;
            return true;
        }

        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            int clickedIndex = findRowAt(event.x(), event.y());
            if (clickedIndex >= 0) {
                rows.get(clickedIndex).onClick().run();
                SkinManager.playUiSound(SoundEvents.UI_BUTTON_CLICK, 1.0F);
                return true;
            }
        }

        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(@NonNull MouseButtonEvent event, double dragX, double dragY) {
        if (this.draggingScrollbar && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            updateScrollFromMouseY(event.y());
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(@NonNull MouseButtonEvent event) {
        if (this.draggingScrollbar && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            this.draggingScrollbar = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    private void updateScrollFromMouseY(double mouseY) {
        if (!isScrollable()) {
            return;
        }
        int viewportHeight = this.viewportBottom - this.viewportTop;
        int thumbH = getScrollThumbHeight();
        int trackSpan = Math.max(1, viewportHeight - thumbH);
        double desiredThumbTop = mouseY - this.scrollbarDragGrabOffset;
        double ratio = Math.clamp((desiredThumbTop - this.viewportTop) / trackSpan, 0.0, 1.0);
        this.scrollOffset = ratio * this.maxScroll;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (isScrollable()) {
            this.scrollOffset = Math.clamp(this.scrollOffset - scrollY * SCROLL_STEP_PX, 0.0, this.maxScroll);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(@NonNull KeyEvent event) {
        if (isScrollable()) {
            int key = event.key();
            if (key == InputConstants.KEY_DOWN) {
                this.scrollOffset = Math.clamp(this.scrollOffset + SCROLL_STEP_PX, 0.0, this.maxScroll);
                return true;
            }
            if (key == InputConstants.KEY_UP) {
                this.scrollOffset = Math.clamp(this.scrollOffset - SCROLL_STEP_PX, 0.0, this.maxScroll);
                return true;
            }
            if (key == InputConstants.KEY_PAGEDOWN) {
                this.scrollOffset = Math.clamp(this.scrollOffset + (this.viewportBottom - this.viewportTop), 0.0, this.maxScroll);
                return true;
            }
            if (key == InputConstants.KEY_PAGEUP) {
                this.scrollOffset = Math.clamp(this.scrollOffset - (this.viewportBottom - this.viewportTop), 0.0, this.maxScroll);
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        Objects.requireNonNull(this.minecraft).gui.setScreen(this.parent);
    }

    private static void drawInfoButtonIcon(GuiGraphicsExtractor gfx, int bx, int by, boolean hovered) {
        int ringTop = 0xFFF2F5FA;
        int ringMid = hovered ? 0xFFD0D8E8 : 0xFFB8C0D0;
        int ringShadow = hovered ? 0xFF9EA6BA : 0xFF848B9E;
        int innerFill = 0xFF222530;
        int dotAccent = hovered ? 0xFFA2D2FF : 0xFF88C0FF;
        int stemColor = 0xFFF2F5FA;

        // Dark circular interior backing (12x12 rounded badge centered at bx+8, by+8)
        gfx.fill(bx + 4, by + 3, bx + 12, by + 13, innerFill);
        gfx.fill(bx + 3, by + 4, bx + 13, by + 12, innerFill);

        // Shaded outer circular frame (cols 2..13, rows 2..13)
        gfx.fill(bx + 4, by + 2, bx + 12, by + 3, ringTop);
        gfx.fill(bx + 3, by + 3, bx + 4, by + 4, ringTop);
        gfx.fill(bx + 12, by + 3, bx + 13, by + 4, ringTop);
        gfx.fill(bx + 2, by + 4, bx + 3, by + 6, ringTop);
        gfx.fill(bx + 13, by + 4, bx + 14, by + 6, ringTop);

        gfx.fill(bx + 2, by + 6, bx + 3, by + 12, ringMid);
        gfx.fill(bx + 13, by + 6, bx + 14, by + 12, ringMid);

        gfx.fill(bx + 3, by + 12, bx + 4, by + 13, ringShadow);
        gfx.fill(bx + 12, by + 12, bx + 13, by + 13, ringShadow);
        gfx.fill(bx + 4, by + 13, bx + 12, by + 14, ringShadow);

        // Centered 'i' glyph (2x2 sky-blue accent dot + 1px gap + 2x5 crisp white stem)
        gfx.fill(bx + 7, by + 4, bx + 9, by + 6, dotAccent);
        gfx.fill(bx + 7, by + 7, bx + 9, by + 12, stemColor);
    }

    private static final class InfoIconButton extends Button {
        private InfoIconButton(int x, int y, int width, int height, OnPress onPress) {
            super(x, y, width, height, Component.empty(), onPress, Button.DEFAULT_NARRATION);
        }

        @Override
        //? if >=26.4 {
        /*protected void extractContents(@NonNull GuiGraphicsExtractor gfx) {
        *///?} else {
        protected void extractContents(@NonNull GuiGraphicsExtractor gfx, int mouseX, int mouseY, float partialTick) {
        //?}
            this.extractDefaultSprite(gfx);
            drawInfoButtonIcon(gfx, this.getX() + 2, this.getY() + 2, this.isHovered() || this.isFocused());
        }
    }
}