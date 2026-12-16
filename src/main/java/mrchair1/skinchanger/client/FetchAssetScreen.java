package mrchair1.skinchanger.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.NonNull;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Centered popup modal for fetching skins or capes by Mojang username or direct PNG URL.
 * Styled to match {@link RenameSkinScreen} and {@link SettingsScreen} with full input isolation.
 */
public class FetchAssetScreen extends Screen {
    private static final int PANEL_WIDTH = 248;
    private static final int PANEL_HEIGHT = 178;
    private static final int PAD_X = 14;
    private static final int INNER_WIDTH = PANEL_WIDTH - PAD_X * 2; // 220

    private static final int TOGGLE_Y_OFFSET = 26;
    private static final int TOGGLE_HEIGHT = 20;
    private static final int TOGGLE_GAP = 4;
    private static final int TOGGLE_BTN_WIDTH = (INNER_WIDTH - TOGGLE_GAP) / 2; // 108

    // Palette consistent with SettingsScreen and FilterSortDropdown
    private static final int COLOR_BACKDROP = 0xC0101010;
    private static final int COLOR_PANEL_BG = 0xFF1F1F26;
    private static final int COLOR_PANEL_BORDER = 0xFF3D3D42;
    private static final int COLOR_TOGGLE_BG = 0xFF282831;
    private static final int COLOR_TOGGLE_HOVER = 0xFF32323D;
    private static final int COLOR_TOGGLE_ACTIVE = 0xFF2D3342;
    private static final int COLOR_ACCENT = 0xFF88C0FF;
    private static final int COLOR_LABEL = 0xFFCCCCD4;
    private static final int COLOR_HINT = 0xFF7E7E8A;
    private static final int COLOR_ERROR = 0xFFFF6666;

    private final Screen parent;
    private SkinDownloader.AssetType selectedType;
    private final AtomicBoolean cancelled = new AtomicBoolean(false);

    private EditBox sourceBox;
    private EditBox filenameBox;
    private Button cancelButton;
    private Button downloadButton;

    // Preserved across window resizes (Screen.init re-runs on resize)
    private String sourceDraft = "";
    private String filenameDraft = "";
    private boolean fetching = false;
    private String statusMessage = null;
    private int statusColor = COLOR_HINT;

    public FetchAssetScreen(Screen parent, SkinSelectionList.ListMode initialMode) {
        super(Component.literal("Fetch Skin / Cape"));
        this.parent = parent;
        this.selectedType = initialMode == SkinSelectionList.ListMode.CAPES
                ? SkinDownloader.AssetType.CAPE
                : SkinDownloader.AssetType.SKIN;
    }

    private int getPanelX() {
        return (this.width - PANEL_WIDTH) / 2;
    }

    private int getPanelY() {
        return (this.height - PANEL_HEIGHT) / 2;
    }

    private boolean isInsidePanel(double mouseX, double mouseY) {
        int px = getPanelX();
        int py = getPanelY();
        return mouseX >= px && mouseX <= px + PANEL_WIDTH && mouseY >= py && mouseY <= py + PANEL_HEIGHT;
    }

    private boolean isOverToggleSegment(int index, double mouseX, double mouseY) {
        int tx = getPanelX() + PAD_X + index * (TOGGLE_BTN_WIDTH + TOGGLE_GAP);
        int ty = getPanelY() + TOGGLE_Y_OFFSET;
        return mouseX >= tx && mouseX < tx + TOGGLE_BTN_WIDTH && mouseY >= ty && mouseY < ty + TOGGLE_HEIGHT;
    }

    @Override
    protected void init() {
        int px = getPanelX();
        int py = getPanelY();
        int fieldX = px + PAD_X;

        // Source input (username or direct PNG URL)
        this.sourceBox = new EditBox(this.font, fieldX, py + 64, INNER_WIDTH, 20, Component.literal("Username or URL"));
        this.sourceBox.setMaxLength(512);
        this.sourceBox.setHint(Component.literal("Username or PNG URL..."));
        this.sourceBox.setValue(this.sourceDraft);
        this.sourceBox.setResponder(text -> {
            this.sourceDraft = text;
            if (!this.fetching && this.statusColor == COLOR_ERROR) {
                this.statusMessage = null;
            }
        });
        this.addRenderableWidget(this.sourceBox);

        // Optional custom filename input
        this.filenameBox = new EditBox(this.font, fieldX, py + 101, INNER_WIDTH, 20, Component.literal("Custom filename"));
        this.filenameBox.setMaxLength(64);
        this.filenameBox.setHint(Component.literal("Auto-generated if blank..."));
        this.filenameBox.setValue(this.filenameDraft);
        this.filenameBox.setResponder(text -> {
            this.filenameDraft = text;
            if (!this.fetching && this.statusColor == COLOR_ERROR) {
                this.statusMessage = null;
            }
        });
        this.addRenderableWidget(this.filenameBox);

        // Action buttons
        int btnGap = 8;
        int btnWidth = (INNER_WIDTH - btnGap) / 2; // 106
        int btnY = py + 150;

        this.cancelButton = Button.builder(Component.literal("Cancel"), _ -> this.onClose())
                .bounds(fieldX, btnY, btnWidth, 20)
                .build();
        this.addRenderableWidget(this.cancelButton);

        this.downloadButton = Button.builder(Component.literal(this.fetching ? "Fetching..." : "Download"), _ -> startDownload())
                .bounds(fieldX + btnWidth + btnGap, btnY, btnWidth, 20)
                .build();
        this.addRenderableWidget(this.downloadButton);

        applyFetchingControlState();
        this.setInitialFocus(this.sourceBox);
    }

    private void applyFetchingControlState() {
        if (this.sourceBox != null) {
            this.sourceBox.setEditable(!this.fetching);
        }
        if (this.filenameBox != null) {
            this.filenameBox.setEditable(!this.fetching);
        }
        if (this.downloadButton != null) {
            this.downloadButton.active = !this.fetching;
            this.downloadButton.setMessage(Component.literal(this.fetching ? "Fetching..." : "Download"));
        }
    }

    private void startDownload() {
        if (this.fetching || this.cancelled.get()) {
            return;
        }

        String source = this.sourceBox != null ? this.sourceBox.getValue().trim() : this.sourceDraft.trim();
        String customName = this.filenameBox != null ? this.filenameBox.getValue().trim() : this.filenameDraft.trim();

        if (source.isEmpty()) {
            this.statusMessage = "Please enter a username or PNG URL.";
            this.statusColor = COLOR_ERROR;
            if (this.sourceBox != null) {
                this.setFocused(this.sourceBox);
            }
            return;
        }

        final SkinDownloader.AssetType requestedType = this.selectedType;
        this.fetching = true;
        this.statusMessage = requestedType == SkinDownloader.AssetType.CAPE
                ? "Fetching cape..."
                : "Fetching skin...";
        this.statusColor = COLOR_ACCENT;
        applyFetchingControlState();

        SkinDownloader.downloadAsset(
                requestedType,
                source,
                customName,
                this.cancelled::get,
                (finalFileName, wasRenamed) -> {
                    if (this.cancelled.get() || this.minecraft == null || this.minecraft.gui.screen() != this) {
                        return;
                    }
                    this.cancelled.set(true);
                    this.fetching = false;

                    SkinSelectionList.ListMode targetMode = requestedType == SkinDownloader.AssetType.CAPE
                            ? SkinSelectionList.ListMode.CAPES
                            : SkinSelectionList.ListMode.SKINS;

                    this.minecraft.gui.setScreen(this.parent);
                    if (this.parent instanceof SkinSelectionScreen skinScreen
                            && this.minecraft.gui.screen() == skinScreen) {
                        skinScreen.onAssetDownloaded(targetMode, finalFileName, wasRenamed);
                    } else if (this.parent == null) {
                        String kind = targetMode == SkinSelectionList.ListMode.CAPES ? "cape" : "skin";
                        String suffix = wasRenamed ? " (renamed)" : "";
                        NotificationManager.showHud(
                                "Downloaded " + kind + ": " + KeyInputHandler.stripPngExtension(finalFileName) + suffix,
                                NotificationManager.COLOR_SUCCESS
                        );
                    }
                },
                errorMessage -> {
                    if (this.cancelled.get() || this.minecraft == null || this.minecraft.gui.screen() != this) {
                        return;
                    }
                    this.fetching = false;
                    this.statusMessage = (errorMessage != null && !errorMessage.isBlank())
                            ? errorMessage
                            : "Download failed.";
                    this.statusColor = COLOR_ERROR;
                    applyFetchingControlState();
                }
        );
    }

    @Override
    //? if >=26.4 {
    /*public void extractRenderState(@NonNull GuiGraphicsExtractor gfx) {
        int mouseX = gfx.mouseX();
        int mouseY = gfx.mouseY();
    *///?} else {
    public void extractRenderState(@NonNull GuiGraphicsExtractor gfx, int mouseX, int mouseY, float partialTick) {
    //?}
        // Dimmed backdrop (matches RenameSkinScreen)
        gfx.fill(0, 0, this.width, this.height, COLOR_BACKDROP);

        int px = getPanelX();
        int py = getPanelY();

        // Subtle drop shadow + framed dark panel
        gfx.fill(px + 3, py + 3, px + PANEL_WIDTH + 3, py + PANEL_HEIGHT + 3, 0x66000000);
        gfx.fill(px, py, px + PANEL_WIDTH, py + PANEL_HEIGHT, COLOR_PANEL_BG);
        gfx.fill(px, py, px + PANEL_WIDTH, py + 1, COLOR_PANEL_BORDER);
        gfx.fill(px, py + PANEL_HEIGHT - 1, px + PANEL_WIDTH, py + PANEL_HEIGHT, COLOR_PANEL_BORDER);
        gfx.fill(px, py, px + 1, py + PANEL_HEIGHT, COLOR_PANEL_BORDER);
        gfx.fill(px + PANEL_WIDTH - 1, py, px + PANEL_WIDTH, py + PANEL_HEIGHT, COLOR_PANEL_BORDER);

        // Top accent stripe
        gfx.fill(px + 1, py + 1, px + PANEL_WIDTH - 1, py + 3, COLOR_ACCENT);

        // Title
        gfx.centeredText(this.font, this.title, px + PANEL_WIDTH / 2, py + 10, 0xFFFFFFFF);

        // Target Type Segmented Toggle: Skin | Cape
        renderTypeSegment(gfx, 0, "Skin", this.selectedType == SkinDownloader.AssetType.SKIN, mouseX, mouseY);
        renderTypeSegment(gfx, 1, "Cape", this.selectedType == SkinDownloader.AssetType.CAPE, mouseX, mouseY);

        // Field labels
        int fieldX = px + PAD_X;
        gfx.text(this.font, "Username or URL:", fieldX, py + 53, COLOR_LABEL);
        gfx.text(this.font, "Save as (optional):", fieldX, py + 90, COLOR_LABEL);

        // Inline status / error line (wrapped safely to 2 lines within panel width)
        String displayStatus = this.statusMessage != null
                ? this.statusMessage
                : "Enter a Mojang username or direct PNG URL";
        int displayColor = this.statusMessage != null ? this.statusColor : COLOR_HINT;
        List<FormattedCharSequence> lines = this.font.split(Component.literal(displayStatus), INNER_WIDTH);
        int maxLines = Math.min(2, lines.size());
        int statusStartY = maxLines == 1 ? (py + 131) : (py + 126);
        for (int i = 0; i < maxLines; i++) {
            gfx.text(this.font, lines.get(i), fieldX, statusStartY + i * 10, displayColor);
        }

        //? if >=26.4 {
        /*super.extractRenderState(gfx);
        *///?} else {
        super.extractRenderState(gfx, mouseX, mouseY, partialTick);
        //?}
    }

    private void renderTypeSegment(
            GuiGraphicsExtractor gfx,
            int index,
            String label,
            boolean active,
            int mouseX,
            int mouseY
    ) {
        int tx = getPanelX() + PAD_X + index * (TOGGLE_BTN_WIDTH + TOGGLE_GAP);
        int ty = getPanelY() + TOGGLE_Y_OFFSET;
        boolean hovered = !this.fetching && isOverToggleSegment(index, mouseX, mouseY);

        int bg = active ? COLOR_TOGGLE_ACTIVE : (hovered ? COLOR_TOGGLE_HOVER : COLOR_TOGGLE_BG);
        int border = active ? COLOR_ACCENT : (hovered ? 0xFF555764 : COLOR_PANEL_BORDER);
        int textColor = active ? COLOR_ACCENT : (hovered ? 0xFFE8E8EC : 0xFFA0A0AC);
        if (this.fetching && !active) {
            textColor = 0xFF646470;
        }

        gfx.fill(tx, ty, tx + TOGGLE_BTN_WIDTH, ty + TOGGLE_HEIGHT, bg);
        gfx.fill(tx, ty, tx + TOGGLE_BTN_WIDTH, ty + 1, border);
        gfx.fill(tx, ty + TOGGLE_HEIGHT - 1, tx + TOGGLE_BTN_WIDTH, ty + TOGGLE_HEIGHT, border);
        gfx.fill(tx, ty, tx + 1, ty + TOGGLE_HEIGHT, border);
        gfx.fill(tx + TOGGLE_BTN_WIDTH - 1, ty, tx + TOGGLE_BTN_WIDTH, ty + TOGGLE_HEIGHT, border);

        if (active) {
            gfx.fill(tx + 1, ty + TOGGLE_HEIGHT - 2, tx + TOGGLE_BTN_WIDTH - 1, ty + TOGGLE_HEIGHT - 1, COLOR_ACCENT);
        }

        gfx.centeredText(this.font, label, tx + TOGGLE_BTN_WIDTH / 2, ty + 6, textColor);
    }

    @Override
    public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean doubleClick) {
        if (!isInsidePanel(event.x(), event.y())) {
            this.onClose();
            return true;
        }

        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && !this.fetching) {
            if (isOverToggleSegment(0, event.x(), event.y())) {
                selectType(SkinDownloader.AssetType.SKIN);
                return true;
            }
            if (isOverToggleSegment(1, event.x(), event.y())) {
                selectType(SkinDownloader.AssetType.CAPE);
                return true;
            }
        }

        super.mouseClicked(event, doubleClick);
        return true;
    }

    private void selectType(SkinDownloader.AssetType type) {
        if (this.selectedType != type) {
            this.selectedType = type;
            if (this.statusColor == COLOR_ERROR) {
                this.statusMessage = null;
            }
            SkinManager.playUiSound(SoundEvents.UI_BUTTON_CLICK, 1.0F);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        return true;
    }

    @Override
    public boolean mouseDragged(@NonNull MouseButtonEvent event, double dragX, double dragY) {
        super.mouseDragged(event, dragX, dragY);
        return true;
    }

    @Override
    public boolean keyPressed(@NonNull KeyEvent event) {
        int key = event.key();
        if (key == InputConstants.KEY_ESCAPE) {
            this.onClose();
            return true;
        }
        if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
            if (!this.fetching) {
                startDownload();
            }
            return true;
        }
        if (key == InputConstants.KEY_TAB && !this.fetching) {
            if (this.sourceBox != null && this.sourceBox.isFocused()) {
                this.setFocused(this.filenameBox);
            } else {
                this.setFocused(this.sourceBox);
            }
            return true;
        }
        super.keyPressed(event);
        return true;
    }

    @Override
    public void removed() {
        this.cancelled.set(true);
        super.removed();
    }

    @Override
    public void onClose() {
        this.cancelled.set(true);
        Objects.requireNonNull(this.minecraft).gui.setScreen(this.parent);
    }
}
