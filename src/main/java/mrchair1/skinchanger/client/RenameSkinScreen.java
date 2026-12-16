package mrchair1.skinchanger.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.NonNull;

import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.BiConsumer;

import static mrchair1.skinchanger.MrChair1SSkinChanger.LOGGER;

/**
 * Centered popup modal for renaming local skin or cape PNG files.
 * Styled to match {@link FetchAssetScreen} and {@link LoadoutsScreen} with full input isolation.
 */
public class RenameSkinScreen extends Screen {
    private static final int MAX_PANEL_WIDTH = 248;
    private static final int PANEL_HEIGHT = 124;
    private static final int PAD_X = 14;
    private static final String INVALID_FILENAME_CHARS = "/\\:*?\"<>|";

    // Palette shared with FetchAssetScreen and LoadoutsScreen
    private static final int COLOR_BACKDROP = 0xC0101010;
    private static final int COLOR_PANEL_BG = 0xFF1F1F26;
    private static final int COLOR_PANEL_BORDER = 0xFF3D3D42;
    private static final int COLOR_ACCENT = 0xFF88C0FF;
    private static final int COLOR_LABEL = 0xFFCCCCD4;
    private static final int COLOR_HINT = 0xFF7E7E8A;
    private static final int COLOR_ERROR = 0xFFFF6666;

    private final Screen parent;
    private final PlayerSkinInfo skinInfo;
    private final BiConsumer<PlayerSkinInfo, PlayerSkinInfo> onSkinRenamed;
    private final PlayerCapeInfo capeInfo;
    private final BiConsumer<PlayerCapeInfo, PlayerCapeInfo> onCapeRenamed;

    // Preserved across window resizes (Screen.init re-runs on resize)
    private String draftName;
    private String errorText = null;

    private int panelX;
    private int panelY;
    private int panelW;
    private int innerW;

    private EditBox nameBox;

    public RenameSkinScreen(Screen parent, PlayerSkinInfo skinInfo, BiConsumer<PlayerSkinInfo, PlayerSkinInfo> onRenamed) {
        super(Component.literal("Rename Skin"));
        this.parent = parent;
        this.skinInfo = skinInfo;
        this.onSkinRenamed = onRenamed;
        this.capeInfo = null;
        this.onCapeRenamed = null;
        this.draftName = stripPngExtension(skinInfo != null ? skinInfo.name() : "");
    }

    public RenameSkinScreen(Screen parent, PlayerCapeInfo capeInfo, BiConsumer<PlayerCapeInfo, PlayerCapeInfo> onRenamed) {
        super(Component.literal("Rename Cape"));
        this.parent = parent;
        this.skinInfo = null;
        this.onSkinRenamed = null;
        this.capeInfo = capeInfo;
        this.onCapeRenamed = onRenamed;
        this.draftName = stripPngExtension(capeInfo != null ? capeInfo.name() : "");
    }

    private boolean isCapeMode() {
        return this.capeInfo != null;
    }

    private static String stripPngExtension(String name) {
        if (name == null) {
            return "";
        }
        return name.toLowerCase(Locale.ROOT).endsWith(".png")
                ? name.substring(0, name.length() - 4)
                : name;
    }

    private static boolean hasInvalidFilenameCharacters(String baseName) {
        if (baseName.equals(".") || baseName.equals("..") || baseName.endsWith(".")) {
            return true;
        }
        for (int i = 0; i < baseName.length(); i++) {
            char c = baseName.charAt(i);
            if (c < 0x20 || c == 0x7F || INVALID_FILENAME_CHARS.indexOf(c) >= 0) {
                return true;
            }
        }
        return false;
    }

    private boolean isInsidePanel(double mouseX, double mouseY) {
        return mouseX >= this.panelX && mouseX <= this.panelX + this.panelW
                && mouseY >= this.panelY && mouseY <= this.panelY + PANEL_HEIGHT;
    }

    @Override
    protected void init() {
        this.panelW = Math.min(MAX_PANEL_WIDTH, Math.max(200, this.width - 24));
        this.panelX = (this.width - this.panelW) / 2;
        this.panelY = (this.height - PANEL_HEIGHT) / 2;
        this.innerW = this.panelW - PAD_X * 2;

        int fieldX = this.panelX + PAD_X;

        this.nameBox = new EditBox(this.font, fieldX, this.panelY + 40, this.innerW, 20, Component.literal("New name"));
        this.nameBox.setMaxLength(50);
        this.nameBox.setHint(Component.literal(isCapeMode() ? "Enter cape name..." : "Enter skin name..."));
        this.nameBox.setValue(this.draftName);
        this.nameBox.setResponder(text -> {
            this.draftName = text;
            this.errorText = null;
        });
        this.addRenderableWidget(this.nameBox);
        this.setInitialFocus(this.nameBox);

        int btnGap = 8;
        int btnWidth = (this.innerW - btnGap) / 2;
        int btnY = this.panelY + PANEL_HEIGHT - 28;

        this.addRenderableWidget(Button.builder(Component.literal("Cancel"), _ -> this.onClose())
                .bounds(fieldX, btnY, btnWidth, 20)
                .build());

        this.addRenderableWidget(Button.builder(Component.literal("Rename"), _ -> doRename())
                .bounds(fieldX + btnWidth + btnGap, btnY, btnWidth, 20)
                .build());
    }

    private void doRename() {
        String rawInput = this.nameBox != null ? this.nameBox.getValue().trim() : this.draftName.trim();
        String baseName = stripPngExtension(rawInput).trim();

        if (baseName.isEmpty()) {
            this.errorText = "Please enter a name.";
            if (this.nameBox != null) {
                this.setFocused(this.nameBox);
            }
            return;
        }

        if (hasInvalidFilenameCharacters(baseName)) {
            this.errorText = "Name contains invalid filename characters.";
            if (this.nameBox != null) {
                this.setFocused(this.nameBox);
            }
            return;
        }

        String newFileName = baseName + ".png";
        String currentFileName = isCapeMode() ? capeInfo.name() : skinInfo.name();
        if (newFileName.equals(currentFileName)) {
            this.onClose();
            return;
        }

        if (isCapeMode()) {
            doRenameCape(newFileName);
        } else {
            doRenameSkin(newFileName);
        }
    }

    private void doRenameSkin(String newFileName) {
        File oldFile = new File(SkinManager.getSkinsFolder(), skinInfo.name());
        File newFile = new File(SkinManager.getSkinsFolder(), newFileName);

        if (newFile.exists() && !skinInfo.name().equalsIgnoreCase(newFileName)) {
            this.errorText = "A skin with that name already exists.";
            return;
        }

        if (oldFile.renameTo(newFile)) {
            SkinManager.invalidateCache(skinInfo);
            LoadoutManager.onSkinRenamed(skinInfo.name(), newFileName);
            PlayerSkinInfo newInfo = new PlayerSkinInfo(newFileName, skinInfo.model(), skinInfo.error());

            if (onSkinRenamed != null) onSkinRenamed.accept(skinInfo, newInfo);

            if (this.parent instanceof SkinSelectionScreen screen) {
                screen.setStatusMessage("Renamed to " + newFileName, 0xFF55FF55);
            }
            this.onClose();
        } else {
            LOGGER.error("Failed to rename skin file: ".concat(skinInfo.name()));
            this.errorText = "Failed to rename skin.";
        }
    }

    private void doRenameCape(String newFileName) {
        File newFile = new File(CapeManager.getCapesFolder(), newFileName);
        if (newFile.exists() && !capeInfo.name().equalsIgnoreCase(newFileName)) {
            this.errorText = "A cape with that name already exists.";
            return;
        }

        if (CapeManager.renameCape(capeInfo.name(), newFileName)) {
            PlayerCapeInfo newInfo = new PlayerCapeInfo(newFileName, capeInfo.width(), capeInfo.height(), capeInfo.error());
            if (onCapeRenamed != null) onCapeRenamed.accept(capeInfo, newInfo);

            if (this.parent instanceof SkinSelectionScreen screen) {
                screen.setStatusMessage("Renamed to " + newFileName, 0xFF55FF55);
            }
            this.onClose();
        } else {
            this.errorText = "Failed to rename cape.";
        }
    }

    @Override
    //? if >=26.4 {
    /*public void extractRenderState(@NonNull GuiGraphicsExtractor gfx) {
    *///?} else {
    public void extractRenderState(@NonNull GuiGraphicsExtractor gfx, int mouseX, int mouseY, float partialTick) {
    //?}
        // Dimmed backdrop (matches FetchAssetScreen & LoadoutsScreen)
        gfx.fill(0, 0, this.width, this.height, COLOR_BACKDROP);

        int px = this.panelX;
        int py = this.panelY;

        // Drop shadow + framed dark panel
        gfx.fill(px + 3, py + 3, px + this.panelW + 3, py + PANEL_HEIGHT + 3, 0x66000000);
        gfx.fill(px, py, px + this.panelW, py + PANEL_HEIGHT, COLOR_PANEL_BG);
        gfx.fill(px, py, px + this.panelW, py + 1, COLOR_PANEL_BORDER);
        gfx.fill(px, py + PANEL_HEIGHT - 1, px + this.panelW, py + PANEL_HEIGHT, COLOR_PANEL_BORDER);
        gfx.fill(px, py, px + 1, py + PANEL_HEIGHT, COLOR_PANEL_BORDER);
        gfx.fill(px + this.panelW - 1, py, px + this.panelW, py + PANEL_HEIGHT, COLOR_PANEL_BORDER);

        // Top accent stripe
        gfx.fill(px + 1, py + 1, px + this.panelW - 1, py + 3, COLOR_ACCENT);

        // Centered header title
        gfx.centeredText(this.font, this.title, px + this.panelW / 2, py + 10, 0xFFFFFFFF);

        // Field label
        int fieldX = px + PAD_X;
        gfx.text(this.font, "New name:", fieldX, py + 28, COLOR_LABEL);

        // Inline validation error or subtle hint (wrapped safely to 2 lines within panel width)
        String displayStatus = this.errorText != null
                ? this.errorText
                : "Press Enter to rename, Esc to cancel";
        int displayColor = this.errorText != null ? COLOR_ERROR : COLOR_HINT;
        List<FormattedCharSequence> lines = this.font.split(Component.literal(displayStatus), this.innerW);
        int maxLines = Math.min(2, lines.size());
        int statusStartY = maxLines == 1 ? (py + 73) : (py + 68);
        for (int i = 0; i < maxLines; i++) {
            gfx.text(this.font, lines.get(i), fieldX, statusStartY + i * 10, displayColor);
        }

        //? if >=26.4 {
        /*super.extractRenderState(gfx);
        *///?} else {
        super.extractRenderState(gfx, mouseX, mouseY, partialTick);
        //?}
    }

    @Override
    public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean doubleClick) {
        if (!isInsidePanel(event.x(), event.y())) {
            this.onClose();
            return true;
        }
        super.mouseClicked(event, doubleClick);
        return true;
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
            doRename();
            return true;
        }
        super.keyPressed(event);
        return true;
    }

    @Override
    public boolean charTyped(@NonNull CharacterEvent event) {
        super.charTyped(event);
        return true;
    }

    @Override
    public void onClose() {
        Objects.requireNonNull(this.minecraft).gui.setScreen(this.parent);
    }
}