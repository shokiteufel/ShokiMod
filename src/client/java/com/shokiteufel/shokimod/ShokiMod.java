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

    // Das Einstellungsfenster darf nicht aus der Chateingabe heraus aufgehen,
    // sonst schließt der Chat es sofort wieder. Deshalb erst im nächsten Tick
    private static boolean openConfigNextTick = false;
    private static boolean openHudNextTick = false;
    private static boolean askResetTrackersNextTick = false;
    private static boolean openCorpseTrackerNextTick = false;
    private static boolean openPetProfitNextTick = false;
    private static boolean openShardProfitNextTick = false;
    private static boolean openCraftProfitNextTick = false;
    private static boolean openFlipProfitNextTick = false;
    private static boolean openSeaCreaturesNextTick = false;
    private static boolean openCocoonsNextTick = false;
    private static boolean openEffectsNextTick = false;
    private static boolean openChatRulesNextTick = false;
    private static boolean openProfitItemsNextTick = false;
    private static boolean openDayProfitNextTick = false;
    /** Statt der Jahresliste gleich die Waren dieses Jahres - 0 heißt: wie bisher */
    private static int openYearNextTick = 0;

    /** Eine Antwort des Befehls /shoki ignorevein in den Chat */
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
        // Paket-Schicht. Ohne Abonnenten und ohne Prüfschalter ohne Wirkung; ein Fehler hier darf den Start nie verhindern
        try {
            com.shokiteufel.shokimod.paket.PaketBus.init();
            com.shokiteufel.shokimod.paket.zustand.PaketZustaende.init();
            // Paket-Kern (Inventarspiegel und Herkunft aus Paketen), Profit-Tracker bei offenem Fenster, Schattenbetrieb
            // (Schalter -Dshokimod.paketzugänge=aus|beobachten|an und -Dshokimod.kern.schatten=aus)
            com.shokiteufel.shokimod.paket.anschluss.KernAnschluss.init();
            com.shokiteufel.shokimod.paket.PaketDiagnose.init();
            // Serverkorrekturen der eigenen Position ins Log (Schalter Logs > Position log), nur lesend
            com.shokiteufel.shokimod.handler.RubberbandLog.init();
            // Dojo: die Block-Updates für die Helfer, die auf Blöcke schauen (nur gelesen, nur mit einem Helfer an)
            com.shokiteufel.shokimod.handler.DojoBlocks.init();
            // Dojo > Tenacity helper: neue und verschwundene Armor Stands, Flammen-Partikel
            com.shokiteufel.shokimod.handler.DojoTenacity.init();
        } catch (Throwable t) {
            com.mojang.logging.LogUtils.getLogger().error("ShokiMod Pakete: Start fehlgeschlagen, die Paket-Schicht bleibt aus", t);
        }
        // Die Ortsbestimmung ist Voraussetzung für alles Weitere, darum zuerst
        LocationScanner.register();
        TabListScanner.register();
        EntityHighlightManager.register();
        // Dojo > Force helper: ein Schlag auf einen Zombie setzt seine Zeit zurück
        com.shokiteufel.shokimod.handler.DojoForce.register();
        FloorDropHandler.register();
        com.shokiteufel.shokimod.handler.ParticleTracer.register();
        RareLootHandler.register();
        com.shokiteufel.shokimod.handler.ProfitTracker.register();
        GuildEvents.register();
        CakeReminder.register();
        com.shokiteufel.shokimod.handler.UbikReminder.register();
        com.shokiteufel.shokimod.handler.HotbarCooldown.register();
        // Befehle nacheinander mit Abstand (ein Klick im Chat führt nur einen aus)
        com.shokiteufel.shokimod.handler.CommandSequence.register();
        com.shokiteufel.shokimod.handler.DarkAuctionReminder.register();
        com.shokiteufel.shokimod.handler.HidePlayers.register();
        com.shokiteufel.shokimod.handler.FrontCamera.register();
        com.shokiteufel.shokimod.handler.NoCursorReset.register();
        com.shokiteufel.shokimod.handler.FireVeil.register();
        com.shokiteufel.shokimod.handler.FrozenBlaze.register();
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
        // Misc > Prevent early commands: merkt den letzten Befehl und holt ihn nach, wenn Hypixel ihn in den ersten Sekunden auf einem Server abweist
        com.shokiteufel.shokimod.handler.EarlyCommands.register();
        // Misc > Transfer cooldown: hält /is, /warp, /hub und /warpforge gleich nach einem Serverwechsel zurück, bis die Sperrzeit um ist
        com.shokiteufel.shokimod.handler.TransferCooldown.register();
        // Hypixels Mod API (optional): die Party und die Rollen von Hypixel selbst, für Guild / Party > Party > Kick by role
        com.shokiteufel.shokimod.handler.PartyInfoApi.register();
        // Chat (Teil 3): Copy Chat (Rechtsklick im Chatfenster), Current Chat Display (merkt den Chat) und die Befehle für Tab Complete
        com.shokiteufel.shokimod.chat.CopyChat.register();
        // Inventory > Quick search: Knöpfe über dem Fenster des Basars und des Auktionshauses
        com.shokiteufel.shokimod.handler.QuickSearch.register();
        // Inventory > Bazaar > Custom icons: Zettel Buy / Sell und eine Uhr statt der Karten im Fenster des Basars
        com.shokiteufel.shokimod.handler.BazaarCustomIcons.register();
        com.shokiteufel.shokimod.chat.CurrentChatDisplay.register();
        com.shokiteufel.shokimod.chat.TabCompleteCommands.register();
        com.shokiteufel.shokimod.handler.EstimatedItemValue.register();
        com.shokiteufel.shokimod.handler.SlayerSpawnParticles.register();
        com.shokiteufel.shokimod.handler.SeaCreatureNear.register();
        com.shokiteufel.shokimod.handler.PestReminder.register();
        com.shokiteufel.shokimod.handler.VisitorReminder.register();
        // Garden: das Fenster der Besucher (Einkaufsliste, Belohnungswarnung) und der Text über ihrem Namen
        com.shokiteufel.shokimod.handler.VisitorWindow.register();
        com.shokiteufel.shokimod.render.VisitorRewardNames.register();
        // NPC Shop Values (eigene Funktion, keine der 26.3-Umstellung): die Liste neben dem Fenster von SkyMart, Pesthunter, Fear Mongerer, Agatha, Miria, Junker Joel, Grand Bakery und dem Bits Shop
        com.shokiteufel.shokimod.handler.ShopValues.register();
        com.shokiteufel.shokimod.handler.RecipeCost.register();
        com.shokiteufel.shokimod.handler.SackValue.register();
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
        // Ein Helfer-Skript von einem Update liegt jetzt nicht mehr im Weg
        com.shokiteufel.shokimod.util.ModUpdater.cleanupHelper();
        HotspotTracker.register();
        com.shokiteufel.shokimod.scanner.DyeRotation.init();
        NestTracker.register();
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
            // Der Fortschritt des Pets steht nur im Pet-Menü; solange es offen ist,
            // wird er mitgelesen
            com.shokiteufel.shokimod.scanner.PetState.tick(client);
            com.shokiteufel.shokimod.handler.EffectsTracker.tick(client);
            com.shokiteufel.shokimod.handler.SeaCreatureTracker.tick(client);
            com.shokiteufel.shokimod.handler.SlayerSpawnCost.tick(client);
            com.shokiteufel.shokimod.handler.SlayerBossSpawn.tick(client);
            com.shokiteufel.shokimod.handler.SlayerKillTime.tick(client);
            // Was an Shards im Lager liegt, sobald die Box offen ist
            com.shokiteufel.shokimod.scanner.ShardStock.tick(client);
            // Nur wenn eingeschaltet - sonst läuft der schnelle Bazaar-Weg allein
            // für die Profit-Fenster, solange sie offen sind
            com.shokiteufel.shokimod.util.BazaarLive.tickAlways();
            // Die Umlaufzeit selbst messen - die Spielerliste taugt bei Hypixel nicht
            com.shokiteufel.shokimod.scanner.PerformanceState.tickPing(client);
            // Die Gewinnliste im Hintergrund holen, damit sie beim Öffnen dasteht
            // und nicht erst beim ersten Blick angefordert wird
            if (com.shokiteufel.shokimod.data.GameState.Server.isSkyblock()) {
                PetProfitData.prefetch();
                // Die Zuordnung Shard-Name -> Basar-Kennung (Bogged ist dort SHARD_SEA_ARCHER) braucht der Tracker, sobald ein Shard fällt: sie soll dann schon da sein.
                // Ist schon etwas geladen, geschieht nichts. Nur, wer den Profit Tracker oder Hunting Box value an hat: Wer beides nicht braucht, holt die Daten nicht
                if (ModConfig.INSTANCE.profit.enabled || ModConfig.INSTANCE.inventory.sacks.huntingBoxValue.enabled) {
                    com.shokiteufel.shokimod.util.ShardProfitData.ensureLoaded();
                }
            }
        });

        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            ModConfig.INSTANCE.saveNow();
            LOGGER.info("ShokiMod config saved successfully on exit.");
            // Liegt eine geholte Fassung bereit, kommt sie jetzt an ihren Platz - nach
            // dem Speichern, damit ein Fehler dabei die Config nicht mitnimmt
            com.shokiteufel.shokimod.util.ModUpdater.swapOnExit();
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) ->
                dispatcher.register(ClientCommands.literal("shoki")
                        // /shoki -> Einstellungen
                        .executes(context -> {
                            openConfigNextTick = true;
                            return 1;
                        })
                        // /shoki hud -> die Kästen verschieben.
                        // "hub" liegt auf derselben Taste daneben und ist als Schreibweise
                        // mit angemeldet, damit der Vertipper nicht ins Leere läuft.
                        // "gui" tut dasselbe - wer das Fenster der Kästen so nennt, soll es auch so öffnen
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
                        // /shoki resettrackers -> alle Tracker auf null, auch der Gesamtstand (Total): nur über diesen Befehl, mit zwei Fragen hintereinander.
                        // Im nächsten Tick, wie die Fenster oben: Der Chat schließt sich nach dem Befehl, eine Frage im selben Tick würde mit ihm wieder zugehen
                        .then(ClientCommands.literal("resettrackers").executes(context -> {
                            askResetTrackersNextTick = true;
                            return 1;
                        }))
                        // /shoki forge -> was die Mod zur Forge weiß und ob die Warnung geprüft wird: Zeilen im Chat, für den Fall "die Warnung kommt nicht"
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
                        // /shoki ubik -> was die Mod zu Ubik's Cube weiß: ob mitgelesen wird, wie lange es noch dauert und ob Fenster oder Zeile erkannt wurden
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
                        // /shoki friends -> was die Mod zu Tab Complete und zur Freundesliste weiß: Zeilen im Chat, für den Fall "Tab Complete klappt nicht"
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
                        // /shoki petprofit -> welche Pets sich zu leveln lohnen.
                        // Die Liste wird nicht hier gerechnet, sondern alle halbe Stunde
                        // auf GitHub; das Holen wird schon hier angestoßen, damit beim
                        // Öffnen im nächsten Tick möglichst etwas dasteht
                        // /shoki pet -> der Baukasten für den Pet-Kasten
                        .then(ClientCommands.literal("pet").executes(context -> {
                            openPetBuilderNextTick = true;
                            return 1;
                        }))
                        .then(ClientCommands.literal("petprofit").executes(context -> {
                            PetProfitData.prefetch();
                            openPetProfitNextTick = true;
                            return 1;
                        }))
                        // /shoki shardprofit -> welche Shard-Fusionen etwas abwerfen.
                        // Auch diese Liste kommt fertig aus dem Netz; das Holen fängt
                        // hier an, damit beim Öffnen schon etwas dasteht
                        .then(ClientCommands.literal("shardprofit").executes(context -> {
                            com.shokiteufel.shokimod.util.ShardProfitData.prefetch();
                            openShardProfitNextTick = true;
                            return 1;
                        }))
                        // /shoki craftprofit -> was sich zu bauen lohnt. Die Rezepte
                        // kommen aus dem Netz, die Preise führt die Mod selbst
                        .then(ClientCommands.literal("craftprofit").executes(context -> {
                            com.shokiteufel.shokimod.util.CraftProfitData.prefetch();
                            openCraftProfitNextTick = true;
                            return 1;
                        }))
                        // /shoki flipprofit -> was der Bazaar zwischen Kaufauftrag und
                        // Verkaufsangebot übrig lässt. Die Preise kommen live, solange
                        // das Fenster offen ist - bei einer Spanne von Zehnteln wäre ein
                        // zehn Minuten alter Stand wertlos
                        .then(ClientCommands.literal("flipprofit").executes(context -> {
                            com.shokiteufel.shokimod.util.BazaarLive.wanted();
                            openFlipProfitNextTick = true;
                            return 1;
                        }))
                        // /shoki corpseprofitcheck -> was eine Leiche im Glacite Mineshaft
                        // (Lapis, Umber, Tungsten, Vanguard) gerade im Schnitt abwirft, mit
                        // und ohne Frozen Corpse RNG Meter. Preise frisch, Ausgabe im Chat
                        .then(ClientCommands.literal("corpseprofitcheck").executes(context -> {
                            com.shokiteufel.shokimod.handler.CorpseProfitCheck.run();
                            return 1;
                        }))
                        // /shoki corpsetracker -> ein Fenster mit dem, was die Leichen gebracht haben: Beute, Zahl der Leichen und der verbrauchten Schlüssel, Gewinn,
                        // in vier Reitern (All, Vanguard, Lapis, Tungsten / Umber) (Mining > Corpse tracker); "list" schreibt dasselbe in den Chat, "reset" setzt den Stand
                        // zurück (nach einer Frage). Auch der Klick auf die Zeile nach einer Leiche führt hierher. Das Fenster erst im nächsten Tick, sonst schließt
                        // der Chat es sofort wieder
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
                                    // Erst nach dem Befehl: Das Fenster mit der Frage darf nicht vom Schließen des Chats weggeräumt werden
                                    Minecraft.getInstance().execute(com.shokiteufel.shokimod.handler.CorpseTracker::askReset);
                                    return 1;
                                })))
                        // /shoki sharechwaypoints [Ort] -> die gemerkten Orte der Crystal Hollows in den Party-Chat, eine kurze Zeile je Ort ("Jungle Temple: 500, 70, 400"), die die Mod
                        // und Skyblocker lesen können; ohne Namen alle, mit Namen nur dieser (Mining > Map)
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
                        // /shoki chwaypoint -> die Orte der Crystal Hollows (Mining > Map): "add" ohne Zahlen zeigt eine Zeile mit Knöpfen, als was die eigene Stelle
                        // gemerkt werden soll; "add <x> <y> <z> <Ort>" setzt einen Ort (so führt auch jeder Knopf es aus); "remove" zeigt, was man entfernen kann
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
                        // /shoki translate <Sprachcode> <Text> -> den Text in diese Sprache übersetzen (Googles Übersetzer) und in die Zwischenablage legen.
                        // Geht nur auf ausdrücklichen Befehl; es geht genau dieser Text raus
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
                        // /shoki translateline <Nummer> -> das Ziel des Klicks auf eine Chatzeile (Chat > Translator): die Nummer nennt den gemerkten Text
                        .then(ClientCommands.literal("translateline")
                                .then(ClientCommands.argument("number", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0))
                                        .executes(context -> {
                                            com.shokiteufel.shokimod.chat.Translator.clickLine(
                                                    com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "number"));
                                            return 1;
                                        })))
                        // /shoki sackkeys -> das Ziel der Chatzeile "[Get Keys from Sacks]": holt die Schlüssel
                        // der Leichen im Schacht aus dem Sack (/gfs UMBER_KEY n, /gfs TUNGSTEN_KEY n). Ohne Angabe:
                        // was geholt wird, steht in der Mod, nicht in der Zeile
                        .then(ClientCommands.literal("sackkeys").executes(context -> {
                            com.shokiteufel.shokimod.handler.MineshaftKeys.run();
                            return 1;
                        }))
                        // /shoki refuel -> das Ziel der Chatzeile "[Refuel: n Oil Barrels]": holt die Barrels aus dem Sack
                        // (/gfs OIL_BARREL n), wartet eine Sekunde und ruft an (/call jotraeline). Menge steht in der Mod
                        .then(ClientCommands.literal("refuel").executes(context -> {
                            com.shokiteufel.shokimod.handler.DrillRefuel.run();
                            return 1;
                        }))
                        // /shoki seacreatures -> welcher Meeresbewohner sich meldet.
                        // Neunzig Zeilen passen in keine Einstellungsliste
                        .then(ClientCommands.literal("seacreatures").executes(context -> {
                            openSeaCreaturesNextTick = true;
                            return 1;
                        }))
                        // /shoki bzreorder -> das Ziel der Chatzeile nach einem abgebrochenen Kaufauftrag: das Stück im Basar neu suchen
                        .then(ClientCommands.literal("bzreorder").executes(context -> {
                            com.shokiteufel.shokimod.handler.BazaarHelpers.reorder();
                            return 1;
                        }))
                        // /shoki cocoons -> welcher Meeresbewohner bei einem Cocoon einen Titel und eine Zeile im Gruppenchat bekommt
                        .then(ClientCommands.literal("cocoons").executes(context -> {
                            openCocoonsNextTick = true;
                            return 1;
                        }))
                        // /shoki chatrules -> die Chat-Regeln: Wörter und was bei ihnen passiert.
                        // Nur noch hier, nicht mehr in den Einstellungen
                        .then(ClientCommands.literal("chatrules").executes(context -> {
                            openChatRulesNextTick = true;
                            return 1;
                        }))
                        // /shoki shortcut -> zwei Reiter: Tasten, die einen Befehl oder Satz abschicken, und Aliase (/g schickt /warp garden)
                        .then(ClientCommands.literal("shortcut").executes(context -> {
                            com.shokiteufel.shokimod.handler.ShortcutHandler.requestOpen();
                            return 1;
                        }))
                        // /shoki topslayer -> die drei schnellsten Boss-Zeiten je Slayer im Chat, nur von der höchsten Stufe (beim Vampire IV und V)
                        .then(ClientCommands.literal("topslayer").executes(context -> {
                            com.shokiteufel.shokimod.handler.SlayerKillTime.showTop();
                            return 1;
                        }))
                        // /shoki effects -> die gemerkten Tränke: Kasten und Alarm je Effekt
                        .then(ClientCommands.literal("effects").executes(context -> {
                            openEffectsNextTick = true;
                            return 1;
                        }))
                        // /shoki profit -> die Liste des Profit-Trackers: was gefunden wurde,
                        // was davon im Kasten steht und wie es zu Geld gemacht wird
                        .then(ClientCommands.literal("profit").executes(context -> {
                            openProfitItemsNextTick = true;
                            return 1;
                        }))
                        // /shoki profittracker <Ware> set|add|remove <Zahl> -> eine Zahl im
                        // Kasten geradeziehen, ohne sie im Inventar wegzuklicken. Der
                        // Name wird vorgeschlagen, sobald der erste Buchstabe steht
                        .then(ClientCommands.literal("profittracker")
                                .then(ClientCommands.argument("item", StringArgumentType.string())
                                        .suggests((context, builder) -> {
                                            String bisher = builder.getRemaining().toLowerCase(java.util.Locale.ROOT);
                                            for (String name : com.shokiteufel.shokimod.handler.ProfitTracker.trackedNames()) {
                                                // Namen mit Leerzeichen brauchen
                                                // Anführungszeichen, sonst hört das
                                                // Argument beim ersten Leerzeichen auf
                                                String vorschlag = name.contains(" ") ? "\"" + name + "\"" : name;
                                                if (vorschlag.toLowerCase(java.util.Locale.ROOT).startsWith(bisher)
                                                        || name.toLowerCase(java.util.Locale.ROOT).startsWith(bisher)) {
                                                    builder.suggest(vorschlag);
                                                }
                                            }
                                            return builder.buildFuture();
                                        })
                                        // ... countas <Ziel> -> als welche Ware sie zählt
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
                        // /shoki dayprofit -> was die vergangenen Tage gebracht haben
                        // /shoki dayprofit [Jahr] -> die Übersicht, oder gleich die
                        // Waren eines bestimmten SkyBlock-Jahres. Das zweite ist das Ziel
                        // der Zeile, die beim Jahreswechsel im Chat steht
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
                        // /shoki profitlog -> wo die abgeschlossenen Tage des Profit-Trackers liegen und wie viele es sind
                        // /shoki profitlog migrate -> die Tage, die noch in der Config stehen, ins Log schreiben
                        .then(ClientCommands.literal("profitlog")
                                .then(ClientCommands.literal("migrate").executes(context -> {
                                    com.shokiteufel.shokimod.handler.ProfitLog.migrateNow();
                                    return 1;
                                }))
                                .executes(context -> {
                                    com.shokiteufel.shokimod.handler.ProfitLog.sayStatus();
                                    return 1;
                                }))
                        // /shoki ignorevein -> die nächste angezeigte Ader (der Kristall im
                        // Schacht) künftig nicht mehr anschreiben; "clear" nimmt es zurück
                        .then(ClientCommands.literal("ignorevein")
                                .then(ClientCommands.literal("clear").executes(context -> {
                                    sayVein(com.shokiteufel.shokimod.scanner.OreVeins.clearIgnored());
                                    return 1;
                                }))
                                .executes(context -> {
                                    sayVein(com.shokiteufel.shokimod.scanner.OreVeins.ignoreNearest());
                                    return 1;
                                }))
                        // /shoki update -> die neueste Fassung holen. Eingesetzt wird sie
                        // beim Beenden des Spiels: Solange die laufende Jar im Ordner
                        // liegt, fände Fabric beim Start zwei Fassungen derselben Mod
                        .then(ClientCommands.literal("update").executes(context -> {
                            com.shokiteufel.shokimod.util.ModUpdater.run();
                            return 1;
                        }))
                        // /shoki tab -> die Tab-Liste ins Log schreiben.
                        // Hypixels Zeilen ändern sich mit jedem Update; ohne den Blick
                        // auf die echten Zeilen ist jede Auswertung geraten
                        // /shoki test 7  oder  /shoki test Side card  -> zeigt das Design mit Beispieltext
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
                                                // dann ist es ein Name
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
                        // /shoki menu -> das nächste Fenster ins Log schreiben.
                        //
                        // Manche Auskunft steht nur in einem Menü: /dyes etwa öffnet
                        // eine Kiste, in der jeder Kopf sagt, welche Farbe gerade
                        // begünstigt ist. Gedumpt wird das NAECHSTE Menü, nicht das
                        // offene - bei offener Kiste lässt sich kein Befehl tippen,
                        // und wer sie schließt, um ihn zu tippen, hat nichts mehr zu
                        // lesen. Also vormerken und beim Öffnen auslösen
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
                            // Was der Mining-Leser daraus gemacht hat, gehört daneben:
                            // sonst sieht man die Zeilen, aber nicht, warum sie nicht ankamen
                            String mining = com.shokiteufel.shokimod.scanner.MiningState.diagnostics();
                            LOGGER.info("[ShokiMod] Mining: {}", mining);
                            context.getSource().sendFeedback(Component.literal(
                                    "Wrote " + lines.size() + " tab lines to the log."));
                            context.getSource().sendFeedback(Component.literal(mining));
                            return 1;
                        }))));

        LOGGER.info("ShokiMod initialized (Mojang Mapping).");
    }

    public static void openConfigScreen() {
        openConfigScreen(null);
    }

    /**
     * Das Einstellungsfenster öffnen, wahlweise gleich bei einer Funktion.
     *
     * @param suche Text für das Suchfeld, etwa "Mining HUD" - null zeigt alles
     */
    public static void openConfigScreen(String suche) {
        try {
            MoulConfigProcessor<ModConfig> processor = MoulConfigProcessor.withDefaults(ModConfig.INSTANCE);
            ConfigProcessorDriver driver = new ConfigProcessorDriver(processor);
            driver.processConfig(ModConfig.INSTANCE);

            ShokiConfigEditor editor = new ShokiConfigEditor(processor);
            // Erst Suche und Reiter vom letzten Mal, dann - falls gewünscht - die Suche, die sie übertrumpft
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
     * Ein Zweig des Profit-Befehls: set, add oder remove, jeder mit seiner Zahl.
     *
     * Dreimal derselbe Aufbau - einmal geschrieben, dreimal benutzt, statt ihn zu
     * wiederholen und beim nächsten Zusatz zwei der drei zu vergessen.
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
