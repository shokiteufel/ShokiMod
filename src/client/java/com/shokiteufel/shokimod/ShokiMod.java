package com.shokiteufel.shokimod;

import com.shokiteufel.shokimod.data.BannerDesign;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.PetProfitData;
import com.shokiteufel.shokimod.util.BundledSounds;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.gui.PetHudBuilderScreen;
import com.shokiteufel.shokimod.gui.PetProfitScreen;
import com.shokiteufel.shokimod.gui.ShokiConfigEditor;
import com.shokiteufel.shokimod.handler.FloorDropHandler;
import com.shokiteufel.shokimod.handler.NetworkHandler;
import com.shokiteufel.shokimod.handler.CakeReminder;
import com.shokiteufel.shokimod.handler.GuildEvents;
import com.shokiteufel.shokimod.handler.HotspotTracker;
import com.shokiteufel.shokimod.handler.RareLootHandler;
import com.shokiteufel.shokimod.render.DropBanner;
import com.shokiteufel.shokimod.render.EntityHighlightManager;
import com.shokiteufel.shokimod.scanner.LocationScanner;
import com.shokiteufel.shokimod.scanner.ContestState;
import com.shokiteufel.shokimod.scanner.NestTracker;
import com.shokiteufel.shokimod.session.SessionManager;
import com.shokiteufel.shokimod.scanner.TabListScanner;

import com.mojang.brigadier.arguments.StringArgumentType;
import io.github.notenoughupdates.moulconfig.gui.GuiContext;
import io.github.notenoughupdates.moulconfig.gui.GuiElementComponent;
import io.github.notenoughupdates.moulconfig.platform.MoulConfigScreenComponent;
import io.github.notenoughupdates.moulconfig.processor.ConfigProcessorDriver;
import io.github.notenoughupdates.moulconfig.processor.MoulConfigProcessor;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ShokiMod implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("ShokiMod");

    // The settings window must not open from within the chat input,
    // otherwise the chat closes it again immediately. Hence only in the next tick
    private static boolean openConfigNextTick = false;
    private static boolean openHudNextTick = false;
    private static boolean askResetTrackersNextTick = false;
    private static boolean openCorpseTrackerNextTick = false;
    private static boolean openPetProfitNextTick = false;
    private static boolean openShardProfitNextTick = false;
    private static boolean openMinionCalcNextTick = false;
    private static boolean openCraftProfitNextTick = false;
    private static boolean openFlipProfitNextTick = false;
    private static boolean openFishingProfitNextTick = false;
    private static boolean openDyeRotationNextTick = false;
    private static boolean openSeaCreaturesNextTick = false;
    private static boolean openCocoonsNextTick = false;
    private static boolean openEffectsNextTick = false;
    private static boolean openChatRulesNextTick = false;
    private static boolean openProfitItemsNextTick = false;
    private static boolean openDayProfitNextTick = false;
    /** Instead of the list of years, show this year's goods right away - 0 means: as before */
    private static int openYearNextTick = 0;

    /** A reply of the command /shoki ignorevein into chat */
    private static void sayVein(String text) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        client.player.sendSystemMessage(Component.literal("[ShokiMod] ")
                .withStyle(net.minecraft.ChatFormatting.DARK_AQUA)
                .append(Component.literal(text).withStyle(net.minecraft.ChatFormatting.GRAY)));
    }
    private static boolean openPetBuilderNextTick = false;


    @Override
    public void onInitializeClient() {
        ModConfig.load();
        BundledSounds.seed();
        NetworkHandler.init();
        // Packet layer. Without subscribers and without the check switch it has no effect; an error here must never prevent startup
        try {
            com.shokiteufel.shokimod.paket.PaketBus.init();
            com.shokiteufel.shokimod.paket.zustand.PaketZustaende.init();
            // Packet core (inventory mirror and origin from packets), profit tracker with the window open, shadow mode
            // (switches -Dshokimod.paketzugänge=aus|beobachten|an and -Dshokimod.kern.schatten=aus)
            com.shokiteufel.shokimod.paket.anschluss.KernAnschluss.init();
            com.shokiteufel.shokimod.paket.PaketDiagnose.init();
            // Server corrections of the own position into the log (switch Logs > Position log), read-only
            com.shokiteufel.shokimod.handler.RubberbandLog.init();
            // Dojo: the block updates for the helpers that watch blocks (only read, only with a helper on)
            com.shokiteufel.shokimod.handler.DojoBlocks.init();
            // Dojo > Tenacity helper: new and vanished armor stands, flame particles
            com.shokiteufel.shokimod.handler.DojoTenacity.init();
        } catch (Throwable t) {
            com.mojang.logging.LogUtils.getLogger().error("ShokiMod packets: start failed, the packet layer stays off", t);
        }
        // Location detection is a prerequisite for everything else, so it comes first
        LocationScanner.register();
        TabListScanner.register();
        EntityHighlightManager.register();
        // Dojo > Force helper: a hit on a zombie resets its time
        com.shokiteufel.shokimod.handler.DojoForce.register();
        FloorDropHandler.register();
        com.shokiteufel.shokimod.handler.ParticleTracer.register();
        RareLootHandler.register();
        com.shokiteufel.shokimod.handler.ProfitTracker.register();
        GuildEvents.register();
        CakeReminder.register();
        com.shokiteufel.shokimod.handler.UbikReminder.register();
        com.shokiteufel.shokimod.handler.HotbarCooldown.register();
        // Commands one after another with a gap (a click in chat only runs one)
        com.shokiteufel.shokimod.handler.CommandSequence.register();
        com.shokiteufel.shokimod.handler.DarkAuctionReminder.register();
        com.shokiteufel.shokimod.handler.HidePlayers.register();
        com.shokiteufel.shokimod.handler.FrontCamera.register();
        com.shokiteufel.shokimod.handler.NoCursorReset.register();
        com.shokiteufel.shokimod.handler.FireVeil.register();
        com.shokiteufel.shokimod.handler.FrozenBlaze.register();
        com.shokiteufel.shokimod.handler.HideFishingMobs.register();
        com.shokiteufel.shokimod.handler.TreasureTracker.register();
        com.shokiteufel.shokimod.handler.FishingHookDisplay.register();
        com.shokiteufel.shokimod.handler.CorpseTracker.register();
        com.shokiteufel.shokimod.handler.CrystalMap.register();
        com.shokiteufel.shokimod.handler.FishingBaitDisplay.register();
        com.shokiteufel.shokimod.handler.SeaCreatureCocoon.register();
        com.shokiteufel.shokimod.handler.SlayerCocoon.register();
        com.shokiteufel.shokimod.handler.SkillProgress.register();
        com.shokiteufel.shokimod.handler.AuctionUnderbid.register();
        com.shokiteufel.shokimod.handler.AuctionHighlights.register();
        com.shokiteufel.shokimod.handler.BazaarHelpers.register();
        com.shokiteufel.shokimod.handler.NpcDayLimit.register();
        com.shokiteufel.shokimod.handler.LegionBobbin.register();
        com.shokiteufel.shokimod.handler.WarpCommands.register();
        // Misc > Prevent early commands: remembers the last command and runs it again if Hypixel rejects it in the first seconds on a server
        com.shokiteufel.shokimod.handler.EarlyCommands.register();
        // Misc > Transfer cooldown: holds back /is, /warp, /hub and /warpforge right after a server change until the cooldown is over
        com.shokiteufel.shokimod.handler.TransferCooldown.register();
        // Hypixel's Mod API (optional): the party and the roles from Hypixel itself, for Guild / Party > Party > Kick by role
        com.shokiteufel.shokimod.handler.PartyInfoApi.register();
        // Chat (part 3): Copy Chat (right-click in the chat window), Current Chat Display (remembers the chat) and the commands for Tab Complete
        com.shokiteufel.shokimod.chat.CopyChat.register();
        // Inventory > Quick search: buttons above the window of the Bazaar and the Auction House
        com.shokiteufel.shokimod.handler.QuickSearch.register();
        // Inventory > Bazaar > Custom icons: Buy / Sell notes and a clock instead of the maps in the Bazaar window
        com.shokiteufel.shokimod.handler.BazaarCustomIcons.register();
        com.shokiteufel.shokimod.chat.CurrentChatDisplay.register();
        com.shokiteufel.shokimod.chat.TabCompleteCommands.register();
        com.shokiteufel.shokimod.handler.EstimatedItemValue.register();
        com.shokiteufel.shokimod.handler.SlayerSpawnParticles.register();
        com.shokiteufel.shokimod.handler.SeaCreatureNear.register();
        com.shokiteufel.shokimod.handler.PestReminder.register();
        com.shokiteufel.shokimod.handler.VisitorReminder.register();
        // Garden: the visitor window (shopping list, reward warning) and the text above their name
        com.shokiteufel.shokimod.handler.VisitorWindow.register();
        com.shokiteufel.shokimod.render.VisitorRewardNames.register();
        // NPC Shop Values (a feature of its own, not one of the 26.3 migration): the list next to the window of SkyMart, Pesthunter, Fear Mongerer, Agatha, Miria, Junker Joel, Grand Bakery and the Bits Shop
        com.shokiteufel.shokimod.handler.ShopValues.register();
        com.shokiteufel.shokimod.handler.RecipeCost.register();
        com.shokiteufel.shokimod.handler.SackValue.register();
        com.shokiteufel.shokimod.handler.SackStoredValue.register();
        com.shokiteufel.shokimod.handler.ChestValue.register();
        com.shokiteufel.shokimod.handler.PetExpTooltip.register();
        com.shokiteufel.shokimod.handler.PestTimer.register();
        com.shokiteufel.shokimod.handler.FarmingHudState.register();
        com.shokiteufel.shokimod.chat.ChatTabs.register();
        com.shokiteufel.shokimod.handler.SackOverview.register();
        com.shokiteufel.shokimod.handler.AuctionDuration.register();
        com.shokiteufel.shokimod.handler.HeartPerks.register();
        com.shokiteufel.shokimod.handler.StatsTuning.register();
        com.shokiteufel.shokimod.handler.ChocolateFactory.register();
        com.shokiteufel.shokimod.handler.VisitorChat.register();
        com.shokiteufel.shokimod.handler.HuntingBoxValue.register();
        com.shokiteufel.shokimod.handler.CalendarRealTime.register();
        com.shokiteufel.shokimod.handler.HudEditorKey.register();
        com.shokiteufel.shokimod.handler.LavaFishing.register();
        com.shokiteufel.shokimod.garden.PlotIcons.register();
        com.shokiteufel.shokimod.handler.ItemSearchKey.register();
        com.shokiteufel.shokimod.handler.DeployableReminder.register();
        com.shokiteufel.shokimod.handler.KuudraKeyCost.register();
        com.shokiteufel.shokimod.handler.JungleSkip.register();
        com.shokiteufel.shokimod.handler.HideyhoSure.register();
        com.shokiteufel.shokimod.handler.FerocityCake.register();
        com.shokiteufel.shokimod.handler.SeaCreatureHp.register();
        com.shokiteufel.shokimod.handler.TrashBooks.register();
        com.shokiteufel.shokimod.handler.SoundMute.register();
        com.shokiteufel.shokimod.handler.OutOfAirAlert.register();
        com.shokiteufel.shokimod.handler.ColdAlert.register();
        com.shokiteufel.shokimod.handler.ForgeAlert.register();
        com.shokiteufel.shokimod.handler.ForgeWindow.register();
        com.shokiteufel.shokimod.dungeonkarte.FunnyKarte.register();
        com.shokiteufel.shokimod.handler.DungeonLauf.register();
        com.shokiteufel.shokimod.util.PerfSampler.register();
        com.shokiteufel.shokimod.util.DungeonLog.register();
        com.shokiteufel.shokimod.handler.IHateDoors.register();
        com.shokiteufel.shokimod.sprung.SprungTeam.register();
        com.shokiteufel.shokimod.handler.MistBoden.register();
        com.shokiteufel.shokimod.handler.HotspotShare.register();
        com.shokiteufel.shokimod.handler.PartyInvites.register();
        com.shokiteufel.shokimod.handler.PartySync.register();
        com.shokiteufel.shokimod.handler.ShortcutHandler.register();
        com.shokiteufel.shokimod.handler.CommandAliasHandler.register();
        com.shokiteufel.shokimod.scanner.MineshaftState.register();
        com.shokiteufel.shokimod.scanner.CorpseFinder.register();
        com.shokiteufel.shokimod.scanner.OreVeins.register();
        com.shokiteufel.shokimod.handler.MineshaftProfit.register();
        com.shokiteufel.shokimod.scanner.RouteGuide.register();
        // A helper script from an update is no longer in the way now
        com.shokiteufel.shokimod.util.ModUpdater.cleanupHelper();
        HotspotTracker.register();
        com.shokiteufel.shokimod.scanner.DyeRotation.init();
        NestTracker.register();
        com.shokiteufel.shokimod.handler.FishingProfitReader.register();
        com.shokiteufel.shokimod.handler.DyeCheck.register();
        ContestState.register();
        SessionManager.register();

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (openConfigNextTick) {
                openConfigNextTick = false;
                openConfigScreen();
            }
            if (openHudNextTick) {
                openHudNextTick = false;
                client.setScreenAndShow(new HudEditorScreen(null, false));
            }
            if (askResetTrackersNextTick) {
                askResetTrackersNextTick = false;
                com.shokiteufel.shokimod.handler.TrackerResetAll.ask();
            }
            if (openCorpseTrackerNextTick) {
                openCorpseTrackerNextTick = false;
                client.setScreenAndShow(new com.shokiteufel.shokimod.gui.CorpseTrackerScreen(null));
            }
            if (openPetProfitNextTick) {
                openPetProfitNextTick = false;
                client.setScreenAndShow(new PetProfitScreen(null));
            }
            if (openShardProfitNextTick) {
                openShardProfitNextTick = false;
                client.setScreenAndShow(new com.shokiteufel.shokimod.gui.ShardProfitScreen(null));
            }
            if (openCraftProfitNextTick) {
                openCraftProfitNextTick = false;
                client.setScreenAndShow(new com.shokiteufel.shokimod.gui.CraftProfitScreen(null));
            }
            if (openMinionCalcNextTick) {
                openMinionCalcNextTick = false;
                client.setScreenAndShow(new com.shokiteufel.shokimod.gui.MinionCalcScreen(null));
            }
            if (openFishingProfitNextTick) {
                openFishingProfitNextTick = false;
                client.setScreenAndShow(new com.shokiteufel.shokimod.gui.FishingProfitScreen(""));
            }
            if (openDyeRotationNextTick) {
                openDyeRotationNextTick = false;
                client.setScreenAndShow(new com.shokiteufel.shokimod.gui.DyeRotationScreen());
            }
            if (openFlipProfitNextTick) {
                openFlipProfitNextTick = false;
                client.setScreenAndShow(new com.shokiteufel.shokimod.gui.FlipProfitScreen(null));
            }
            if (openSeaCreaturesNextTick) {
                openSeaCreaturesNextTick = false;
                client.setScreenAndShow(new com.shokiteufel.shokimod.gui.SeaCreatureScreen(null));
            }
            if (openCocoonsNextTick) {
                openCocoonsNextTick = false;
                client.setScreenAndShow(new com.shokiteufel.shokimod.gui.CocoonScreen(null));
            }
            if (openChatRulesNextTick) {
                openChatRulesNextTick = false;
                client.setScreenAndShow(new com.shokiteufel.shokimod.gui.ChatRuleScreen(null));
            }
            if (openEffectsNextTick) {
                openEffectsNextTick = false;
                client.setScreenAndShow(new com.shokiteufel.shokimod.gui.EffectsScreen(null));
            }
            if (openProfitItemsNextTick) {
                openProfitItemsNextTick = false;
                client.setScreenAndShow(new com.shokiteufel.shokimod.gui.ProfitItemScreen(null));
            }
            if (openDayProfitNextTick) {
                openDayProfitNextTick = false;
                int jahr = openYearNextTick;
                openYearNextTick = 0;
                com.shokiteufel.shokimod.data.ModConfig.DayRecord satz =
                        jahr > 0 ? com.shokiteufel.shokimod.gui.DayProfitScreen.yearRecord(jahr) : null;
                client.setScreenAndShow(satz != null
                        ? new com.shokiteufel.shokimod.gui.DayItemScreen(null, satz, "SkyBlock Year " + jahr)
                        : new com.shokiteufel.shokimod.gui.DayProfitScreen(null));
            }
            if (openPetBuilderNextTick) {
                openPetBuilderNextTick = false;
                client.setScreenAndShow(new PetHudBuilderScreen(null));
            }
            // The pet's progress is only shown in the pet menu; while that is open,
            // it is read along
            com.shokiteufel.shokimod.scanner.PetState.tick(client);
            com.shokiteufel.shokimod.handler.EssenceBonus.tick();
            com.shokiteufel.shokimod.handler.EffectsTracker.tick(client);
            com.shokiteufel.shokimod.handler.SeaCreatureTracker.tick(client);
            com.shokiteufel.shokimod.handler.SlayerSpawnCost.tick(client);
            com.shokiteufel.shokimod.handler.SlayerBossSpawn.tick(client);
            com.shokiteufel.shokimod.handler.SlayerKillTime.tick(client);
            // How many shards are in storage, as soon as the box is open
            com.shokiteufel.shokimod.scanner.ShardStock.tick(client);
            // Stat, Bestiary and attribute menus for the profit calculator, if that export is switched on
            com.shokiteufel.shokimod.scanner.CalcExport.tick(client);
            // Only if switched on - otherwise the fast Bazaar path runs alone
            // for the profit windows, as long as they are open
            com.shokiteufel.shokimod.util.BazaarLive.tickAlways();
            // Measure the round-trip time ourselves - the player list is no good for that on Hypixel
            com.shokiteufel.shokimod.scanner.PerformanceState.tickPing(client);
            // Fetch the profit list in the background, so that it is there when opened
            // and is not only requested at the first look
            if (com.shokiteufel.shokimod.data.GameState.Server.isSkyblock()) {
                PetProfitData.prefetch();
                // The tracker needs the mapping shard name -> Bazaar ID (Bogged is SHARD_SEA_ARCHER there) as soon as a shard drops: it should already be there then.
                // If something is already loaded, nothing happens. Only for those who have the Profit Tracker or Hunting Box value on: whoever needs neither does not fetch the data
                if (ModConfig.INSTANCE.profit.enabled || ModConfig.INSTANCE.inventory.sacks.huntingBoxValue.enabled) {
                    com.shokiteufel.shokimod.util.ShardProfitData.ensureLoaded();
                }
            }
        });

        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            ModConfig.INSTANCE.saveNow();
            LOGGER.info("ShokiMod config saved successfully on exit.");
            // If a fetched version is waiting, it now takes its place - after
            // saving, so that an error in the process does not take the config with it
            com.shokiteufel.shokimod.util.ModUpdater.swapOnExit();
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> {
                // /dyerotation is the short way to /shoki dyerotation
                dispatcher.register(ClientCommands.literal("dyerotation").executes(context -> {
                    openDyeRotationNextTick = true;
                    return 1;
                }));
                dispatcher.register(ClientCommands.literal("shoki")
                        // /shoki -> settings
                        .executes(context -> {
                            openConfigNextTick = true;
                            return 1;
                        })
                        // /shoki hud -> move the boxes.
                        // "hub" is right next to it on the same key and is registered as a
                        // spelling too, so that the typo does not lead nowhere.
                        // "gui" does the same - whoever calls the window of the boxes that should be able to open it that way
                        .then(ClientCommands.literal("hud").executes(context -> {
                            openHudNextTick = true;
                            return 1;
                        }))
                        .then(ClientCommands.literal("hub").executes(context -> {
                            openHudNextTick = true;
                            return 1;
                        }))
                        .then(ClientCommands.literal("gui").executes(context -> {
                            openHudNextTick = true;
                            return 1;
                        }))
                        // /shoki resettrackers -> all trackers to zero, including the grand total (Total): only via this command, with two questions in a row.
                        // In the next tick, like the windows above: the chat closes after the command, a question in the same tick would close again with it
                        .then(ClientCommands.literal("resettrackers").executes(context -> {
                            askResetTrackersNextTick = true;
                            return 1;
                        }))
                        // /shoki forge -> what the mod knows about the Forge and whether the warning is being checked: lines in chat, for the case "the warning does not show up"
                        .then(ClientCommands.literal("forge").executes(context -> {
                            net.minecraft.client.Minecraft game = net.minecraft.client.Minecraft.getInstance();
                            if (game.player != null) {
                                for (String line : com.shokiteufel.shokimod.handler.ForgeTracker.status(System.currentTimeMillis(),
                                        com.shokiteufel.shokimod.data.GameState.Server.isSkyblock())) {
                                    game.player.sendSystemMessage(net.minecraft.network.chat.Component.literal("[Forge] " + line));
                                }
                            }
                            return 1;
                        }))
                        // /shoki ubik -> what the mod knows about Ubik's Cube: whether it is reading along, how long it still takes and whether the window or line was recognised
                        .then(ClientCommands.literal("ubik").executes(context -> {
                            net.minecraft.client.Minecraft game = net.minecraft.client.Minecraft.getInstance();
                            if (game.player != null) {
                                for (String line : com.shokiteufel.shokimod.handler.UbikReminder.status(System.currentTimeMillis(),
                                        com.shokiteufel.shokimod.data.GameState.Server.isSkyblock())) {
                                    game.player.sendSystemMessage(net.minecraft.network.chat.Component.literal("[Ubik] " + line));
                                }
                            }
                            return 1;
                        }))
                        // /shoki friends -> what the mod knows about Tab Complete and the friends list: lines in chat, for the case "Tab Complete does not work"
                        .then(ClientCommands.literal("friends").executes(context -> {
                            net.minecraft.client.Minecraft game = net.minecraft.client.Minecraft.getInstance();
                            if (game.player != null) {
                                for (String line : com.shokiteufel.shokimod.chat.TabCompleteCommands.status(System.currentTimeMillis(),
                                        com.shokiteufel.shokimod.data.GameState.Server.isSkyblock())) {
                                    game.player.sendSystemMessage(net.minecraft.network.chat.Component.literal("[Friends] " + line));
                                }
                            }
                            return 1;
                        }))
                        // /shoki petprofit -> which pets are worth levelling.
                        // The list is not calculated here but every half hour
                        // on GitHub; fetching is already triggered here so that when
                        // it opens in the next tick there is hopefully something there
                        // /shoki pet -> the builder for the pet box
                        .then(ClientCommands.literal("pet").executes(context -> {
                            openPetBuilderNextTick = true;
                            return 1;
                        }))
                        .then(ClientCommands.literal("petprofit").executes(context -> {
                            PetProfitData.prefetch();
                            openPetProfitNextTick = true;
                            return 1;
                        }))
                        // /shoki shardprofit -> which shard fusions make a profit.
                        // This list also comes ready-made from the net; fetching starts
                        // here, so that there is already something there when it opens
                        .then(ClientCommands.literal("shardprofit").executes(context -> {
                            com.shokiteufel.shokimod.util.ShardProfitData.prefetch();
                            openShardProfitNextTick = true;
                            return 1;
                        }))
                        // /shoki craftprofit -> what is worth crafting. The recipes
                        // come from the net, the mod keeps track of the prices itself
                        .then(ClientCommands.literal("craftprofit").executes(context -> {
                            com.shokiteufel.shokimod.util.CraftProfitData.prefetch();
                            openCraftProfitNextTick = true;
                            return 1;
                        }))
                        // /shoki fishingprofit -> what an hour of fishing brings at every spot,
                        // with the player's own stats
                        .then(ClientCommands.literal("fishingprofit").executes(context -> {
                            openFishingProfitNextTick = true;
                            return 1;
                        }))
                        // /shoki dyerotation -> the boosted dyes of the coming SkyBlock years
                        .then(ClientCommands.literal("dyerotation").executes(context -> {
                            openDyeRotationNextTick = true;
                            return 1;
                        }))
                        .then(ClientCommands.literal("Dyerotation").executes(context -> {
                            openDyeRotationNextTick = true;
                            return 1;
                        }))
                        // /shoki minioncalculator -> which minions bring the most and when they have paid for themselves
                        .then(ClientCommands.literal("minioncalculator").executes(context -> {
                            com.shokiteufel.shokimod.util.ItemValue.prefetch();
                            openMinionCalcNextTick = true;
                            return 1;
                        }))
                        // /shoki dyecheck -> reads the Dye Guide and puts a code for Discord into the chat
                        .then(ClientCommands.literal("dyecheck").executes(context -> {
                            com.shokiteufel.shokimod.handler.DyeCheck.start();
                            return 1;
                        }))
                        // /shoki flipprofit -> what the Bazaar leaves between buy order and
                        // sell offer. The prices come live as long as
                        // the window is open - with a margin of tenths, a ten-minute-old
                        // state would be worthless
                        .then(ClientCommands.literal("flipprofit").executes(context -> {
                            com.shokiteufel.shokimod.util.BazaarLive.wanted();
                            openFlipProfitNextTick = true;
                            return 1;
                        }))
                        // /shoki corpseprofitcheck -> what a corpse in the Glacite Mineshaft
                        // (Lapis, Umber, Tungsten, Vanguard) currently yields on average, with
                        // and without the Frozen Corpse RNG Meter. Fresh prices, output in chat
                        .then(ClientCommands.literal("corpseprofitcheck").executes(context -> {
                            com.shokiteufel.shokimod.handler.CorpseProfitCheck.run();
                            return 1;
                        }))
                        // /shoki corpsetracker -> a window with what the corpses have brought: loot, number of corpses and of keys used, profit,
                        // in four tabs (All, Vanguard, Lapis, Tungsten / Umber) (Mining > Corpse tracker); "list" writes the same into chat, "reset" resets the
                        // state (after a question). Clicking the line after a corpse leads here too. The window only in the next tick, otherwise
                        // the chat closes it again immediately
                        .then(ClientCommands.literal("corpsetracker")
                                .executes(context -> {
                                    openCorpseTrackerNextTick = true;
                                    return 1;
                                })
                                .then(ClientCommands.literal("list").executes(context -> {
                                    com.shokiteufel.shokimod.handler.CorpseTracker.printList();
                                    return 1;
                                }))
                                .then(ClientCommands.literal("reset").executes(context -> {
                                    // Only after the command: the window with the question must not be cleared away by the chat closing
                                    Minecraft.getInstance().execute(com.shokiteufel.shokimod.handler.CorpseTracker::askReset);
                                    return 1;
                                })))
                        // /shoki sharechwaypoints [place] -> the remembered places of the Crystal Hollows into party chat, one short line per place ("Jungle Temple: 500, 70, 400") that the mod
                        // and Skyblocker can read; without a name all of them, with a name only that one (Mining > Map)
                        .then(ClientCommands.literal("sharechwaypoints")
                                .executes(context -> {
                                    com.shokiteufel.shokimod.handler.CrystalMap.commandShare("");
                                    return 1;
                                })
                                .then(ClientCommands.argument("place", StringArgumentType.greedyString())
                                        .suggests((context, builder) -> net.minecraft.commands.SharedSuggestionProvider
                                                .suggest(com.shokiteufel.shokimod.handler.CrystalMap.foundLabels(), builder))
                                        .executes(context -> {
                                            com.shokiteufel.shokimod.handler.CrystalMap.commandShare(StringArgumentType.getString(context, "place"));
                                            return 1;
                                        })))
                        // /shoki chwaypoint -> the places of the Crystal Hollows (Mining > Map): "add" without numbers shows a line with buttons for what your own position
                        // should be remembered as; "add <x> <y> <z> <place>" sets a place (every button runs it this way too); "remove" shows what can be removed
                        .then(ClientCommands.literal("chwaypoint")
                                .then(ClientCommands.literal("add")
                                        .executes(context -> {
                                            com.shokiteufel.shokimod.handler.CrystalMap.commandAddHere();
                                            return 1;
                                        })
                                        .then(ClientCommands.argument("x", com.mojang.brigadier.arguments.IntegerArgumentType.integer())
                                                .then(ClientCommands.argument("y", com.mojang.brigadier.arguments.IntegerArgumentType.integer())
                                                        .then(ClientCommands.argument("z", com.mojang.brigadier.arguments.IntegerArgumentType.integer())
                                                                .then(ClientCommands.argument("place", StringArgumentType.greedyString())
                                                                        .suggests((context, builder) -> net.minecraft.commands.SharedSuggestionProvider
                                                                                .suggest(com.shokiteufel.shokimod.util.CrystalPlaces.labels(false), builder))
                                                                        .executes(context -> {
                                                                            com.shokiteufel.shokimod.handler.CrystalMap.commandAdd(
                                                                                    com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "x"),
                                                                                    com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "y"),
                                                                                    com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "z"),
                                                                                    StringArgumentType.getString(context, "place"));
                                                                            return 1;
                                                                        }))))))
                                .then(ClientCommands.literal("remove")
                                        .executes(context -> {
                                            com.shokiteufel.shokimod.handler.CrystalMap.commandRemoveMenu();
                                            return 1;
                                        })
                                        .then(ClientCommands.argument("place", StringArgumentType.greedyString())
                                                .suggests((context, builder) -> net.minecraft.commands.SharedSuggestionProvider
                                                        .suggest(com.shokiteufel.shokimod.util.CrystalPlaces.labels(false), builder))
                                                .executes(context -> {
                                                    com.shokiteufel.shokimod.handler.CrystalMap.commandRemove(StringArgumentType.getString(context, "place"));
                                                    return 1;
                                                }))))
                        // /shoki translate <language code> <text> -> translate the text into this language (Google's translator) and put it into the clipboard.
                        // Only works on explicit command; exactly this text is sent out
                        .then(ClientCommands.literal("translate")
                                .executes(context -> {
                                    com.shokiteufel.shokimod.chat.Translator.usage();
                                    return 1;
                                })
                                .then(ClientCommands.argument("language", StringArgumentType.word())
                                        .suggests((context, builder) -> {
                                            String bisher = builder.getRemaining().toLowerCase(java.util.Locale.ROOT);
                                            for (com.shokiteufel.shokimod.chat.TranslatableLanguage language : com.shokiteufel.shokimod.chat.TranslatableLanguage.values()) {
                                                if (!language.languageCode().isEmpty() && language.languageCode().startsWith(bisher)) builder.suggest(language.languageCode());
                                            }
                                            return builder.buildFuture();
                                        })
                                        .executes(context -> {
                                            com.shokiteufel.shokimod.chat.Translator.usage();
                                            return 1;
                                        })
                                        .then(ClientCommands.argument("text", StringArgumentType.greedyString())
                                                .executes(context -> {
                                                    com.shokiteufel.shokimod.chat.Translator.command(
                                                            StringArgumentType.getString(context, "language"), StringArgumentType.getString(context, "text"));
                                                    return 1;
                                                }))))
                        // /shoki translateline <number> -> the target of clicking a chat line (Chat > Translator): the number names the remembered text
                        .then(ClientCommands.literal("translateline")
                                .then(ClientCommands.argument("number", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0))
                                        .executes(context -> {
                                            com.shokiteufel.shokimod.chat.Translator.clickLine(
                                                    com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "number"));
                                            return 1;
                                        })))
                        // /shoki sackkeys -> the target of the chat line "[Get Keys from Sacks]": gets the keys
                        // for the corpses in the shaft from the sack (/gfs UMBER_KEY n, /gfs TUNGSTEN_KEY n). Without an argument:
                        // what is fetched is stored in the mod, not in the line
                        .then(ClientCommands.literal("sackkeys").executes(context -> {
                            com.shokiteufel.shokimod.handler.MineshaftKeys.run();
                            return 1;
                        }))
                        // /shoki refuel -> the target of the chat line "[Refuel: n Oil Barrels]": gets the barrels from the sack
                        // (/gfs OIL_BARREL n), waits a second and makes the call (/call jotraeline). The amount is stored in the mod
                        // /shoki jungleskip -> the target of the chat line "[Calculate Jungle Skip]": the three points of the Jungle Temple skip
                        .then(ClientCommands.literal("jungleskip").executes(context -> {
                            com.shokiteufel.shokimod.handler.JungleSkip.run();
                            return 1;
                        }))
                        .then(ClientCommands.literal("refuel").executes(context -> {
                            com.shokiteufel.shokimod.handler.DrillRefuel.run();
                            return 1;
                        }))
                        // /shoki seacreatures -> which sea creature announces itself.
                        // Ninety lines do not fit into any settings list
                        .then(ClientCommands.literal("seacreatures").executes(context -> {
                            openSeaCreaturesNextTick = true;
                            return 1;
                        }))
                        // /shoki bzreorder -> the target of the chat line after a cancelled buy order: search for the item in the Bazaar again
                        .then(ClientCommands.literal("bzreorder").executes(context -> {
                            com.shokiteufel.shokimod.handler.BazaarHelpers.reorder();
                            return 1;
                        }))
                        // /shoki cocoons -> which sea creature gets a title and a line in party chat on a Cocoon
                        .then(ClientCommands.literal("cocoons").executes(context -> {
                            openCocoonsNextTick = true;
                            return 1;
                        }))
                        // /shoki chatrules -> the chat rules: words and what happens on them.
                        // Only here now, no longer in the settings
                        .then(ClientCommands.literal("chatrules").executes(context -> {
                            openChatRulesNextTick = true;
                            return 1;
                        }))
                        // /shoki shortcut -> two tabs: keys that send off a command or sentence, and aliases (/g sends /warp garden)
                        .then(ClientCommands.literal("shortcut").executes(context -> {
                            com.shokiteufel.shokimod.handler.ShortcutHandler.requestOpen();
                            return 1;
                        }))
                        // /shoki topslayer -> the three fastest boss times per Slayer in chat, only from the highest tier (IV and V for the Vampire)
                        // /shoki topnucleusrun -> the three fastest Crystal Nucleus runs (loot bundle to loot bundle) in chat
                        .then(ClientCommands.literal("topnucleusrun").executes(context -> {
                            com.shokiteufel.shokimod.handler.NucleusRunTime.showTop();
                            return 1;
                        }))
                        .then(ClientCommands.literal("topslayer").executes(context -> {
                            com.shokiteufel.shokimod.handler.SlayerKillTime.showTop();
                            return 1;
                        }))
                        // /shoki effects -> the remembered potions: box and alarm per effect
                        .then(ClientCommands.literal("effects").executes(context -> {
                            openEffectsNextTick = true;
                            return 1;
                        }))
                        // /shoki profit -> the Profit Tracker's list: what was found,
                        // what of it is in the box and how it is turned into money
                        .then(ClientCommands.literal("profit").executes(context -> {
                            openProfitItemsNextTick = true;
                            return 1;
                        }))
                        // /shoki profittracker <item> set|add|remove <number> -> correct a number in the
                        // box without clicking it away in the inventory. The
                        // name is suggested as soon as the first letter is typed
                        .then(ClientCommands.literal("profittracker")
                                .then(ClientCommands.argument("item", StringArgumentType.string())
                                        .suggests((context, builder) -> {
                                            String bisher = builder.getRemaining().toLowerCase(java.util.Locale.ROOT);
                                            for (String name : com.shokiteufel.shokimod.handler.ProfitTracker.trackedNames()) {
                                                // Names with spaces need
                                                // quotation marks, otherwise the
                                                // argument stops at the first space
                                                String vorschlag = name.contains(" ") ? "\"" + name + "\"" : name;
                                                if (vorschlag.toLowerCase(java.util.Locale.ROOT).startsWith(bisher)
                                                        || name.toLowerCase(java.util.Locale.ROOT).startsWith(bisher)) {
                                                    builder.suggest(vorschlag);
                                                }
                                            }
                                            return builder.buildFuture();
                                        })
                                        // ... countas <target> -> which item it counts as
                                        .then(ClientCommands.literal("countas")
                                                .then(ClientCommands.argument("target", StringArgumentType.string())
                                                        .suggests((context, builder) -> {
                                                            String bisher = builder.getRemaining().toLowerCase(java.util.Locale.ROOT);
                                                            java.util.List<String> namen = new java.util.ArrayList<>(
                                                                    com.shokiteufel.shokimod.handler.ProfitTracker.countAsCandidates(
                                                                            StringArgumentType.getString(context, "item")));
                                                            namen.add("none");
                                                            for (String name : namen) {
                                                                String vorschlag = name.contains(" ") ? "\"" + name + "\"" : name;
                                                                if (vorschlag.toLowerCase(java.util.Locale.ROOT).startsWith(bisher)
                                                                        || name.toLowerCase(java.util.Locale.ROOT).startsWith(bisher)) {
                                                                    builder.suggest(vorschlag);
                                                                }
                                                            }
                                                            return builder.buildFuture();
                                                        })
                                                        .executes(context -> {
                                                            com.shokiteufel.shokimod.handler.ProfitTracker.applyCountAs(
                                                                    StringArgumentType.getString(context, "item"),
                                                                    StringArgumentType.getString(context, "target"));
                                                            return 1;
                                                        })))
                                        .then(profitChange("set", com.shokiteufel.shokimod.handler.ProfitTracker.Change.SET))
                                        .then(profitChange("add", com.shokiteufel.shokimod.handler.ProfitTracker.Change.ADD))
                                        .then(profitChange("remove", com.shokiteufel.shokimod.handler.ProfitTracker.Change.REMOVE))))
                        // /shoki dayprofit -> what the past days have brought
                        // /shoki dayprofit [year] -> the overview, or right away the
                        // goods of a particular SkyBlock year. The second is the target
                        // of the line that appears in chat at the turn of the year
                        .then(ClientCommands.literal("dayprofit")
                                .then(ClientCommands.argument("year",
                                                com.mojang.brigadier.arguments.IntegerArgumentType.integer(1))
                                        .executes(context -> {
                                            openYearNextTick = com.mojang.brigadier.arguments
                                                    .IntegerArgumentType.getInteger(context, "year");
                                            openDayProfitNextTick = true;
                                            return 1;
                                        }))
                                .executes(context -> {
                                    openDayProfitNextTick = true;
                                    return 1;
                                }))
                        // /shoki profitlog -> where the Profit Tracker's completed days are stored and how many there are
                        // /shoki profitlog migrate -> write the days that are still in the config into the log
                        .then(ClientCommands.literal("profitlog")
                                .then(ClientCommands.literal("migrate").executes(context -> {
                                    com.shokiteufel.shokimod.handler.ProfitLog.migrateNow();
                                    return 1;
                                }))
                                .executes(context -> {
                                    com.shokiteufel.shokimod.handler.ProfitLog.sayStatus();
                                    return 1;
                                }))
                        // /shoki ignorevein -> no longer announce the next displayed vein (the crystal in the
                        // shaft) from now on; "clear" takes it back
                        .then(ClientCommands.literal("ignorevein")
                                .then(ClientCommands.literal("clear").executes(context -> {
                                    sayVein(com.shokiteufel.shokimod.scanner.OreVeins.clearIgnored());
                                    return 1;
                                }))
                                .executes(context -> {
                                    sayVein(com.shokiteufel.shokimod.scanner.OreVeins.ignoreNearest());
                                    return 1;
                                }))
                        // /shoki update -> fetch the latest version. It is put in place
                        // when the game is closed: as long as the running jar is in the folder,
                        // Fabric would find two versions of the same mod at startup
                        .then(ClientCommands.literal("update").executes(context -> {
                            com.shokiteufel.shokimod.util.ModUpdater.run();
                            return 1;
                        }))
                        // /shoki tab -> write the tab list into the log.
                        // Hypixel's lines change with every update; without looking
                        // at the real lines, any evaluation is guesswork
                        // /shoki test 7  or  /shoki test Side card  -> shows the design with sample text
                        .then(ClientCommands.literal("test")
                                .then(ClientCommands.argument("banner", StringArgumentType.greedyString())
                                        .executes(context -> {
                                            String raw = StringArgumentType.getString(context, "banner").trim();
                                            List<BannerDesign> designs = ModConfig.INSTANCE.chat.banner.designs;
                                            BannerDesign chosen = null;
                                            try {
                                                int number = Integer.parseInt(raw.replaceAll("(?i)^b", ""));
                                                if (number >= 1 && number <= designs.size()) chosen = designs.get(number - 1);
                                            } catch (NumberFormatException ignored) {
                                                // then it is a name
                                            }
                                            if (chosen == null) chosen = ModConfig.INSTANCE.chat.banner.design(raw);
                                            if (chosen == null) {
                                                context.getSource().sendFeedback(Component.literal(
                                                        "Use /shoki test <1-" + designs.size() + "> or a design name."));
                                                return 0;
                                            }
                                            DropBanner.preview(chosen);
                                            context.getSource().sendFeedback(Component.literal("Banner: " + chosen.name));
                                            return 1;
                                        })))
                        // /shoki menu -> write the next window into the log.
                        //
                        // Some information is only in a menu: /dyes, for instance, opens
                        // a chest in which every head says which colour is currently
                        // favoured. What gets dumped is the NEXT menu, not the
                        // open one - with a chest open you cannot type a command,
                        // and whoever closes it to type it has nothing left to
                        // read. So make a note and trigger it on opening
                        .then(ClientCommands.literal("menu").executes(context -> {
                            com.shokiteufel.shokimod.scanner.DyeRotation.dumpNextMenu();
                            context.getSource().sendFeedback(Component.literal(
                                    "Open a menu - its contents go to the log."));
                            return 1;
                        }))
                        .then(ClientCommands.literal("tab").executes(context -> {
                            List<String> lines = TabListScanner.lastLines();
                            LOGGER.info("[ShokiMod] Tab list, {} lines:", lines.size());
                            for (int i = 0; i < lines.size(); i++) {
                                LOGGER.info("[ShokiMod]   {}: {}", i, lines.get(i));
                            }
                            // What the mining reader made of it belongs next to it:
                            // otherwise you see the lines, but not why they did not arrive
                            String mining = com.shokiteufel.shokimod.scanner.MiningState.diagnostics();
                            LOGGER.info("[ShokiMod] Mining: {}", mining);
                            context.getSource().sendFeedback(Component.literal(
                                    "Wrote " + lines.size() + " tab lines to the log."));
                            context.getSource().sendFeedback(Component.literal(mining));
                            return 1;
                        })));
        });

        LOGGER.info("ShokiMod initialized (Mojang Mapping).");
    }

    public static void openConfigScreen() {
        openConfigScreen(null);
    }

    /**
     * Open the settings window, optionally right at a feature.
     *
     * @param suche text for the search field, such as "Mining HUD" - null shows everything
     */
    public static void openConfigScreen(String suche) {
        try {
            MoulConfigProcessor<ModConfig> processor = MoulConfigProcessor.withDefaults(ModConfig.INSTANCE);
            ConfigProcessorDriver driver = new ConfigProcessorDriver(processor);
            driver.processConfig(ModConfig.INSTANCE);

            ShokiConfigEditor editor = new ShokiConfigEditor(processor);
            // First the search and tab from last time, then - if desired - the search that overrides them
            editor.restoreLast();
            editor.preset(suche);
            GuiElementComponent editorComponent = new GuiElementComponent(editor);
            GuiContext guiContext = new GuiContext(editorComponent);

            MoulConfigScreenComponent configScreen = new MoulConfigScreenComponent(
                    Component.literal("ShokiMod Configuration"),
                    guiContext,
                    Minecraft.getInstance().gui.screen()
            );

            Minecraft.getInstance().setScreenAndShow(configScreen);
        } catch (Exception e) {
            LOGGER.error("Failed to open MoulConfig screen!", e);
        }
    }

    /**
     * A branch of the profit command: set, add or remove, each with its number.
     *
     * The same structure three times - written once, used three times, instead of
     * repeating it and forgetting two of the three at the next addition.
     */
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource>
            profitChange(String name, com.shokiteufel.shokimod.handler.ProfitTracker.Change change) {
        return ClientCommands.literal(name)
                .then(ClientCommands.argument("amount", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0))
                        .executes(context -> {
                            com.shokiteufel.shokimod.handler.ProfitTracker.applyChange(
                                    StringArgumentType.getString(context, "item"),
                                    change,
                                    com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "amount"));
                            return 1;
                        }));
    }
}
