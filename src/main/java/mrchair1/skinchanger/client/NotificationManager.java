package mrchair1.skinchanger.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.effect.MobEffectInstance;

import java.util.List;

/**
 * Shared slide-in notification manager and renderer used by both mod screens ({@link Scope#MENU})
 * and the in-game HUD ({@link Scope#HUD}).
 *
 * <p>Guarantees zero double-rendering: HUD rendering only runs when {@code client.gui.screen() == null}
 * for {@link Scope#HUD} notifications, while screens only render {@link Scope#MENU} notifications.
 */
public final class NotificationManager {
    public static final int COLOR_SUCCESS = 0xFF55FF55;
    public static final int COLOR_WARN = 0xFFFFBB00;
    public static final int COLOR_ERROR = 0xFFFF5555;
    public static final int COLOR_INFO = 0xFF88C0FF;
    public static final int COLOR_MUTED = 0xFFAAAAAA;

    private static final long SLIDE_MS = 220L;
    private static final long HOLD_MS = 3000L;
    private static final long TOTAL_DURATION_MS = SLIDE_MS + HOLD_MS + SLIDE_MS;

    private static final int MARGIN_TOP = 10;
    private static final int MAX_WIDTH = 220;
    private static final int MIN_WIDTH = 120;
    private static final int PADDING_X = 12;
    private static final int LINE_HEIGHT = 10;
    private static final int PADDING_Y = 6;
    private static final int LIFE_BAR_HEIGHT = 2;

    private enum Scope {
        HUD,
        MENU
    }

    private static Scope activeScope = null;
    private static String text = null;
    private static int accentColor = COLOR_SUCCESS;
    private static List<FormattedCharSequence> lines = List.of();
    private static int boxWidth = MIN_WIDTH;
    private static int boxHeight = 32;

    private static long accumulatedMs = 0L;
    private static long lastTickTimeMs = 0L;
    private static boolean hovered = false;

    private NotificationManager() {
    }

    public static void showHud(String message, int argbColor) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null) {
            return;
        }
        if (mc.gui.hud.isHidden()) {
            clearHud();
            return;
        }
        show(Scope.HUD, message, argbColor);
    }

    public static void showMenu(String message, int argbColor) {
        show(Scope.MENU, message, argbColor);
    }

    private static void show(Scope scope, String message, int argbColor) {
        if (!SkinManager.notificationsEnabled || message == null || message.isBlank()) {
            clearAll();
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.font == null) {
            return;
        }

        long now = Util.getMillis();
        boolean updatingVisibleSameScope = text != null && activeScope == scope;
        long previousElapsed = 0L;
        if (updatingVisibleSameScope) {
            long delta = Math.max(0L, now - lastTickTimeMs);
            previousElapsed = hovered ? accumulatedMs : (accumulatedMs + delta);
        }

        activeScope = scope;
        text = message;
        accentColor = (argbColor & 0xFF000000) == 0 ? (0xFF000000 | argbColor) : argbColor;
        recomputeLayout(mc.font, message);

        // Smoothly update in-place on rapid triggers instead of snapping or overlapping
        if (updatingVisibleSameScope && previousElapsed < TOTAL_DURATION_MS) {
            if (previousElapsed < SLIDE_MS) {
                // Keep ongoing slide-in smooth with fresh 3-second hold ahead
                accumulatedMs = previousElapsed;
            } else if (previousElapsed < SLIDE_MS + HOLD_MS) {
                // Already fully visible — stay anchored and reset full 3-second lifetime bar
                accumulatedMs = SLIDE_MS;
            } else {
                // Currently sliding out — smoothly reverse back into slide-in from current X ratio
                long outElapsed = previousElapsed - SLIDE_MS - HOLD_MS;
                float outT = Mth.clamp(outElapsed / (float) SLIDE_MS, 0.0F, 1.0F);
                float currentOffsetRatio = outT * outT;
                float mappedInT = 1.0F - (float) Math.sqrt(currentOffsetRatio);
                accumulatedMs = (long) (mappedInT * SLIDE_MS);
            }
        } else {
            accumulatedMs = 0L;
        }

        lastTickTimeMs = now;
        hovered = false;
    }

    public static void clearMenu() {
        if (activeScope == Scope.MENU) {
            clearAll();
        }
    }

    public static void clearHud() {
        if (activeScope == Scope.HUD) {
            clearAll();
        }
    }

    public static void clearAll() {
        activeScope = null;
        text = null;
        lines = List.of();
        accumulatedMs = 0L;
        lastTickTimeMs = 0L;
        hovered = false;
    }

    /**
     * Renders active {@link Scope#HUD} notifications directly onto the in-game HUD.
     * Skipped whenever any screen is open, HUD is hidden (F1), or no world is loaded.
     */
    public static void renderHud(GuiGraphicsExtractor gfx) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null) {
            clearHud();
            return;
        }
        if (mc.gui.hud.isHidden()) {
            clearHud();
            return;
        }
        if (!SkinManager.notificationsEnabled) {
            clearAll();
            return;
        }
        if (mc.gui.screen() != null || activeScope != Scope.HUD || text == null) {
            return;
        }

        int topY = computeHudTopY(mc);
        renderInternal(gfx, mc.font, gfx.guiWidth(), topY, false, -1, -1);
    }

    /**
     * Renders active {@link Scope#MENU} notifications inside mod screens/modals.
     */
    public static void renderInScreen(GuiGraphicsExtractor gfx, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.font == null) {
            return;
        }
        if (!SkinManager.notificationsEnabled) {
            clearAll();
            return;
        }
        if (activeScope != Scope.MENU || text == null) {
            return;
        }

        renderInternal(gfx, mc.font, gfx.guiWidth(), MARGIN_TOP, true, mouseX, mouseY);
    }

    private static void renderInternal(
            GuiGraphicsExtractor gfx,
            Font font,
            int viewportWidth,
            int topY,
            boolean allowHoverPause,
            int mouseX,
            int mouseY
    ) {
        long now = Util.getMillis();
        long delta = Math.max(0L, now - lastTickTimeMs);
        lastTickTimeMs = now;

        if (!allowHoverPause || !hovered) {
            accumulatedMs += delta;
        }

        long elapsed = accumulatedMs;
        if (elapsed >= TOTAL_DURATION_MS) {
            clearAll();
            return;
        }

        int boxX = computeBoxX(viewportWidth, elapsed);
        int boxY = topY;

        if (allowHoverPause && elapsed >= SLIDE_MS && elapsed < SLIDE_MS + HOLD_MS) {
            hovered = mouseX >= boxX && mouseX <= boxX + boxWidth
                    && mouseY >= boxY && mouseY <= boxY + boxHeight;
        } else {
            hovered = false;
        }

        // Background — dark, semi-transparent
        gfx.fill(boxX, boxY, boxX + boxWidth, boxY + boxHeight, 0xE0181818);

        // Accent bar on the left edge
        gfx.fill(boxX, boxY, boxX + 4, boxY + boxHeight, accentColor);

        // Message text, wrapped cleanly within box width
        int textY = boxY + PADDING_Y;
        for (FormattedCharSequence line : lines) {
            gfx.text(font, line, boxX + PADDING_X, textY, 0xFFEEEEEE);
            textY += LINE_HEIGHT;
        }

        // Life bar at the bottom, shrinking smoothly during the 3-second hold phase
        long holdElapsed = Mth.clamp(elapsed - SLIDE_MS, 0L, HOLD_MS);
        float lifeRatio = 1.0F - (holdElapsed / (float) HOLD_MS);
        int lifeBarWidth = (int) (boxWidth * lifeRatio);
        gfx.fill(boxX, boxY + boxHeight - LIFE_BAR_HEIGHT, boxX + lifeBarWidth, boxY + boxHeight, accentColor);
    }

    private static int computeBoxX(int viewportWidth, long elapsed) {
        float xOffset;
        if (elapsed < SLIDE_MS) {
            // Sliding in — ease-out
            float t = elapsed / (float) SLIDE_MS;
            float eased = 1.0F - (1.0F - t) * (1.0F - t);
            xOffset = (1.0F - eased) * boxWidth;
        } else if (elapsed < SLIDE_MS + HOLD_MS) {
            xOffset = 0.0F;
        } else {
            // Sliding out — ease-in
            long outElapsed = elapsed - SLIDE_MS - HOLD_MS;
            float t = outElapsed / (float) SLIDE_MS;
            float eased = t * t;
            xOffset = eased * boxWidth;
        }
        return viewportWidth - boxWidth + (int) xOffset;
    }

    /**
     * Anchors HUD notifications cleanly below vanilla's top-right status effect icon rows
     * (row 1: beneficial y=1..25, row 2: harmful y=27..51) when any effect icon is active.
     */
    private static int computeHudTopY(Minecraft mc) {
        if (mc.player == null) {
            return MARGIN_TOP;
        }
        boolean hasBeneficial = false;
        boolean hasHarmful = false;
        for (MobEffectInstance effect : mc.player.getActiveEffects()) {
            if (!effect.showIcon()) {
                continue;
            }
            if (effect.getEffect().value().isBeneficial()) {
                hasBeneficial = true;
            } else {
                hasHarmful = true;
            }
        }
        if (hasHarmful) {
            return 58;
        }
        if (hasBeneficial) {
            return 32;
        }
        return MARGIN_TOP;
    }

    private static void recomputeLayout(Font font, String message) {
        lines = font.split(Component.literal(message), MAX_WIDTH - PADDING_X * 2);
        int maxTextWidth = 0;
        for (FormattedCharSequence line : lines) {
            maxTextWidth = Math.max(maxTextWidth, font.width(line));
        }
        boxWidth = Mth.clamp(maxTextWidth + PADDING_X * 2, MIN_WIDTH, MAX_WIDTH);
        boxHeight = LINE_HEIGHT * Math.max(1, lines.size()) + PADDING_Y * 2 + LIFE_BAR_HEIGHT;
    }
}
