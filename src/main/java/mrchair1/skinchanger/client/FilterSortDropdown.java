package mrchair1.skinchanger.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/**
 * Modular sort and filter dropdown anchored to the search bar filter button.
 * Skin-specific model filters (Wide-only / Slim-only) are toggled via
 * {@link #setShowModelFilters(boolean)} when switching between Skins and Capes.
 */
public class FilterSortDropdown {
    private static final int MENU_WIDTH = 136;
    private static final int HEADER_HEIGHT = 14;
    private static final int ROW_HEIGHT = 18;
    private static final int DIVIDER_HEIGHT = 5;
    private static final int PADDING_Y = 3;

    // Palette matching SettingsScreen and the Model dropdown
    private static final int COLOR_BG = 0xFF232329;
    private static final int COLOR_ROW_HOVER = 0xFF33333C;
    private static final int COLOR_ROW_SELECTED = 0xFF2D313B;
    private static final int COLOR_BORDER = 0xFF3D3D42;
    private static final int COLOR_DIVIDER = 0xFF34343B;
    private static final int COLOR_TEXT = 0xFFE8E8EC;
    private static final int COLOR_TEXT_DIM = 0xFF8A8A94;
    private static final int COLOR_ACCENT = 0xFF88C0FF;
    private static final int COLOR_CONTROL_BORDER = 0xFF6B6B76;

    private static final SkinManager.SkinSortMode[] SORT_MODES = {
            SkinManager.SkinSortMode.ALPHABETICAL,
            SkinManager.SkinSortMode.CUSTOM
    };
    private static final String[] SORT_LABELS = {
            "Alphabetical",
            "Custom order"
    };

    private boolean open = false;
    private boolean showModelFilters = true;
    private final Runnable onOptionsChanged;

    public FilterSortDropdown(Runnable onOptionsChanged) {
        this.onOptionsChanged = onOptionsChanged;
    }

    public boolean isOpen() {
        return open;
    }

    public void setOpen(boolean open) {
        this.open = open;
    }

    public void toggle() {
        this.open = !this.open;
    }

    public void setShowModelFilters(boolean showModelFilters) {
        this.showModelFilters = showModelFilters;
    }

    public boolean isShowingModelFilters() {
        return showModelFilters;
    }

    public boolean hasActiveNonDefaultState() {
        if (SkinManager.sortMode != SkinManager.DEFAULT_SORT_MODE || SkinManager.sortReverse) {
            return true;
        }
        return showModelFilters && (SkinManager.wideOnly || SkinManager.slimOnly);
    }

    private int getCheckboxCount() {
        return showModelFilters ? 3 : 1;
    }

    public int getMenuX(AbstractWidget anchor, int screenWidth) {
        int desiredX = anchor.getX() + anchor.getWidth() - MENU_WIDTH;
        return Math.max(4, Math.min(desiredX, screenWidth - MENU_WIDTH - 4));
    }

    public int getMenuY(AbstractWidget anchor) {
        return anchor.getY() + anchor.getHeight() + 2;
    }

    public int getMenuWidth() {
        return MENU_WIDTH;
    }

    public int getMenuHeight() {
        int sortSection = HEADER_HEIGHT + SORT_MODES.length * ROW_HEIGHT;
        int filterSection = HEADER_HEIGHT + getCheckboxCount() * ROW_HEIGHT;
        return PADDING_Y + sortSection + DIVIDER_HEIGHT + filterSection + PADDING_Y;
    }

    public boolean isPointInside(AbstractWidget anchor, int screenWidth, double mouseX, double mouseY) {
        if (!open || anchor == null) {
            return false;
        }
        int x = getMenuX(anchor, screenWidth);
        int y = getMenuY(anchor);
        int w = getMenuWidth();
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
     * Renders the crisp filter icon and optional active-state dot on the anchor button.
     */
    public void renderAnchorIcon(GuiGraphicsExtractor gfx, AbstractWidget anchor) {
        if (anchor == null) {
            return;
        }
        boolean active = hasActiveNonDefaultState();
        int iconColor = (open || active) ? COLOR_ACCENT : COLOR_TEXT;

        int cx = anchor.getX() + anchor.getWidth() / 2;
        int topY = anchor.getY() + 6;
        // Three centered bars forming a funnel/filter glyph (font-independent)
        gfx.fill(cx - 5, topY, cx + 5, topY + 2, iconColor);
        gfx.fill(cx - 3, topY + 3, cx + 3, topY + 5, iconColor);
        gfx.fill(cx - 1, topY + 6, cx + 1, topY + 8, iconColor);

        if (active) {
            int dotX = anchor.getX() + anchor.getWidth() - 5;
            int dotY = anchor.getY() + 2;
            gfx.fill(dotX, dotY, dotX + 3, dotY + 3, COLOR_ACCENT);
        }
    }

    public void render(GuiGraphicsExtractor gfx, Font font, AbstractWidget anchor, int screenWidth, int mouseX, int mouseY) {
        if (!open || anchor == null) {
            return;
        }

        int x = getMenuX(anchor, screenWidth);
        int y = getMenuY(anchor);
        int w = getMenuWidth();
        int h = getMenuHeight();

        // Subtle drop shadow
        gfx.fill(x + 2, y + 2, x + w + 2, y + h + 2, 0x66000000);

        // Panel background + 1px border
        gfx.fill(x, y, x + w, y + h, COLOR_BG);
        gfx.fill(x, y, x + w, y + 1, COLOR_BORDER);
        gfx.fill(x, y + h - 1, x + w, y + h, COLOR_BORDER);
        gfx.fill(x, y, x + 1, y + h, COLOR_BORDER);
        gfx.fill(x + w - 1, y, x + w, y + h, COLOR_BORDER);

        int cursorY = y + PADDING_Y;

        // --- Sort section ---
        gfx.text(font, "Sort", x + 8, cursorY + 3, COLOR_TEXT_DIM);
        cursorY += HEADER_HEIGHT;

        for (int i = 0; i < SORT_MODES.length; i++) {
            boolean selected = SkinManager.sortMode == SORT_MODES[i];
            boolean hovered = isInsideRow(x, cursorY, w, mouseX, mouseY);
            int rowBg = hovered ? COLOR_ROW_HOVER : (selected ? COLOR_ROW_SELECTED : COLOR_BG);
            gfx.fill(x + 1, cursorY, x + w - 1, cursorY + ROW_HEIGHT, rowBg);

            drawRadioIndicator(gfx, x + 8, cursorY + 5, selected);
            gfx.text(font, SORT_LABELS[i], x + 22, cursorY + 5, selected ? COLOR_ACCENT : COLOR_TEXT);
            cursorY += ROW_HEIGHT;
        }

        // Divider
        int dividerY = cursorY + DIVIDER_HEIGHT / 2;
        gfx.fill(x + 6, dividerY, x + w - 6, dividerY + 1, COLOR_DIVIDER);
        cursorY += DIVIDER_HEIGHT;

        // --- Filter section ---
        gfx.text(font, "Filter", x + 8, cursorY + 3, COLOR_TEXT_DIM);
        cursorY += HEADER_HEIGHT;

        int checkboxCount = getCheckboxCount();
        for (int i = 0; i < checkboxCount; i++) {
            String label = getCheckboxLabel(i);
            boolean checked = getCheckboxValue(i);
            boolean hovered = isInsideRow(x, cursorY, w, mouseX, mouseY);
            int rowBg = hovered ? COLOR_ROW_HOVER : COLOR_BG;
            gfx.fill(x + 1, cursorY, x + w - 1, cursorY + ROW_HEIGHT, rowBg);

            drawCheckboxIndicator(gfx, x + 8, cursorY + 5, checked);
            gfx.text(font, label, x + 22, cursorY + 5, checked ? COLOR_ACCENT : COLOR_TEXT);
            cursorY += ROW_HEIGHT;
        }
    }

    /**
     * Handles mouse clicks while the dropdown is open. Always consumes clicks
     * when open (whether inside the panel, on the anchor button, or outside to dismiss)
     * so clicks never bleed through to list entries underneath.
     */
    public boolean handleMouseClicked(AbstractWidget anchor, int screenWidth, double mouseX, double mouseY, int button) {
        if (!open || anchor == null) {
            return false;
        }

        if (isPointOverAnchor(anchor, mouseX, mouseY)) {
            if (button == InputConstants.MOUSE_BUTTON_LEFT) {
                open = false;
                playUiClick();
            }
            return true;
        }

        if (!isPointInside(anchor, screenWidth, mouseX, mouseY)) {
            open = false;
            return true;
        }

        if (button != InputConstants.MOUSE_BUTTON_LEFT) {
            return true;
        }

        int x = getMenuX(anchor, screenWidth);
        int w = getMenuWidth();
        int cursorY = getMenuY(anchor) + PADDING_Y + HEADER_HEIGHT;

        // Sort radio rows
        for (SkinManager.SkinSortMode mode : SORT_MODES) {
            if (isInsideRow(x, cursorY, w, mouseX, mouseY)) {
                if (SkinManager.sortMode != mode) {
                    SkinManager.sortMode = mode;
                    SkinManager.saveConfig();
                    if (onOptionsChanged != null) {
                        onOptionsChanged.run();
                    }
                }
                playUiClick();
                return true;
            }
            cursorY += ROW_HEIGHT;
        }

        cursorY += DIVIDER_HEIGHT + HEADER_HEIGHT;

        // Filter checkbox rows
        int checkboxCount = getCheckboxCount();
        for (int i = 0; i < checkboxCount; i++) {
            if (isInsideRow(x, cursorY, w, mouseX, mouseY)) {
                toggleCheckbox(i);
                SkinManager.saveConfig();
                if (onOptionsChanged != null) {
                    onOptionsChanged.run();
                }
                playUiClick();
                return true;
            }
            cursorY += ROW_HEIGHT;
        }

        // Clicked header/divider/padding inside the dropdown — still consume click
        return true;
    }

    private String getCheckboxLabel(int index) {
        return switch (index) {
            case 0 -> "Reverse";
            case 1 -> "Wide-only";
            default -> "Slim-only";
        };
    }

    private boolean getCheckboxValue(int index) {
        return switch (index) {
            case 0 -> SkinManager.sortReverse;
            case 1 -> SkinManager.wideOnly;
            default -> SkinManager.slimOnly;
        };
    }

    private void toggleCheckbox(int index) {
        switch (index) {
            case 0 -> SkinManager.sortReverse = !SkinManager.sortReverse;
            case 1 -> {
                SkinManager.wideOnly = !SkinManager.wideOnly;
                if (SkinManager.wideOnly) {
                    SkinManager.slimOnly = false;
                }
            }
            case 2 -> {
                SkinManager.slimOnly = !SkinManager.slimOnly;
                if (SkinManager.slimOnly) {
                    SkinManager.wideOnly = false;
                }
            }
            default -> {}
        }
    }

    private static boolean isInsideRow(int menuX, int rowY, int menuWidth, double mouseX, double mouseY) {
        return mouseX >= menuX + 1 && mouseX <= menuX + menuWidth - 1
                && mouseY >= rowY && mouseY < rowY + ROW_HEIGHT;
    }

    private static void drawRadioIndicator(GuiGraphicsExtractor gfx, int x, int y, boolean selected) {
        int border = selected ? COLOR_ACCENT : COLOR_CONTROL_BORDER;
        // 8x8 diamond-rounded radio ring
        gfx.fill(x + 1, y, x + 7, y + 1, border);
        gfx.fill(x + 1, y + 7, x + 7, y + 8, border);
        gfx.fill(x, y + 1, x + 1, y + 7, border);
        gfx.fill(x + 7, y + 1, x + 8, y + 7, border);
        if (selected) {
            gfx.fill(x + 2, y + 2, x + 6, y + 6, COLOR_ACCENT);
        }
    }

    private static void drawCheckboxIndicator(GuiGraphicsExtractor gfx, int x, int y, boolean checked) {
        int border = checked ? COLOR_ACCENT : COLOR_CONTROL_BORDER;
        // 8x8 square checkbox
        gfx.fill(x, y, x + 8, y + 1, border);
        gfx.fill(x, y + 7, x + 8, y + 8, border);
        gfx.fill(x, y, x + 1, y + 8, border);
        gfx.fill(x + 7, y, x + 8, y + 8, border);
        if (checked) {
            gfx.fill(x + 2, y + 2, x + 6, y + 6, COLOR_ACCENT);
        }
    }

    private static void playUiClick() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }
}
