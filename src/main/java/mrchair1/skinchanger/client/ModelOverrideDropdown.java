package mrchair1.skinchanger.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.PlayerModelType;
import org.jspecify.annotations.NonNull;

import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Modular upward-opening dropdown for per-skin model selection (Auto / Wide / Slim),
 * sharing exact visual tokens, radio indicators, shadows, and input isolation with
 * {@link FilterSortDropdown}, {@link FetchAssetScreen}, and {@link SettingsScreen}.
 */
public class ModelOverrideDropdown {
    public static final int DEFAULT_WIDTH = 90;

    private static final PlayerModelType[] OPTIONS = {null, PlayerModelType.WIDE, PlayerModelType.SLIM};
    private static final String[] LABELS = {"Auto", "Wide", "Slim"};

    private static final int ROW_HEIGHT = 18;
    private static final int PADDING_Y = 3;
    private static final int ANCHOR_GAP = 2;

    // Shared palette matching FilterSortDropdown, SettingsScreen, and FetchAssetScreen
    private static final int COLOR_BG = 0xFF232329;
    private static final int COLOR_BG_HOVER = 0xFF2E2E36;
    private static final int COLOR_BG_OPEN = 0xFF2D313B;
    private static final int COLOR_BG_DISABLED = 0xFF1A1A20;

    private static final int COLOR_ROW_HOVER = 0xFF33333C;
    private static final int COLOR_ROW_SELECTED = 0xFF2D313B;

    private static final int COLOR_BORDER = 0xFF3D3D42;
    private static final int COLOR_BORDER_HOVER = 0xFF555764;
    private static final int COLOR_BORDER_DISABLED = 0xFF2C2C33;

    private static final int COLOR_TEXT = 0xFFE8E8EC;
    private static final int COLOR_LABEL = 0xFF9E9EA8;
    private static final int COLOR_TEXT_DISABLED = 0xFF646470;
    private static final int COLOR_CARET_DISABLED = 0xFF555560;
    private static final int COLOR_ACCENT = 0xFF88C0FF;
    private static final int COLOR_CONTROL_BORDER = 0xFF6B6B76;

    private boolean open = false;
    private final Supplier<PlayerModelType> activeOverrideSupplier;
    private final Consumer<PlayerModelType> onOptionSelected;

    public ModelOverrideDropdown(
            Supplier<PlayerModelType> activeOverrideSupplier,
            Consumer<PlayerModelType> onOptionSelected
    ) {
        this.activeOverrideSupplier = activeOverrideSupplier;
        this.onOptionSelected = onOptionSelected;
    }

    public boolean isOpen() {
        return this.open;
    }

    public void setOpen(boolean open) {
        this.open = open;
    }

    public void toggle() {
        this.open = !this.open;
    }

    public String getActiveValueLabel() {
        PlayerModelType activeOverride = this.activeOverrideSupplier.get();
        for (int i = 0; i < OPTIONS.length; i++) {
            if (OPTIONS[i] == activeOverride) {
                return LABELS[i];
            }
        }
        return LABELS[0];
    }

    public String getTriggerLabel() {
        return "Model: " + getActiveValueLabel();
    }

    public int getMenuWidth(AbstractWidget anchor) {
        return anchor != null ? anchor.getWidth() : DEFAULT_WIDTH;
    }

    public int getMenuHeight() {
        return PADDING_Y + OPTIONS.length * ROW_HEIGHT + PADDING_Y;
    }

    public int getMenuX(AbstractWidget anchor, int screenWidth) {
        int width = getMenuWidth(anchor);
        return Math.max(4, Math.min(anchor.getX(), screenWidth - width - 4));
    }

    public int getMenuY(AbstractWidget anchor) {
        int bottom = anchor.getY() - ANCHOR_GAP;
        return Math.max(4, bottom - getMenuHeight());
    }

    public boolean isPointInside(AbstractWidget anchor, int screenWidth, double mouseX, double mouseY) {
        if (!this.open || anchor == null) {
            return false;
        }
        int x = getMenuX(anchor, screenWidth);
        int y = getMenuY(anchor);
        int w = getMenuWidth(anchor);
        int h = getMenuHeight();
        return mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
    }

    public boolean isPointOverAnchor(AbstractWidget anchor, double mouseX, double mouseY) {
        if (anchor == null) {
            return false;
        }
        return mouseX >= anchor.getX() && mouseX <= anchor.getX() + anchor.getWidth()
                && mouseY >= anchor.getY() && mouseY <= anchor.getY() + anchor.getHeight();
    }

    /**
     * Creates a custom-rendered trigger {@link Button} matching the mod's dark flat UI
     * controls while preserving vanilla keyboard focus, narration, and pointer cursor handling.
     */
    public Button createTriggerButton(Font font, int x, int y, int width, int height, Runnable onTogglePress) {
        return new TriggerButton(font, x, y, width, height, onTogglePress);
    }

    public void render(GuiGraphicsExtractor gfx, Font font, AbstractWidget anchor, int screenWidth, int mouseX, int mouseY) {
        if (!this.open || anchor == null) {
            return;
        }

        int x = getMenuX(anchor, screenWidth);
        int y = getMenuY(anchor);
        int w = getMenuWidth(anchor);
        int h = getMenuHeight();

        // Render in a fresh stratum so the popup cleanly covers the 3D preview and Skin/Cape labels behind it
        gfx.nextStratum();

        // Subtle drop shadow matching FilterSortDropdown
        gfx.fill(x + 2, y + 2, x + w + 2, y + h + 2, 0x66000000);

        // Panel background + crisp 1px border (preserved around inset rows)
        gfx.fill(x, y, x + w, y + h, COLOR_BG);
        gfx.fill(x, y, x + w, y + 1, COLOR_BORDER);
        gfx.fill(x, y + h - 1, x + w, y + h, COLOR_BORDER);
        gfx.fill(x, y, x + 1, y + h, COLOR_BORDER);
        gfx.fill(x + w - 1, y, x + w, y + h, COLOR_BORDER);

        int cursorY = y + PADDING_Y;

        PlayerModelType activeOverride = this.activeOverrideSupplier.get();
        for (int i = 0; i < OPTIONS.length; i++) {
            boolean selected = activeOverride == OPTIONS[i];
            boolean hovered = isInsideRow(x, cursorY, w, mouseX, mouseY);
            int rowBg = hovered ? COLOR_ROW_HOVER : (selected ? COLOR_ROW_SELECTED : COLOR_BG);
            gfx.fill(x + 1, cursorY, x + w - 1, cursorY + ROW_HEIGHT, rowBg);

            drawRadioIndicator(gfx, x + 8, cursorY + 5, selected);
            gfx.text(font, LABELS[i], x + 22, cursorY + 5, selected ? COLOR_ACCENT : COLOR_TEXT);
            cursorY += ROW_HEIGHT;
        }
    }

    /**
     * Handles mouse clicks while the dropdown is open. Always consumes clicks
     * (inside panel, on trigger button, or outside to dismiss) so clicks never
     * bleed through to the 3D preview or underlying widgets.
     */
    public boolean handleMouseClicked(AbstractWidget anchor, int screenWidth, double mouseX, double mouseY, int button) {
        if (!this.open || anchor == null) {
            return false;
        }

        if (isPointOverAnchor(anchor, mouseX, mouseY)) {
            if (button == InputConstants.MOUSE_BUTTON_LEFT) {
                this.open = false;
                playUiClick();
            }
            return true;
        }

        if (!isPointInside(anchor, screenWidth, mouseX, mouseY)) {
            this.open = false;
            return true;
        }

        if (button != InputConstants.MOUSE_BUTTON_LEFT) {
            return true;
        }

        int x = getMenuX(anchor, screenWidth);
        int w = getMenuWidth(anchor);
        int cursorY = getMenuY(anchor) + PADDING_Y;

        for (PlayerModelType option : OPTIONS) {
            if (isInsideRow(x, cursorY, w, mouseX, mouseY)) {
                if (this.onOptionSelected != null) {
                    this.onOptionSelected.accept(option);
                }
                playUiClick();
                this.open = false;
                return true;
            }
            cursorY += ROW_HEIGHT;
        }

        // Clicked padding/border inside the panel — consume without closing
        return true;
    }

    private static boolean isInsideRow(int menuX, int rowY, int menuWidth, double mouseX, double mouseY) {
        return mouseX >= menuX + 1 && mouseX <= menuX + menuWidth - 1
                && mouseY >= rowY && mouseY < rowY + ROW_HEIGHT;
    }

    private static void drawRadioIndicator(GuiGraphicsExtractor gfx, int x, int y, boolean selected) {
        int border = selected ? COLOR_ACCENT : COLOR_CONTROL_BORDER;
        // 8x8 diamond-rounded radio ring (identical to FilterSortDropdown)
        gfx.fill(x + 1, y, x + 7, y + 1, border);
        gfx.fill(x + 1, y + 7, x + 7, y + 8, border);
        gfx.fill(x, y + 1, x + 1, y + 7, border);
        gfx.fill(x + 7, y + 1, x + 8, y + 7, border);
        if (selected) {
            gfx.fill(x + 2, y + 2, x + 6, y + 6, COLOR_ACCENT);
        }
    }

    private static void drawCaret(GuiGraphicsExtractor gfx, int cx, int topY, boolean pointingUp, int color) {
        if (pointingUp) {
            gfx.fill(cx, topY, cx + 1, topY + 1, color);
            gfx.fill(cx - 1, topY + 1, cx + 2, topY + 2, color);
            gfx.fill(cx - 2, topY + 2, cx + 3, topY + 3, color);
        } else {
            gfx.fill(cx - 2, topY, cx + 3, topY + 1, color);
            gfx.fill(cx - 1, topY + 1, cx + 2, topY + 2, color);
            gfx.fill(cx, topY + 2, cx + 1, topY + 3, color);
        }
    }

    private static void playUiClick() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    private final class TriggerButton extends Button {
        private final Font font;

        private TriggerButton(Font font, int x, int y, int width, int height, Runnable onTogglePress) {
            super(
                    x,
                    y,
                    width,
                    height,
                    Component.literal(getTriggerLabel()),
                    _ -> onTogglePress.run(),
                    Button.DEFAULT_NARRATION
            );
            this.font = font;
        }

        @Override
        protected void extractContents(@NonNull GuiGraphicsExtractor gfx, int mouseX, int mouseY, float partialTick) {
            int x = this.getX();
            int y = this.getY();
            int w = this.getWidth();
            int h = this.getHeight();
            boolean isOpen = ModelOverrideDropdown.this.open;
            boolean hovered = this.active && this.isHovered();
            boolean focused = this.active && this.isFocused();

            int bg;
            int border;
            if (!this.active) {
                bg = COLOR_BG_DISABLED;
                border = COLOR_BORDER_DISABLED;
            } else if (isOpen) {
                bg = COLOR_BG_OPEN;
                border = COLOR_ACCENT;
            } else if (hovered) {
                bg = COLOR_BG_HOVER;
                border = COLOR_BORDER_HOVER;
            } else {
                bg = COLOR_BG;
                border = focused ? COLOR_BORDER_HOVER : COLOR_BORDER;
            }

            gfx.fill(x, y, x + w, y + h, bg);
            gfx.fill(x, y, x + w, y + 1, border);
            gfx.fill(x, y + h - 1, x + w, y + h, border);
            gfx.fill(x, y, x + 1, y + h, border);
            gfx.fill(x + w - 1, y, x + w, y + h, border);

            if (this.active && isOpen) {
                // Crisp 2px top accent lip linking the open trigger to the menu directly above it
                gfx.fill(x + 1, y + 1, x + w - 1, y + 2, COLOR_ACCENT);
            }

            PlayerModelType activeOverride = ModelOverrideDropdown.this.activeOverrideSupplier.get();
            String prefix = "Model: ";
            String value = getActiveValueLabel();
            int prefixColor = !this.active ? COLOR_TEXT_DISABLED : COLOR_LABEL;
            int valueColor = !this.active
                    ? COLOR_TEXT_DISABLED
                    : ((isOpen || activeOverride != null) ? COLOR_ACCENT : COLOR_TEXT);

            int textX = x + 8;
            int textY = y + (h - 8) / 2;
            gfx.text(this.font, prefix, textX, textY, prefixColor);
            gfx.text(this.font, value, textX + this.font.width(prefix), textY, valueColor);

            int caretColor = !this.active
                    ? COLOR_CARET_DISABLED
                    : (isOpen ? COLOR_ACCENT : (hovered ? COLOR_TEXT : COLOR_LABEL));
            int caretCenterX = x + w - 10;
            int caretTopY = y + (h - 3) / 2 + 1;
            drawCaret(gfx, caretCenterX, caretTopY, isOpen, caretColor);
        }
    }
}
