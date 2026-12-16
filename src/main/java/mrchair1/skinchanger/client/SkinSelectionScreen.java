package mrchair1.skinchanger.client;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.InputConstants;
//? if >=26.3 {
/*import com.mojang.blaze3d.Blaze3D;
*///?}
import mrchair1.skinchanger.MrChair1SSkinChanger;
import static mrchair1.skinchanger.MrChair1SSkinChanger.LOGGER;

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
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
//? if <26.3 {
import net.minecraft.util.Util;
//?}
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import org.jspecify.annotations.NonNull;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class SkinSelectionScreen extends Screen{
    private final Screen parent;
    private SkinSelectionList skinList;
    private EditBox searchBox;
    private PlayerPreviewWidget previewSkinWidget;

    // BUTTONS
    private Button settingsButton;
    private Button folderButton;
    private Button resetButton;
    private Button modeButton;
    private Button realSkinVisionButton;
    private Button modelDropdownButton;
    private Button filterButton;
    private Button downloadButton;
    private Button loadoutsButton;

    // ICONS
    private static final Identifier ICON_FOLDER = MrChair1SSkinChanger.id("textures/gui/icon_folder.png");
    private static final Identifier ICON_BAD_FILE = MrChair1SSkinChanger.id("textures/gui/icon_bad_file.png");
    private static final Identifier ICON_MODE_FOLLOW = MrChair1SSkinChanger.id("textures/gui/icon_follow.png");
    private static final Identifier ICON_MODE_DRAG = MrChair1SSkinChanger.id("textures/gui/icon_drag.png");
    private static final Identifier ICON_SETTINGS = MrChair1SSkinChanger.id("textures/gui/icon_settings.png");

    // MODE & SIDE FOLDER TABS (flush-aligned to right border of list; scrollbar sits on left)
    private static final int TAB_WIDTH_ACTIVE = 26;
    private static final int TAB_WIDTH_INACTIVE = 22;
    private static final int TAB_HEIGHT = 28;
    private static final int TAB_GAP = 4;
    private static final int TAB_TOP_OFFSET = 8;
    private static final int CAPE_TOGGLE_SUB_TAB_WIDTH = 18;
    private static final int CAPE_TOGGLE_SUB_TAB_HEIGHT = 18;

    private SkinSelectionList.ListMode activeMode = SkinSelectionList.ListMode.SKINS;
    private String capeSearchQuery = "";
    private boolean suppressSearchResponder = false;

    // PREVIEW STATE
    private PlayerSkinInfo tempSelectedSkin = null;
    private PlayerCapeInfo tempSelectedCape = null;
    private float currentPitch = 0f;
    private float currentYaw = 0f;

    // DROPDOWNS
    private final ModelOverrideDropdown modelDropdown = new ModelOverrideDropdown(
            this::getActiveModelOverride,
            this::onModelOptionSelected
    );
    private final FilterSortDropdown filterDropdown = new FilterSortDropdown(this::onFilterOptionsChanged);

    public void closeDropdowns() {
        this.filterDropdown.setOpen(false);
        this.modelDropdown.setOpen(false);
    }

    public PlayerSkinInfo getTempSelectedSkin() {
        return this.tempSelectedSkin;
    }

    public void updateTempSelectedSkin(PlayerSkinInfo info) {
        this.tempSelectedSkin = info;
    }

    public PlayerCapeInfo getTempSelectedCape() {
        return this.tempSelectedCape;
    }

    public void updateTempSelectedCape(PlayerCapeInfo info) {
        this.tempSelectedCape = info;
    }

    private boolean isCapeMode() {
        return this.activeMode == SkinSelectionList.ListMode.CAPES;
    }

    private String getCurrentSearchQuery() {
        return isCapeMode() ? this.capeSearchQuery : SkinManager.lastSearchQuery;
    }

    private void setCurrentSearchQuery(String query) {
        String normalized = query != null ? query : "";
        if (isCapeMode()) {
            this.capeSearchQuery = normalized;
        } else {
            SkinManager.lastSearchQuery = normalized;
        }
    }

    private static String stripPngExtension(String fileName) {
        if (fileName == null) {
            return "";
        }
        return fileName.toLowerCase(Locale.ROOT).endsWith(".png")
                ? fileName.substring(0, fileName.length() - 4)
                : fileName;
    }

    public SkinSelectionScreen(Screen parent) {
        super(Component.literal("Skin Changer"));
        this.parent = parent;
    }

    private void onFilterOptionsChanged() {
        if (this.skinList != null) {
            this.skinList.refreshEntries(false);
            restoreActiveListSelection();
        }
    }

    private void restoreActiveListSelection() {
        if (this.skinList == null) {
            return;
        }
        if (isCapeMode()) {
            if (this.tempSelectedCape != null && this.tempSelectedCape.name() != null) {
                this.skinList.selectByName(this.tempSelectedCape.name());
            } else {
                this.skinList.setSelected(null);
            }
        } else {
            if (this.tempSelectedSkin != null && this.tempSelectedSkin.name() != null) {
                this.skinList.selectByName(this.tempSelectedSkin.name());
            } else {
                this.skinList.setSelected(null);
            }
        }
    }

    private void updateSearchHint() {
        if (this.searchBox != null) {
            this.searchBox.setHint(Component.literal(isCapeMode() ? "Search capes..." : "Search skins..."));
        }
    }

    private void updateModeTooltips() {
        if (this.folderButton != null) {
            this.folderButton.setTooltip(Tooltip.create(Component.literal(
                    isCapeMode() ? "Open capes folder" : "Open skins folder")));
        }
        if (this.resetButton != null) {
            this.resetButton.setTooltip(Tooltip.create(Component.literal(
                    isCapeMode() ? "Reset active cape" : "Reset active skin")));
        }
    }

    private void switchMode(SkinSelectionList.ListMode newMode) {
        applyModeState(newMode, true);
    }

    private void applyModeState(SkinSelectionList.ListMode newMode, boolean playSound) {
        if (newMode == null || newMode == this.activeMode) {
            return;
        }
        this.activeMode = newMode;
        closeDropdowns();
        this.filterDropdown.setShowModelFilters(!isCapeMode());

        String query = getCurrentSearchQuery();
        if (this.searchBox != null) {
            this.searchBox.setFocused(false);
            this.suppressSearchResponder = true;
            try {
                this.searchBox.setValue(query);
                updateSearchHint();
            } finally {
                this.suppressSearchResponder = false;
            }
        }

        if (this.skinList != null) {
            this.skinList.setMode(newMode, query);
            restoreActiveListSelection();
        }

        updateModeTooltips();
        if (playSound) {
            SkinManager.playUiSound(SoundEvents.UI_BUTTON_CLICK, 1.0F);
        }
    }

    public void onAssetDownloaded(SkinSelectionList.ListMode targetMode, String finalFileName, boolean wasRenamed) {
        if (targetMode == null || finalFileName == null) {
            return;
        }

        if (targetMode != this.activeMode) {
            applyModeState(targetMode, false);
        }

        // Clear the active mode's search query only if it would hide the newly downloaded item
        String activeQuery = getCurrentSearchQuery();
        if (!activeQuery.isEmpty()
                && !finalFileName.toLowerCase(Locale.ROOT).contains(activeQuery.toLowerCase(Locale.ROOT))) {
            setCurrentSearchQuery("");
            if (this.searchBox != null) {
                this.suppressSearchResponder = true;
                try {
                    this.searchBox.setValue("");
                } finally {
                    this.suppressSearchResponder = false;
                }
            }
            if (this.skinList != null) {
                this.skinList.updateFilter("");
            }
        }

        boolean selected = false;
        if (this.skinList != null) {
            this.skinList.refreshEntries(false);
            selected = this.skinList.selectByNameAndPreview(finalFileName);
        }

        // If a downloaded skin is currently hidden by Wide-only/Slim-only, still show it in the preview
        if (!selected && targetMode == SkinSelectionList.ListMode.SKINS) {
            File savedFile = new File(SkinManager.getSkinsFolder(), finalFileName);
            if (savedFile.isFile()) {
                this.tempSelectedSkin = SkinManager.inspectSkinFile(savedFile);
                if (this.modelDropdownButton != null) {
                    this.modelDropdownButton.setMessage(Component.literal(getModelLabel()));
                }
            }
        }

        String baseName = stripPngExtension(finalFileName);
        String kind = targetMode == SkinSelectionList.ListMode.CAPES ? "cape" : "skin";
        String suffix = wasRenamed ? " (renamed)" : "";
        setStatusMessage("Downloaded " + kind + ": " + baseName + suffix, 0xFF55FF55);
    }

    /**
     * Captures the currently selected/previewed Skin + Cape + Model combo (falling back to
     * the currently applied skin or cape when no different entry is selected), matching the
     * main screen's 3D preview without requiring the user to apply changes first.
     */
    public LoadoutManager.LoadoutSnapshot captureCurrentLoadoutState() {
        String skinName = getActiveModelTargetSkinName();

        String capeName = null;
        boolean capeHidden = false;
        if (this.tempSelectedCape != null && this.tempSelectedCape.isValid() && this.tempSelectedCape.name() != null) {
            capeName = this.tempSelectedCape.name();
        } else if (CapeManager.isCapeHidden()) {
            capeHidden = true;
        } else {
            String activeCape = CapeManager.getActiveCapeName();
            if (activeCape != null && !activeCape.isBlank()) {
                capeName = activeCape;
            }
        }

        LoadoutManager.LoadoutModelMode modelMode = LoadoutManager.LoadoutModelMode.fromPlayerModelType(
                getActiveModelOverride()
        );
        return new LoadoutManager.LoadoutSnapshot(skinName, capeName, modelMode, capeHidden);
    }

    public void onLoadoutApplied(LoadoutManager.LoadoutApplyResult result) {
        if (result == null || !result.applied()) {
            return;
        }

        // Sync preview and selection directly to the newly applied active skin, cape, and model override
        this.tempSelectedSkin = null;
        this.tempSelectedCape = null;
        closeDropdowns();

        if (this.modelDropdownButton != null) {
            this.modelDropdownButton.setMessage(Component.literal(getModelLabel()));
        }

        if (this.skinList != null) {
            if (!isCapeMode() && (SkinManager.wideOnly || SkinManager.slimOnly)) {
                this.skinList.refreshEntries(false);
            }
            restoreActiveListSelection();
        }

        if (!result.hasMissingFiles()) {
            setStatusMessage("Applied " + result.loadoutName(), 0xFF55FF55);
        } else {
            String missingDetail;
            if (result.skinMissing() && result.capeMissing()) {
                missingDetail = "missing skin & cape";
            } else if (result.skinMissing()) {
                missingDetail = "missing skin: " + stripPngExtension(result.missingSkinName());
            } else {
                missingDetail = "missing cape: " + stripPngExtension(result.missingCapeName());
            }
            setStatusMessage("Applied " + result.loadoutName() + " (" + missingDetail + ")", 0xFFFFBB00);
        }
    }

    @Override
    protected void init() {
        SkinManager.ensurePersistedSkinLoaded();
        CapeManager.getCurrentCapeLocation();
        this.filterDropdown.setShowModelFilters(!isCapeMode());

        int listWidth = this.width / 2;
        int searchBoxHeight = 20;
        int padding = 5;
        int iconBtnWidth = 20;
        int gap = 2;
        int rightEdgeMargin = 5;
        int searchBoxWidth = Math.max(40, (listWidth - 20) - (iconBtnWidth * 2) - (gap * 2));

        // 1. Search Box
        this.searchBox = new EditBox(this.font, 10, 30, searchBoxWidth, searchBoxHeight, Component.literal("Search"));
        this.searchBox.setMaxLength(50);
        this.searchBox.setValue(getCurrentSearchQuery());
        updateSearchHint();
        this.searchBox.setResponder(text -> {
            if (this.suppressSearchResponder) {
                return;
            }
            setCurrentSearchQuery(text);
            if (this.skinList != null) {
                this.skinList.updateFilter(text);
            }
        });
        this.addRenderableWidget(this.searchBox);

        // 2. Clear Button
        Button clearBtn = Button.builder(Component.literal("X"), _ -> {
            setCurrentSearchQuery("");
            this.suppressSearchResponder = true;
            try {
                this.searchBox.setValue("");
            } finally {
                this.suppressSearchResponder = false;
            }
            if (this.skinList != null) {
                this.skinList.updateFilter("");
            }
        }).bounds(10 + searchBoxWidth + gap, 30, iconBtnWidth, searchBoxHeight).build();
        this.addRenderableWidget(clearBtn);

        // 3. Sort & Filter Dropdown Button
        this.filterButton = Button.builder(Component.empty(), _ -> {
            this.modelDropdown.setOpen(false);
            if (this.skinList != null) {
                this.skinList.cancelDrag();
            }
            this.filterDropdown.toggle();
        }).bounds(10 + searchBoxWidth + gap + iconBtnWidth + gap, 30, iconBtnWidth, searchBoxHeight).build();
        this.filterButton.setTooltip(Tooltip.create(Component.literal("Sort & Filter")));
        this.addRenderableWidget(this.filterButton);

        // 3b. Top-Right Fetch Skin / Cape Button (aligned with Search row and bottom-right Rotate button)
        int rightRailX = this.width - iconBtnWidth - rightEdgeMargin;
        this.downloadButton = Button.builder(Component.empty(), _ -> {
            closeDropdowns();
            if (this.skinList != null) {
                this.skinList.cancelDrag();
            }
            Objects.requireNonNull(this.minecraft).gui.setScreen(new FetchAssetScreen(this, this.activeMode));
        }).bounds(rightRailX, 30, iconBtnWidth, searchBoxHeight).build();
        this.downloadButton.setTooltip(Tooltip.create(Component.literal("Fetch Skin / Cape")));
        this.addRenderableWidget(this.downloadButton);

        // 3c. Top-Right Loadouts Button (stacked directly beneath Fetch button with a crisp 4px gap)
        this.loadoutsButton = Button.builder(Component.empty(), _ -> {
            closeDropdowns();
            if (this.skinList != null) {
                this.skinList.cancelDrag();
            }
            Objects.requireNonNull(this.minecraft).gui.setScreen(new LoadoutsScreen(this, captureCurrentLoadoutState()));
        }).bounds(rightRailX, 30 + searchBoxHeight + 4, iconBtnWidth, searchBoxHeight).build();
        this.loadoutsButton.setTooltip(Tooltip.create(Component.literal("Loadouts")));
        this.addRenderableWidget(this.loadoutsButton);

        // 4. Setup List
        int listTop = 30 + searchBoxHeight + padding;
        int bottom = this.height - 40;

        this.skinList = new SkinSelectionList(
                this.minecraft,
                listWidth,
                listTop,
                bottom,
                28,
                this.activeMode,
                (skin) -> {
                    // Update preview immediately and sync Model dropdown to this skin's stored model mode
                    this.tempSelectedSkin = skin;
                    if (this.modelDropdownButton != null) {
                        this.modelDropdownButton.setMessage(Component.literal(getModelLabel()));
                    }
                },
                (cape) -> {
                    // Update preview immediately when clicking a cape list item
                    this.tempSelectedCape = cape;
                },
                this::applySkin,
                this::applyCape
        );

        this.skinList.updateFilter(getCurrentSearchQuery());
        restoreActiveListSelection();
        this.skinList.setX(0);
        this.addRenderableWidget(this.skinList);

        // 5. Initialize Dummy Player for Preview
        int previewCenterX = (this.width / 4) * 3 + 10;
        int previewCenterY = (this.height / 2) + 68;

        this.previewSkinWidget = new PlayerPreviewWidget(
                200, 200,
                Minecraft.getInstance().getEntityModels(),
                this::resolvePreviewSkin
        );
        this.previewSkinWidget.setPosition(previewCenterX - 100, previewCenterY - 185);
        this.addRenderableWidget(this.previewSkinWidget);
        this.previewSkinWidget.setPreviewVisible(false);
        this.previewSkinWidget.active = !SkinManager.followMouseMode;
        setPreviewRotation(SkinManager.savedGrabRotationX, SkinManager.savedGrabRotationY);

        // 6. Bottom Buttons
        int buttonY = this.height - 26;
        int startX = 5;
        int iconBtnSize = 20;
        int btnPadding = 5;
        int buttonWidth = 58;

        // SETTINGS BUTTON (Square)
        this.settingsButton = Button.builder(Component.empty(), _ -> {
            closeDropdowns();
            if (this.skinList != null) {
                this.skinList.cancelDrag();
            }
            Minecraft.getInstance().gui.setScreen(new SettingsScreen(this));
        }).bounds(startX, buttonY, iconBtnSize, iconBtnSize).build();
        this.settingsButton.setTooltip(Tooltip.create(Component.literal("Settings")));
        this.addRenderableWidget(this.settingsButton);

        // MODE BUTTON (Square, bottom-right)
        int bottomRightRailX = this.width - iconBtnSize - startX;
        this.modeButton = Button.builder(Component.empty(), btn -> {
            SkinManager.followMouseMode = !SkinManager.followMouseMode;
            previewSkinWidget.active = !SkinManager.followMouseMode;
            SkinManager.saveConfig();
            btn.setTooltip(Tooltip.create(Component.literal(getModeTooltipText())));
        }).bounds(bottomRightRailX, buttonY, iconBtnSize, iconBtnSize).build();
        this.modeButton.setTooltip(Tooltip.create(Component.literal(getModeTooltipText())));
        this.addRenderableWidget(this.modeButton);

        // REAL SKIN VISION TOGGLE BUTTON (Square, right-rail directly above preview mode button with a crisp 4px gap)
        this.realSkinVisionButton = new RealSkinVisionButton(
                bottomRightRailX,
                buttonY - iconBtnSize - 4,
                iconBtnSize,
                iconBtnSize,
                btn -> {
                    closeDropdowns();
                    if (this.skinList != null) {
                        this.skinList.cancelDrag();
                    }
                    boolean enabled = SkinManager.toggleRealSkinVision();
                    SkinManager.playClickSound();
                    btn.setTooltip(Tooltip.create(Component.literal(getRealSkinVisionTooltipText())));
                    setStatusMessage(
                            enabled ? "Real Skin Vision: On" : "Real Skin Vision: Off",
                            enabled ? NotificationManager.COLOR_INFO : NotificationManager.COLOR_MUTED
                    );
                }
        );
        this.realSkinVisionButton.setTooltip(Tooltip.create(Component.literal(getRealSkinVisionTooltipText())));
        this.addRenderableWidget(this.realSkinVisionButton);

        // FOLDER BUTTON (Square)
        this.folderButton = Button.builder(Component.empty(), _ -> {
            try {
                File targetFolder = isCapeMode() ? CapeManager.getCapesFolder() : SkinManager.getSkinsFolder();
                //? if >=26.3 {
                /*Blaze3D.openPath(targetFolder.toPath());
                *///?} else {
                Util.getPlatform().openUri(targetFolder.toURI());
                //?}
            } catch (Exception e) { LOGGER.error("Failed to open file manager!", e); }
        }).bounds(startX + iconBtnSize + btnPadding, buttonY, iconBtnSize, iconBtnSize).build();
        this.addRenderableWidget(this.folderButton);

        // RESET BUTTON - Resets only the active mode (skin or cape)
        this.resetButton = Button.builder(Component.literal("Reset"), _ -> {
            closeDropdowns();
            if (isCapeMode()) {
                this.tempSelectedCape = null;
                this.skinList.setSelected(null);
                CapeManager.resetCape();
                setStatusMessage("Cape reset", 0xFFFFBB00);
            } else {
                this.tempSelectedSkin = null;
                SkinManager.modelOverride = null;
                if (this.modelDropdownButton != null) {
                    this.modelDropdownButton.setMessage(Component.literal(getModelLabel()));
                }
                this.skinList.setSelected(null);
                SkinManager.setSkin(new PlayerSkinInfo(null, null, null));
                setStatusMessage("Skin reset", 0xFFFFBB00);
            }
        }).bounds(startX + (iconBtnSize + btnPadding) * 2, buttonY, buttonWidth, 20).build();
        this.addRenderableWidget(this.resetButton);

        // CANCEL BUTTON
        this.addRenderableWidget(Button.builder(Component.literal("Close"), _ -> this.onClose())
                .bounds(startX + (iconBtnSize + btnPadding) * 2 + buttonWidth + btnPadding, buttonY, buttonWidth, 20).build());

        // APPLY BUTTON - Applies only the active mode (skin or cape)
        this.addRenderableWidget(Button.builder(Component.literal("Apply"), _ -> {
            if (isCapeMode()) {
                applyCape(this.tempSelectedCape);
            } else {
                applySkin(this.tempSelectedSkin);
            }
        }).bounds(startX + (iconBtnSize + btnPadding) * 2 + (buttonWidth + btnPadding) * 2, buttonY, buttonWidth, 20).build());

        // --- MODEL OVERRIDE DROPDOWN ---
        int modelBoxX = previewCenterX - ModelOverrideDropdown.DEFAULT_WIDTH / 2;

        this.modelDropdownButton = this.modelDropdown.createTriggerButton(
                this.font,
                modelBoxX,
                buttonY,
                ModelOverrideDropdown.DEFAULT_WIDTH,
                20,
                () -> {
                    this.filterDropdown.setOpen(false);
                    if (this.skinList != null) {
                        this.skinList.cancelDrag();
                    }
                    this.modelDropdown.toggle();
                }
        );
        this.addRenderableWidget(this.modelDropdownButton);

        updateModeTooltips();
    }

    private void applySkin(PlayerSkinInfo skin) {
        if (skin == null || skin.error() != null) {
            return;
        }
        this.tempSelectedSkin = skin;
        PlayerModelType selectedOverride = SkinManager.getSkinModelOverride(skin.name());
        SkinManager.modelOverride = selectedOverride;
        SkinManager.setSkin(skin, selectedOverride);
        String skinName = stripPngExtension(skin.name());
        if (this.skinList != null && (SkinManager.wideOnly || SkinManager.slimOnly)) {
            this.skinList.refreshEntries(true);
        }
        if (SkinManager.applyAndCloseEnabled) {
            if (this.parent == null) {
                NotificationManager.showHud("Applied skin: " + skinName, NotificationManager.COLOR_SUCCESS);
            }
            this.onClose();
        } else {
            setStatusMessage("Applied skin: " + skinName, NotificationManager.COLOR_SUCCESS);
        }
    }

    private void applyCape(PlayerCapeInfo cape) {
        if (cape == null || !cape.isValid()) {
            return;
        }
        this.tempSelectedCape = cape;
        boolean applied = CapeManager.applyCape(cape);
        if (applied) {
            String capeName = stripPngExtension(cape.name());
            if (SkinManager.applyAndCloseEnabled) {
                if (this.parent == null) {
                    NotificationManager.showHud("Applied cape: " + capeName, NotificationManager.COLOR_SUCCESS);
                }
                this.onClose();
            } else {
                setStatusMessage("Applied cape: " + capeName, NotificationManager.COLOR_SUCCESS);
            }
        } else {
            setStatusMessage("Failed to apply cape", NotificationManager.COLOR_ERROR);
        }
    }

    /**
     * Returns the filename of the skin currently targeted by the Model dropdown:
     * prefers the selected valid skin in the list, falling back to the currently applied skin.
     */
    private String getActiveModelTargetSkinName() {
        if (this.tempSelectedSkin != null && this.tempSelectedSkin.error() == null && this.tempSelectedSkin.name() != null) {
            return this.tempSelectedSkin.name();
        }
        if (SkinManager.currentSkinInfo != null && SkinManager.currentSkinInfo.name() != null) {
            return SkinManager.currentSkinInfo.name();
        }
        return null;
    }

    private PlayerModelType getActiveModelOverride() {
        String targetSkinName = getActiveModelTargetSkinName();
        if (targetSkinName != null) {
            return SkinManager.getSkinModelOverride(targetSkinName);
        }
        return SkinManager.modelOverride;
    }

    private String getModelLabel() {
        return this.modelDropdown.getTriggerLabel();
    }

    private void onModelOptionSelected(PlayerModelType chosenModel) {
        String targetSkinName = getActiveModelTargetSkinName();
        if (targetSkinName != null) {
            SkinManager.setSkinModelOverride(targetSkinName, chosenModel);

            // Only reapply live if the target skin IS the currently applied skin
            if (SkinManager.currentSkinInfo != null
                    && targetSkinName.equals(SkinManager.currentSkinInfo.name())) {
                SkinManager.modelOverride = chosenModel;
                SkinManager.setSkin(SkinManager.currentSkinInfo, chosenModel);
            }

            if (!isCapeMode() && (SkinManager.wideOnly || SkinManager.slimOnly)) {
                this.skinList.refreshEntries(false);
                restoreActiveListSelection();
            }
        } else {
            // No custom skin selected or applied -> update default player skin model override
            SkinManager.modelOverride = chosenModel;
        }

        if (this.modelDropdownButton != null) {
            this.modelDropdownButton.setMessage(Component.literal(getModelLabel()));
        }
    }

    private PlayerSkin resolvePreviewSkin() {
        SkinManager.ensurePersistedSkinLoaded();
        GameProfile profile = Minecraft.getInstance().getGameProfile();
        PlayerSkin realSkin = Minecraft.getInstance().getSkinManager().createLookup(profile, false).get();

        // Previewed valid cape takes precedence; else respect capeHidden, else active custom cape, else vanilla cape
        Identifier previewCapeLoc = null;
        boolean hidePreviewCape = false;
        if (this.tempSelectedCape != null && this.tempSelectedCape.isValid()) {
            previewCapeLoc = CapeManager.loadCapeTexture(this.tempSelectedCape);
        } else if (CapeManager.isCapeHidden()) {
            hidePreviewCape = true;
        } else {
            previewCapeLoc = CapeManager.getCurrentCapeLocation();
        }

        ClientAsset.Texture capeTex;
        ClientAsset.Texture elytraTex;
        if (hidePreviewCape) {
            capeTex = null;
            elytraTex = null;
        } else if (previewCapeLoc != null) {
            capeTex = new ClientAsset.ResourceTexture(previewCapeLoc, previewCapeLoc);
            elytraTex = capeTex;
        } else {
            capeTex = realSkin.cape();
            elytraTex = realSkin.elytra();
        }

        // A. Selected valid skin from the list
        if (tempSelectedSkin != null && tempSelectedSkin.error() == null) {
            Identifier tex = SkinManager.loadSkinFromFile(tempSelectedSkin);
            if (tex != null) {
                ClientAsset.Texture skinTexture = new ClientAsset.ResourceTexture(tex, tex);
                PlayerModelType override = SkinManager.getSkinModelOverride(tempSelectedSkin.name());
                PlayerModelType model = override != null ? override : tempSelectedSkin.model();
                return new PlayerSkin(skinTexture, capeTex, elytraTex, model, true);
            }
        }

        // B. Currently applied custom skin (persists across screen/world changes)
        if (SkinManager.currentSkinInfo != null && SkinManager.currentSkinLocation != null) {
            ClientAsset.Texture skinTexture = new ClientAsset.ResourceTexture(SkinManager.currentSkinLocation, SkinManager.currentSkinLocation);
            PlayerModelType override = SkinManager.getAppliedModelOverride();
            PlayerModelType model = override != null ? override : SkinManager.currentSkinInfo.model();
            return new PlayerSkin(skinTexture, capeTex, elytraTex, model, true);
        }

        // C. Real logged-in player's actual skin (no custom skin applied)
        if (SkinManager.modelOverride != null || previewCapeLoc != null || hidePreviewCape) {
            PlayerModelType model = SkinManager.modelOverride != null ? SkinManager.modelOverride : realSkin.model();
            return new PlayerSkin(realSkin.body(), capeTex, elytraTex, model, realSkin.secure());
        }

        return realSkin;
    }

    private float getRotationXLimit() {
        return PlayerPreviewWidget.ROTATION_X_LIMIT;
    }

    private float getWidgetRotationX() {
        return this.previewSkinWidget != null ? this.previewSkinWidget.getRotationX() : 0f;
    }

    private float getWidgetRotationY() {
        return this.previewSkinWidget != null ? this.previewSkinWidget.getRotationY() : 0f;
    }

    private void setPreviewRotation(float rotX, float rotY) {
        if (this.previewSkinWidget != null) {
            this.previewSkinWidget.setRotation(rotX, rotY);
        }
    }

    private int getSideTabAnchorX() {
        return this.skinList != null ? this.skinList.getX() + this.skinList.getWidth() : this.width / 2;
    }

    private int getSideTabX(SkinSelectionList.ListMode mode) {
        int listRight = getSideTabAnchorX();
        return this.activeMode == mode ? listRight - 1 : listRight;
    }

    private int getSideTabY(SkinSelectionList.ListMode mode) {
        int baseTop = (this.skinList != null ? this.skinList.getY() : 55) + TAB_TOP_OFFSET;
        return mode == SkinSelectionList.ListMode.SKINS ? baseTop : baseTop + TAB_HEIGHT + TAB_GAP;
    }

    private int getSideTabWidth(SkinSelectionList.ListMode mode) {
        return this.activeMode == mode ? TAB_WIDTH_ACTIVE : TAB_WIDTH_INACTIVE;
    }

    private SkinSelectionList.ListMode getHoveredSideTab(double mouseX, double mouseY) {
        if (this.skinList == null) {
            return null;
        }
        for (SkinSelectionList.ListMode mode : SkinSelectionList.ListMode.values()) {
            int tabX = getSideTabX(mode);
            int tabY = getSideTabY(mode);
            int tabW = getSideTabWidth(mode);
            if (mouseX >= tabX && mouseX < tabX + tabW && mouseY >= tabY && mouseY < tabY + TAB_HEIGHT) {
                return mode;
            }
        }
        return null;
    }

    private int getCapeHideButtonX() {
        return getSideTabAnchorX() + (isCapeMode() ? 3 : 2);
    }

    private int getCapeHideButtonY() {
        return getSideTabY(SkinSelectionList.ListMode.CAPES) + TAB_HEIGHT;
    }

    private boolean isOverCapeHideButton(double mouseX, double mouseY) {
        if (this.skinList == null) {
            return false;
        }
        int x = getCapeHideButtonX();
        int y = getCapeHideButtonY();
        return mouseX >= x && mouseX < x + CAPE_TOGGLE_SUB_TAB_WIDTH
                && mouseY >= y && mouseY < y + CAPE_TOGGLE_SUB_TAB_HEIGHT;
    }

    private void handleCapeHideToggle() {
        if (this.skinList != null) {
            this.skinList.cancelDrag();
        }
        CapeManager.ToggleCapeResult result = CapeManager.toggleCape();
        SkinManager.playClickSound();
        this.tempSelectedCape = null;
        if (this.skinList != null && isCapeMode()) {
            this.skinList.setSelected(null);
        }
        if (result.status() == CapeManager.ToggleCapeStatus.HIDDEN) {
            setStatusMessage("Cape hidden", NotificationManager.COLOR_WARN);
        } else if (result.capeName() != null) {
            setStatusMessage("Cape shown: " + stripPngExtension(result.capeName()), NotificationManager.COLOR_SUCCESS);
        } else {
            setStatusMessage("Cape shown", NotificationManager.COLOR_INFO);
        }
    }

    private void renderCapeHideButton(GuiGraphicsExtractor gfx, boolean hovered) {
        if (this.skinList == null) {
            return;
        }
        int x = getCapeHideButtonX();
        int y = getCapeHideButtonY();
        int w = CAPE_TOGGLE_SUB_TAB_WIDTH;
        int h = CAPE_TOGGLE_SUB_TAB_HEIGHT;
        boolean hidden = CapeManager.isCapeHidden();

        int bg;
        int border;
        if (hidden) {
            bg = hovered ? 0xFF2B2D36 : 0xFF22232B;
            border = hovered ? 0xFF565866 : 0xFF42444F;
        } else {
            bg = hovered ? 0xFF25262E : 0xFF1A1A20;
            border = hovered ? 0xFF4B4D5A : 0xFF33333A;
        }

        // Hanging sub-tab body with 1px chamfered bottom corners (rotated 90° downward from side tabs)
        gfx.fill(x + 1, y, x + w - 1, y + h - 1, bg);
        gfx.fill(x, y, x + 1, y + h - 2, border); // left border
        gfx.fill(x + w - 1, y, x + w, y + h - 2, border); // right border
        gfx.fill(x + 1, y + h - 2, x + 2, y + h - 1, border); // bottom-left chamfer pixel
        gfx.fill(x + w - 2, y + h - 2, x + w - 1, y + h - 1, border); // bottom-right chamfer pixel
        gfx.fill(x + 2, y + h - 1, x + w - 2, y + h, border); // bottom border

        // Recessed 1px top shadow so the sub-tab visually tucks underneath the Capes tab
        gfx.fill(x + 1, y, x + w - 1, y + 1, 0xBB0A0A0E);

        // Center 10x12 cape + eye emblem inside the 16x16 interior of the 18x18 sub-tab
        drawCapeToggleIcon(gfx, x + 1, y + 1, hidden, hovered);
    }

    private void drawCapeToggleIcon(GuiGraphicsExtractor gfx, int bx, int by, boolean hidden, boolean hovered) {
        int cutout = 0xFF161820;

        int claspColor;
        int collarColor;
        int capeLight;
        int capeBase;
        int capeShadow;
        if (hidden) {
            // Muted/dimmed cape silhouette so the closed eye remains the clear focal point
            claspColor = hovered ? 0xFF70829E : 0xFF5C6B82;
            collarColor = hovered ? 0xFF666B7A : 0xFF545866;
            capeLight = hovered ? 0xFF7C8291 : 0xFF666C7A;
            capeBase = hovered ? 0xFF666C7A : 0xFF525764;
            capeShadow = hovered ? 0xFF4E5360 : 0xFF3E424E;
        } else {
            // Slightly brighter cape silhouette behind the open eye when capes are visible
            claspColor = hovered ? 0xFFA2D2FF : 0xFF88C0FF;
            collarColor = hovered ? 0xFF9EA6BA : 0xFF7D8599;
            capeLight = hovered ? 0xFFB8C0D0 : 0xFF9AA2B4;
            capeBase = hovered ? 0xFF949CAE : 0xFF7A8294;
            capeShadow = hovered ? 0xFF6F7688 : 0xFF5A6173;
        }

        // --- MINI CAPE SILHOUETTE (10x12: cols 3..12, rows 2..13) ---
        // Two small 2x2 shoulder clasps connected by a thin 1px collar strap
        gfx.fill(bx + 4, by + 2, bx + 6, by + 4, claspColor);
        gfx.fill(bx + 10, by + 2, bx + 12, by + 4, claspColor);
        gfx.fill(bx + 6, by + 3, bx + 10, by + 4, collarColor);

        // Upper shoulder drape (8px wide: cols 4..11, rows 4..5)
        gfx.fill(bx + 4, by + 4, bx + 5, by + 6, capeLight);
        gfx.fill(bx + 5, by + 4, bx + 11, by + 6, capeBase);
        gfx.fill(bx + 11, by + 4, bx + 12, by + 6, capeShadow);

        // Hanging cape body (10px wide: cols 3..12, rows 6..12)
        gfx.fill(bx + 3, by + 6, bx + 4, by + 13, capeLight);
        gfx.fill(bx + 4, by + 6, bx + 12, by + 13, capeBase);
        gfx.fill(bx + 12, by + 6, bx + 13, by + 13, capeShadow);

        // Subtle inner vertical fold + shadow above bottom notch
        gfx.fill(bx + 7, by + 5, bx + 8, by + 13, capeShadow);
        gfx.fill(bx + 8, by + 12, bx + 9, by + 13, capeShadow);

        // Twin-tail notched bottom hem (cols 3..6 and 9..12, row 13; 2px center notch at cols 7..8)
        gfx.fill(bx + 3, by + 13, bx + 4, by + 14, capeLight);
        gfx.fill(bx + 4, by + 13, bx + 7, by + 14, capeBase);
        gfx.fill(bx + 9, by + 13, bx + 12, by + 14, capeBase);
        gfx.fill(bx + 12, by + 13, bx + 13, by + 14, capeShadow);

        if (!hidden) {
            // --- OPEN EYE (10x5 almond: cols 3..12, rows 6..10) ---
            // 1px dark cutout silhouette & inner eye cavity
            gfx.fill(bx + 6, by + 5, bx + 10, by + 6, cutout);
            gfx.fill(bx + 4, by + 6, bx + 12, by + 7, cutout);
            gfx.fill(bx + 3, by + 7, bx + 13, by + 8, cutout);
            gfx.fill(bx + 2, by + 8, bx + 14, by + 9, cutout);
            gfx.fill(bx + 3, by + 9, bx + 13, by + 10, cutout);
            gfx.fill(bx + 4, by + 10, bx + 12, by + 11, cutout);
            gfx.fill(bx + 6, by + 11, bx + 10, by + 12, cutout);

            int upperLid = hovered ? 0xFFFFFFFF : 0xFFF2F5FA;
            int lowerLid = hovered ? 0xFFE2E8F4 : 0xFFD0D8E8;
            int irisColor = hovered ? 0xFFA2D2FF : 0xFF88C0FF;

            // Upper eyelid arch + outer almond corners
            gfx.fill(bx + 6, by + 6, bx + 10, by + 7, upperLid);
            gfx.fill(bx + 4, by + 7, bx + 6, by + 8, upperLid);
            gfx.fill(bx + 10, by + 7, bx + 12, by + 8, upperLid);
            gfx.fill(bx + 3, by + 8, bx + 4, by + 9, upperLid);
            gfx.fill(bx + 12, by + 8, bx + 13, by + 9, upperLid);

            // Lower eyelid arch
            gfx.fill(bx + 4, by + 9, bx + 6, by + 10, lowerLid);
            gfx.fill(bx + 10, by + 9, bx + 12, by + 10, lowerLid);
            gfx.fill(bx + 6, by + 10, bx + 10, by + 11, lowerLid);

            // Centered 2x2 sky-blue iris/pupil
            gfx.fill(bx + 7, by + 7, bx + 9, by + 9, irisColor);
        } else {
            // --- CLOSED EYE (10x4 downward arc + lashes: cols 3..12, rows 7..10) ---
            // 1px dark cutout backing separating the closed lid and lashes from the cape behind
            gfx.fill(bx + 3, by + 6, bx + 5, by + 7, cutout);
            gfx.fill(bx + 11, by + 6, bx + 13, by + 7, cutout);
            gfx.fill(bx + 2, by + 7, bx + 6, by + 8, cutout);
            gfx.fill(bx + 10, by + 7, bx + 14, by + 8, cutout);
            gfx.fill(bx + 3, by + 8, bx + 13, by + 9, cutout);
            gfx.fill(bx + 3, by + 9, bx + 13, by + 10, cutout);
            gfx.fill(bx + 4, by + 10, bx + 12, by + 11, cutout);
            gfx.fill(bx + 6, by + 11, bx + 7, by + 12, cutout);
            gfx.fill(bx + 9, by + 11, bx + 10, by + 12, cutout);

            int lidColor = hovered ? 0xFFF2F5FA : 0xFFE2E6F0;
            int lashColor = hovered ? 0xFFD0D8E8 : 0xFFB8C0D0;

            // Smooth downward-curving closed eyelid arc (outer corners higher, center dipping down)
            gfx.fill(bx + 3, by + 7, bx + 4, by + 8, lidColor);
            gfx.fill(bx + 12, by + 7, bx + 13, by + 8, lidColor);
            gfx.fill(bx + 4, by + 8, bx + 6, by + 9, lidColor);
            gfx.fill(bx + 10, by + 8, bx + 12, by + 9, lidColor);
            gfx.fill(bx + 6, by + 9, bx + 10, by + 10, lidColor);

            // Crisp 1px downward eyelash ticks along the underside
            gfx.fill(bx + 4, by + 9, bx + 5, by + 10, lashColor);
            gfx.fill(bx + 11, by + 9, bx + 12, by + 10, lashColor);
            gfx.fill(bx + 6, by + 10, bx + 7, by + 11, lashColor);
            gfx.fill(bx + 9, by + 10, bx + 10, by + 11, lashColor);
        }
    }

    private void renderSideTabs(GuiGraphicsExtractor gfx, int mouseX, int mouseY, boolean allowHover) {
        if (this.skinList == null) {
            return;
        }
        SkinSelectionList.ListMode hoveredTab = allowHover ? getHoveredSideTab(mouseX, mouseY) : null;
        boolean hoveredCapeToggle = allowHover && hoveredTab == null && isOverCapeHideButton(mouseX, mouseY);

        // Crisp 1px vertical right border for the list, split cleanly around the active tab opening
        int borderX = getSideTabAnchorX() - 1;
        int listTop = this.skinList.getY();
        int listBottom = this.skinList.getBottom();
        int activeTabY = getSideTabY(this.activeMode);
        int activeOpenTop = activeTabY + 1;
        int activeOpenBottom = activeTabY + TAB_HEIGHT - 1;
        int listBorderColor = 0xFF3E404C;
        if (activeOpenTop > listTop) {
            gfx.fill(borderX, listTop, borderX + 1, Math.min(listBottom, activeOpenTop), listBorderColor);
        }
        if (activeOpenBottom < listBottom) {
            gfx.fill(borderX, Math.max(listTop, activeOpenBottom), borderX + 1, listBottom, listBorderColor);
        }

        // Draw hanging Cape Toggle sub-tab first so the Capes tab's bottom border and shadow layer cleanly over its top edge
        renderCapeHideButton(gfx, hoveredCapeToggle);

        // Draw inactive tab first, active tab second so active state always layers cleanly in front
        for (SkinSelectionList.ListMode mode : SkinSelectionList.ListMode.values()) {
            if (mode != this.activeMode) {
                renderSingleSideTab(gfx, mode, false, hoveredTab == mode);
            }
        }
        renderSingleSideTab(gfx, this.activeMode, true, hoveredTab == this.activeMode);

        if (hoveredTab != null) {
            String tooltip = hoveredTab == SkinSelectionList.ListMode.SKINS ? "Skins" : "Capes";
            gfx.setTooltipForNextFrame(this.font, Component.literal(tooltip), mouseX, mouseY);
        } else if (hoveredCapeToggle) {
            String tooltip = CapeManager.isCapeHidden() ? "Show Cape" : "Hide Cape";
            gfx.setTooltipForNextFrame(this.font, Component.literal(tooltip), mouseX, mouseY);
        }
    }

    private void renderSingleSideTab(GuiGraphicsExtractor gfx, SkinSelectionList.ListMode mode, boolean active, boolean hovered) {
        int x = getSideTabX(mode);
        int y = getSideTabY(mode);
        int w = getSideTabWidth(mode);
        int h = TAB_HEIGHT;

        int bgColor = active ? 0xFF2B2C35 : (hovered ? 0xFF25262E : 0xFF1A1A20);
        int borderColor = active ? 0xFF565866 : (hovered ? 0xFF4B4D5A : 0xFF33333A);

        // Subtle drop shadow under/beside active tab for depth
        if (active) {
            gfx.fill(x + 1, y + h, x + w - 1, y + h + 1, 0x55000000);
            gfx.fill(x + w, y + 2, x + w + 1, y + h - 1, 0x44000000);
        }

        // Bookmark body with subtle 1px chamfered right corners
        gfx.fill(x, y + 1, x + w - 1, y + h - 1, bgColor);
        gfx.fill(x, y, x + w - 2, y + 1, borderColor); // top border
        gfx.fill(x, y + h - 1, x + w - 2, y + h, borderColor); // bottom border
        gfx.fill(x + w - 1, y + 2, x + w, y + h - 2, borderColor); // right border
        gfx.fill(x + w - 2, y + 1, x + w - 1, y + 2, borderColor); // top-right corner pixel
        gfx.fill(x + w - 2, y + h - 2, x + w - 1, y + h - 1, borderColor); // bottom-right corner pixel

        if (active) {
            // Crisp accent bar along right edge of the active tab; flush left edge merges into list
            gfx.fill(x + w - 3, y + 3, x + w - 1, y + h - 3, 0xFF88C0FF);
        } else {
            // Subtle recessed shadow along left edge so inactive tab visually tucks behind the list border
            gfx.fill(x, y + 1, x + 1, y + h - 1, 0xBB0A0A0E);
        }

        int iconCenterX = active ? (x + (w - 2) / 2) : (x + w / 2);
        int iconCenterY = y + h / 2;
        int primaryColor = active ? 0xFFE8F1FF : (hovered ? 0xFFD2D4DC : 0xFF8A8A94);
        int detailColor = active ? 0xFF88C0FF : (hovered ? 0xFF9EA2B0 : 0xFF5D5E68);

        if (mode == SkinSelectionList.ListMode.SKINS) {
            drawSkinsTabIcon(gfx, iconCenterX, iconCenterY, primaryColor, detailColor);
        } else {
            drawCapesTabIcon(gfx, iconCenterX, iconCenterY, primaryColor, detailColor);
        }
    }

    private void drawSkinsTabIcon(GuiGraphicsExtractor gfx, int cx, int cy, int primaryColor, int detailColor) {
        // Miniature player head (6x6)
        gfx.fill(cx - 3, cy - 6, cx + 3, cy, primaryColor);
        // Subtle eye pixels for clear player silhouette
        gfx.fill(cx - 2, cy - 4, cx - 1, cy - 3, 0xFF1F2027);
        gfx.fill(cx + 1, cy - 4, cx + 2, cy - 3, 0xFF1F2027);
        // Shoulders & torso (10x6)
        gfx.fill(cx - 5, cy + 1, cx + 5, cy + 7, detailColor);
        gfx.fill(cx - 3, cy + 1, cx + 3, cy + 7, primaryColor);
    }

    private void drawCapesTabIcon(GuiGraphicsExtractor gfx, int cx, int cy, int primaryColor, int detailColor) {
        // Top collar / clasp
        gfx.fill(cx - 3, cy - 6, cx + 3, cy - 4, detailColor);
        // Draped cape silhouette flaring gently downward
        gfx.fill(cx - 4, cy - 4, cx + 4, cy + 1, primaryColor);
        gfx.fill(cx - 5, cy + 1, cx + 5, cy + 7, primaryColor);
        // Vertical inner fold / emblem highlight
        gfx.fill(cx - 1, cy - 2, cx + 1, cy + 5, detailColor);
    }

    private void drawFetchButtonIcon(GuiGraphicsExtractor gfx, int bx, int by, boolean hovered) {
        int arrowHighlight = hovered ? 0xFFD9EEFF : 0xFFC4E2FF;
        int arrowBase = hovered ? 0xFFA2D2FF : 0xFF88C0FF;
        int arrowShadow = hovered ? 0xFF72AAEA : 0xFF5C94D6;

        int trayHighlight = 0xFFF2F5FA;
        int trayMid = hovered ? 0xFFD0D8E8 : 0xFFB8C0D0;
        int trayShadow = hovered ? 0xFF9EA6BA : 0xFF848B9E;

        // Centered downward arrow (symmetric around bx + 8; x: bx+4..bx+12, y: by+2..by+9)
        // Shaft (4px wide, top-lit)
        gfx.fill(bx + 6, by + 2, bx + 10, by + 3, arrowHighlight);
        gfx.fill(bx + 6, by + 3, bx + 10, by + 5, arrowBase);

        // Arrowhead (8 -> 6 -> 4 -> 2 px) with crisp wing highlights and lower diagonal bevel
        gfx.fill(bx + 4, by + 5, bx + 6, by + 6, arrowHighlight);
        gfx.fill(bx + 6, by + 5, bx + 10, by + 6, arrowBase);
        gfx.fill(bx + 10, by + 5, bx + 12, by + 6, arrowHighlight);

        gfx.fill(bx + 5, by + 6, bx + 6, by + 7, arrowShadow);
        gfx.fill(bx + 6, by + 6, bx + 10, by + 7, arrowBase);
        gfx.fill(bx + 10, by + 6, bx + 11, by + 7, arrowShadow);

        gfx.fill(bx + 6, by + 7, bx + 7, by + 8, arrowShadow);
        gfx.fill(bx + 7, by + 7, bx + 9, by + 8, arrowBase);
        gfx.fill(bx + 9, by + 7, bx + 10, by + 8, arrowShadow);

        gfx.fill(bx + 7, by + 8, bx + 9, by + 9, arrowShadow);

        // Shallow U-shaped download tray (x: bx+2..bx+14, y: by+10..by+14; 1px gap at by+9)
        // Top rims & bright inner U-surface
        gfx.fill(bx + 2, by + 10, bx + 4, by + 11, trayHighlight);
        gfx.fill(bx + 12, by + 10, bx + 14, by + 11, trayHighlight);
        gfx.fill(bx + 3, by + 11, bx + 4, by + 12, trayHighlight);
        gfx.fill(bx + 12, by + 11, bx + 13, by + 12, trayHighlight);
        gfx.fill(bx + 3, by + 12, bx + 13, by + 13, trayHighlight);

        // Outer side walls & underside bevel matching Loadouts card depth tones
        gfx.fill(bx + 2, by + 11, bx + 3, by + 13, trayMid);
        gfx.fill(bx + 13, by + 11, bx + 14, by + 13, trayMid);
        gfx.fill(bx + 2, by + 13, bx + 14, by + 14, trayShadow);
    }

    private void drawLoadoutsButtonIcon(GuiGraphicsExtractor gfx, int bx, int by, boolean hovered) {
        int backCard = hovered ? 0xFF9EA6BA : 0xFF848B9E;
        int midCard = hovered ? 0xFFD0D8E8 : 0xFFB8C0D0;
        int frontFrame = 0xFFF2F5FA;
        int frontFill = 0xFF222530;
        int accent = hovered ? 0xFFA2D2FF : 0xFF88C0FF;

        // Back card peek (top-right)
        gfx.fill(bx + 6, by + 2, bx + 14, by + 3, backCard);
        gfx.fill(bx + 13, by + 2, bx + 14, by + 10, backCard);

        // Middle card peek
        gfx.fill(bx + 4, by + 4, bx + 12, by + 5, midCard);
        gfx.fill(bx + 11, by + 4, bx + 12, by + 12, midCard);

        // Front loadout card (bottom-left, 8x8)
        gfx.fill(bx + 2, by + 6, bx + 10, by + 14, frontFrame);
        gfx.fill(bx + 3, by + 7, bx + 9, by + 13, frontFill);

        // Crisp mini outfit silhouette inside front card
        gfx.fill(bx + 5, by + 8, bx + 7, by + 10, accent);
        gfx.fill(bx + 4, by + 11, bx + 8, by + 13, frontFrame);
    }

    private void drawRealSkinVisionIcon(GuiGraphicsExtractor gfx, int bx, int by, boolean enabled, boolean hovered) {
        int cavity = enabled ? 0xFF181B24 : 0xFF222530;
        int pupil = 0xFF141720;

        int upperLid;
        int lowerLid;
        int bottomLid;
        int irisHighlight;
        int irisBase;
        int irisShadow;

        if (enabled) {
            upperLid = 0xFFF2F5FA;
            lowerLid = hovered ? 0xFFD0D8E8 : 0xFFB8C0D0;
            bottomLid = hovered ? 0xFF9EA6BA : 0xFF848B9E;
            irisHighlight = hovered ? 0xFFD9EEFF : 0xFFC4E2FF;
            irisBase = hovered ? 0xFFA2D2FF : 0xFF88C0FF;
            irisShadow = hovered ? 0xFF72AAEA : 0xFF5C94D6;
        } else {
            upperLid = hovered ? 0xFFD0D8E8 : 0xFFB8C0D0;
            lowerLid = hovered ? 0xFF9EA6BA : 0xFF848B9E;
            bottomLid = hovered ? 0xFF848B9E : 0xFF6E7588;
            irisHighlight = hovered ? 0xFFB8C0D0 : 0xFF9EA6BA;
            irisBase = hovered ? 0xFF9EA6BA : 0xFF848B9E;
            irisShadow = hovered ? 0xFF7A8194 : 0xFF666C7E;
        }

        // Inner eye recess (symmetric around bx + 8, by + 8)
        gfx.fill(bx + 5, by + 5, bx + 11, by + 11, cavity);
        gfx.fill(bx + 4, by + 6, bx + 12, by + 10, cavity);
        gfx.fill(bx + 3, by + 7, bx + 13, by + 9, cavity);

        // Rounded 6x6 iris + centered 2x2 pupil
        gfx.fill(bx + 7, by + 5, bx + 9, by + 6, irisHighlight);
        gfx.fill(bx + 6, by + 6, bx + 10, by + 10, irisBase);
        gfx.fill(bx + 5, by + 7, bx + 11, by + 9, irisBase);
        gfx.fill(bx + 7, by + 10, bx + 9, by + 11, irisShadow);
        gfx.fill(bx + 7, by + 7, bx + 9, by + 9, pupil);

        // Crisp 12x8 almond eyelid contour (cols 2..13, rows 4..11)
        gfx.fill(bx + 5, by + 4, bx + 11, by + 5, upperLid);
        gfx.fill(bx + 4, by + 5, bx + 6, by + 6, upperLid);
        gfx.fill(bx + 10, by + 5, bx + 12, by + 6, upperLid);
        gfx.fill(bx + 3, by + 6, bx + 4, by + 7, upperLid);
        gfx.fill(bx + 12, by + 6, bx + 13, by + 7, upperLid);
        gfx.fill(bx + 2, by + 7, bx + 3, by + 8, upperLid);
        gfx.fill(bx + 13, by + 7, bx + 14, by + 8, upperLid);

        gfx.fill(bx + 2, by + 8, bx + 3, by + 9, lowerLid);
        gfx.fill(bx + 13, by + 8, bx + 14, by + 9, lowerLid);
        gfx.fill(bx + 3, by + 9, bx + 4, by + 10, lowerLid);
        gfx.fill(bx + 12, by + 9, bx + 13, by + 10, lowerLid);
        gfx.fill(bx + 4, by + 10, bx + 6, by + 11, lowerLid);
        gfx.fill(bx + 10, by + 10, bx + 12, by + 11, lowerLid);
        gfx.fill(bx + 5, by + 11, bx + 11, by + 12, bottomLid);

        if (!enabled) {
            // Crisp diagonal slash indicating Real Skin Vision is currently inactive (Off)
            int slashColor = hovered ? 0xFFF2F5FA : 0xFFD8DEE9;
            for (int i = 0; i < 10; i++) {
                if (i < 9) {
                    gfx.fill(bx + 4 + i, by + 3 + i, bx + 5 + i, by + 4 + i, cavity);
                }
                gfx.fill(bx + 3 + i, by + 3 + i, bx + 4 + i, by + 4 + i, slashColor);
            }
        }
    }

    private String clipPreviewValue(String label, String value, int maxWidth) {
        int labelWidth = this.font.width(label);
        if (labelWidth + this.font.width(value) <= maxWidth) {
            return value;
        }
        String ellipsis = "...";
        int available = maxWidth - labelWidth - this.font.width(ellipsis);
        if (available <= 0) {
            return ellipsis;
        }
        return this.font.plainSubstrByWidth(value, available) + ellipsis;
    }

    private void drawLabeledPreviewLine(
            GuiGraphicsExtractor gfx,
            String label,
            String value,
            int valueColor,
            int centerX,
            int y,
            int maxWidth
    ) {
        String clippedValue = clipPreviewValue(label, value, maxWidth);
        int labelWidth = this.font.width(label);
        int totalWidth = labelWidth + this.font.width(clippedValue);
        int startX = centerX - totalWidth / 2;
        gfx.text(this.font, label, startX, y, 0xFF9E9EA8);
        gfx.text(this.font, clippedValue, startX + labelWidth, y, valueColor);
    }

    private boolean isPointerOverOpenDropdown(double mouseX, double mouseY) {
        return filterDropdown.isPointInside(this.filterButton, this.width, mouseX, mouseY)
                || modelDropdown.isPointInside(this.modelDropdownButton, this.width, mouseX, mouseY);
    }

    @Override
    //? if >=26.4 {
    /*public void extractRenderState(@NonNull GuiGraphicsExtractor gfx) {
        int mouseX = gfx.mouseX();
        int mouseY = gfx.mouseY();
    *///?} else {
    public void extractRenderState(@NonNull GuiGraphicsExtractor gfx, int mouseX, int mouseY, float partialTick) {
    //?}
        boolean hasBadSkinPreview = tempSelectedSkin != null && tempSelectedSkin.error() != null;
        boolean hasBadCapePreview = tempSelectedCape != null && !tempSelectedCape.isValid();
        boolean hasBadActivePreview = isCapeMode() ? hasBadCapePreview : hasBadSkinPreview;

        // Sync Model trigger enabled state before rendering widgets so disabled/open states are never 1 frame stale
        boolean hasActiveSkin = !hasBadSkinPreview && (
                tempSelectedSkin != null
                        || (SkinManager.currentSkinInfo != null && SkinManager.currentSkinInfo.name() != null)
        );
        if (this.modelDropdownButton != null) {
            this.modelDropdownButton.active = hasActiveSkin;
            if (!hasActiveSkin) {
                this.modelDropdown.setOpen(false);
            }
        }

        boolean anyDropdownOpen = this.filterDropdown.isOpen() || this.modelDropdown.isOpen();
        boolean pointerOverActiveAnchor = (this.filterDropdown.isOpen()
                && this.filterDropdown.isPointOverAnchor(this.filterButton, mouseX, mouseY))
                || (this.modelDropdown.isOpen()
                && this.modelDropdown.isPointOverAnchor(this.modelDropdownButton, mouseX, mouseY));
        boolean listReordering = this.skinList != null && this.skinList.isReorderingDrag();
        boolean pointerOverSideTab = !anyDropdownOpen && !listReordering
                && (getHoveredSideTab(mouseX, mouseY) != null || isOverCapeHideButton(mouseX, mouseY));

        if (this.skinList != null) {
            this.skinList.setHoverBlocked(anyDropdownOpen || pointerOverSideTab);
        }

        if (this.previewSkinWidget != null) {
            this.previewSkinWidget.setPreviewVisible(!hasBadActivePreview);
            if (!hasBadActivePreview && SkinManager.followMouseMode && !anyDropdownOpen) {
                float lookX = previewSkinWidget.getX() + previewSkinWidget.getWidth() / 2f - mouseX;
                float lookY = previewSkinWidget.getY() + previewSkinWidget.getHeight() / 2f - mouseY;
                float targetYaw = (float) Math.atan(lookX / 40.0F) * (180F / (float) Math.PI);
                float targetPitch = (float) Math.atan(lookY / 40.0F) * (180F / (float) Math.PI);
                targetPitch -= 50;
                float limit = getRotationXLimit();
                targetPitch = Math.clamp(targetPitch, -limit + 20, limit);

                float desiredYaw = isCapeMode() ? (180F - targetYaw) : -targetYaw;
                currentPitch = Mth.lerp(0.1f, currentPitch, targetPitch);
                currentYaw = Mth.lerp(0.1f, currentYaw, desiredYaw);

                setPreviewRotation(currentPitch, currentYaw);
            }
        }

        // Mask mouse coordinates passed to underlying widgets while a dropdown is open (except over its own
        // anchor button) or while hovering a side tab, preventing bleed-through highlights and tooltips.
        boolean maskUnderlyingPointer = pointerOverSideTab || (anyDropdownOpen && !pointerOverActiveAnchor);
        //? if >=26.4 {
        /*if (maskUnderlyingPointer) {
            gfx.extractWithoutMouse(() -> super.extractRenderState(gfx));
        } else {
            super.extractRenderState(gfx);
        }
        var guiTextured = GuiPipeline.TEXTURED;
        *///?} else {
        int bgMouseX = maskUnderlyingPointer ? -1 : mouseX;
        int bgMouseY = maskUnderlyingPointer ? -1 : mouseY;
        super.extractRenderState(gfx, bgMouseX, bgMouseY, partialTick);
        var guiTextured = RenderPipelines.GUI_TEXTURED;
        //?}

        gfx.centeredText(this.font, this.title, this.width / 2, 10, 0xFFFFFFFF);
        gfx.text(this.font, isCapeMode() ? "Search Capes:" : "Search Skins:", 12, 20, 0xFFFFFFFF);

        // Preview Rendering & Two-Line Skin/Cape Labels
        int previewCenterX = (this.width / 4) * 3 + 10;
        int previewCenterY = (this.height / 2) + 68;
        int buttonY = this.height - 26;

        if (this.previewSkinWidget != null) {
            if (hasBadActivePreview) {
                gfx.blit(guiTextured, ICON_BAD_FILE,
                        previewCenterX - 16, previewCenterY - 50, 0, 0, 32, 32, 32, 32);
            }

            // Resolve skin display name & color
            String skinDisplayName = "Default";
            int skinColor = 0xFFAAAAAA;
            if (tempSelectedSkin != null && tempSelectedSkin.name() != null) {
                skinDisplayName = stripPngExtension(tempSelectedSkin.name());
                skinColor = tempSelectedSkin.error() != null ? 0xFFFF5555 : 0xFFFFFFFF;
            } else if (SkinManager.currentSkinInfo != null && SkinManager.currentSkinInfo.name() != null) {
                skinDisplayName = stripPngExtension(SkinManager.currentSkinInfo.name());
                skinColor = 0xFFFFFFFF;
            }

            // Resolve cape display name & color
            String capeDisplayName = "Default";
            int capeColor = 0xFFAAAAAA;
            if (tempSelectedCape != null && tempSelectedCape.name() != null) {
                capeDisplayName = stripPngExtension(tempSelectedCape.name());
                capeColor = !tempSelectedCape.isValid() ? 0xFFFF5555 : 0xFFFFFFFF;
            } else if (CapeManager.isCapeHidden()) {
                capeDisplayName = "Hidden";
                capeColor = 0xFFFFBB00;
            } else {
                String activeCape = CapeManager.getActiveCapeName();
                if (activeCape != null && !activeCape.isBlank()) {
                    capeDisplayName = stripPngExtension(activeCape);
                    capeColor = 0xFFFFFFFF;
                }
            }

            // Position labels cleanly below the 3D preview's feet while preserving clearance above Model: Auto
            int lineSpacing = 11;
            int modelButtonTopY = this.modelDropdownButton != null ? this.modelDropdownButton.getY() : buttonY;
            int maxBottomY = modelButtonTopY - 7;
            int firstLineY = Math.min(previewCenterY + 16, maxBottomY - lineSpacing - this.font.lineHeight);
            int leftBound = getSideTabAnchorX() + TAB_WIDTH_ACTIVE + 5;
            int rightBound = this.width - 30;
            int halfSpan = Math.max(30, Math.min(previewCenterX - leftBound, rightBound - previewCenterX));
            int maxTextWidth = Math.max(60, halfSpan * 2);

            drawLabeledPreviewLine(gfx, "Skin: ", skinDisplayName, skinColor, previewCenterX, firstLineY, maxTextWidth);
            drawLabeledPreviewLine(gfx, "Cape: ", capeDisplayName, capeColor, previewCenterX, firstLineY + lineSpacing, maxTextWidth);
        }

        // Right-side folder tabs (drawn after list/preview, before dropdowns & notifications)
        renderSideTabs(gfx, mouseX, mouseY, !anyDropdownOpen && !listReordering);

        // --- DRAW ICON BUTTON ITEMS ---
        this.filterDropdown.renderAnchorIcon(gfx, this.filterButton);

        if (this.settingsButton != null) {
            gfx.blit(guiTextured, ICON_SETTINGS,
                    this.settingsButton.getX() + 2, this.settingsButton.getY() + 2,
                    0, 0, 16, 16, 16, 16);
        }

        if (this.modeButton != null) {
            Identifier modeIcon = SkinManager.followMouseMode ? ICON_MODE_FOLLOW : ICON_MODE_DRAG;
            gfx.blit(guiTextured, modeIcon,
                    modeButton.getX() + 2, modeButton.getY() + 2,
                    0, 0, 16, 16, 16, 16);
        }

        if (this.folderButton != null) {
            gfx.blit(guiTextured, ICON_FOLDER,
                    this.folderButton.getX() + 2, this.folderButton.getY() + 2,
                    0, 0, 16, 16, 16, 16);
        }

        if (this.downloadButton != null) {
            drawFetchButtonIcon(gfx, this.downloadButton.getX() + 2, this.downloadButton.getY() + 2,
                    this.downloadButton.isHovered() || this.downloadButton.isFocused());
        }

        if (this.loadoutsButton != null) {
            drawLoadoutsButtonIcon(gfx, this.loadoutsButton.getX() + 2, this.loadoutsButton.getY() + 2,
                    this.loadoutsButton.isHovered() || this.loadoutsButton.isFocused());
        }

        // Dropdowns — drawn last so they sit cleanly on top of the list, preview labels, side tabs, and other widgets
        this.modelDropdown.render(gfx, this.font, this.modelDropdownButton, this.width, mouseX, mouseY);
        this.filterDropdown.render(gfx, this.font, this.filterButton, this.width, mouseX, mouseY);

        drawNotification(gfx, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean doubleClick) {
        if (this.filterDropdown.isOpen()) {
            return this.filterDropdown.handleMouseClicked(this.filterButton, this.width, event.x(), event.y(), event.button());
        }

        if (this.modelDropdown.isOpen()) {
            return this.modelDropdown.handleMouseClicked(this.modelDropdownButton, this.width, event.x(), event.y(), event.button());
        }

        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            SkinSelectionList.ListMode clickedTab = getHoveredSideTab(event.x(), event.y());
            if (clickedTab != null) {
                switchMode(clickedTab);
                return true;
            }
            if (isOverCapeHideButton(event.x(), event.y())) {
                handleCapeHideToggle();
                return true;
            }
        }

        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.filterDropdown.isOpen() || this.modelDropdown.isOpen() || isPointerOverOpenDropdown(mouseX, mouseY)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseDragged(@NonNull MouseButtonEvent event, double dragX, double dragY) {
        if (this.filterDropdown.isOpen() || this.modelDropdown.isOpen()) {
            return true;
        }
        if (this.skinList != null && this.skinList.hasPendingDrag()) {
            return this.skinList.mouseDragged(event, dragX, dragY);
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(@NonNull MouseButtonEvent event) {
        if (this.skinList != null && this.skinList.hasPendingDrag()) {
            this.skinList.finishDragOnRelease();
            this.setDragging(false);
            this.skinList.setDragging(false);
            return true;
        }
        if (this.filterDropdown.isOpen() || this.modelDropdown.isOpen()) {
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public void onFilesDrop(List<Path> paths) {
        boolean capeMode = isCapeMode();
        int imported = 0;
        int skippedNonPng = 0;
        int renamed = 0;

        for (Path path : paths) {
            if (!path.toString().toLowerCase(Locale.ROOT).endsWith(".png")) {
                skippedNonPng++;
                continue;
            }

            SkinManager.UniqueTargetResult result = capeMode
                    ? CapeManager.resolveUniqueTarget(path.getFileName().toString())
                    : SkinManager.resolveUniqueTarget(path.getFileName().toString());
            Path target = result.path();
            if (result.wasRenamed()) {
                renamed++;
            }

            try {
                if (target.getParent() != null) {
                    Files.createDirectories(target.getParent());
                }
                Files.copy(path, target);
                imported++;
            } catch (IOException e) {
                LOGGER.error("Failed to import dropped {} file: {}", capeMode ? "cape" : "skin", path.getFileName(), e);
            }
        }

        this.skinList.refreshEntries(true);

        // Build status message
        StringBuilder message = new StringBuilder();
        int color = 0xFF55FF55; // green

        if (imported > 0) {
            String noun = capeMode
                    ? (imported == 1 ? " cape imported" : " capes imported")
                    : (imported == 1 ? " skin imported" : " skins imported");
            message.append(imported).append(noun);
            if (renamed > 0) {
                message.append(" (").append(renamed).append(" renamed to avoid conflict)");
            }
        }
        if (skippedNonPng > 0) {
            if (!message.isEmpty()) message.append(", ");
            message.append(skippedNonPng).append(" non-PNG file").append(skippedNonPng == 1 ? "" : "s").append(" skipped");
            color = imported > 0 ? 0xFFFFFF55 : 0xFFFF5555; // yellow if partial, red if nothing imported
        }
        if (imported == 0 && skippedNonPng == 0) {
            message.append("Failed to import dropped file(s)");
            color = 0xFFFF5555;
        }

        setStatusMessage(message.toString(), color);
    }

    private String getModeTooltipText() {
        return SkinManager.followMouseMode ? "Mode: Follow Mouse" : "Mode: Drag to Rotate";
    }

    private String getRealSkinVisionTooltipText() {
        return SkinManager.realSkinVision ? "Real Skin Vision: On" : "Real Skin Vision: Off";
    }

    public void setStatusMessage(String text, int color) {
        NotificationManager.showMenu(text, color);
    }

    private void drawNotification(GuiGraphicsExtractor gfx, int mouseX, int mouseY) {
        NotificationManager.renderInScreen(gfx, mouseX, mouseY);
    }

    @Override
    public boolean keyPressed(@NonNull KeyEvent event) {
        if (event.key() == InputConstants.KEY_ESCAPE) {
            if (this.filterDropdown.isOpen()) {
                this.filterDropdown.setOpen(false);
                return true;
            }
            if (this.modelDropdown.isOpen()) {
                this.modelDropdown.setOpen(false);
                return true;
            }
            if (this.skinList != null && this.skinList.hasPendingDrag()) {
                this.skinList.cancelDrag();
                return true;
            }
        }

        if (this.searchBox.isFocused()) {
            if (event.key() == InputConstants.KEY_ESCAPE) {
                this.onClose();
                return true;
            }
            return this.searchBox.keyPressed(event);
        }
        if (KeyInputHandler.openSkinsMenuKey.matches(event)) {
            this.onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(@NonNull CharacterEvent event) {
        if (this.searchBox.isFocused()) {
            return this.searchBox.charTyped(event);
        }
        return super.charTyped(event);
    }

    @Override
    public void onClose() {
        closeDropdowns();
        if (this.skinList != null) {
            this.skinList.cancelDrag();
        }
        NotificationManager.clearMenu();
        SkinManager.savedGrabRotationX = getWidgetRotationX();
        SkinManager.savedGrabRotationY = getWidgetRotationY();
        Objects.requireNonNull(this.minecraft).gui.setScreen(this.parent);
    }

    private final class RealSkinVisionButton extends Button {
        private RealSkinVisionButton(int x, int y, int width, int height, OnPress onPress) {
            super(x, y, width, height, Component.empty(), onPress, Button.DEFAULT_NARRATION);
        }

        @Override
        //? if >=26.4 {
        /*protected void extractContents(@NonNull GuiGraphicsExtractor gfx) {
        *///?} else {
        protected void extractContents(@NonNull GuiGraphicsExtractor gfx, int mouseX, int mouseY, float partialTick) {
        //?}
            boolean enabled = SkinManager.realSkinVision;
            boolean hovered = this.isHovered();
            if (enabled) {
                int x = this.getX();
                int y = this.getY();
                int w = this.getWidth();
                int h = this.getHeight();
                int bg = hovered ? 0xFF343B4B : 0xFF2D313B;
                int border = hovered ? 0xFFA2D2FF : 0xFF88C0FF;

                gfx.fill(x, y, x + w, y + h, bg);
                gfx.fill(x, y, x + w, y + 1, border);
                gfx.fill(x, y + h - 1, x + w, y + h, border);
                gfx.fill(x, y, x + 1, y + h, border);
                gfx.fill(x + w - 1, y, x + w, y + h, border);
                gfx.fill(x + 1, y + 1, x + w - 1, y + 2, 0x4488C0FF);
            } else {
                this.extractDefaultSprite(gfx);
            }

            drawRealSkinVisionIcon(gfx, this.getX() + 2, this.getY() + 2, enabled, hovered || this.isFocused());
        }

        @Override
        public void playDownSound(@NonNull SoundManager soundManager) {
            // Configured mod click sound is played directly in onPress
        }
    }
}
