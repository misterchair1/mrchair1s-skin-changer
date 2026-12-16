package mrchair1.skinchanger.client;

import com.mojang.blaze3d.platform.InputConstants;
import mrchair1.skinchanger.MrChair1SSkinChanger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.input.MouseButtonEvent;
//? if >=26.4 {
/*import net.minecraft.client.gui.GuiPipeline;
*///?} else {
import net.minecraft.client.renderer.RenderPipelines;
//?}
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.PlayerModelType;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import static mrchair1.skinchanger.MrChair1SSkinChanger.LOGGER;

public class SkinSelectionList extends ObjectSelectionList<SkinSelectionList.SkinEntry> {
    public enum ListMode {
        SKINS,
        CAPES
    }

    private static final double DRAG_THRESHOLD_PX = 5.0;
    private static final int AUTO_SCROLL_EDGE_PX = 24;
    private static final double AUTO_SCROLL_MAX_PX_PER_SEC = 220.0;
    private static final long DOUBLE_CLICK_WINDOW_MS = 300L;

    // Store all entries matching current mode/model filter/sort for search filtering
    private final List<SkinEntry> allEntries = new ArrayList<>();
    private final Consumer<PlayerSkinInfo> onSkinClicked;
    private final Consumer<PlayerCapeInfo> onCapeClicked;
    private final Consumer<PlayerSkinInfo> onSkinDoubleClicked;
    private final Consumer<PlayerCapeInfo> onCapeDoubleClicked;
    private ListMode mode;
    private String activeSearchQuery = "";
    private boolean hoverBlocked = false;

    // Double-click tracking (only populated for valid row body left-clicks, cleared on drag/button/mode changes)
    private String lastClickFileName = null;
    private ListMode lastClickMode = null;
    private long lastClickTimeMs = 0L;

    // Drag-and-drop state
    private SkinEntry dragCandidate = null;
    private double dragStartX = 0;
    private double dragStartY = 0;
    private double dragMouseX = 0;
    private double dragMouseY = 0;
    private boolean dragging = false;
    private int dropTargetIndex = -1;
    private long lastAutoScrollTimeMs = 0L;

    private static final Identifier ICON_BAD_FILE = MrChair1SSkinChanger.id("textures/gui/icon_bad_file.png");
    private static final Identifier ICON_RENAME = MrChair1SSkinChanger.id("textures/gui/icon_rename.png");

    private static final int SCROLLBAR_LEFT_PADDING = 2;
    private static final int ROW_LEFT_GAP = 4;
    private static final int ROW_RIGHT_PADDING = 4;

    private static final int DELETE_BTN_OFFSET_X = 11;
    private static final int RENAME_BTN_OFFSET_X = 25; // sits left of the delete button
    private static final int BADGE_RIGHT_OFFSET = 32;  // sits left of the rename button

    public SkinSelectionList(
            Minecraft minecraft,
            int width,
            int top,
            int bottom,
            int itemHeight,
            ListMode initialMode,
            Consumer<PlayerSkinInfo> onSkinClicked,
            Consumer<PlayerCapeInfo> onCapeClicked,
            Consumer<PlayerSkinInfo> onSkinDoubleClicked,
            Consumer<PlayerCapeInfo> onCapeDoubleClicked
    ) {
        super(minecraft, width, bottom - top, top, itemHeight);
        this.mode = initialMode != null ? initialMode : ListMode.SKINS;
        this.onSkinClicked = onSkinClicked;
        this.onCapeClicked = onCapeClicked;
        this.onSkinDoubleClicked = onSkinDoubleClicked;
        this.onCapeDoubleClicked = onCapeDoubleClicked;
        refreshEntries(false);
    }

    private void clearDoubleClickTracking() {
        this.lastClickFileName = null;
        this.lastClickMode = null;
        this.lastClickTimeMs = 0L;
    }

    public ListMode getMode() {
        return this.mode;
    }

    public void setMode(ListMode newMode, String searchQuery) {
        cancelDrag();
        clearDoubleClickTracking();
        this.mode = newMode != null ? newMode : ListMode.SKINS;
        this.activeSearchQuery = searchQuery != null ? searchQuery : "";
        refreshEntries(false);
    }

    public void setHoverBlocked(boolean hoverBlocked) {
        this.hoverBlocked = hoverBlocked;
    }

    @Override
    protected @Nullable SkinEntry getHovered() {
        if (this.hoverBlocked || this.dragging) {
            return null;
        }
        return super.getHovered();
    }

    public boolean isReorderingDrag() {
        return dragging;
    }

    public boolean hasPendingDrag() {
        return dragCandidate != null;
    }

    public void cancelDrag() {
        this.dragCandidate = null;
        this.dragging = false;
        this.dropTargetIndex = -1;
        this.lastAutoScrollTimeMs = 0L;
    }

    /**
     * Drag-reordering is only allowed in Custom order when no search query (or active skin model filter
     * in Skins mode) is hiding entries, and at least two entries exist.
     * When Reverse is active in Custom order, dragging remains enabled and maps back to canonical order.
     */
    public boolean canDragReorder() {
        if (SkinManager.sortMode != SkinManager.SkinSortMode.CUSTOM) {
            return false;
        }
        if (activeSearchQuery != null && !activeSearchQuery.isBlank()) {
            return false;
        }
        if (this.mode == ListMode.SKINS && (SkinManager.wideOnly || SkinManager.slimOnly)) {
            return false;
        }
        return this.children().size() > 1;
    }

    public void refreshSkins() {
        refreshEntries(false);
    }

    public void refreshSkins(boolean preserveScroll) {
        refreshEntries(preserveScroll);
    }

    public void refreshEntries(boolean preserveScroll) {
        cancelDrag();
        clearDoubleClickTracking();
        double prevScroll = this.scrollAmount();
        SkinEntry prevSelected = this.getSelected();
        String prevSelectedName = prevSelected != null ? prevSelected.fileName() : null;

        this.clearEntries();
        this.allEntries.clear();

        if (this.mode == ListMode.CAPES) {
            List<PlayerCapeInfo> capes = CapeManager.listCapes();
            for (PlayerCapeInfo capeInfo : capes) {
                this.allEntries.add(new SkinEntry(capeInfo));
            }
        } else {
            List<PlayerSkinInfo> skins = SkinManager.getAvailableSkins();
            for (PlayerSkinInfo skinInfo : skins) {
                this.allEntries.add(new SkinEntry(skinInfo));
            }
        }

        applySearchFilter(this.activeSearchQuery, preserveScroll ? prevScroll : 0.0);

        if (prevSelectedName != null) {
            selectByName(prevSelectedName);
        }
    }

    public void updateFilter(String query) {
        cancelDrag();
        clearDoubleClickTracking();
        this.activeSearchQuery = query != null ? query : "";
        applySearchFilter(this.activeSearchQuery, 0.0);
    }

    private void applySearchFilter(String query, double targetScroll) {
        this.clearEntries();
        String lowerQuery = query.toLowerCase(Locale.ROOT);

        for (SkinEntry entry : this.allEntries) {
            if (lowerQuery.isEmpty() || entry.fileName().toLowerCase(Locale.ROOT).contains(lowerQuery)) {
                this.addEntry(entry);
            }
        }
        this.setScrollAmount(Math.clamp(targetScroll, 0.0, this.maxScrollAmount()));
    }

    public void selectByName(String fileName) {
        if (fileName == null) {
            this.setSelected(null);
            return;
        }
        for (SkinEntry entry : this.children()) {
            if (fileName.equals(entry.fileName())) {
                this.setSelected(entry);
                return;
            }
        }
        this.setSelected(null);
    }

    /**
     * Selects the matching entry, scrolls it into view, and triggers its preview callback.
     *
     * @return {@code true} if the entry was found and selected
     */
    public boolean selectByNameAndPreview(String fileName) {
        if (fileName == null) {
            return false;
        }
        for (SkinEntry entry : this.children()) {
            if (fileName.equals(entry.fileName())) {
                this.setSelected(entry);
                this.centerScrollOn(entry);
                if (entry.isCape()) {
                    if (this.onCapeClicked != null) {
                        this.onCapeClicked.accept(entry.capeInfo);
                    }
                } else if (this.onSkinClicked != null) {
                    this.onSkinClicked.accept(entry.skinInfo);
                }
                return true;
            }
        }
        return false;
    }

    private void beginDragCandidate(SkinEntry entry, double mouseX, double mouseY) {
        this.dragCandidate = entry;
        this.dragStartX = mouseX;
        this.dragStartY = mouseY;
        this.dragMouseX = mouseX;
        this.dragMouseY = mouseY;
        this.dragging = false;
        this.dropTargetIndex = -1;
        this.lastAutoScrollTimeMs = 0L;
    }

    public void finishDragOnRelease() {
        SkinEntry candidate = this.dragCandidate;
        boolean wasDragging = this.dragging;
        int targetSlot = this.dropTargetIndex;
        cancelDrag();

        if (candidate == null) {
            return;
        }

        if (wasDragging) {
            clearDoubleClickTracking();
            commitDragReorder(candidate, targetSlot);
        } else {
            candidate.confirmingDelete = false;
            candidate.handleSelectClick(true);
        }
    }

    private int computeDropTargetIndex(double mouseY) {
        List<SkinEntry> entries = this.children();
        if (entries.isEmpty()) {
            return -1;
        }
        for (int i = 0; i < entries.size(); i++) {
            SkinEntry entry = entries.get(i);
            int midY = entry.getY() + entry.getHeight() / 2;
            if (mouseY < midY) {
                return i;
            }
        }
        return entries.size();
    }

    private void commitDragReorder(SkinEntry movedEntry, int targetSlot) {
        if (!canDragReorder() || targetSlot < 0) {
            return;
        }

        List<SkinEntry> reordered = new ArrayList<>(this.children());
        int fromIndex = reordered.indexOf(movedEntry);
        if (fromIndex < 0) {
            return;
        }

        int insertIndex = targetSlot > fromIndex ? targetSlot - 1 : targetSlot;
        insertIndex = Math.clamp(insertIndex, 0, reordered.size() - 1);
        if (insertIndex == fromIndex) {
            return;
        }

        reordered.remove(fromIndex);
        reordered.add(insertIndex, movedEntry);

        List<String> newCanonicalOrder = new ArrayList<>(reordered.size());
        for (SkinEntry entry : reordered) {
            newCanonicalOrder.add(entry.fileName());
        }
        // When Reverse is active in Custom order, map the visual order back to canonical order
        if (SkinManager.sortReverse) {
            Collections.reverse(newCanonicalOrder);
        }

        if (this.mode == ListMode.CAPES) {
            CapeManager.setCustomOrder(newCanonicalOrder);
        } else {
            SkinManager.setCustomOrder(newCanonicalOrder);
        }

        double prevScroll = this.scrollAmount();
        SkinEntry prevSelected = this.getSelected();

        this.clearEntries();
        this.allEntries.clear();
        for (SkinEntry entry : reordered) {
            this.allEntries.add(entry);
            this.addEntry(entry);
        }
        this.setScrollAmount(Math.clamp(prevScroll, 0.0, this.maxScrollAmount()));
        this.setSelected(prevSelected);

        SkinManager.playUiSound(SoundEvents.UI_BUTTON_CLICK, 1.2F);
    }

    @Override
    public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean doubleClick) {
        if (this.isOverScrollbar(event.x(), event.y())) {
            cancelDrag();
            clearDoubleClickTracking();
            if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && this.scrollable()) {
                int thumbTop = this.scrollBarY();
                int thumbHeight = this.scrollerHeight();
                // Clicking directly on the track outside the thumb jumps cleanly to that position
                if (event.y() < thumbTop || event.y() > thumbTop + thumbHeight) {
                    int trackSpan = Math.max(1, this.height - thumbHeight);
                    double ratio = Math.clamp((event.y() - this.getY() - thumbHeight / 2.0) / trackSpan, 0.0, 1.0);
                    this.setScrollAmount(ratio * this.maxScrollAmount());
                }
                this.updateScrolling(event);
            }
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(@NonNull MouseButtonEvent event, double dragX, double dragY) {
        if (this.dragCandidate != null && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            this.dragMouseX = event.x();
            this.dragMouseY = event.y();

            if (!this.dragging) {
                if (!canDragReorder()) {
                    cancelDrag();
                    return false;
                }
                double dist = Math.hypot(event.x() - this.dragStartX, event.y() - this.dragStartY);
                if (dist >= DRAG_THRESHOLD_PX) {
                    this.dragging = true;
                    clearDoubleClickTracking();
                    this.dragCandidate.confirmingDelete = false;
                    this.lastAutoScrollTimeMs = Util.getMillis();
                }
            }

            if (this.dragging) {
                this.dropTargetIndex = computeDropTargetIndex(event.y());
                return true;
            }
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(@NonNull MouseButtonEvent event) {
        if (this.dragCandidate != null) {
            finishDragOnRelease();
            this.setDragging(false);
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    //? if >=26.4 {
    /*public void extractWidgetRenderState(@NonNull GuiGraphicsExtractor gfx) {
    *///?} else {
    public void extractWidgetRenderState(@NonNull GuiGraphicsExtractor gfx, int mouseX, int mouseY, float partialTick) {
    //?}
        if (this.dragging && this.dragCandidate != null) {
            updateAutoScroll();
        }

        //? if >=26.4 {
        /*super.extractWidgetRenderState(gfx);
        *///?} else {
        super.extractWidgetRenderState(gfx, mouseX, mouseY, partialTick);
        //?}

        if (this.dragging && this.dragCandidate != null) {
            renderDragOverlay(gfx);
        }
    }

    private void updateAutoScroll() {
        long now = Util.getMillis();
        if (this.lastAutoScrollTimeMs == 0L) {
            this.lastAutoScrollTimeMs = now;
            return;
        }
        double dtSec = Math.clamp((now - this.lastAutoScrollTimeMs) / 1000.0, 0.0, 0.05);
        this.lastAutoScrollTimeMs = now;
        if (dtSec <= 0.0) {
            return;
        }

        int top = this.getY();
        int bottom = this.getBottom();
        double scroll = this.scrollAmount();
        double maxScroll = this.maxScrollAmount();

        if (this.dragMouseY < top + AUTO_SCROLL_EDGE_PX && scroll > 0.0) {
            double intensity = Math.clamp((top + AUTO_SCROLL_EDGE_PX - this.dragMouseY) / AUTO_SCROLL_EDGE_PX, 0.25, 1.5);
            this.setScrollAmount(Math.max(0.0, scroll - intensity * AUTO_SCROLL_MAX_PX_PER_SEC * dtSec));
            this.dropTargetIndex = computeDropTargetIndex(this.dragMouseY);
        } else if (this.dragMouseY > bottom - AUTO_SCROLL_EDGE_PX && scroll < maxScroll) {
            double intensity = Math.clamp((this.dragMouseY - (bottom - AUTO_SCROLL_EDGE_PX)) / AUTO_SCROLL_EDGE_PX, 0.25, 1.5);
            this.setScrollAmount(Math.min(maxScroll, scroll + intensity * AUTO_SCROLL_MAX_PX_PER_SEC * dtSec));
            this.dropTargetIndex = computeDropTargetIndex(this.dragMouseY);
        }
    }

    private void renderDragOverlay(GuiGraphicsExtractor gfx) {
        List<SkinEntry> entries = this.children();
        if (entries.isEmpty()) {
            return;
        }

        int top = this.getY();
        int bottom = this.getBottom();

        // 1. Crisp horizontal insertion indicator line at the target drop slot
        if (this.dropTargetIndex >= 0 && this.dropTargetIndex <= entries.size()) {
            int rawLineY;
            if (this.dropTargetIndex < entries.size()) {
                rawLineY = entries.get(this.dropTargetIndex).getY();
            } else {
                SkinEntry last = entries.get(entries.size() - 1);
                rawLineY = last.getY() + last.getHeight();
            }

            if (rawLineY >= top - 4 && rawLineY <= bottom + 4) {
                int lineY = Math.clamp(rawLineY, top + 2, bottom - 2);
                int left = this.getRowLeft();
                int right = left + this.getRowWidth();

                gfx.fill(left, lineY - 1, right, lineY + 1, 0xFF88C0FF);
                gfx.fill(left - 1, lineY - 2, left + 3, lineY + 2, 0xFFB8DCFF);
                gfx.fill(right - 3, lineY - 2, right + 1, lineY + 2, 0xFFB8DCFF);
            }
        }

        // 2. Compact floating ghost pill following the cursor
        Font font = Minecraft.getInstance().font;
        String label = this.dragCandidate.fileName().replace(".png", "");
        int maxLabelWidth = Math.max(40, this.getRowWidth() - 40);
        if (font.width(label) > maxLabelWidth) {
            int ellipsisW = font.width("...");
            label = font.plainSubstrByWidth(label, Math.max(0, maxLabelWidth - ellipsisW)) + "...";
        }
        int pillW = font.width(label) + 12;
        int pillH = 16;
        int minPillX = this.getRowLeft();
        int maxPillX = Math.max(minPillX, this.getRowRight() - pillW);
        int pillX = Math.clamp((int) this.dragMouseX + 10, minPillX, maxPillX);
        int pillY = Math.clamp((int) this.dragMouseY - pillH / 2, top + 2, bottom - pillH - 2);

        gfx.fill(pillX, pillY, pillX + pillW, pillY + pillH, 0xD81E1E26);
        gfx.fill(pillX, pillY, pillX + pillW, pillY + 1, 0xFF88C0FF);
        gfx.fill(pillX, pillY + pillH - 1, pillX + pillW, pillY + pillH, 0xFF88C0FF);
        gfx.fill(pillX, pillY, pillX + 1, pillY + pillH, 0xFF88C0FF);
        gfx.fill(pillX + pillW - 1, pillY, pillX + pillW, pillY + pillH, 0xFF88C0FF);
        gfx.text(font, label, pillX + 6, pillY + 4, 0xFFE8E8EC);
    }

    private int computeIndexColumnWidth(Font font) {
        if (!SkinManager.showSkinIndexNumbers) {
            return 0;
        }
        int maxIndex = Math.max(1, this.children().size());
        int maxDigitsWidth = font.width(String.valueOf(maxIndex));
        return Math.max(font.width("9"), maxDigitsWidth) + 6;
    }

    @Override
    protected int scrollBarX() {
        return this.getX() + SCROLLBAR_LEFT_PADDING;
    }

    @Override
    public int getRowLeft() {
        return this.scrollBarX() + this.scrollbarWidth() + ROW_LEFT_GAP;
    }

    @Override
    public int getRowWidth() {
        return Math.max(40, this.getRight() - this.getRowLeft() - ROW_RIGHT_PADDING);
    }

    @Override
    protected void enableScissor(@NonNull GuiGraphicsExtractor graphics) {
        int clipLeft = this.scrollBarX() + this.scrollbarWidth() + 1;
        graphics.enableScissor(
                Math.clamp(clipLeft, 0, graphics.guiWidth()),
                Math.clamp(this.getY(), 0, graphics.guiHeight()),
                Math.clamp(this.getRight(), 0, graphics.guiWidth()),
                Math.clamp(this.getBottom(), 0, graphics.guiHeight())
        );
    }

    public class SkinEntry extends Entry<SkinEntry> {
        public final PlayerSkinInfo skinInfo;
        public final PlayerCapeInfo capeInfo;
        private boolean confirmingDelete = false; // Tracks the 2-click state

        public SkinEntry(PlayerSkinInfo skinInfo) {
            this.skinInfo = skinInfo;
            this.capeInfo = null;
        }

        public SkinEntry(PlayerCapeInfo capeInfo) {
            this.skinInfo = null;
            this.capeInfo = capeInfo;
        }

        public boolean isCape() {
            return this.capeInfo != null;
        }

        public String fileName() {
            return isCape() ? capeInfo.name() : skinInfo.name();
        }

        public String error() {
            return isCape() ? capeInfo.error() : skinInfo.error();
        }

        @Override
        public @NotNull Component getNarration() {
            return Component.literal(fileName());
        }

        private boolean isOverDeleteButton(double x, double y) {
            int deleteX = getX() + getWidth() - DELETE_BTN_OFFSET_X;
            return x >= deleteX - 2 && x <= deleteX + 6 && y >= getY() + 10 && y <= getY() + 18;
        }

        private boolean isOverRenameButton(double x, double y) {
            int renameX = getX() + getWidth() - RENAME_BTN_OFFSET_X;
            return x >= renameX && x <= renameX + 10 && y >= getY() + 8 && y <= getY() + 18;
        }

        @Override
        //? if >=26.4 {
        /*public void extractContent(@NonNull GuiGraphicsExtractor gfx, boolean hovering) {
            int mouseX = gfx.mouseX();
            int mouseY = gfx.mouseY();
        *///?} else {
        public void extractContent(@NonNull GuiGraphicsExtractor gfx, int mouseX, int mouseY, boolean hovering, float partialTick) {
        //?}
            //? if >=26.4 {
            /*var guiTextured = GuiPipeline.TEXTURED;
            *///?} else {
            var guiTextured = RenderPipelines.GUI_TEXTURED;
            //?}
            Font font = Minecraft.getInstance().font;
            boolean isApplied = isAppliedEntry();
            String err = error();
            boolean hasError = err != null;
            boolean isDraggedEntry = dragging && dragCandidate == this;
            boolean effectiveHover = hovering && !hoverBlocked && !dragging;
            boolean reorderable = canDragReorder();

            // 1. Row background highlight (drag ghost vs normal hover)
            if (isDraggedEntry) {
                gfx.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), 0x3888C0FF);
                gfx.fill(getX(), getY(), getX() + 2, getY() + getHeight(), 0xFF88C0FF);
            } else if (effectiveHover) {
                gfx.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), 0x40FFFFFF);
            }

            // 2. Subtle drag handle dots (only shown when drag-reordering is enabled)
            int cursorX = getX() + 4;
            if (reorderable) {
                int dotColor = (effectiveHover || isDraggedEntry) ? 0xCC88C0FF : 0x60A0A0AA;
                int gripX = getX() + 2;
                int gripTop = getY() + 9;
                for (int row = 0; row < 3; row++) {
                    int dy = gripTop + row * 4;
                    gfx.fill(gripX, dy, gripX + 1, dy + 1, dotColor);
                    gfx.fill(gripX + 2, dy, gripX + 3, dy + 1, dotColor);
                }
                cursorX = getX() + 8;
            }

            // 3. Compact, uniformly aligned index number
            if (SkinManager.showSkinIndexNumbers) {
                int index = SkinSelectionList.this.children().indexOf(this) + 1;
                int indexColWidth = computeIndexColumnWidth(font);
                String indexText = String.valueOf(index);
                int indexTextW = font.width(indexText);
                int indexX = cursorX + (indexColWidth - 4) - indexTextW;
                int indexColor = isDraggedEntry ? 0xFF88C0FF : (isApplied ? 0xFF88CC88 : 0xFF8A8A94);
                gfx.text(font, indexText, indexX, getY() + 10, indexColor);
                cursorX += indexColWidth;
            }

            // 4. Render Thumbnail (Player Head for skins, framed front cape face for capes)
            int thumbX = cursorX;
            if (isCape()) {
                Identifier tex = CapeManager.loadCapeTexture(capeInfo);
                if (tex != null) {
                    int frameX = thumbX + 3;
                    int frameY = getY() + 4;
                    gfx.fill(frameX, frameY, frameX + 14, frameY + 20, 0xFF18181E);
                    gfx.fill(frameX, frameY, frameX + 14, frameY + 1, 0xFF3E3E48);
                    gfx.fill(frameX, frameY + 19, frameX + 14, frameY + 20, 0xFF3E3E48);
                    gfx.fill(frameX, frameY, frameX + 1, frameY + 20, 0xFF3E3E48);
                    gfx.fill(frameX + 13, frameY, frameX + 14, frameY + 20, 0xFF3E3E48);
                    // Front face of a standard/normalized 64x32 cape sheet sits at UV (1, 1) with size 10x16
                    gfx.blit(guiTextured, tex, frameX + 1, frameY + 1, 1, 1, 12, 18, 10, 16, 64, 32);
                } else {
                    gfx.blit(guiTextured, ICON_BAD_FILE, thumbX + 2, getY() + 6, 0, 0, 16, 16, 16, 16);
                }
            } else {
                Identifier tex = SkinManager.loadSkinFromFile(skinInfo);
                if (tex != null) {
                    gfx.blit(guiTextured, tex, thumbX, getY() + 4, 8, 8, 20, 20, 8, 8, 64, 64);
                } else {
                    gfx.blit(guiTextured, ICON_BAD_FILE, thumbX + 2, getY() + 6, 0, 0, 16, 16, 16, 16);
                }
            }

            // 5. Right-side badge (model type for skins when enabled, HD tag for HD capes, or Err)
            String badgeText;
            if (hasError) {
                badgeText = "Err";
            } else if (isCape()) {
                badgeText = capeInfo.width() > 64 ? "HD" : "";
            } else if (SkinManager.showModelTags) {
                PlayerModelType effectiveModel = SkinManager.resolveEffectiveModel(skinInfo);
                badgeText = (effectiveModel == PlayerModelType.SLIM) ? "Slim" : "Wide";
            } else {
                badgeText = "";
            }
            int badgeWidth = badgeText.isEmpty() ? 0 : font.width(badgeText);
            int badgeX = getX() + getWidth() - badgeWidth - BADGE_RIGHT_OFFSET;

            // 6. Draw Name (pixel-width truncated to prevent crowding)
            int nameX = thumbX + 24;
            int color = isApplied ? 0xFF55FF55 : 0xFFFFFFFF;
            if (hasError) {
                color = 0xFFFF5555;
            } else if (isDraggedEntry) {
                color = 0xFFB8DCFF;
            }

            String originalName = fileName().replace(".png", "");
            String displayName = isApplied ? ("◆ " + originalName) : originalName;
            boolean wasNameShortened = false;

            int rightLimit = badgeText.isEmpty() ? (getX() + getWidth() - (RENAME_BTN_OFFSET_X + 5)) : (badgeX - 6);
            int maxNameWidth = Math.max(16, rightLimit - nameX);
            if (font.width(displayName) > maxNameWidth) {
                int ellipsisWidth = font.width("...");
                displayName = font.plainSubstrByWidth(displayName, Math.max(0, maxNameWidth - ellipsisWidth)) + "...";
                wasNameShortened = true;
            }
            gfx.text(font, displayName, nameX, getY() + 10, color);

            // --- CALCULATE BUTTON HOVER (disabled while dragging or covered by dropdown) ---
            boolean hoveringDelete = !hoverBlocked && !dragging && isOverDeleteButton(mouseX, mouseY);
            boolean hoveringRename = !hoverBlocked && !dragging && isOverRenameButton(mouseX, mouseY);

            // 7. Draw Badge + Tooltips
            if (hasError) {
                gfx.text(font, badgeText, badgeX, getY() + 10, 0xFFFF5555);
                if (effectiveHover && !hoveringDelete && !hoveringRename) {
                    gfx.setTooltipForNextFrame(font, Component.literal(err), mouseX, mouseY);
                }
            } else {
                if (!badgeText.isEmpty()) {
                    gfx.text(font, badgeText, badgeX, getY() + 10, 0xFFAAAAAA);
                }
                if (effectiveHover && !hoveringDelete && !hoveringRename && wasNameShortened) {
                    gfx.setTooltipForNextFrame(font, Component.literal(originalName), mouseX, mouseY);
                }
            }

            // 8. Draw Rename Button
            gfx.blit(guiTextured, ICON_RENAME,
                    getX() + getWidth() - RENAME_BTN_OFFSET_X, getY() + 8,
                    0, 0, 10, 10, 10, 10,
                    hoveringRename ? 0xFF88C0FF : 0xFFFFFFFF);

            if (hoveringRename && !hoveringDelete) {
                gfx.setTooltipForNextFrame(font, Component.literal("Rename"), mouseX, mouseY);
            }

            // 9. Draw Delete Button ('X' or '?')
            String delChar = confirmingDelete ? "?" : "X";
            int delColor = hoveringDelete ? 0xFFFF5555 : (confirmingDelete ? 0xFFFFBB00 : 0xFFAA0000);
            gfx.text(font, delChar, getX() + getWidth() - DELETE_BTN_OFFSET_X, getY() + 10, delColor);

            if (hoveringDelete) {
                Component tipComp = Component.literal(confirmingDelete ? "Are you sure?" : "Delete");
                gfx.setTooltipForNextFrame(font, tipComp, mouseX, mouseY);
            }
        }

        private boolean isAppliedEntry() {
            if (isCape()) {
                String activeCape = CapeManager.getActiveCapeName();
                return activeCape != null && activeCape.equals(capeInfo.name());
            }
            if (SkinManager.currentSkinInfo != null && SkinManager.currentSkinInfo.name() != null) {
                return SkinManager.currentSkinInfo.name().equals(skinInfo.name());
            }
            return false;
        }

        @Override
        public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean doubleClick) {
            if (isOverRenameButton(event.x(), event.y())) {
                cancelDrag();
                clearDoubleClickTracking();
                if (Minecraft.getInstance().gui.screen() instanceof SkinSelectionScreen currentScreen) {
                    currentScreen.closeDropdowns();
                    if (isCape()) {
                        Minecraft.getInstance().gui.setScreen(new RenameSkinScreen(
                                currentScreen,
                                capeInfo,
                                (oldInfo, newInfo) -> {
                                    SkinSelectionList.this.refreshEntries(true);
                                    if (currentScreen.getTempSelectedCape() != null
                                            && currentScreen.getTempSelectedCape().name().equals(oldInfo.name())) {
                                        currentScreen.updateTempSelectedCape(newInfo);
                                    }
                                }
                        ));
                    } else {
                        Minecraft.getInstance().gui.setScreen(new RenameSkinScreen(
                                currentScreen,
                                skinInfo,
                                (oldInfo, newInfo) -> {
                                    // Preserve exact position in custom order and per-skin model override before refreshing
                                    SkinManager.renameInCustomOrder(oldInfo.name(), newInfo.name());
                                    SkinManager.renameSkinModelOverride(oldInfo.name(), newInfo.name());
                                    SkinSelectionList.this.refreshEntries(true);

                                    if (SkinManager.currentSkinInfo != null && SkinManager.currentSkinInfo.name().equals(oldInfo.name())) {
                                        SkinManager.setSkin(newInfo, SkinManager.getSkinModelOverride(newInfo.name())); // reapplies under new name, preserving model override
                                    }

                                    if (currentScreen.getTempSelectedSkin() != null
                                            && currentScreen.getTempSelectedSkin().name().equals(oldInfo.name())) {
                                        currentScreen.updateTempSelectedSkin(newInfo);
                                    }
                                }
                        ));
                    }
                }
                return true;
            }
            if (isOverDeleteButton(event.x(), event.y())) {
                cancelDrag();
                clearDoubleClickTracking();
                handleDeleteClick();
                return true;
            }

            if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && SkinSelectionList.this.canDragReorder()) {
                SkinSelectionList.this.beginDragCandidate(this, event.x(), event.y());
                return true;
            }

            confirmingDelete = false;
            handleSelectClick(event.button() == InputConstants.MOUSE_BUTTON_LEFT);
            return true;
        }

        @Override
        public boolean mouseReleased(@NonNull MouseButtonEvent event) {
            if (SkinSelectionList.this.dragCandidate != null) {
                SkinSelectionList.this.finishDragOnRelease();
                return true;
            }
            return super.mouseReleased(event);
        }

        private void handleDeleteClick() {
            // FIRST CLICK: Set confirmation state and return early
            if (!confirmingDelete) {
                confirmingDelete = true;
                SkinManager.playUiSound(SoundEvents.UI_BUTTON_CLICK, 1.0F);
                return;
            }

            // SECOND CLICK: Actually delete the file
            if (isCape()) {
                handleDeleteCape();
            } else {
                handleDeleteSkin();
            }
        }

        private void handleDeleteCape() {
            boolean deleted = CapeManager.deleteCape(capeInfo.name());
            if (deleted && Minecraft.getInstance().gui.screen() instanceof SkinSelectionScreen screen) {
                if (screen.getTempSelectedCape() != null
                        && capeInfo.name().equals(screen.getTempSelectedCape().name())) {
                    SkinSelectionList.this.setSelected(null);
                    if (onCapeClicked != null) {
                        onCapeClicked.accept(null);
                    }
                }
                screen.setStatusMessage("Cape deleted", 0xFFFFBB00);
            } else if (!deleted && Minecraft.getInstance().gui.screen() instanceof SkinSelectionScreen screen) {
                screen.setStatusMessage("Failed to delete cape!", 0xFFFF5555);
            }

            SkinSelectionList.this.refreshEntries(true);
            SkinManager.playUiSound(SoundEvents.UI_BUTTON_CLICK, 0.5F);
        }

        private void handleDeleteSkin() {
            java.io.File toDelete = new java.io.File(SkinManager.getSkinsFolder(), skinInfo.name());
            boolean movedToTrash = false;
            boolean operationSuccessful = true;

            if (toDelete.exists()) {
                if (java.awt.Desktop.isDesktopSupported() && java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.MOVE_TO_TRASH)) {
                    movedToTrash = java.awt.Desktop.getDesktop().moveToTrash(toDelete);
                }
                if (!movedToTrash) {
                    if (!toDelete.delete()) {
                        LOGGER.error("Failed to delete file: ".concat(toDelete.getName()));
                        operationSuccessful = false;
                    }
                }
            }

            if (operationSuccessful) {
                SkinManager.invalidateCache(skinInfo);
                SkinManager.removeFromCustomOrder(skinInfo.name());
                SkinManager.removeSkinModelOverride(skinInfo.name());
            }

            clearPreviewIfMatching();

            if (Minecraft.getInstance().gui.screen() instanceof SkinSelectionScreen screen) {
                if (operationSuccessful)
                    screen.setStatusMessage(movedToTrash ? "Skin moved to trash" : "Skin deleted", 0xFFFFBB00);
                else
                    screen.setStatusMessage("Failed to delete skin!", 0xFFFF5555);
            }

            SkinSelectionList.this.refreshEntries(true);
            SkinManager.playUiSound(SoundEvents.UI_BUTTON_CLICK, 0.5F);
        }

        private void clearPreviewIfMatching() {
            boolean wasApplied = isAppliedEntry();
            boolean wasTempSelected = Minecraft.getInstance().gui.screen() instanceof SkinSelectionScreen screen
                    && screen.getTempSelectedSkin() != null
                    && screen.getTempSelectedSkin().name() != null
                    && screen.getTempSelectedSkin().name().equals(skinInfo.name());

            if (wasApplied) {
                SkinManager.setSkin(new PlayerSkinInfo(null, null, null));
            }

            if (wasApplied || wasTempSelected) {
                SkinSelectionList.this.setSelected(null);
                if (onSkinClicked != null) {
                    onSkinClicked.accept(null);
                }
            }
        }

        private boolean checkAndRecordDoubleClick() {
            if (!SkinManager.doubleClickToApply) {
                clearDoubleClickTracking();
                return false;
            }
            long now = Util.getMillis();
            String name = fileName();
            ListMode currentMode = SkinSelectionList.this.mode;
            boolean isDoubleClick = name != null
                    && name.equals(SkinSelectionList.this.lastClickFileName)
                    && currentMode == SkinSelectionList.this.lastClickMode
                    && (now - SkinSelectionList.this.lastClickTimeMs) <= DOUBLE_CLICK_WINDOW_MS;
            if (isDoubleClick) {
                clearDoubleClickTracking();
                return true;
            }
            SkinSelectionList.this.lastClickFileName = name;
            SkinSelectionList.this.lastClickMode = currentMode;
            SkinSelectionList.this.lastClickTimeMs = now;
            return false;
        }

        private void handleSelectClick(boolean allowDoubleClickApply) {
            if (isCape()) {
                if (!capeInfo.isValid()) {
                    clearDoubleClickTracking();
                    SkinSelectionList.this.setSelected(null);
                    if (onCapeClicked != null) {
                        onCapeClicked.accept(this.capeInfo);
                    }
                    return;
                }
                SkinSelectionList.this.setSelected(this);
                if (onCapeClicked != null) {
                    onCapeClicked.accept(this.capeInfo);
                }
                if (allowDoubleClickApply && checkAndRecordDoubleClick()) {
                    SkinManager.playUiSound(SoundEvents.UI_BUTTON_CLICK, 1.0F);
                    if (onCapeDoubleClicked != null) {
                        onCapeDoubleClicked.accept(this.capeInfo);
                    }
                } else {
                    if (!allowDoubleClickApply) {
                        clearDoubleClickTracking();
                    }
                    SkinManager.playClickSound();
                }
                return;
            }

            // Prevent selecting if the skin file has an error
            if (skinInfo.error() != null) {
                clearDoubleClickTracking();
                SkinSelectionList.this.setSelected(null);
                if (onSkinClicked != null) {
                    onSkinClicked.accept(this.skinInfo);
                }
                return;
            }

            // Normal Selection Logic
            SkinSelectionList.this.setSelected(this);
            if (onSkinClicked != null) {
                onSkinClicked.accept(this.skinInfo);
            }

            if (allowDoubleClickApply && checkAndRecordDoubleClick()) {
                SkinManager.playUiSound(SoundEvents.UI_BUTTON_CLICK, 1.0F);
                if (onSkinDoubleClicked != null) {
                    onSkinDoubleClicked.accept(this.skinInfo);
                }
            } else {
                if (!allowDoubleClickApply) {
                    clearDoubleClickTracking();
                }
                SkinManager.playClickSound();
            }
        }
    }
}
