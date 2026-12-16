package mrchair1.skinchanger.client;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.InputConstants;
import mrchair1.skinchanger.MrChair1SSkinChanger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
//? if >=26.4 {
/*import net.minecraft.client.gui.GuiPipeline;
*///?} else {
import net.minecraft.client.renderer.RenderPipelines;
//?}
import net.minecraft.core.ClientAsset;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.Locale;
import java.util.Objects;

/**
 * Modal overlay screen displaying 3 persisted Skin + Cape + Model loadout slots.
 * Styled to match {@link FetchAssetScreen} and {@link SettingsScreen} with full input isolation
 * and live, interactive 3D previews per populated card.
 */
public class LoadoutsScreen extends Screen {
    private static final int MAX_PANEL_WIDTH = 420;
    private static final int MAX_PANEL_HEIGHT = 250;
    private static final int PANEL_PAD_X = 10;
    private static final int CARD_GAP = 8;
    private static final int CARD_PAD_X = 5;
    private static final int BTN_HEIGHT = 18;
    private static final int CLEAR_BTN_WIDTH = 18;
    private static final int BTN_GAP = 3;

    // Palette matching FetchAssetScreen and SettingsScreen
    private static final int COLOR_BACKDROP = 0xC0101010;
    private static final int COLOR_PANEL_BG = 0xFF1F1F26;
    private static final int COLOR_PANEL_BORDER = 0xFF3D3D42;
    private static final int COLOR_CARD_BG = 0xFF262630;
    private static final int COLOR_CARD_BORDER = 0xFF3A3A44;
    private static final int COLOR_CARD_BORDER_ACTIVE = 0xFF4D5870;
    private static final int COLOR_CARD_BORDER_WARN = 0xFF7A4444;
    private static final int COLOR_PREVIEW_BG = 0xFF181820;
    private static final int COLOR_PREVIEW_BORDER = 0xFF31313B;
    private static final int COLOR_ACCENT = 0xFF88C0FF;
    private static final int COLOR_TEXT = 0xFFE8E8EC;
    private static final int COLOR_LABEL = 0xFF9A9AA6;
    private static final int COLOR_MUTED = 0xFF6E6E7A;
    private static final int COLOR_ERROR = 0xFFFF6666;
    private static final int COLOR_SUCCESS = 0xFF55FF55;
    private static final int COLOR_WARN = 0xFFFFBB00;

    private static final Identifier ICON_RENAME = MrChair1SSkinChanger.id("textures/gui/icon_rename.png");
    private static final Identifier ICON_BAD_FILE = MrChair1SSkinChanger.id("textures/gui/icon_bad_file.png");

    private final Screen parent;
    private final LoadoutManager.LoadoutSnapshot currentSnapshot;

    // Cached slot inspections & resolved GPU textures (never inspected from disk per frame)
    private final SlotCache[] slotCaches = new SlotCache[LoadoutManager.SLOT_COUNT];

    // Per-card widgets & layout bounds
    private final CardLayout[] cardLayouts = new CardLayout[LoadoutManager.SLOT_COUNT];
    private final PlayerPreviewWidget[] previewWidgets = new PlayerPreviewWidget[LoadoutManager.SLOT_COUNT];
    private final Button[] applyButtons = new Button[LoadoutManager.SLOT_COUNT];
    private final Button[] saveButtons = new Button[LoadoutManager.SLOT_COUNT];
    private final Button[] clearButtons = new Button[LoadoutManager.SLOT_COUNT];

    // Preserved preview rotations across window resizes
    private final float[] previewRotX = {-5.0F, -5.0F, -5.0F};
    private final float[] previewRotY = {30.0F, 30.0F, 30.0F};

    // Inline slot-name editing state
    private int editingSlotIndex = -1;
    private EditBox renameBox = null;

    // Panel geometry computed in init()
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;

    private record SlotCache(
            LoadoutManager.LoadoutInspection inspection,
            @Nullable Identifier skinTexture,
            @Nullable Identifier capeTexture
    ) {}

    private record CardLayout(
            int x,
            int y,
            int w,
            int h,
            int headerY,
            int renameBtnX,
            int renameBtnY,
            int previewX,
            int previewY,
            int previewW,
            int previewH,
            int detailsY
    ) {
        boolean isOverRename(double mx, double my) {
            return mx >= renameBtnX - 1 && mx <= renameBtnX + 11 && my >= renameBtnY - 1 && my <= renameBtnY + 11;
        }
    }

    public LoadoutsScreen(Screen parent, LoadoutManager.LoadoutSnapshot currentSnapshot) {
        super(Component.literal("Loadouts"));
        this.parent = parent;
        this.currentSnapshot = currentSnapshot != null
                ? currentSnapshot
                : new LoadoutManager.LoadoutSnapshot(null, null, LoadoutManager.LoadoutModelMode.AUTO, false);
        LoadoutManager.init();
    }

    private void refreshSlotCache(int slotIndex) {
        LoadoutManager.LoadoutInspection inspection = LoadoutManager.inspectSlot(slotIndex);
        Identifier skinTex = null;
        if (!inspection.skinMissing() && inspection.skinInfo() != null) {
            skinTex = SkinManager.loadSkinFromFile(inspection.skinInfo());
        }
        Identifier capeTex = null;
        if (!inspection.capeMissing() && inspection.capeInfo() != null) {
            capeTex = CapeManager.loadCapeTexture(inspection.capeInfo());
        }
        this.slotCaches[slotIndex] = new SlotCache(inspection, skinTex, capeTex);
    }

    private void refreshAllSlotCaches() {
        for (int i = 0; i < LoadoutManager.SLOT_COUNT; i++) {
            refreshSlotCache(i);
        }
    }

    public void showNotification(String text, int color) {
        NotificationManager.showMenu(text, color);
    }

    private boolean isInsidePanel(double mouseX, double mouseY) {
        return mouseX >= this.panelX && mouseX <= this.panelX + this.panelW
                && mouseY >= this.panelY && mouseY <= this.panelY + this.panelH;
    }

    @Override
    protected void init() {
        // Save any active preview rotations before rebuilding widgets on resize
        for (int i = 0; i < LoadoutManager.SLOT_COUNT; i++) {
            if (this.previewWidgets[i] != null) {
                this.previewRotX[i] = this.previewWidgets[i].getRotationX();
                this.previewRotY[i] = this.previewWidgets[i].getRotationY();
            }
        }

        // Cancel inline rename on resize so EditBox bounds stay clean
        this.editingSlotIndex = -1;
        this.renameBox = null;

        refreshAllSlotCaches();

        this.panelW = Math.min(MAX_PANEL_WIDTH, Math.max(300, this.width - 20));
        this.panelH = Math.min(MAX_PANEL_HEIGHT, Math.max(200, this.height - 16));
        this.panelX = (this.width - this.panelW) / 2;
        this.panelY = (this.height - this.panelH) / 2;

        int cardsY = this.panelY + 34;
        int closeBtnY = this.panelY + this.panelH - 24;
        int cardsBottom = closeBtnY - 7;
        int cardH = Math.max(120, cardsBottom - cardsY);

        int totalInnerW = this.panelW - PANEL_PAD_X * 2;
        int cardW = (totalInnerW - CARD_GAP * (LoadoutManager.SLOT_COUNT - 1)) / LoadoutManager.SLOT_COUNT;
        int totalCardsW = cardW * LoadoutManager.SLOT_COUNT + CARD_GAP * (LoadoutManager.SLOT_COUNT - 1);
        int cardsStartX = this.panelX + (this.panelW - totalCardsW) / 2;

        for (int i = 0; i < LoadoutManager.SLOT_COUNT; i++) {
            final int slotIndex = i;
            int cx = cardsStartX + i * (cardW + CARD_GAP);
            int cy = cardsY;

            int innerX = cx + CARD_PAD_X;
            int innerW = cardW - CARD_PAD_X * 2;

            int headerY = cy + 5;
            int renameBtnX = cx + cardW - CARD_PAD_X - 10;
            int renameBtnY = cy + 4;

            int btnRow2Y = cy + cardH - BTN_HEIGHT - 4;
            int btnRow1Y = btnRow2Y - BTN_HEIGHT - BTN_GAP;
            int detailsY = btnRow1Y - 23;

            int previewX = innerX;
            int previewY = cy + 19;
            int previewW = innerW;
            int previewH = Math.max(36, detailsY - previewY - 4);

            this.cardLayouts[i] = new CardLayout(
                    cx, cy, cardW, cardH,
                    headerY, renameBtnX, renameBtnY,
                    previewX, previewY, previewW, previewH,
                    detailsY
            );

            // Interactive 3D player + cape preview widget (drag to inspect cape!)
            PlayerPreviewWidget preview = new PlayerPreviewWidget(
                    Math.max(16, previewW - 2),
                    Math.max(16, previewH - 2),
                    Minecraft.getInstance().getEntityModels(),
                    () -> resolveSlotPreviewSkin(slotIndex)
            );
            preview.setPosition(previewX + 1, previewY + 1);
            preview.setRotation(this.previewRotX[i], this.previewRotY[i]);
            preview.setClipToBounds(true);
            this.previewWidgets[i] = preview;
            this.addRenderableWidget(preview);

            // Apply button
            this.applyButtons[i] = Button.builder(Component.literal("Apply"), _ -> handleApplySlot(slotIndex))
                    .bounds(innerX, btnRow1Y, innerW, BTN_HEIGHT)
                    .build();
            this.addRenderableWidget(this.applyButtons[i]);

            // Save / Overwrite button
            int saveBtnW = Math.max(36, innerW - CLEAR_BTN_WIDTH - BTN_GAP);
            this.saveButtons[i] = Button.builder(Component.literal("Save"), _ -> handleSaveSlot(slotIndex))
                    .bounds(innerX, btnRow2Y, saveBtnW, BTN_HEIGHT)
                    .build();
            this.addRenderableWidget(this.saveButtons[i]);

            // Clear ('X') button
            this.clearButtons[i] = Button.builder(Component.literal("X"), _ -> handleClearSlot(slotIndex))
                    .bounds(innerX + saveBtnW + BTN_GAP, btnRow2Y, CLEAR_BTN_WIDTH, BTN_HEIGHT)
                    .build();
            this.clearButtons[i].setTooltip(Tooltip.create(Component.literal("Clear Slot")));
            this.addRenderableWidget(this.clearButtons[i]);

            syncSlotWidgets(i);
        }

        // Bottom Close button
        int closeBtnW = 96;
        Button closeButton = Button.builder(Component.literal("Close"), _ -> this.onClose())
                .bounds(this.panelX + (this.panelW - closeBtnW) / 2, closeBtnY, closeBtnW, BTN_HEIGHT)
                .build();
        this.addRenderableWidget(closeButton);
    }

    private void syncSlotWidgets(int slotIndex) {
        SlotCache cache = this.slotCaches[slotIndex];
        LoadoutManager.LoadoutInspection inspection = cache.inspection();
        LoadoutManager.LoadoutSlot slot = inspection.slot();
        boolean populated = slot.populated();

        if (this.previewWidgets[slotIndex] != null) {
            this.previewWidgets[slotIndex].setPreviewVisible(populated);
            this.previewWidgets[slotIndex].active = populated;
        }
        if (this.applyButtons[slotIndex] != null) {
            this.applyButtons[slotIndex].active = inspection.canApply();
        }
        if (this.saveButtons[slotIndex] != null) {
            this.saveButtons[slotIndex].setMessage(Component.literal(populated ? "Overwrite" : "Save"));
        }
        if (this.clearButtons[slotIndex] != null) {
            this.clearButtons[slotIndex].active = populated;
        }
    }

    private PlayerSkin resolveSlotPreviewSkin(int slotIndex) {
        GameProfile profile = Minecraft.getInstance().getGameProfile();
        PlayerSkin realSkin = Minecraft.getInstance().getSkinManager().createLookup(profile, false).get();

        SlotCache cache = this.slotCaches[slotIndex];
        if (cache == null || !cache.inspection().slot().populated()) {
            return realSkin;
        }

        LoadoutManager.LoadoutInspection inspection = cache.inspection();
        LoadoutManager.LoadoutSlot slot = inspection.slot();

        // Body texture & model
        ClientAsset.Texture bodyTex = realSkin.body();
        PlayerModelType baseModel = realSkin.model();
        if (slot.skinName() != null && !inspection.skinMissing() && cache.skinTexture() != null && inspection.skinInfo() != null) {
            bodyTex = new ClientAsset.ResourceTexture(cache.skinTexture(), cache.skinTexture());
            baseModel = inspection.skinInfo().model() != null ? inspection.skinInfo().model() : PlayerModelType.WIDE;
        }

        PlayerModelType effectiveModel = slot.modelMode().toPlayerModelType() != null
                ? slot.modelMode().toPlayerModelType()
                : baseModel;

        // Cape texture: null when slot hides capes, explicit custom cape if present, else vanilla cape
        ClientAsset.Texture capeTex;
        ClientAsset.Texture elytraTex;
        if (slot.capeHidden()) {
            capeTex = null;
            elytraTex = null;
        } else if (slot.capeName() != null && !inspection.capeMissing() && cache.capeTexture() != null) {
            capeTex = new ClientAsset.ResourceTexture(cache.capeTexture(), cache.capeTexture());
            elytraTex = capeTex;
        } else {
            capeTex = realSkin.cape();
            elytraTex = realSkin.elytra();
        }

        return new PlayerSkin(bodyTex, capeTex, elytraTex, effectiveModel, true);
    }

    private void handleApplySlot(int slotIndex) {
        commitInlineRenameIfActive();
        LoadoutManager.LoadoutApplyResult result = LoadoutManager.applyLoadout(slotIndex);
        if (!result.applied()) {
            showNotification("Cannot apply: missing files", COLOR_ERROR);
            refreshSlotCache(slotIndex);
            syncSlotWidgets(slotIndex);
            return;
        }

        Objects.requireNonNull(this.minecraft).gui.setScreen(this.parent);
        if (this.parent instanceof SkinSelectionScreen skinScreen
                && this.minecraft.gui.screen() == skinScreen) {
            skinScreen.onLoadoutApplied(result);
        } else if (this.parent == null) {
            NotificationManager.clearMenu();
            KeyInputHandler.notifyLoadoutAppliedInWorld(result);
        }
    }

    private void handleSaveSlot(int slotIndex) {
        commitInlineRenameIfActive();
        LoadoutManager.LoadoutSlot existing = LoadoutManager.getSlot(slotIndex);
        if (existing.populated()) {
            if (SkinManager.confirmLoadoutOverwrite) {
                Objects.requireNonNull(this.minecraft).gui.setScreen(
                        new ConfirmOverwriteScreen(this, slotIndex, existing.name(), this.currentSnapshot)
                );
                return;
            }
            saveSnapshotToSlot(slotIndex, true);
            return;
        }
        saveSnapshotToSlot(slotIndex, false);
    }

    void confirmOverwriteSlot(int slotIndex) {
        saveSnapshotToSlot(slotIndex, true);
    }

    private void saveSnapshotToSlot(int slotIndex, boolean wasOverwrite) {
        LoadoutManager.LoadoutSlot saved = LoadoutManager.saveSlot(
                slotIndex,
                this.currentSnapshot.skinName(),
                this.currentSnapshot.capeName(),
                this.currentSnapshot.modelMode(),
                this.currentSnapshot.capeHidden()
        );
        refreshSlotCache(slotIndex);
        syncSlotWidgets(slotIndex);
        SkinManager.playUiSound(SoundEvents.UI_BUTTON_CLICK, 1.1F);
        showNotification((wasOverwrite ? "Overwrote " : "Saved ") + saved.name(), COLOR_SUCCESS);
    }

    private void handleClearSlot(int slotIndex) {
        commitInlineRenameIfActive();
        String previousName = LoadoutManager.getSlot(slotIndex).name();
        LoadoutManager.clearSlot(slotIndex);
        this.previewRotX[slotIndex] = -5.0F;
        this.previewRotY[slotIndex] = 30.0F;
        if (this.previewWidgets[slotIndex] != null) {
            this.previewWidgets[slotIndex].setRotation(-5.0F, 30.0F);
        }
        refreshSlotCache(slotIndex);
        syncSlotWidgets(slotIndex);
        SkinManager.playUiSound(SoundEvents.UI_BUTTON_CLICK, 0.85F);
        showNotification("Cleared " + previousName, COLOR_WARN);
    }

    private void beginInlineRename(int slotIndex) {
        commitInlineRenameIfActive();
        CardLayout layout = this.cardLayouts[slotIndex];
        LoadoutManager.LoadoutSlot slot = LoadoutManager.getSlot(slotIndex);

        this.editingSlotIndex = slotIndex;
        int editW = Math.max(40, layout.w() - CARD_PAD_X * 2);
        this.renameBox = new EditBox(this.font, layout.x() + CARD_PAD_X, layout.y() + 2, editW, 14, Component.literal("Loadout name"));
        this.renameBox.setMaxLength(24);
        this.renameBox.setValue(slot.name());
        this.renameBox.setFocused(true);
        this.addRenderableWidget(this.renameBox);
        this.setFocused(this.renameBox);
    }

    private void commitInlineRenameIfActive() {
        if (this.editingSlotIndex < 0 || this.renameBox == null) {
            return;
        }
        int slotIndex = this.editingSlotIndex;
        String updatedValue = this.renameBox.getValue();
        this.removeWidget(this.renameBox);
        this.renameBox = null;
        this.editingSlotIndex = -1;

        LoadoutManager.LoadoutSlot updated = LoadoutManager.renameSlot(slotIndex, updatedValue);
        refreshSlotCache(slotIndex);
        showNotification("Renamed to " + updated.name(), COLOR_ACCENT);
    }

    private void cancelInlineRename() {
        if (this.renameBox != null) {
            this.removeWidget(this.renameBox);
            this.renameBox = null;
        }
        this.editingSlotIndex = -1;
    }

    @Override
    //? if >=26.4 {
    /*public void extractRenderState(@NonNull GuiGraphicsExtractor gfx) {
        int mouseX = gfx.mouseX();
        int mouseY = gfx.mouseY();
    *///?} else {
    public void extractRenderState(@NonNull GuiGraphicsExtractor gfx, int mouseX, int mouseY, float partialTick) {
    //?}
        // Dimmed backdrop (no parent re-render, matches FetchAssetScreen / RenameSkinScreen)
        gfx.fill(0, 0, this.width, this.height, COLOR_BACKDROP);

        // Panel drop shadow + framed background
        gfx.fill(this.panelX + 3, this.panelY + 3, this.panelX + this.panelW + 3, this.panelY + this.panelH + 3, 0x66000000);
        gfx.fill(this.panelX, this.panelY, this.panelX + this.panelW, this.panelY + this.panelH, COLOR_PANEL_BG);
        drawBorder(gfx, this.panelX, this.panelY, this.panelW, this.panelH, COLOR_PANEL_BORDER);

        // Top accent stripe
        gfx.fill(this.panelX + 1, this.panelY + 1, this.panelX + this.panelW - 1, this.panelY + 3, COLOR_ACCENT);

        // Title
        gfx.centeredText(this.font, this.title, this.panelX + this.panelW / 2, this.panelY + 7, 0xFFFFFFFF);

        // Current state strip: Current: <Skin> | <Cape> [(Wide/Slim)]
        renderCurrentStateStrip(gfx);

        // Card frames, headers, preview backgrounds, details, and missing-file indicators
        for (int i = 0; i < LoadoutManager.SLOT_COUNT; i++) {
            renderCardBackdropAndDetails(gfx, i, mouseX, mouseY);
        }

        // Render widgets (3D previews, buttons, and any active inline rename EditBox) on top of card backgrounds
        //? if >=26.4 {
        /*super.extractRenderState(gfx);
        *///?} else {
        super.extractRenderState(gfx, mouseX, mouseY, partialTick);
        //?}

        // Draw subtle overlays (model override badge, empty/missing indicators) over preview boxes after widgets
        for (int i = 0; i < LoadoutManager.SLOT_COUNT; i++) {
            renderCardPreviewOverlays(gfx, i, mouseX, mouseY);
        }

        // Slide-in status notification (top-right, matching SkinSelectionScreen)
        drawNotification(gfx, mouseX, mouseY);
    }

    private void renderCurrentStateStrip(GuiGraphicsExtractor gfx) {
        String skinLabel = this.currentSnapshot.skinName() != null
                ? stripPngExtension(this.currentSnapshot.skinName())
                : "Default";
        String capeLabel = this.currentSnapshot.capeHidden()
                ? "Hidden"
                : (this.currentSnapshot.capeName() != null
                        ? stripPngExtension(this.currentSnapshot.capeName())
                        : "Default");
        String modelSuffix = this.currentSnapshot.modelMode() != LoadoutManager.LoadoutModelMode.AUTO
                ? " (" + this.currentSnapshot.modelMode().displayLabel() + ")"
                : "";

        String fullLine = "Selected: " + skinLabel + modelSuffix + "  |  Cape: " + capeLabel;
        int maxW = this.panelW - PANEL_PAD_X * 2 - 4;
        String displayLine = ellipsize(fullLine, maxW);
        gfx.centeredText(this.font, displayLine, this.panelX + this.panelW / 2, this.panelY + 20, COLOR_LABEL);
    }

    private void renderCardBackdropAndDetails(GuiGraphicsExtractor gfx, int slotIndex, int mouseX, int mouseY) {
        CardLayout layout = this.cardLayouts[slotIndex];
        SlotCache cache = this.slotCaches[slotIndex];
        LoadoutManager.LoadoutInspection inspection = cache.inspection();
        LoadoutManager.LoadoutSlot slot = inspection.slot();
        boolean populated = slot.populated();

        int borderColor = !populated
                ? COLOR_CARD_BORDER
                : (inspection.hasAnyMissing() ? COLOR_CARD_BORDER_WARN : COLOR_CARD_BORDER_ACTIVE);

        // Card container
        gfx.fill(layout.x(), layout.y(), layout.x() + layout.w(), layout.y() + layout.h(), COLOR_CARD_BG);
        drawBorder(gfx, layout.x(), layout.y(), layout.w(), layout.h(), borderColor);

        // Card header (hidden while inline EditBox is active for this slot)
        if (this.editingSlotIndex != slotIndex) {
            int maxNameW = Math.max(24, layout.renameBtnX() - (layout.x() + CARD_PAD_X) - 4);
            String titleStr = ellipsize(slot.name(), maxNameW);
            gfx.text(this.font, titleStr, layout.x() + CARD_PAD_X, layout.headerY(), populated ? COLOR_TEXT : COLOR_LABEL);

            boolean hoverRename = layout.isOverRename(mouseX, mouseY);
            //? if >=26.4 {
            /*var guiTextured = GuiPipeline.TEXTURED;
            *///?} else {
            var guiTextured = RenderPipelines.GUI_TEXTURED;
            //?}
            gfx.blit(
                    guiTextured,
                    ICON_RENAME,
                    layout.renameBtnX(),
                    layout.renameBtnY(),
                    0, 0, 10, 10, 10, 10,
                    hoverRename ? COLOR_ACCENT : 0xFFA0A0AC
            );
            if (hoverRename) {
                gfx.setTooltipForNextFrame(this.font, Component.literal("Rename Slot"), mouseX, mouseY);
            }
        }

        // Preview well background + border
        gfx.fill(
                layout.previewX(),
                layout.previewY(),
                layout.previewX() + layout.previewW(),
                layout.previewY() + layout.previewH(),
                COLOR_PREVIEW_BG
        );
        drawBorder(gfx, layout.previewX(), layout.previewY(), layout.previewW(), layout.previewH(), COLOR_PREVIEW_BORDER);

        // Details lines
        int detailX = layout.x() + CARD_PAD_X;
        int detailMaxW = layout.w() - CARD_PAD_X * 2;
        if (!populated) {
            gfx.centeredText(
                    this.font,
                    "Empty",
                    layout.previewX() + layout.previewW() / 2,
                    layout.previewY() + (layout.previewH() - this.font.lineHeight) / 2,
                    COLOR_MUTED
            );
            gfx.centeredText(this.font, "No outfit saved", layout.x() + layout.w() / 2, layout.detailsY() + 5, COLOR_MUTED);
            return;
        }

        // Skin detail line
        String skinValue = slot.skinName() != null ? stripPngExtension(slot.skinName()) : "Default";
        int skinNormalColor = slot.skinName() != null ? COLOR_TEXT : COLOR_LABEL;
        drawDetailLine(
                gfx,
                "Skin: ",
                skinValue,
                inspection.skinMissing(),
                slot.skinName(),
                skinNormalColor,
                detailX,
                layout.detailsY(),
                detailMaxW,
                mouseX,
                mouseY
        );

        // Cape detail line
        String capeValue = slot.capeHidden()
                ? "Hidden"
                : (slot.capeName() != null ? stripPngExtension(slot.capeName()) : "Default");
        int capeNormalColor = slot.capeHidden()
                ? COLOR_WARN
                : (slot.capeName() != null ? COLOR_TEXT : COLOR_LABEL);
        drawDetailLine(
                gfx,
                "Cape: ",
                capeValue,
                inspection.capeMissing(),
                slot.capeName(),
                capeNormalColor,
                detailX,
                layout.detailsY() + 10,
                detailMaxW,
                mouseX,
                mouseY
        );
    }

    private void drawDetailLine(
            GuiGraphicsExtractor gfx,
            String prefix,
            String value,
            boolean missing,
            @Nullable String rawFileName,
            int normalValueColor,
            int x,
            int y,
            int maxWidth,
            int mouseX,
            int mouseY
    ) {
        int prefixW = this.font.width(prefix);
        int availW = Math.max(12, maxWidth - prefixW);

        String displayValue;
        boolean truncated;
        if (missing) {
            String suffix = " (Missing)";
            int suffixW = this.font.width(suffix);
            if (suffixW >= availW) {
                displayValue = ellipsize("(Missing)", availW);
                truncated = true;
            } else {
                String shortName = ellipsize(value, availW - suffixW);
                truncated = !shortName.equals(value);
                displayValue = shortName + suffix;
            }
        } else {
            displayValue = ellipsize(value, availW);
            truncated = !displayValue.equals(value);
        }

        int valueColor = missing ? COLOR_ERROR : normalValueColor;

        gfx.text(this.font, prefix, x, y, COLOR_LABEL);
        gfx.text(this.font, displayValue, x + prefixW, y, valueColor);

        boolean hovered = mouseX >= x && mouseX < x + maxWidth && mouseY >= y && mouseY < y + 10;
        if (hovered) {
            if (missing && rawFileName != null) {
                gfx.setTooltipForNextFrame(this.font, Component.literal("Missing file: " + rawFileName), mouseX, mouseY);
            } else if (truncated) {
                gfx.setTooltipForNextFrame(this.font, Component.literal(value), mouseX, mouseY);
            }
        }
    }

    private void renderCardPreviewOverlays(GuiGraphicsExtractor gfx, int slotIndex, int mouseX, int mouseY) {
        CardLayout layout = this.cardLayouts[slotIndex];
        SlotCache cache = this.slotCaches[slotIndex];
        LoadoutManager.LoadoutInspection inspection = cache.inspection();
        LoadoutManager.LoadoutSlot slot = inspection.slot();
        if (!slot.populated()) {
            return;
        }

        // Non-Auto model override tag in top-right corner of preview well
        if (slot.modelMode() != LoadoutManager.LoadoutModelMode.AUTO) {
            String badge = slot.modelMode().displayLabel();
            int badgeW = this.font.width(badge) + 6;
            int badgeH = 11;
            int bx = layout.previewX() + layout.previewW() - badgeW - 2;
            int by = layout.previewY() + 2;
            gfx.fill(bx, by, bx + badgeW, by + badgeH, 0xCC161822);
            drawBorder(gfx, bx, by, badgeW, badgeH, 0xFF475773);
            gfx.text(this.font, badge, bx + 3, by + 2, COLOR_ACCENT);

            if (mouseX >= bx && mouseX < bx + badgeW && mouseY >= by && mouseY < by + badgeH) {
                gfx.setTooltipForNextFrame(
                        this.font,
                        Component.literal("Model Override: " + badge),
                        mouseX,
                        mouseY
                );
            }
        }

        // Subtle warning icon in top-left corner of preview well if a referenced file is missing
        if (inspection.hasAnyMissing()) {
            int ix = layout.previewX() + 3;
            int iy = layout.previewY() + 3;
            //? if >=26.4 {
            /*var guiTextured = GuiPipeline.TEXTURED;
            *///?} else {
            var guiTextured = RenderPipelines.GUI_TEXTURED;
            //?}
            gfx.blit(guiTextured, ICON_BAD_FILE, ix, iy, 0, 0, 12, 12, 12, 12);
            if (mouseX >= ix && mouseX < ix + 12 && mouseY >= iy && mouseY < iy + 12) {
                String tip = (inspection.skinMissing() && inspection.capeMissing())
                        ? "Skin & cape files missing"
                        : (inspection.skinMissing() ? "Skin file missing" : "Cape file missing");
                gfx.setTooltipForNextFrame(this.font, Component.literal(tip), mouseX, mouseY);
            }
        }
    }

    private static void drawBorder(GuiGraphicsExtractor gfx, int x, int y, int w, int h, int color) {
        gfx.fill(x, y, x + w, y + 1, color);
        gfx.fill(x, y + h - 1, x + w, y + h, color);
        gfx.fill(x, y, x + 1, y + h, color);
        gfx.fill(x + w - 1, y, x + w, y + h, color);
    }

    private String ellipsize(String text, int maxWidth) {
        if (text == null || maxWidth <= 0) {
            return "";
        }
        if (this.font.width(text) <= maxWidth) {
            return text;
        }
        int ellipsisW = this.font.width("...");
        if (ellipsisW >= maxWidth) {
            return this.font.plainSubstrByWidth(text, maxWidth);
        }
        return this.font.plainSubstrByWidth(text, maxWidth - ellipsisW) + "...";
    }

    private static String stripPngExtension(String fileName) {
        if (fileName == null) {
            return "";
        }
        return fileName.toLowerCase(Locale.ROOT).endsWith(".png")
                ? fileName.substring(0, fileName.length() - 4)
                : fileName;
    }

    @Override
    public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean doubleClick) {
        // If inline rename is open and click is outside the EditBox, commit rename first
        if (this.editingSlotIndex >= 0 && this.renameBox != null) {
            if (this.renameBox.isMouseOver(event.x(), event.y())) {
                return super.mouseClicked(event, doubleClick);
            }
            commitInlineRenameIfActive();
            if (!isInsidePanel(event.x(), event.y())) {
                return true;
            }
        }

        // Click outside panel dismisses modal cleanly
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && !isInsidePanel(event.x(), event.y())) {
            this.onClose();
            return true;
        }

        // Check card header rename pencil icon clicks
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            for (int i = 0; i < LoadoutManager.SLOT_COUNT; i++) {
                if (this.cardLayouts[i] != null && this.cardLayouts[i].isOverRename(event.x(), event.y())) {
                    SkinManager.playUiSound(SoundEvents.UI_BUTTON_CLICK, 1.0F);
                    beginInlineRename(i);
                    return true;
                }
            }
        }

        // Isolate all clicks inside the modal
        super.mouseClicked(event, doubleClick);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return true;
    }

    @Override
    public boolean keyPressed(@NonNull KeyEvent event) {
        if (this.editingSlotIndex >= 0 && this.renameBox != null) {
            if (event.key() == InputConstants.KEY_ESCAPE) {
                cancelInlineRename();
                return true;
            }
            if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
                commitInlineRenameIfActive();
                return true;
            }
            return this.renameBox.keyPressed(event);
        }

        if (event.key() == InputConstants.KEY_ESCAPE) {
            this.onClose();
            return true;
        }

        super.keyPressed(event);
        return true;
    }

    @Override
    public boolean charTyped(@NonNull CharacterEvent event) {
        if (this.editingSlotIndex >= 0 && this.renameBox != null) {
            return this.renameBox.charTyped(event);
        }
        return true;
    }

    @Override
    public void onClose() {
        cancelInlineRename();
        NotificationManager.clearMenu();
        Objects.requireNonNull(this.minecraft).gui.setScreen(this.parent);
    }

    private void drawNotification(GuiGraphicsExtractor gfx, int mouseX, int mouseY) {
        NotificationManager.renderInScreen(gfx, mouseX, mouseY);
    }

    /**
     * Confirmation dialog shown before overwriting an already populated loadout slot.
     * Fully isolates input and returns cleanly to {@link LoadoutsScreen} on Cancel, Esc, or click-outside.
     */
    private static final class ConfirmOverwriteScreen extends Screen {
        private static final int MAX_DIALOG_WIDTH = 248;
        private static final int DIALOG_HEIGHT = 96;
        private static final int PAD_X = 14;

        private final LoadoutsScreen parent;
        private final int slotIndex;
        private final String slotName;
        private final LoadoutManager.LoadoutSnapshot incomingSnapshot;

        private int dialogX;
        private int dialogY;
        private int dialogW;

        ConfirmOverwriteScreen(
                LoadoutsScreen parent,
                int slotIndex,
                String slotName,
                LoadoutManager.LoadoutSnapshot incomingSnapshot
        ) {
            super(Component.literal("Overwrite Loadout"));
            this.parent = parent;
            this.slotIndex = slotIndex;
            this.slotName = slotName;
            this.incomingSnapshot = incomingSnapshot;
        }

        private boolean isInsideDialog(double mouseX, double mouseY) {
            return mouseX >= this.dialogX && mouseX <= this.dialogX + this.dialogW
                    && mouseY >= this.dialogY && mouseY <= this.dialogY + DIALOG_HEIGHT;
        }

        @Override
        protected void init() {
            this.dialogW = Math.min(MAX_DIALOG_WIDTH, Math.max(200, this.width - 24));
            this.dialogX = (this.width - this.dialogW) / 2;
            this.dialogY = (this.height - DIALOG_HEIGHT) / 2;

            int innerW = this.dialogW - PAD_X * 2;
            int btnGap = 8;
            int btnW = (innerW - btnGap) / 2;
            int btnY = this.dialogY + DIALOG_HEIGHT - 28;

            this.addRenderableWidget(Button.builder(Component.literal("Cancel"), _ -> this.onClose())
                    .bounds(this.dialogX + PAD_X, btnY, btnW, 20)
                    .build());

            this.addRenderableWidget(Button.builder(Component.literal("Overwrite"), _ -> confirmAndClose())
                    .bounds(this.dialogX + PAD_X + btnW + btnGap, btnY, btnW, 20)
                    .build());
        }

        private void confirmAndClose() {
            Objects.requireNonNull(this.minecraft).gui.setScreen(this.parent);
            if (this.minecraft.gui.screen() == this.parent) {
                this.parent.confirmOverwriteSlot(this.slotIndex);
            }
        }

        private String ellipsizeText(String text, int maxWidth) {
            if (text == null || maxWidth <= 0) {
                return "";
            }
            if (this.font.width(text) <= maxWidth) {
                return text;
            }
            int ellipsisW = this.font.width("...");
            if (ellipsisW >= maxWidth) {
                return this.font.plainSubstrByWidth(text, maxWidth);
            }
            return this.font.plainSubstrByWidth(text, maxWidth - ellipsisW) + "...";
        }

        @Override
        //? if >=26.4 {
        /*public void extractRenderState(@NonNull GuiGraphicsExtractor gfx) {
        *///?} else {
        public void extractRenderState(@NonNull GuiGraphicsExtractor gfx, int mouseX, int mouseY, float partialTick) {
        //?}
            gfx.fill(0, 0, this.width, this.height, COLOR_BACKDROP);

            gfx.fill(this.dialogX + 3, this.dialogY + 3, this.dialogX + this.dialogW + 3, this.dialogY + DIALOG_HEIGHT + 3, 0x66000000);
            gfx.fill(this.dialogX, this.dialogY, this.dialogX + this.dialogW, this.dialogY + DIALOG_HEIGHT, COLOR_PANEL_BG);
            drawBorder(gfx, this.dialogX, this.dialogY, this.dialogW, DIALOG_HEIGHT, COLOR_PANEL_BORDER);

            // Amber warning accent stripe along top
            gfx.fill(this.dialogX + 1, this.dialogY + 1, this.dialogX + this.dialogW - 1, this.dialogY + 3, COLOR_WARN);

            int maxTextW = this.dialogW - PAD_X * 2;
            String promptTitle = ellipsizeText("Overwrite \"" + this.slotName + "\"?", maxTextW);
            gfx.centeredText(this.font, promptTitle, this.dialogX + this.dialogW / 2, this.dialogY + 16, 0xFFFFFFFF);

            String skinLabel = this.incomingSnapshot.skinName() != null
                    ? stripPngExtension(this.incomingSnapshot.skinName())
                    : "Default";
            String capeLabel = this.incomingSnapshot.capeHidden()
                    ? "Hidden"
                    : (this.incomingSnapshot.capeName() != null
                            ? stripPngExtension(this.incomingSnapshot.capeName())
                            : "Default");
            String modelSuffix = this.incomingSnapshot.modelMode() != LoadoutManager.LoadoutModelMode.AUTO
                    ? " (" + this.incomingSnapshot.modelMode().displayLabel() + ")"
                    : "";
            String summary = ellipsizeText("Save: " + skinLabel + modelSuffix + "  |  Cape: " + capeLabel, maxTextW);
            gfx.centeredText(this.font, summary, this.dialogX + this.dialogW / 2, this.dialogY + 34, COLOR_LABEL);

            gfx.centeredText(
                    this.font,
                    ellipsizeText("This will replace the saved outfit.", maxTextW),
                    this.dialogX + this.dialogW / 2,
                    this.dialogY + 48,
                    COLOR_MUTED
            );

            //? if >=26.4 {
            /*super.extractRenderState(gfx);
            *///?} else {
            super.extractRenderState(gfx, mouseX, mouseY, partialTick);
            //?}
        }

        @Override
        public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean doubleClick) {
            if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && !isInsideDialog(event.x(), event.y())) {
                this.onClose();
                return true;
            }
            super.mouseClicked(event, doubleClick);
            return true;
        }

        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
            return true;
        }

        @Override
        public boolean keyPressed(@NonNull KeyEvent event) {
            if (event.key() == InputConstants.KEY_ESCAPE) {
                this.onClose();
                return true;
            }
            super.keyPressed(event);
            return true;
        }

        @Override
        public boolean charTyped(@NonNull CharacterEvent event) {
            return true;
        }

        @Override
        public void onClose() {
            Objects.requireNonNull(this.minecraft).gui.setScreen(this.parent);
        }
    }
}
