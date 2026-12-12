package mrchair1.skinchanger.client;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import mrchair1.skinchanger.MrChair1SSkinChanger;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.PlayerModelType;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * Client-side command support registering {@code /mrchair1sskinchanger} and a collision-safe
 * {@code /msc} alias wired directly into the mod's skin, cape, loadout, fetch, Real Skin Vision,
 * and UI screen managers.
 */
public final class SkinChangerCommands {
    public static final String PRIMARY_COMMAND = "mrchair1sskinchanger";
    public static final String ALIAS_COMMAND = "msc";

    private static final Identifier ALIAS_PHASE = MrChair1SSkinChanger.id("command_alias");
    private static final int COLOR_ACCENT = 0x88C0FF;
    private static final long SUGGESTION_CACHE_TTL_MS = 2000L;

    // Collision tracking for /msc (client-mod phase check + server command tree check)
    private static boolean mscRegisteredOnClient = false;
    private static CommandDispatcher<?> lastInspectedServerDispatcher = null;
    private static boolean serverHasMscCommand = false;

    // Deferred screen-opening state (waits until ChatScreen closes after command execution)
    private static Supplier<Screen> pendingScreenFactory = null;
    private static int pendingScreenWaitTicks = 0;

    // Short-TTL suggestion caches to avoid re-parsing PNG headers on every chat keystroke
    private static List<String> cachedValidSkinNames = List.of();
    private static long cachedSkinsTimestampMs = 0L;
    private static List<String> cachedValidCapeNames = List.of();
    private static long cachedCapesTimestampMs = 0L;

    private static final SuggestionProvider<FabricClientCommandSource> SKIN_SUGGESTIONS =
            (_, builder) -> suggestNames(builder, getValidSkinSuggestionNames(), true);

    private static final SuggestionProvider<FabricClientCommandSource> CAPE_SUGGESTIONS =
            (_, builder) -> suggestNames(builder, getValidCapeSuggestionNames(), false);

    private SkinChangerCommands() {
    }

    public static void register() {
        ClientCommandRegistrationCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, ALIAS_PHASE);

        // Always register the primary command in the default phase
        ClientCommandRegistrationCallback.EVENT.register(Event.DEFAULT_PHASE, (dispatcher, _) -> {
            resetServerCollisionCache();
            dispatcher.register(buildRootCommand(PRIMARY_COMMAND));
        });

        // Register /msc in a post-default phase only if no other client mod already claimed it
        ClientCommandRegistrationCallback.EVENT.register(ALIAS_PHASE, (dispatcher, _) -> {
            if (dispatcher.getRoot().getChild(ALIAS_COMMAND) == null) {
                LiteralArgumentBuilder<FabricClientCommandSource> aliasRoot = buildRootCommand(ALIAS_COMMAND)
                        .requires(SkinChangerCommands::canUseMscAlias);
                dispatcher.register(aliasRoot);
                mscRegisteredOnClient = true;
            } else {
                mscRegisteredOnClient = false;
            }
        });

        ClientTickEvents.END_CLIENT_TICK.register(SkinChangerCommands::tickPendingScreenOpen);
    }

    public static void onDisconnect() {
        pendingScreenFactory = null;
        pendingScreenWaitTicks = 0;
        resetServerCollisionCache();
        invalidateSuggestionCaches();
    }

    private static void resetServerCollisionCache() {
        lastInspectedServerDispatcher = null;
        serverHasMscCommand = false;
    }

    private static void invalidateSuggestionCaches() {
        cachedSkinsTimestampMs = 0L;
        cachedCapesTimestampMs = 0L;
    }

    /**
     * Checks once per received server command tree (before Fabric copies client nodes into it)
     * whether the server defines {@code /msc}, so our alias never shadows a server command.
     */
    private static boolean canUseMscAlias(FabricClientCommandSource source) {
        if (!mscRegisteredOnClient) {
            return false;
        }
        Minecraft client = source != null ? source.getClient() : Minecraft.getInstance();
        if (client == null || client.getConnection() == null) {
            return true;
        }
        CommandDispatcher<?> serverDispatcher = client.getConnection().getCommands();
        if (serverDispatcher != lastInspectedServerDispatcher) {
            lastInspectedServerDispatcher = serverDispatcher;
            serverHasMscCommand = serverDispatcher != null
                    && serverDispatcher.getRoot().getChild(ALIAS_COMMAND) != null;
        }
        return !serverHasMscCommand;
    }

    private static boolean isMscAliasActive(FabricClientCommandSource source) {
        return canUseMscAlias(source);
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> buildRootCommand(String rootName) {
        return ClientCommands.literal(rootName)
                // Bare command prints help (avoids Brigadier's bare-redirect pitfall on /msc)
                .executes(ctx -> executeHelp(ctx.getSource()))
                .then(ClientCommands.literal("help")
                        .executes(ctx -> executeHelp(ctx.getSource())))
                .then(ClientCommands.literal("skin")
                        .then(ClientCommands.argument("name", StringArgumentType.string())
                                .suggests(SKIN_SUGGESTIONS)
                                .executes(ctx -> executeApplySkin(
                                        StringArgumentType.getString(ctx, "name"),
                                        false,
                                        null
                                ))
                                .then(ClientCommands.literal("auto")
                                        .executes(ctx -> executeApplySkin(
                                                StringArgumentType.getString(ctx, "name"),
                                                true,
                                                null
                                        )))
                                .then(ClientCommands.literal("wide")
                                        .executes(ctx -> executeApplySkin(
                                                StringArgumentType.getString(ctx, "name"),
                                                true,
                                                PlayerModelType.WIDE
                                        )))
                                .then(ClientCommands.literal("slim")
                                        .executes(ctx -> executeApplySkin(
                                                StringArgumentType.getString(ctx, "name"),
                                                true,
                                                PlayerModelType.SLIM
                                        )))))
                .then(ClientCommands.literal("cape")
                        .then(ClientCommands.argument("name", StringArgumentType.greedyString())
                                .suggests(CAPE_SUGGESTIONS)
                                .executes(ctx -> executeApplyCape(StringArgumentType.getString(ctx, "name")))))
                .then(ClientCommands.literal("loadout")
                        .then(ClientCommands.literal("1")
                                .executes(_ -> {
                                    KeyInputHandler.handleApplyLoadout(0);
                                    return 1;
                                }))
                        .then(ClientCommands.literal("2")
                                .executes(_ -> {
                                    KeyInputHandler.handleApplyLoadout(1);
                                    return 1;
                                }))
                        .then(ClientCommands.literal("3")
                                .executes(_ -> {
                                    KeyInputHandler.handleApplyLoadout(2);
                                    return 1;
                                }))
                        .then(ClientCommands.literal("next")
                                .executes(_ -> {
                                    KeyInputHandler.handleCycleLoadout();
                                    return 1;
                                })))
                .then(ClientCommands.literal("reset")
                        .executes(_ -> {
                            KeyInputHandler.handleResetSkinAndCape();
                            return 1;
                        })
                        .then(ClientCommands.literal("all")
                                .executes(_ -> {
                                    KeyInputHandler.handleResetSkinAndCape();
                                    return 1;
                                }))
                        .then(ClientCommands.literal("skin")
                                .executes(_ -> {
                                    KeyInputHandler.handleResetSkin();
                                    return 1;
                                }))
                        .then(ClientCommands.literal("cape")
                                .executes(_ -> {
                                    KeyInputHandler.handleResetCape();
                                    return 1;
                                })))
                .then(ClientCommands.literal("toggle")
                        .then(ClientCommands.literal("cape")
                                .executes(_ -> {
                                    KeyInputHandler.handleToggleCape();
                                    return 1;
                                })))
                .then(ClientCommands.literal("random")
                        .executes(_ -> {
                            KeyInputHandler.handleRandomSkin();
                            return 1;
                        }))
                .then(ClientCommands.literal("vision")
                        .executes(_ -> {
                            KeyInputHandler.handleToggleRealSkinVision();
                            return 1;
                        })
                        .then(ClientCommands.literal("toggle")
                                .executes(_ -> {
                                    KeyInputHandler.handleToggleRealSkinVision();
                                    return 1;
                                }))
                        .then(ClientCommands.literal("on")
                                .executes(_ -> {
                                    KeyInputHandler.handleSetRealSkinVision(true);
                                    return 1;
                                }))
                        .then(ClientCommands.literal("off")
                                .executes(_ -> {
                                    KeyInputHandler.handleSetRealSkinVision(false);
                                    return 1;
                                })))
                .then(ClientCommands.literal("fetch")
                        .then(ClientCommands.literal("skin")
                                .then(ClientCommands.argument("source", StringArgumentType.greedyString())
                                        .executes(ctx -> executeFetch(
                                                SkinDownloader.AssetType.SKIN,
                                                StringArgumentType.getString(ctx, "source")
                                        ))))
                        .then(ClientCommands.literal("cape")
                                .then(ClientCommands.argument("source", StringArgumentType.greedyString())
                                        .executes(ctx -> executeFetch(
                                                SkinDownloader.AssetType.CAPE,
                                                StringArgumentType.getString(ctx, "source")
                                        )))))
                .then(ClientCommands.literal("open")
                        .executes(_ -> scheduleScreenOpen(() -> new SkinSelectionScreen(null)))
                        .then(ClientCommands.literal("menu")
                                .executes(_ -> scheduleScreenOpen(() -> new SkinSelectionScreen(null))))
                        .then(ClientCommands.literal("loadouts")
                                .executes(_ -> scheduleScreenOpen(
                                        () -> new LoadoutsScreen(null, LoadoutManager.captureActiveSnapshot())
                                )))
                        .then(ClientCommands.literal("fetch")
                                .executes(_ -> scheduleScreenOpen(
                                        () -> new FetchAssetScreen(null, SkinSelectionList.ListMode.SKINS)
                                )))
                        .then(ClientCommands.literal("settings")
                                .executes(_ -> scheduleScreenOpen(() -> new SettingsScreen(null)))));
    }

    // --- COMMAND HANDLERS ---

    private static int executeHelp(FabricClientCommandSource source) {
        boolean aliasActive = isMscAliasActive(source);
        String prefix = aliasActive ? ("/" + ALIAS_COMMAND) : ("/" + PRIMARY_COMMAND);

        MutableComponent header = Component.literal("MrChair1's Skin Changer Commands ")
                .withStyle(style -> style.withColor(COLOR_ACCENT).withBold(true));
        if (aliasActive) {
            header.append(Component.literal("(/msc active)").withStyle(ChatFormatting.GRAY));
        } else {
            header.append(Component.literal("(/msc inactive - already in use)").withStyle(ChatFormatting.YELLOW));
        }
        source.sendFeedback(header);

        sendHelpLine(source, prefix + " skin <name> [auto | wide | slim]", "Apply a local skin");
        sendHelpLine(source, prefix + " cape <name>", "Apply a local cape");
        sendHelpLine(source, prefix + " loadout <1 | 2 | 3 | next>", "Apply or cycle loadouts");
        sendHelpLine(source, prefix + " reset [skin | cape | all]", "Reset skin and/or cape");
        sendHelpLine(source, prefix + " toggle cape", "Hide or restore active cape");
        sendHelpLine(source, prefix + " random", "Apply a random valid skin");
        sendHelpLine(source, prefix + " vision [on | off | toggle]", "Toggle Real Skin Vision");
        sendHelpLine(source, prefix + " fetch <skin | cape> <source>", "Download by username or URL");
        sendHelpLine(source, prefix + " open [menu | loadouts | fetch | settings]", "Open mod UI screens");
        sendHelpLine(source, prefix + " help", "Show this command list");
        return 1;
    }

    private static void sendHelpLine(FabricClientCommandSource source, String usage, String description) {
        MutableComponent line = Component.literal("  ")
                .append(Component.literal(usage).withStyle(style -> style.withColor(COLOR_ACCENT)))
                .append(Component.literal(" - ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.literal(description).withStyle(ChatFormatting.GRAY));
        source.sendFeedback(line);
    }

    private static int executeApplySkin(String rawName, boolean hasExplicitModel, PlayerModelType explicitModel) {
        String query = normalizeInputName(rawName);
        if (query.isEmpty()) {
            NotificationManager.showHud("Please specify a skin name", NotificationManager.COLOR_ERROR);
            return 0;
        }

        File matchedFile = findPngFileInFolder(SkinManager.getSkinsFolder(), query);
        if (matchedFile == null) {
            NotificationManager.showHud("Skin not found: " + query, NotificationManager.COLOR_ERROR);
            return 0;
        }

        PlayerSkinInfo skin = SkinManager.inspectSkinFile(matchedFile);
        String displayName = KeyInputHandler.stripPngExtension(skin.name());
        if (skin.error() != null) {
            NotificationManager.showHud("Invalid skin file: " + displayName, NotificationManager.COLOR_ERROR);
            return 0;
        }

        PlayerModelType effectiveOverride;
        if (hasExplicitModel) {
            SkinManager.setSkinModelOverride(skin.name(), explicitModel);
            effectiveOverride = explicitModel;
        } else {
            effectiveOverride = SkinManager.getSkinModelOverride(skin.name());
        }

        SkinManager.modelOverride = effectiveOverride;
        SkinManager.setSkin(skin, effectiveOverride);
        SkinManager.playClickSound();

        String toastText = hasExplicitModel
                ? "Applied skin: " + displayName + " (" + formatModelLabel(explicitModel) + ")"
                : "Applied skin: " + displayName;
        NotificationManager.showHud(toastText, NotificationManager.COLOR_SUCCESS);
        return 1;
    }

    private static int executeApplyCape(String rawName) {
        String query = normalizeInputName(rawName);
        if (query.isEmpty()) {
            NotificationManager.showHud("Please specify a cape name", NotificationManager.COLOR_ERROR);
            return 0;
        }

        File matchedFile = findPngFileInFolder(CapeManager.getCapesFolder(), query);
        if (matchedFile == null) {
            NotificationManager.showHud("Cape not found: " + query, NotificationManager.COLOR_ERROR);
            return 0;
        }

        PlayerCapeInfo cape = CapeManager.inspectCapeFile(matchedFile);
        String displayName = KeyInputHandler.stripPngExtension(cape.name());
        if (!cape.isValid()) {
            NotificationManager.showHud("Invalid cape file: " + displayName, NotificationManager.COLOR_ERROR);
            return 0;
        }

        boolean applied = CapeManager.applyCape(cape);
        if (!applied) {
            NotificationManager.showHud("Failed to apply cape: " + displayName, NotificationManager.COLOR_ERROR);
            return 0;
        }

        SkinManager.playClickSound();
        NotificationManager.showHud("Applied cape: " + displayName, NotificationManager.COLOR_SUCCESS);
        return 1;
    }

    private static int executeFetch(SkinDownloader.AssetType type, String rawSource) {
        String source = normalizeInputName(rawSource);
        if (source.isEmpty()) {
            NotificationManager.showHud("Please provide a username or PNG URL", NotificationManager.COLOR_ERROR);
            return 0;
        }

        String kind = type == SkinDownloader.AssetType.CAPE ? "cape" : "skin";
        NotificationManager.showHud("Fetching " + kind + "...", NotificationManager.COLOR_INFO);

        SkinDownloader.downloadAsset(
                type,
                source,
                "",
                () -> false,
                (finalFileName, wasRenamed) -> {
                    invalidateSuggestionCaches();

                    // Reconcile custom order immediately so the new asset is registered on disk
                    if (type == SkinDownloader.AssetType.CAPE) {
                        CapeManager.listCapes();
                    } else {
                        SkinManager.getAvailableSkins();
                    }

                    Minecraft mc = Minecraft.getInstance();
                    if (mc == null || mc.player == null || mc.level == null) {
                        return;
                    }

                    SkinSelectionList.ListMode targetMode = type == SkinDownloader.AssetType.CAPE
                            ? SkinSelectionList.ListMode.CAPES
                            : SkinSelectionList.ListMode.SKINS;

                    if (mc.gui.screen() instanceof SkinSelectionScreen skinScreen) {
                        skinScreen.onAssetDownloaded(targetMode, finalFileName, wasRenamed);
                        return;
                    }

                    SkinManager.playClickSound();
                    String baseName = KeyInputHandler.stripPngExtension(finalFileName);
                    String suffix = wasRenamed ? " (renamed)" : "";
                    NotificationManager.showHud(
                            "Downloaded " + kind + ": " + baseName + suffix,
                            NotificationManager.COLOR_SUCCESS
                    );
                },
                errorMessage -> {
                    String msg = (errorMessage != null && !errorMessage.isBlank())
                            ? errorMessage
                            : "Download failed.";
                    Minecraft mc = Minecraft.getInstance();
                    if (mc != null && mc.gui.screen() instanceof SkinSelectionScreen skinScreen) {
                        skinScreen.setStatusMessage(msg, NotificationManager.COLOR_ERROR);
                    } else {
                        NotificationManager.showHud(msg, NotificationManager.COLOR_ERROR);
                    }
                }
        );
        return 1;
    }

    // --- NEXT-TICK DEFERRED SCREEN OPENING ---

    private static int scheduleScreenOpen(Supplier<Screen> screenFactory) {
        pendingScreenFactory = screenFactory;
        pendingScreenWaitTicks = 0;
        return 1;
    }

    private static void tickPendingScreenOpen(Minecraft client) {
        if (pendingScreenFactory == null) {
            return;
        }
        if (client.player == null || client.level == null) {
            pendingScreenFactory = null;
            pendingScreenWaitTicks = 0;
            return;
        }

        // Wait until ChatScreen has finished dismissing so it never wipes out the newly opened mod screen
        if (client.gui.screen() instanceof ChatScreen) {
            pendingScreenWaitTicks++;
            if (pendingScreenWaitTicks < 5) {
                return;
            }
        }

        Supplier<Screen> factory = pendingScreenFactory;
        pendingScreenFactory = null;
        pendingScreenWaitTicks = 0;

        if (client.gui.screen() == null || client.gui.screen() instanceof ChatScreen) {
            client.gui.setScreen(factory.get());
        }
    }

    // --- SUGGESTIONS & FILENAME MATCHING ---

    private static List<String> getValidSkinSuggestionNames() {
        long now = Util.getMillis();
        if (now - cachedSkinsTimestampMs <= SUGGESTION_CACHE_TTL_MS) {
            return cachedValidSkinNames;
        }
        List<PlayerSkinInfo> validSkins = SkinManager.getValidSkins();
        List<String> names = new ArrayList<>(validSkins.size());
        for (PlayerSkinInfo skin : validSkins) {
            if (skin != null && skin.name() != null) {
                names.add(KeyInputHandler.stripPngExtension(skin.name()));
            }
        }
        names.sort(String.CASE_INSENSITIVE_ORDER);
        cachedValidSkinNames = names;
        cachedSkinsTimestampMs = now;
        return names;
    }

    private static List<String> getValidCapeSuggestionNames() {
        long now = Util.getMillis();
        if (now - cachedCapesTimestampMs <= SUGGESTION_CACHE_TTL_MS) {
            return cachedValidCapeNames;
        }
        List<PlayerCapeInfo> capes = CapeManager.listCapes();
        List<String> names = new ArrayList<>(capes.size());
        for (PlayerCapeInfo cape : capes) {
            if (cape != null && cape.isValid() && cape.name() != null) {
                names.add(KeyInputHandler.stripPngExtension(cape.name()));
            }
        }
        names.sort(String.CASE_INSENSITIVE_ORDER);
        cachedValidCapeNames = names;
        cachedCapesTimestampMs = now;
        return names;
    }

    private static CompletableFuture<Suggestions> suggestNames(
            SuggestionsBuilder builder,
            List<String> baseNames,
            boolean quoteForBrigadierString
    ) {
        String remaining = builder.getRemaining();
        String normalizedPrefix = remaining.startsWith("\"") ? remaining.substring(1) : remaining;
        String lowerPrefix = normalizedPrefix.toLowerCase(Locale.ROOT);

        for (String baseName : baseNames) {
            String lowerBase = baseName.toLowerCase(Locale.ROOT);
            String lowerWithExt = lowerBase + ".png";
            if (lowerPrefix.isEmpty() || lowerBase.startsWith(lowerPrefix) || lowerWithExt.startsWith(lowerPrefix)) {
                String candidate = quoteForBrigadierString
                        ? StringArgumentType.escapeIfRequired(baseName)
                        : baseName;
                builder.suggest(candidate);
            }
        }
        return builder.buildFuture();
    }

    private static File findPngFileInFolder(File folder, String query) {
        if (folder == null || !folder.isDirectory()) {
            return null;
        }
        File[] files = folder.listFiles((_, name) -> name.toLowerCase(Locale.ROOT).endsWith(".png"));
        if (files == null || files.length == 0) {
            return null;
        }

        String queryStem = KeyInputHandler.stripPngExtension(query);
        File caseInsensitiveMatch = null;

        // Sort deterministically so tie-breaking on case-sensitive filesystems is predictable
        java.util.Arrays.sort(files, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        for (File file : files) {
            String fileName = file.getName();
            String fileStem = KeyInputHandler.stripPngExtension(fileName);

            if (fileName.equals(query) || fileStem.equals(queryStem)) {
                return file;
            }
            if (caseInsensitiveMatch == null
                    && (fileName.equalsIgnoreCase(query) || fileStem.equalsIgnoreCase(queryStem))) {
                caseInsensitiveMatch = file;
            }
        }
        return caseInsensitiveMatch;
    }

    private static String normalizeInputName(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        if (trimmed.length() >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            trimmed = trimmed.substring(1, trimmed.length() - 1).trim();
        }
        return trimmed;
    }

    private static String formatModelLabel(PlayerModelType model) {
        if (model == PlayerModelType.WIDE) {
            return "Wide";
        }
        if (model == PlayerModelType.SLIM) {
            return "Slim";
        }
        return "Auto";
    }
}
