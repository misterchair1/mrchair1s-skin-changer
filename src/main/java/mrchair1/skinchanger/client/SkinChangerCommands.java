package mrchair1.skinchanger.client;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
//? if >=26.4 {
/*import com.mojang.brigadier.context.CommandContext;
*///?}
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
//? if >=26.4 {
/*import net.minecraft.commands.SuggestionBox;
import net.minecraft.commands.suggestions.SerializableCustomSuggestion;
import net.minecraft.commands.suggestions.SuggestionContext;
*///?}
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.PlayerModelType;

//? fabric {
import mrchair1.skinchanger.MrChair1SSkinChanger;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.resources.Identifier;
//?} elif neoforge {
/*import net.minecraft.commands.CommandSourceStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.common.NeoForge;
*///?}

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Client-side command support registering {@code /mrchair1sskinchanger} and a collision-safe
 * {@code /msc} alias wired directly into the mod's skin, cape, loadout, fetch, Real Skin Vision,
 * and UI screen managers.
 */
public final class SkinChangerCommands {
    public static final String PRIMARY_COMMAND = "mrchair1sskinchanger";
    public static final String ALIAS_COMMAND = "msc";

    //? fabric {
    private static final Identifier ALIAS_PHASE = MrChair1SSkinChanger.id("command_alias");
    //?}
    private static final int COLOR_ACCENT = 0x88C0FF;
    private static final long SUGGESTION_CACHE_TTL_MS = 2000L;

    // Collision tracking for /msc (client-mod phase check + server command tree check)
    private static boolean mscRegisteredOnClient = false;
    //? if >=26.4 {
    /*private static SuggestionBox lastInspectedServerSuggestions = null;
    *///?} else {
    private static CommandDispatcher<?> lastInspectedServerDispatcher = null;
    //?}
    private static boolean serverHasMscCommand = false;

    // Deferred screen-opening state (waits until ChatScreen closes after command execution)
    private static Supplier<Screen> pendingScreenFactory = null;
    private static int pendingScreenWaitTicks = 0;

    // Short-TTL suggestion caches to avoid re-parsing PNG headers on every chat keystroke
    private static List<String> cachedValidSkinNames = List.of();
    private static long cachedSkinsTimestampMs = 0L;
    private static List<String> cachedValidCapeNames = List.of();
    private static long cachedCapesTimestampMs = 0L;

    private SkinChangerCommands() {
    }

    public static void register() {
        //? fabric {
        ClientCommandRegistrationCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, ALIAS_PHASE);

        // Always register the primary command in the default phase
        ClientCommandRegistrationCallback.EVENT.register(Event.DEFAULT_PHASE, (dispatcher, _) -> {
            resetServerCollisionCache();
            dispatcher.register(buildFabricRootCommand(PRIMARY_COMMAND));
        });

        // Register /msc in a post-default phase only if no other client mod already claimed it
        ClientCommandRegistrationCallback.EVENT.register(ALIAS_PHASE, (dispatcher, _) -> {
            if (dispatcher.getRoot().getChild(ALIAS_COMMAND) == null) {
                LiteralArgumentBuilder<FabricClientCommandSource> aliasRoot = buildFabricRootCommand(ALIAS_COMMAND)
                        .requires(SkinChangerCommands::canUseMscAlias);
                dispatcher.register(aliasRoot);
                mscRegisteredOnClient = true;
            } else {
                mscRegisteredOnClient = false;
            }
        });

        ClientTickEvents.END_CLIENT_TICK.register(SkinChangerCommands::tickPendingScreenOpen);
        //?} elif neoforge {
        /*// Always register the primary command at normal priority
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, RegisterClientCommandsEvent.class, event -> {
            resetServerCollisionCache();
            event.getDispatcher().register(buildNeoForgeRootCommand(PRIMARY_COMMAND));
        });

        // Register /msc at low priority only if neither another client mod nor the server claimed it.
        // At this point during ClientCommandHandler.mergeServerCommands, mc.getConnection().getCommands()
        // still holds the fresh, unmerged server-only command dispatcher.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, RegisterClientCommandsEvent.class, event -> {
            boolean clientClaimed = event.getDispatcher().getRoot().getChild(ALIAS_COMMAND) != null;
            boolean serverClaimed = hasServerMscCommand(Minecraft.getInstance());
            serverHasMscCommand = serverClaimed;
            if (!clientClaimed && !serverClaimed) {
                event.getDispatcher().register(buildNeoForgeRootCommand(ALIAS_COMMAND));
                mscRegisteredOnClient = true;
            } else {
                mscRegisteredOnClient = false;
            }
        });

        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, _ -> tickPendingScreenOpen(Minecraft.getInstance()));
        *///?}
    }

    public static void onDisconnect() {
        pendingScreenFactory = null;
        pendingScreenWaitTicks = 0;
        resetServerCollisionCache();
        invalidateSuggestionCaches();
    }

    private static void resetServerCollisionCache() {
        //? if >=26.4 {
        /*lastInspectedServerSuggestions = null;
        *///?} else {
        lastInspectedServerDispatcher = null;
        //?}
        serverHasMscCommand = false;
    }

    private static void invalidateSuggestionCaches() {
        cachedSkinsTimestampMs = 0L;
        cachedCapesTimestampMs = 0L;
    }

    //? fabric {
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
        //? if >=26.4 {
        /*SuggestionBox serverSuggestions = client.getConnection().commandSuggestions();
        if (serverSuggestions != lastInspectedServerSuggestions) {
            lastInspectedServerSuggestions = serverSuggestions;
            serverHasMscCommand = serverSuggestions != null
                    && !serverSuggestions.parse(ALIAS_COMMAND, client.getConnection().getSuggestionsProvider())
                            .parseResults().getContext().getNodes().isEmpty();
        }
        *///?} else {
        CommandDispatcher<?> serverDispatcher = client.getConnection().getCommands();
        if (serverDispatcher != lastInspectedServerDispatcher) {
            lastInspectedServerDispatcher = serverDispatcher;
            serverHasMscCommand = serverDispatcher != null
                    && serverDispatcher.getRoot().getChild(ALIAS_COMMAND) != null;
        }
        //?}
        return !serverHasMscCommand;
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> buildFabricRootCommand(String rootName) {
        return new CommandTree<FabricClientCommandSource>(ctx -> {
            FabricClientCommandSource source = ctx.getSource();
            return executeHelp(source::sendFeedback, canUseMscAlias(source));
        }).build(rootName);
    }
    //?} elif neoforge {
    /*private static LiteralArgumentBuilder<CommandSourceStack> buildNeoForgeRootCommand(String rootName) {
        return new CommandTree<CommandSourceStack>(ctx -> {
            CommandSourceStack source = ctx.getSource();
            return executeHelp(msg -> source.sendSuccess(() -> msg, false), mscRegisteredOnClient);
        }).build(rootName);
    }
    *///?}

    //? if neoforge && >=26.4 {
    /*private static boolean hasServerMscCommand(Minecraft client) {
        // On NeoForge 26.4, ClientCommandHandler.mergeServerCommands fires RegisterClientCommandsEvent
        // before assigning the new server SuggestionBox to ClientPacketListener, so only client-mod
        // collision checks are available at registration time.
        return false;
    }
    *///?} elif neoforge {
    /*private static boolean hasServerMscCommand(Minecraft client) {
        if (client == null || client.getConnection() == null) {
            return false;
        }
        CommandDispatcher<?> serverDispatcher = client.getConnection().getCommands();
        lastInspectedServerDispatcher = serverDispatcher;
        return serverDispatcher != null
                && serverDispatcher.getRoot().getChild(ALIAS_COMMAND) != null;
    }
    *///?}

    private static <S> SuggestionProvider<S> createSuggestionProvider(
            Function<SuggestionsBuilder, CompletableFuture<Suggestions>> generator
    ) {
        //? if >=26.4 {
        /*return new ClientCustomSuggestion(generator).toBrigadier();
        *///?} else {
        return (_, builder) -> generator.apply(builder);
        //?}
    }

    //? if >=26.4 {
    /*// Client-side SerializableCustomSuggestion wrapper required by Minecraft 26.4 / NeoForge's
    // ClientCommandHandler.mergeServerCommands. Returning a distinct non-AskServer Type ensures
    // NeoForge merges the wrapper directly into the client SuggestionBox (SuggestionContext source)
    // instead of invoking it through ClientCommandSourceStack.
    private static final class ClientCustomSuggestion implements SerializableCustomSuggestion {
        private final Function<SuggestionsBuilder, CompletableFuture<Suggestions>> generator;
        private final SerializableCustomSuggestion.Type<ClientCustomSuggestion> type;

        private ClientCustomSuggestion(Function<SuggestionsBuilder, CompletableFuture<Suggestions>> generator) {
            this.generator = generator;
            this.type = SerializableCustomSuggestion.singletonType(this);
        }

        @Override
        public SerializableCustomSuggestion.Type<ClientCustomSuggestion> type() {
            return this.type;
        }

        @Override
        public CompletableFuture<Suggestions> generate(
                CommandContext<? extends SuggestionContext> context,
                SuggestionsBuilder builder
        ) {
            return this.generator.apply(builder);
        }
    }
    *///?}

    private static final class CommandTree<S> {
        private final Command<S> helpCommand;
        private final SuggestionProvider<S> skinSuggestions =
                createSuggestionProvider(builder -> suggestNames(builder, getValidSkinSuggestionNames(), true));
        private final SuggestionProvider<S> capeSuggestions =
                createSuggestionProvider(builder -> suggestNames(builder, getValidCapeSuggestionNames(), false));

        private CommandTree(Command<S> helpCommand) {
            this.helpCommand = helpCommand;
        }

        private LiteralArgumentBuilder<S> literal(String name) {
            return LiteralArgumentBuilder.literal(name);
        }

        private <T> RequiredArgumentBuilder<S, T> argument(String name, ArgumentType<T> type) {
            return RequiredArgumentBuilder.argument(name, type);
        }

        private LiteralArgumentBuilder<S> build(String rootName) {
            return literal(rootName)
                    // Bare command prints help (avoids Brigadier's bare-redirect pitfall on /msc)
                    .executes(this.helpCommand)
                    .then(literal("help")
                            .executes(this.helpCommand))
                    .then(literal("skin")
                            .then(argument("name", StringArgumentType.string())
                                    .suggests(this.skinSuggestions)
                                    .executes(ctx -> executeApplySkin(
                                            StringArgumentType.getString(ctx, "name"),
                                            false,
                                            null
                                    ))
                                    .then(literal("auto")
                                            .executes(ctx -> executeApplySkin(
                                                    StringArgumentType.getString(ctx, "name"),
                                                    true,
                                                    null
                                            )))
                                    .then(literal("wide")
                                            .executes(ctx -> executeApplySkin(
                                                    StringArgumentType.getString(ctx, "name"),
                                                    true,
                                                    PlayerModelType.WIDE
                                            )))
                                    .then(literal("slim")
                                            .executes(ctx -> executeApplySkin(
                                                    StringArgumentType.getString(ctx, "name"),
                                                    true,
                                                    PlayerModelType.SLIM
                                            )))))
                    .then(literal("cape")
                            .then(argument("name", StringArgumentType.greedyString())
                                    .suggests(this.capeSuggestions)
                                    .executes(ctx -> executeApplyCape(StringArgumentType.getString(ctx, "name")))))
                    .then(literal("loadout")
                            .then(literal("1")
                                    .executes(_ -> {
                                        KeyInputHandler.handleApplyLoadout(0);
                                        return 1;
                                    }))
                            .then(literal("2")
                                    .executes(_ -> {
                                        KeyInputHandler.handleApplyLoadout(1);
                                        return 1;
                                    }))
                            .then(literal("3")
                                    .executes(_ -> {
                                        KeyInputHandler.handleApplyLoadout(2);
                                        return 1;
                                    }))
                            .then(literal("next")
                                    .executes(_ -> {
                                        KeyInputHandler.handleCycleLoadout();
                                        return 1;
                                    })))
                    .then(literal("reset")
                            .executes(_ -> {
                                KeyInputHandler.handleResetSkinAndCape();
                                return 1;
                            })
                            .then(literal("all")
                                    .executes(_ -> {
                                        KeyInputHandler.handleResetSkinAndCape();
                                        return 1;
                                    }))
                            .then(literal("skin")
                                    .executes(_ -> {
                                        KeyInputHandler.handleResetSkin();
                                        return 1;
                                    }))
                            .then(literal("cape")
                                    .executes(_ -> {
                                        KeyInputHandler.handleResetCape();
                                        return 1;
                                    })))
                    .then(literal("toggle")
                            .then(literal("cape")
                                    .executes(_ -> {
                                        KeyInputHandler.handleToggleCape();
                                        return 1;
                                    })))
                    .then(literal("random")
                            .executes(_ -> {
                                KeyInputHandler.handleRandomSkin();
                                return 1;
                            }))
                    .then(literal("vision")
                            .executes(_ -> {
                                KeyInputHandler.handleToggleRealSkinVision();
                                return 1;
                            })
                            .then(literal("toggle")
                                    .executes(_ -> {
                                        KeyInputHandler.handleToggleRealSkinVision();
                                        return 1;
                                    }))
                            .then(literal("on")
                                    .executes(_ -> {
                                        KeyInputHandler.handleSetRealSkinVision(true);
                                        return 1;
                                    }))
                            .then(literal("off")
                                    .executes(_ -> {
                                        KeyInputHandler.handleSetRealSkinVision(false);
                                        return 1;
                                    })))
                    .then(literal("fetch")
                            .then(literal("skin")
                                    .then(argument("source", StringArgumentType.greedyString())
                                            .executes(ctx -> executeFetch(
                                                    SkinDownloader.AssetType.SKIN,
                                                    StringArgumentType.getString(ctx, "source")
                                            ))))
                            .then(literal("cape")
                                    .then(argument("source", StringArgumentType.greedyString())
                                            .executes(ctx -> executeFetch(
                                                    SkinDownloader.AssetType.CAPE,
                                                    StringArgumentType.getString(ctx, "source")
                                            )))))
                    .then(literal("open")
                            .executes(_ -> scheduleScreenOpen(() -> new SkinSelectionScreen(null)))
                            .then(literal("menu")
                                    .executes(_ -> scheduleScreenOpen(() -> new SkinSelectionScreen(null))))
                            .then(literal("loadouts")
                                    .executes(_ -> scheduleScreenOpen(
                                            () -> new LoadoutsScreen(null, LoadoutManager.captureActiveSnapshot())
                                    )))
                            .then(literal("fetch")
                                    .executes(_ -> scheduleScreenOpen(
                                            () -> new FetchAssetScreen(null, SkinSelectionList.ListMode.SKINS)
                                    )))
                            .then(literal("settings")
                                    .executes(_ -> scheduleScreenOpen(() -> new SettingsScreen(null)))));
        }
    }

    // --- COMMAND HANDLERS ---

    private static int executeHelp(Consumer<Component> feedback, boolean aliasActive) {
        String prefix = aliasActive ? ("/" + ALIAS_COMMAND) : ("/" + PRIMARY_COMMAND);

        MutableComponent header = Component.literal("MrChair1's Skin Changer Commands ")
                .withStyle(style -> style.withColor(COLOR_ACCENT).withBold(true));
        if (aliasActive) {
            header.append(Component.literal("(/msc active)").withStyle(ChatFormatting.GRAY));
        } else {
            header.append(Component.literal("(/msc inactive - already in use)").withStyle(ChatFormatting.YELLOW));
        }
        feedback.accept(header);

        sendHelpLine(feedback, prefix + " skin <name> [auto | wide | slim]", "Apply a local skin");
        sendHelpLine(feedback, prefix + " cape <name>", "Apply a local cape");
        sendHelpLine(feedback, prefix + " loadout <1 | 2 | 3 | next>", "Apply or cycle loadouts");
        sendHelpLine(feedback, prefix + " reset [skin | cape | all]", "Reset skin and/or cape");
        sendHelpLine(feedback, prefix + " toggle cape", "Hide or show your cape");
        sendHelpLine(feedback, prefix + " random", "Apply a random valid skin");
        sendHelpLine(feedback, prefix + " vision [on | off | toggle]", "Toggle Real Skin Vision");
        sendHelpLine(feedback, prefix + " fetch <skin | cape> <source>", "Download by username or URL");
        sendHelpLine(feedback, prefix + " open [menu | loadouts | fetch | settings]", "Open mod UI screens");
        sendHelpLine(feedback, prefix + " help", "Show this command list");
        return 1;
    }

    private static void sendHelpLine(Consumer<Component> feedback, String usage, String description) {
        MutableComponent line = Component.literal("  ")
                .append(Component.literal(usage).withStyle(style -> style.withColor(COLOR_ACCENT)))
                .append(Component.literal(" - ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.literal(description).withStyle(ChatFormatting.GRAY));
        feedback.accept(line);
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
        if (client == null || pendingScreenFactory == null) {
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
