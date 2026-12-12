package mrchair1.skinchanger.client;

import mrchair1.skinchanger.MrChair1SSkinChanger;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.fabricmc.loader.api.metadata.Person;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.NonNull;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Centered About & Links modal popup opened from {@link SettingsScreen}.
 * Matches the visual palette, framing, and input isolation of {@link FetchAssetScreen},
 * {@link RenameSkinScreen}, and {@link LoadoutsScreen}.
 */
public class AboutModalScreen extends Screen {
    public static final String MODRINTH_URL = "https://modrinth.com/mod/mrchair1s-skin-changer";
    public static final String CURSEFORGE_URL = "https://www.curseforge.com/minecraft/mc-mods/mrchair1s-skin-changer";
    public static final String YOUTUBE_URL = "https://www.youtube.com/@MrChair1";
    // Placeholder Ko-fi link — update with your exact Ko-fi URL
    public static final String KOFI_URL = "https://ko-fi.com/mrchair1";

    private static final int MAX_PANEL_WIDTH = 286;
    private static final int MIN_PANEL_WIDTH = 228;
    private static final int PAD_X = 14;
    private static final int LINK_GAP_X = 8;
    private static final int LINK_GAP_Y = 6;
    private static final int LINK_BTN_HEIGHT = 21;
    private static final int MIN_TIP_BOX_HEIGHT = 42;

    // Palette matching FetchAssetScreen, RenameSkinScreen, LoadoutsScreen, and SettingsScreen
    private static final int COLOR_BACKDROP = 0xC0101010;
    private static final int COLOR_PANEL_BG = 0xFF1F1F26;
    private static final int COLOR_PANEL_BORDER = 0xFF3D3D42;
    private static final int COLOR_DIVIDER = 0xFF31313B;
    private static final int COLOR_ACCENT = 0xFF88C0FF;
    private static final int COLOR_TEXT = 0xFFE8E8EC;
    private static final int COLOR_SUBTEXT = 0xFF9E9EA8;
    private static final int COLOR_MUTED = 0xFF7E7E8A;
    private static final int COLOR_CARD_BG = 0xFF262630;
    private static final int COLOR_CARD_HOVER = 0xFF30303C;
    private static final int COLOR_CARD_BORDER = 0xFF3A3A44;
    private static final int COLOR_CARD_BORDER_HOVER = 0xFF555764;
    private static final int COLOR_TIP_BG = 0xFF181820;
    private static final int COLOR_TIP_BORDER = 0xFF31313B;
    private static final int COLOR_TIP_BORDER_HOVER = 0xFF4B4E5E;

    // Subtle left accent strip tones for the 2x2 link buttons
    private static final int COLOR_MODRINTH = 0xFF1BD96A;
    private static final int COLOR_MODRINTH_HOVER = 0xFF45EC89;
    private static final int COLOR_CURSEFORGE = 0xFFF16436;
    private static final int COLOR_CURSEFORGE_HOVER = 0xFFFF855C;
    private static final int COLOR_YOUTUBE = 0xFFE03E3E;
    private static final int COLOR_YOUTUBE_HOVER = 0xFFFF6161;
    private static final int COLOR_KOFI = 0xFFFF5E5B;
    private static final int COLOR_KOFI_HOVER = 0xFFFF8380;

    private static final String[] TIPS = {
            "Type /msc help in chat to see all available client-side commands.",
            "Drag any skin or cape by its :: handle to reorder your list.",
            "You can save a previewed skin & cape combo to a Loadout without equipping it first.",
            "Bind extra shortcuts like Random Skin, Toggle Cape, or Cycle Loadout in Minecraft's Controls menu.",
            "Use the Eye button or keybind to toggle Real Skin Vision and see players' real Mojang skins.",
            "Run /msc fetch skin <username> or paste a PNG URL in the Fetch popup to download skins quickly.",
            "Turn on Double-Click to Apply in Settings to equip skins and capes with a quick double-click.",
            "The Model dropdown (Auto / Wide / Slim) adjusts the arm width of whichever skin you have selected.",
            "Use /msc loadout next or bind Cycle Loadout to rotate through your saved outfits with one key.",
            "Renaming a skin or cape automatically updates any Loadout slots that reference it.",
            "Enable \"Real Vision: Include Self\" in Settings if you want Real Skin Vision to affect your own player too.",
            "Jump straight to a screen from chat with /msc open loadouts, /msc open fetch, or /msc open settings."
    };

    private static int lastTipIndex = -1;

    private final Screen parent;
    private final String modName;
    private final String modVersion;
    private final String authorName;
    private final String mcVersion;
    private final String fabricLoaderVersion;
    private final String statsLine;

    private String currentTip;
    private List<FormattedCharSequence> wrappedTipLines = List.of();

    // Layout geometry computed in init()
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private int innerW;
    private int tipBoxX;
    private int tipBoxY;
    private int tipBoxW;
    private int tipBoxH;

    public AboutModalScreen(Screen parent) {
        super(Component.literal("About"));
        this.parent = parent;

        ModMetadata metadata = FabricLoader.getInstance()
                .getModContainer(MrChair1SSkinChanger.MOD_ID)
                .map(container -> container.getMetadata())
                .orElse(null);

        this.modName = metadata != null && metadata.getName() != null && !metadata.getName().isBlank()
                ? metadata.getName()
                : "MrChair1's Skin Changer";
        this.modVersion = metadata != null
                ? metadata.getVersion().getFriendlyString()
                : "dev";
        this.authorName = resolveAuthor(metadata);
        this.mcVersion = SharedConstants.getCurrentVersion() != null
                ? SharedConstants.getCurrentVersion().name()
                : "unknown";
        this.fabricLoaderVersion = FabricLoader.getInstance()
                .getModContainer("fabricloader")
                .map(c -> c.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");

        // Compute library counts once on modal open (never per frame)
        this.statsLine = computeLibraryStatsLine();
        this.currentTip = pickRandomTip();
    }

    private static String resolveAuthor(ModMetadata metadata) {
        if (metadata == null || metadata.getAuthors().isEmpty()) {
            return "MrChair1";
        }
        StringBuilder sb = new StringBuilder();
        for (Person person : metadata.getAuthors()) {
            if (person == null || person.getName() == null || person.getName().isBlank()) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append(", ");
            }
            sb.append(person.getName());
        }
        return sb.isEmpty() ? "MrChair1" : sb.toString();
    }

    private static String computeLibraryStatsLine() {
        int skinCount = 0;
        try {
            skinCount = SkinManager.getValidSkins().size();
        } catch (Exception ignored) {
        }

        int capeCount = 0;
        try {
            for (PlayerCapeInfo cape : CapeManager.listCapes()) {
                if (cape != null && cape.isValid()) {
                    capeCount++;
                }
            }
        } catch (Exception ignored) {
        }

        int populatedLoadouts = 0;
        try {
            LoadoutManager.init();
            for (int i = 0; i < LoadoutManager.SLOT_COUNT; i++) {
                if (LoadoutManager.getSlot(i).populated()) {
                    populatedLoadouts++;
                }
            }
        } catch (Exception ignored) {
        }

        String skinsLabel = skinCount == 1 ? "1 Skin" : (skinCount + " Skins");
        String capesLabel = capeCount == 1 ? "1 Cape" : (capeCount + " Capes");
        return skinsLabel + "  •  " + capesLabel + "  •  " + populatedLoadouts + "/" + LoadoutManager.SLOT_COUNT + " Loadouts";
    }

    private static String pickRandomTip() {
        int count = TIPS.length;
        if (count <= 1) {
            lastTipIndex = 0;
            return TIPS[0];
        }
        int next;
        if (lastTipIndex < 0 || lastTipIndex >= count) {
            next = ThreadLocalRandom.current().nextInt(count);
        } else {
            next = ThreadLocalRandom.current().nextInt(count - 1);
            if (next >= lastTipIndex) {
                next++;
            }
        }
        lastTipIndex = next;
        return TIPS[next];
    }

    private void wrapCurrentTip() {
        if (this.font == null || this.tipBoxW <= 16) {
            this.wrappedTipLines = List.of();
            return;
        }
        Component styledTip = Component.literal("Tip: ")
                .withStyle(style -> style.withColor(COLOR_ACCENT))
                .append(Component.literal(this.currentTip).withStyle(style -> style.withColor(0xFFD2D2DC)));
        this.wrappedTipLines = this.font.split(styledTip, this.tipBoxW - 14);
    }

    private void cycleTip() {
        this.currentTip = pickRandomTip();
        wrapCurrentTip();
        SkinManager.playClickSound();
    }

    private void copyDebugInfo() {
        String debugString = this.modName + " v" + this.modVersion
                + " | MC " + this.mcVersion
                + " | Fabric " + this.fabricLoaderVersion;
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.keyboardHandler != null) {
            mc.keyboardHandler.setClipboard(debugString);
        }
        NotificationManager.showMenu("Copied mod info", NotificationManager.COLOR_SUCCESS);
    }

    private void openExternalLink(String url) {
        NotificationManager.clearMenu();
        ConfirmLinkScreen.confirmLinkNow(this, url);
    }

    private boolean isInsidePanel(double mouseX, double mouseY) {
        return mouseX >= this.panelX && mouseX <= this.panelX + this.panelW
                && mouseY >= this.panelY && mouseY <= this.panelY + this.panelH;
    }

    private boolean isInsideTipBox(double mouseX, double mouseY) {
        return mouseX >= this.tipBoxX && mouseX <= this.tipBoxX + this.tipBoxW
                && mouseY >= this.tipBoxY && mouseY <= this.tipBoxY + this.tipBoxH;
    }

    @Override
    protected void init() {
        boolean compact = this.height < 210;
        this.panelW = Math.min(MAX_PANEL_WIDTH, Math.max(MIN_PANEL_WIDTH, this.width - 24));
        this.innerW = this.panelW - PAD_X * 2;
        this.tipBoxW = this.innerW;
        wrapCurrentTip();

        int linkH = compact ? 18 : LINK_BTN_HEIGHT;
        int linkGapY = compact ? 4 : LINK_GAP_Y;
        int neededTipHeight = this.wrappedTipLines.size() * 10 + 12;
        this.tipBoxH = compact
                ? Math.max(30, Math.min(36, neededTipHeight))
                : Math.max(MIN_TIP_BOX_HEIGHT, Math.min(54, neededTipHeight));

        int linksTopOffset = compact ? 54 : 58;
        int linksTotalHeight = linkH * 2 + linkGapY;
        int tipTopOffset = linksTopOffset + linksTotalHeight + (compact ? 6 : 8);
        int closeBtnTopOffset = tipTopOffset + this.tipBoxH + (compact ? 6 : 10);
        this.panelH = closeBtnTopOffset + 20 + (compact ? 6 : 10);

        this.panelX = (this.width - this.panelW) / 2;
        this.panelY = Math.max(4, (this.height - this.panelH) / 2);

        this.tipBoxX = this.panelX + PAD_X;
        this.tipBoxY = this.panelY + tipTopOffset;

        // Compact Copy Info button aligned top-right inside header
        int copyBtnW = 58;
        int copyBtnH = 16;
        int copyBtnX = this.panelX + this.panelW - PAD_X - copyBtnW;
        int copyBtnY = this.panelY + 9;
        this.addRenderableWidget(new CompactActionButton(
                this.font,
                copyBtnX,
                copyBtnY,
                copyBtnW,
                copyBtnH,
                "Copy Info",
                this::copyDebugInfo
        ));

        // 2x2 External Link Grid (Row 1: Modrinth | CurseForge, Row 2: YouTube | Ko-fi)
        int linkW = (this.innerW - LINK_GAP_X) / 2;
        int col0X = this.panelX + PAD_X;
        int col1X = col0X + linkW + LINK_GAP_X;
        int row0Y = this.panelY + linksTopOffset;
        int row1Y = row0Y + linkH + linkGapY;

        this.addRenderableWidget(new LinkCardButton(
                this.font, col0X, row0Y, linkW, linkH,
                "Modrinth", COLOR_MODRINTH, COLOR_MODRINTH_HOVER,
                () -> openExternalLink(MODRINTH_URL)
        ));
        this.addRenderableWidget(new LinkCardButton(
                this.font, col1X, row0Y, linkW, linkH,
                "CurseForge", COLOR_CURSEFORGE, COLOR_CURSEFORGE_HOVER,
                () -> openExternalLink(CURSEFORGE_URL)
        ));
        this.addRenderableWidget(new LinkCardButton(
                this.font, col0X, row1Y, linkW, linkH,
                "YouTube", COLOR_YOUTUBE, COLOR_YOUTUBE_HOVER,
                () -> openExternalLink(YOUTUBE_URL)
        ));
        this.addRenderableWidget(new LinkCardButton(
                this.font, col1X, row1Y, linkW, linkH,
                "Ko-fi", COLOR_KOFI, COLOR_KOFI_HOVER,
                () -> openExternalLink(KOFI_URL)
        ));

        // Bottom Close button
        int closeW = Math.min(110, this.innerW);
        int closeX = this.panelX + (this.panelW - closeW) / 2;
        int closeY = this.panelY + closeBtnTopOffset;
        this.addRenderableWidget(Button.builder(Component.literal("Close"), _ -> this.onClose())
                .bounds(closeX, closeY, closeW, 20)
                .build());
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

    private static void drawBorder(GuiGraphicsExtractor gfx, int x, int y, int w, int h, int color) {
        gfx.fill(x, y, x + w, y + 1, color);
        gfx.fill(x, y + h - 1, x + w, y + h, color);
        gfx.fill(x, y, x + 1, y + h, color);
        gfx.fill(x + w - 1, y, x + w, y + h, color);
    }

    private static void drawExternalLinkArrow(GuiGraphicsExtractor gfx, int x, int y, int color) {
        // Crisp 5x5 top-right arrow (↗)
        gfx.fill(x + 1, y, x + 5, y + 1, color);
        gfx.fill(x + 4, y, x + 5, y + 4, color);
        gfx.fill(x + 2, y + 2, x + 3, y + 3, color);
        gfx.fill(x + 3, y + 1, x + 4, y + 2, color);
        gfx.fill(x + 1, y + 3, x + 2, y + 4, color);
        gfx.fill(x, y + 4, x + 1, y + 5, color);
    }

    @Override
    public void extractRenderState(@NonNull GuiGraphicsExtractor gfx, int mouseX, int mouseY, float partialTick) {
        // Dimmed backdrop (matches FetchAssetScreen / RenameSkinScreen / LoadoutsScreen)
        gfx.fill(0, 0, this.width, this.height, COLOR_BACKDROP);

        // Subtle drop shadow + framed dark panel
        gfx.fill(this.panelX + 3, this.panelY + 3, this.panelX + this.panelW + 3, this.panelY + this.panelH + 3, 0x66000000);
        gfx.fill(this.panelX, this.panelY, this.panelX + this.panelW, this.panelY + this.panelH, COLOR_PANEL_BG);
        drawBorder(gfx, this.panelX, this.panelY, this.panelW, this.panelH, COLOR_PANEL_BORDER);

        // Top signature accent stripe
        gfx.fill(this.panelX + 1, this.panelY + 1, this.panelX + this.panelW - 1, this.panelY + 3, COLOR_ACCENT);

        // Header text (mod name, version/author/runtime metadata, and library summary)
        int textX = this.panelX + PAD_X;
        int titleMaxW = this.innerW - 64;
        gfx.text(this.font, ellipsize(this.modName, titleMaxW), textX, this.panelY + 12, 0xFFFFFFFF);

        String metaLine = "v" + this.modVersion + " • by " + this.authorName + " • MC " + this.mcVersion + " • Fabric";
        gfx.text(this.font, ellipsize(metaLine, this.innerW), textX, this.panelY + 26, COLOR_SUBTEXT);

        gfx.text(this.font, ellipsize(this.statsLine, this.innerW), textX, this.panelY + 38, COLOR_MUTED);

        // Header divider
        gfx.fill(textX, this.panelY + 51, this.panelX + this.panelW - PAD_X, this.panelY + 52, COLOR_DIVIDER);

        // Rotating Tip inset box (clickable to cycle to another tip)
        boolean hoveringTip = isInsideTipBox(mouseX, mouseY);
        gfx.fill(this.tipBoxX, this.tipBoxY, this.tipBoxX + this.tipBoxW, this.tipBoxY + this.tipBoxH, COLOR_TIP_BG);
        drawBorder(
                gfx,
                this.tipBoxX,
                this.tipBoxY,
                this.tipBoxW,
                this.tipBoxH,
                hoveringTip ? COLOR_TIP_BORDER_HOVER : COLOR_TIP_BORDER
        );

        int maxVisibleLines = Math.max(1, (this.tipBoxH - 8) / 10);
        int lineCount = Math.min(maxVisibleLines, this.wrappedTipLines.size());
        int totalTextH = lineCount * 10 - 2;
        int tipTextStartY = this.tipBoxY + Math.max(4, (this.tipBoxH - totalTextH) / 2);
        for (int i = 0; i < lineCount; i++) {
            gfx.text(this.font, this.wrappedTipLines.get(i), this.tipBoxX + 7, tipTextStartY + i * 10, COLOR_TEXT);
        }

        if (hoveringTip) {
            gfx.setTooltipForNextFrame(this.font, Component.literal("Click for another tip"), mouseX, mouseY);
        }

        super.extractRenderState(gfx, mouseX, mouseY, partialTick);

        NotificationManager.renderInScreen(gfx, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0 && !isInsidePanel(event.x(), event.y())) {
            this.onClose();
            return true;
        }
        if (event.button() == 0 && isInsideTipBox(event.x(), event.y())) {
            cycleTip();
            return true;
        }
        super.mouseClicked(event, doubleClick);
        return true;
    }

    @Override
    public boolean mouseDragged(@NonNull MouseButtonEvent event, double dragX, double dragY) {
        super.mouseDragged(event, dragX, dragY);
        return true;
    }

    @Override
    public boolean mouseReleased(@NonNull MouseButtonEvent event) {
        super.mouseReleased(event);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return true;
    }

    @Override
    public boolean keyPressed(@NonNull KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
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
        NotificationManager.clearMenu();
        Objects.requireNonNull(this.minecraft).gui.setScreen(this.parent);
    }

    private static final class CompactActionButton extends Button {
        private final Font font;
        private final String label;

        private CompactActionButton(Font font, int x, int y, int width, int height, String label, Runnable onPress) {
            super(x, y, width, height, Component.literal(label), _ -> onPress.run(), Button.DEFAULT_NARRATION);
            this.font = font;
            this.label = label;
        }

        @Override
        protected void extractContents(@NonNull GuiGraphicsExtractor gfx, int mouseX, int mouseY, float partialTick) {
            int x = this.getX();
            int y = this.getY();
            int w = this.getWidth();
            int h = this.getHeight();
            boolean hovered = this.isHovered();

            gfx.fill(x, y, x + w, y + h, hovered ? COLOR_CARD_HOVER : COLOR_CARD_BG);
            drawBorder(gfx, x, y, w, h, hovered ? COLOR_ACCENT : COLOR_CARD_BORDER);
            gfx.centeredText(
                    this.font,
                    this.label,
                    x + w / 2,
                    y + (h - 8) / 2,
                    hovered ? COLOR_ACCENT : COLOR_TEXT
            );
        }
    }

    private static final class LinkCardButton extends Button {
        private final Font font;
        private final String label;
        private final int accentColor;
        private final int accentHoverColor;

        private LinkCardButton(
                Font font,
                int x,
                int y,
                int width,
                int height,
                String label,
                int accentColor,
                int accentHoverColor,
                Runnable onPress
        ) {
            super(x, y, width, height, Component.literal(label), _ -> onPress.run(), Button.DEFAULT_NARRATION);
            this.font = font;
            this.label = label;
            this.accentColor = accentColor;
            this.accentHoverColor = accentHoverColor;
        }

        @Override
        protected void extractContents(@NonNull GuiGraphicsExtractor gfx, int mouseX, int mouseY, float partialTick) {
            int x = this.getX();
            int y = this.getY();
            int w = this.getWidth();
            int h = this.getHeight();
            boolean hovered = this.isHovered();
            boolean focused = this.isFocused();

            gfx.fill(x, y, x + w, y + h, hovered ? COLOR_CARD_HOVER : COLOR_CARD_BG);
            drawBorder(gfx, x, y, w, h, (hovered || focused) ? COLOR_CARD_BORDER_HOVER : COLOR_CARD_BORDER);

            // Subtle 3px left brand accent strip (matching SettingsScreen row aesthetics)
            gfx.fill(x + 1, y + 1, x + 4, y + h - 1, hovered ? this.accentHoverColor : this.accentColor);

            gfx.text(
                    this.font,
                    this.label,
                    x + 10,
                    y + (h - 8) / 2,
                    hovered ? 0xFFFFFFFF : COLOR_TEXT
            );

            int arrowColor = hovered ? this.accentHoverColor : COLOR_MUTED;
            drawExternalLinkArrow(gfx, x + w - 11, y + (h - 5) / 2, arrowColor);
        }
    }
}
