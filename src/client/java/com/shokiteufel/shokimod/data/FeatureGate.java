package com.shokiteufel.shokimod.data;

import java.util.List;

/**
 * Was ist eingeschaltet, und was darf deshalb überhaupt Arbeit machen.
 *
 * Jeder Scanner fragt hier zuerst nach. Ist sein Bereich aus, kehrt er sofort um -
 * ohne Listen zu bauen, ohne die Tab-Liste zu lesen, ohne die Welt anzufassen. Eine
 * abgeschaltete Funktion soll sich nicht bemerkbar machen, auch nicht in der
 * Bildrate.
 *
 * Die Abfragen laufen jeden Tick, deshalb legen sie nichts an: gezählte Schleifen
 * statt Streams, billige Schalter vor teuren Listen.
 */
public final class FeatureGate {

    private FeatureGate() {
    }

    /**
     * Der 26.3-Schalter (ModConfig {@code update263}, seit 2.6.2): Arbeiten die Funktionen, die seit der Umstellung auf 26.3 (ab 2.4.10) dazukamen? Aus heißt: keine tut
     * etwas - ihre eigenen Schalter bleiben dabei unberührt. Ein fehlender Eintrag (alte Datei, Tests) gilt als an. Jede Abfrage unten, die zu so einer Funktion gehört,
     * fragt zuerst hier; Kästen tun es über {@code SafariHud.Panel#visible()}.
     */
    public static boolean update263() {
        ModConfig config = ModConfig.INSTANCE;
        ModConfig.Update263Category c = config == null ? null : config.update263;
        return c == null || c.enabled;
    }

    /** Soll noch irgendein Mob markiert werden - eigener Eintrag, seltenes Exemplar oder etwas aus dem Slayer-Reiter? */
    public static boolean mobMarkers() {
        // Der Slayer-Reiter hat seine eigenen Schalter und hängt nicht am Hauptschalter der Mobs
        if (ModConfig.INSTANCE.slayer.anyMarker()) return true;
        // Der Sven T5 Helper (ikohS) zieht seine Linie auch ohne die Schalter dort
        if (SvenT5.helper()) return true;
        // Die Pests im Garden haben eigene Schalter und hängen nicht am Hauptschalter der Mobs
        if (PestTarget.scanning()) return true;
        // Die Runic Ghosts der Mist haben ebenfalls eigene Schalter
        if (RunicGhostTarget.scanning()) return true;
        // Ebenso die Stern-Mobs im Dungeon (ikohS): Sie hängen nicht am Hauptschalter der Mobs
        if (StarMobTarget.enabled()) return true;
        if (!ModConfig.INSTANCE.mobVisuals.masterEnabled) return false;
        if (ModConfig.INSTANCE.mobVisuals.safari.hideyhoFinder) return true;
        List<CustomMob> targets = ModConfig.INSTANCE.mobVisuals.customTargets;
        for (int i = 0; i < targets.size(); i++) {
            CustomMob mob = targets.get(i);
            if (mob != null && mob.isUsable() && mob.anyEnabled()) return true;
        }
        return SparklingTarget.INSTANCE.anyEnabled();
    }

    /** Der Contest: der Kasten selbst oder der Warnton vor Schluss */
    public static boolean contest() {
        ModConfig.SafariCategory c = ModConfig.INSTANCE.safari;
        return c.showContestHud || c.contestWarning;
    }

    /** Irgendetwas aus der Safari - Kästen, Markierungen oder das Mitschreiben */
    public static boolean safari() {
        ModConfig.SafariCategory c = ModConfig.INSTANCE.safari;
        return c.trackRuns || c.showProgressHud || c.showMissingHud
                || c.shinyAlertEnabled || c.sparklingEnabled
                || c.highlightSafariWalls || c.highlightMounds
                || c.highlightNests || c.enableFloorDrops;
    }

    /**
     * Soll das Inventar überhaupt beobachtet werden?
     *
     * Ist der Profit-Tracker aus, wird nicht gezählt - und dann fällt das Auslesen
     * der Kennungen weg, das sonst bei jeder Änderung im Inventar anfällt.
     */
    public static boolean itemChanges() {
        // Auch für die Schacht-Bilanz: Sie zählt dieselben Zugänge und braucht deshalb
        // denselben Vergleich. Wer die Mineshaft-Sachen anhat, bekommt sie ohne Zutun
        return ModConfig.INSTANCE.profit.enabled
                || rareLootBrauchtInventar()
                || mineshaftKnown();
    }

    /**
     * Braucht Rare Loot die Funde aus dem Inventar? "Watch inventory" ist von Haus aus an, ohne dass Alarm oder Teilen laufen: Dann wirft
     * {@code RareLootHandler.onInventoryGains} alles weg, und der Paket-Kern muss für nichts mitrechnen.
     */
    private static boolean rareLootBrauchtInventar() {
        ModConfig.RareLootCategory r = ModConfig.INSTANCE.chat.rareLoot;
        return r.watchInventory && (r.enabled || (r.shareEnabled && r.shareInventory));
    }

    /** Der Kasten mit den Mobs in der Nähe */
    public static boolean nearbyPanel() {
        return ModConfig.INSTANCE.mobVisuals.masterEnabled && ModConfig.INSTANCE.mobVisuals.showNearbyHud;
    }

    /** Mindestens eine Chatregel, die auch greifen kann */
    public static boolean chatRules() {
        List<ChatRule> rules = ModConfig.INSTANCE.chat.chatRules;
        for (int i = 0; i < rules.size(); i++) {
            ChatRule rule = rules.get(i);
            if (rule != null && rule.isUsable()) return true;
        }
        return false;
    }

    /** Die Gilden-Events: aus heißt kein Request und kein Kasten */
    public static boolean guildEvents() {
        return ModConfig.INSTANCE.guild.events.enabled;
    }

    /** Der Kuchen-Alarm liest Chat und Tab-Liste - nur wenn er an ist */
    public static boolean cakeReminder() {
        return ModConfig.INSTANCE.chat.reminder.cakeAlert;
    }

    /**
     * Alerts > Reminder > Ubik's Cube: das Fenster "Split or Steal" und die Chatzeile mit der Restzeit lesen - nur wenn er an ist. Eigene Funktion, keine der 26.3-Umstellung: Der
     * 26.3-Schalter wird hier bewusst nicht gefragt. Braucht keinen Ort, nur "in SkyBlock" (GameState.Server.isSkyblock).
     */
    public static boolean ubikReminder() {
        return ModConfig.INSTANCE.chat.reminder.ubikAlert;
    }

    /**
     * Ubik's Cube: Fenster und Chatzeile mitlesen, wenn die Meldung ODER der Kasten an ist. Der Kasten braucht die Zeit auch ohne die Meldung. Auch das keine Funktion der
     * 26.3-Umstellung.
     */
    public static boolean ubikTracking() {
        ModConfig.ReminderCategory r = ModConfig.INSTANCE.chat.reminder;
        return r.ubikAlert || r.ubikHud;
    }

    /** Angel-Hotspots: Ständer suchen, Partikel lesen, Kreise zeichnen - nur wenn an */
    public static boolean hotspots() {
        return ModConfig.INSTANCE.fishing.hotspot.enabled;
    }

    /** Seltene Funde: Alarm oder Teilen. Aus heißt: kein Preis, kein Request */
    public static boolean rareLoot() {
        ModConfig.RareLootCategory c = ModConfig.INSTANCE.chat.rareLoot;
        return c.enabled || c.shareEnabled;
    }

    /**
     * Braucht noch irgendetwas zu wissen, wo man ist?
     *
     * Gebiet und Server stehen in der Tab-Liste. Die zu lesen heißt, jede Zeile in
     * Text zu verwandeln - der teuerste Handgriff dieser Mod, und ohne Abnehmer
     * reine Verschwendung. Billige Schalter stehen deshalb vorn.
     */
    /** Die Leichen-Stellen im Mineshaft lesen die Seitenleiste mit */
    public static boolean mineshaftCorpses() {
        return ModConfig.INSTANCE.mining.mineshaft.corpseWaypoints;
    }

    /**
     * Muss überhaupt bekannt sein, in welchem Schacht man steht?
     *
     * Beides braucht es: Die Leichen-Stellen kommen je Bauplan, und die Erz-Marker
     * suchen den Stein, den der Bauplan nennt. Ist keines von beiden an, muss die
     * Seitenleiste auch nicht gelesen werden.
     */
    public static boolean mineshaftKnown() {
        return ModConfig.INSTANCE.mining.mineshaft.corpseWaypoints
                || ModConfig.INSTANCE.mining.mineshaft.veins != ModConfig.VeinFilter.OFF;
    }

    /**
     * Die Meldung, in welchem Schacht man gelandet ist, liest die Seitenleiste mit - nur wenn sie an ist.
     * Sie braucht den Ort (nur in SkyBlock), aber nicht die Leichen und Adern: Wer nur sie anhat, bekommt
     * weder deren Abruf noch die Schacht-Bilanz (siehe mineshaftKnown).
     */
    public static boolean mineshaftAnnounce() {
        return ModConfig.INSTANCE.mining.mineshaft.announce != ModConfig.ShaftAnnounce.OFF;
    }

    /**
     * Die Zeile "[Get Keys from Sacks]" liest die Leichen aus der Tab-Liste - auch ohne Mining-Kasten - und braucht den Ort.
     * Sie hat ihren eigenen Schalter und hängt nicht an mineshaftKnown(): Wer nur sie anhat, bekommt weder Marker noch Abruf der Leichen-Liste.
     */
    public static boolean mineshaftKeys() {
        return ModConfig.INSTANCE.mining.mineshaft.keysFromSack;
    }

    /** Die Zeile zum Auftanken des Drills liest nur die Chatzeile des Servers - kein Ort, keine Tab-Liste, also auch nicht in location() */
    public static boolean drillRefuel() {
        return ModConfig.INSTANCE.mining.reminder.drillRefuel;
    }

    /** Die Erinnerung an volle Pest-Fallen liest die Tab-Liste mit */
    public static boolean pestTraps() {
        return ModConfig.INSTANCE.garden.traps.alert;
    }

    /** Die Erinnerung an wartende Besucher liest die Tab-Liste mit */
    public static boolean gardenVisitors() {
        return ModConfig.INSTANCE.garden.visitors.alert;
    }

    /** Garden > Visitor Shopping List: die Besucher mitführen und die Liste zeichnen - nur wenn sie an ist. Braucht den Ort (nur in SkyBlock) */
    public static boolean visitorShoppingList() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.garden.shoppingList.enabled;
    }

    /** Garden > Visitor Reward Warning: eine der sechs Sperren für die Knöpfe im Besucherfenster ist an */
    public static boolean visitorBlocking() {
        if (!update263()) return false;
        ModConfig.GardenRewardWarningCategory c = ModConfig.INSTANCE.garden.rewardWarning;
        return c.preventRefusing || c.preventRefusingNew || c.preventRefusingCopper || c.preventAcceptingCopper
                || c.preventRefusingLowLoss || c.preventAcceptingHighLoss;
    }

    /** Garden > Visitor Reward Warning: das Fenster der Besucher lesen - nur wenn eine der Funktionen daraus an ist. Braucht den Ort (nur in SkyBlock) */
    public static boolean visitorRewardWarning() {
        if (!update263()) return false;
        ModConfig.GardenRewardWarningCategory c = ModConfig.INSTANCE.garden.rewardWarning;
        return c.notifyInChat || c.showOverName || visitorBlocking();
    }

    /** Die Besucher im Garden mitführen (Namen aus der Tab-Liste, Angebote aus dem Fenster): für die Einkaufsliste oder die Belohnungswarnung. Braucht den Ort */
    public static boolean visitorBook() {
        return visitorShoppingList() || visitorRewardWarning();
    }

    /** Garden > Garden Plots Widget: die befallenen Plots aus der Tab-Liste lesen und die Karte zeichnen - nur wenn es an ist. Braucht den Ort (nur in SkyBlock) */
    public static boolean gardenPlots() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.garden.plots.enabled;
    }

    /** Die Forge-Zeiten kommen aus der Tab-Liste: Ohne den Schalter wird sie dafür nicht gelesen */
    public static boolean forge() {
        return ModConfig.INSTANCE.mining.forge.enabled;
    }

    /** Die Forge-Warnung schaut alle zehn Ticks auf die gemerkten Zeiten - nur wenn sie an ist (und die Forge gelesen wird). Braucht den Ort */
    public static boolean forgeAlert() {
        return ModConfig.INSTANCE.mining.forge.enabled && ModConfig.INSTANCE.mining.forge.alert;
    }

    /** Die Funny Map liest alle halbe Sekunde die Welt und die Karte - nur wenn sie an ist. Braucht den Ort (nur in SkyBlock) */
    public static boolean funnyMap() {
        return ModConfig.INSTANCE.ikohS.dungeon.funnyMap.enabled;
    }

    /** Das Dungeon log schreibt nur während eines Laufs - und fragt dafür den Dungeon-Zustand ab (DungeonLauf), nur wenn es an ist */
    public static boolean dungeonLog() {
        return ModConfig.INSTANCE.logs.dungeonLog;
    }

    /** Fishing > Hook display > Quiet other sounds: jeder Ton fragt nach, ob er leiser soll - nur wenn es an ist. Braucht den Ort (nur in SkyBlock) */
    public static boolean hookSounds() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.fishing.hookDisplay.quietOthers;
    }

    /** Das Fishing log liest den Haken und die Rüstungsständer um ihn - nur wenn es an ist. Braucht den Ort (nur in SkyBlock), auch bei ausgeschalteter Hook display */
    public static boolean fishingLog() {
        return ModConfig.INSTANCE.logs.fishingLog;
    }

    /** "I hate doors" ersetzt die Türen im Dungeon durch Glas - nur wenn es an ist (dann fragt DungeonLauf, ob man in einem Dungeon steht) */
    public static boolean iHateDoors() {
        return ModConfig.INSTANCE.ikohS.dungeon.iHateDoors.enabled;
    }

    /** Das Leap Menu (ikohS > Dungeon) liest die Tab-Liste und den Chat im Dungeon - nur wenn es an ist (dann fragt DungeonLauf, ob man in einem Dungeon steht) */
    public static boolean leapMenu() {
        return ModConfig.INSTANCE.ikohS.dungeon.leapMenu.enabled;
    }

    /**
     * Der Welt-Scan der Funny Map (die Räume des Dungeons) läuft für die Karte und für die Stern-Mobs (Raum-Regel, und die Namen der Räume, in
     * denen die benannten Figuren nicht zählen). Die Karte selbst wird nur mit {@link #funnyMap()} gezeichnet.
     */
    public static boolean roomScan() {
        ModConfig.DungeonCategory d = ModConfig.INSTANCE.ikohS.dungeon;
        return d.funnyMap.enabled || d.starMobs.enabled;
    }

    /** Der Skill-XP-Zähler liest die Aktionsleiste - nur wenn er an ist */
    public static boolean skillXp() {
        return ModConfig.INSTANCE.skillXp.enabled;
    }

    /** Die Meldung, wenn ein Deployable verschwindet, liest nur den Chat. Die Umberella hat ihren eigenen Schalter */
    public static boolean deployables() {
        return ModConfig.INSTANCE.deployables.enabled || ModConfig.INSTANCE.deployables.umberellaAlert.alert;
    }

    /**
     * Der Zeitkasten der Deployables liest jeden Tick die Namen der Rüstungsständer, die er kennt, und sucht alle zehn Ticks neue - nur wenn er
     * an ist. Braucht den Ort (nur in SkyBlock). Dieselbe Liste speist den Reichweiten-Ring, der auch ohne den Kasten läuft.
     */
    public static boolean deployableHud() {
        return ModConfig.INSTANCE.deployables.hud.enabled || ModConfig.INSTANCE.deployables.hud.rangeRing;
    }

    /** Die HP-Anzeige der Meeresbewohner liest die Namensschilder in der Nähe - nur wenn sie an ist */
    public static boolean seaHp() {
        return ModConfig.INSTANCE.fishing.hp.enabled;
    }

    /** Die Bücher-Markierung liest das Inventar und zeichnet in den Fenstern - nur wenn sie an ist */
    public static boolean trashBooks() {
        return ModConfig.INSTANCE.fishing.books.enabled;
    }

    /** Die Warnung vor dem Ertrinken liest einmal in der Sekunde die Luft - nur wenn sie an ist */
    public static boolean outOfAir() {
        return ModConfig.INSTANCE.fishing.air.enabled;
    }

    /** Die Kälte-Warnung liest viermal je Sekunde die Seitenleiste - nur wenn sie an ist. Braucht den Ort (nur in SkyBlock) */
    public static boolean coldAlert() {
        return ModConfig.INSTANCE.mining.cold.enabled;
    }

    /**
     * Der Pet-Kasten liest Name, Item und Erfahrung des Pets aus der Tab-Liste - nur wenn er an ist.
     * Bis 1.19.4 fehlte er in der Ortserkennung: Wer sonst nichts eingeschaltet hatte, bekam die Tab-Liste nie zu sehen,
     * und der Kasten kannte nur, was Chat und Pet-Menü hergaben.
     */
    public static boolean petHud() {
        return ModConfig.INSTANCE.inventory.pets.petHud.showHud;
    }

    /** Der Teilen-Vorschlag sucht alle halbe Sekunde den nächsten Hotspot, die Taste fragt jeden Tick - nur wenn eines an ist */
    public static boolean hotspotShare() {
        ModConfig.HotspotCategory c = ModConfig.INSTANCE.fishing.hotspot;
        return c.offerShare || c.hasShareKey();
    }

    /** Das Banner beim Boss-Spawn liest alle fünf Ticks die Seitenleiste - nur wenn es an ist */
    public static boolean slayerSpawn() {
        return ModConfig.INSTANCE.slayer.spawnBanner;
    }

    /** Der Titel und der Ton beim Cocoon des Slayer-Bosses lesen die Chatzeile - nur wenn einer der beiden an ist. Braucht den Ort (nur in SkyBlock) */
    public static boolean slayerCocoon() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.slayer.cocoonTitle || ModConfig.INSTANCE.slayer.cocoonDing;
    }

    /** Die Spawn-Partikel des Slayers: tote Mobs suchen und Partikel-Pakete prüfen - nur wenn eine der drei Arten verstellt ist. Braucht den Ort (nur in SkyBlock) */
    public static boolean slayerSpawnParticles() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.slayer.anySpawnParticle();
    }

    /** Skill progress liest die Aktionsleiste, die Tab-Liste und das Menü der Fähigkeiten - nur wenn es an ist. Braucht den Ort (nur in SkyBlock) */
    public static boolean skillProgress() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.skillProgress.enabled;
    }

    /** Skill progress > Hide in action bar: den Zugewinn aus der Aktionsleiste schneiden - nur wenn Skill progress UND der Schalter an sind. Braucht den Ort (nur in SkyBlock; skillProgress() steht schon in location()) */
    public static boolean hideSkillGain() {
        if (!update263()) return false;
        ModConfig.SkillProgressCategory c = ModConfig.INSTANCE.skillProgress;
        return c.enabled && c.hideInActionBar;
    }

    /** Inventory > Auction house > Highlight Auctions und Highlight Underbid Auctions: Manage Auctions lesen und Plätze markieren - nur wenn eines von beiden an ist. Braucht den Ort (nur in SkyBlock) */
    public static boolean auctionHighlights() {
        if (!update263()) return false;
        ModConfig.AuctionHouseHelpersCategory c = ModConfig.INSTANCE.inventory.bazaarAuction.auctions;
        return c.highlightAuctions || c.highlightUnderbid;
    }

    /** Fishing > Shorten Fishing Message und Compact Double Hook: die Fang-Zeilen im Chat lesen und umschreiben - nur wenn eines von beiden an ist. Braucht den Ort (nur in SkyBlock) */
    public static boolean fishingLines() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.fishing.anyChatLine();
    }

    /** Inventory > Auction house: das Fenster zum Einstellen lesen und auf die Taste achten - nur wenn eines von beiden an ist. Braucht den Ort (nur in SkyBlock) */
    public static boolean auctionUnderbid() {
        if (!update263()) return false;
        ModConfig.AuctionHouseHelpersCategory c = ModConfig.INSTANCE.inventory.bazaarAuction.auctions;
        return c.autoCopyUnderbid || c.hasCopyKey();
    }

    /** Inventory > Bazaar: Fenster des Basars lesen, Plätze markieren, Suchen mitschreiben - nur wenn eine der Hilfen an ist (auch Order icons und Order prices). Braucht den Ort (nur in SkyBlock) */
    public static boolean bazaarHelpers() {
        if (!update263()) return false;
        ModConfig.BazaarHelpersCategory c = ModConfig.INSTANCE.inventory.bazaarAuction.bazaar;
        return c.purchaseHelper || c.orderHelper || c.orderIcons || c.bestSellMethod || c.cancelledBuyOrderClipboard || c.orderPrices;
    }

    /**
     * Inventory > Bazaar > Custom icons: andere Bilder für Create Buy Order, Create Sell Offer und die Karte neben der Fackel im Fenster des Basars - nur wenn der Schalter an ist. Der Ordner
     * Bazaar gehört zur 26.3-Umstellung: mit deren Schalter aus ruht es. Braucht den Ort (nur in SkyBlock).
     */
    public static boolean bazaarCustomIcons() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.inventory.bazaarAuction.bazaar.customIcons;
    }

    /**
     * Inventory > NPC Shop Values: die Liste neben dem Fenster eines Händlers - nur wenn sie an ist. Eigene Funktion, keine der 26.3-Umstellung: Der 26.3-Schalter
     * wird hier bewusst nicht gefragt. Braucht keinen Ort, nur "in SkyBlock" (GameState.Server.isSkyblock).
     */
    public static boolean shopValue() {
        return ModConfig.INSTANCE.inventory.shopValue.enabled;
    }

    /**
     * Inventory > Recipe cost: den Kasten mit den Zutatenkosten über dem Rezept-Fenster - nur wenn er an ist. Eigene Funktion, keine der 26.3-Umstellung: Der 26.3-Schalter
     * wird hier bewusst nicht gefragt. Braucht keinen Ort, nur "in SkyBlock" (GameState.Server.isSkyblock).
     */
    public static boolean recipeCost() {
        return ModConfig.INSTANCE.inventory.bazaarAuction.recipeCost.enabled;
    }

    /**
     * ikohS > Lava to Water (see-through): Lava wird als Wasser gezeichnet, durchsichtig - nur wenn der Schalter an ist. Eigene Funktion, keine der 26.3-Umstellung: Der 26.3-Schalter wird hier
     * bewusst nicht gefragt. Wird beim Bauen jedes Flüssigkeits-Blocks gefragt, darum nur ein Feldzugriff (ohne Welt-, Ort- oder Fensterabfrage).
     */
    public static boolean lavaToWater() {
        return ModConfig.INSTANCE.ikohS.lavaToWater.lavaToWater;
    }

    /**
     * Fishing > Lava to Water (SkyHanni): der Schalter. Eigene Funktion, keine der 26.3-Umstellung. Die Fassung braucht den Ort (SkyBlock, Insel) - darum steht er auch in
     * {@link #location()}; ob sie gerade gilt, rechnet der Tick in {@code LavaFishing} und merkt es sich für die Mixins.
     */
    public static boolean lavaReplacement() {
        return ModConfig.INSTANCE.fishing.lavaToWater.enabled;
    }

    /** ikohS > Lava to Water (see-through) > Hide fog: der Lava-Nebel fällt weg - nur mit Lava to Water und dem Unterschalter. Wird je Bild gefragt, solange man in Lava ist: zwei Feldzugriffe */
    public static boolean lavaToWaterHideFog() {
        ModConfig.LavaSeeThroughCategory c = ModConfig.INSTANCE.ikohS.lavaToWater;
        return c.lavaToWater && c.hideFog;
    }

    /**
     * HUD > Editor key: die Taste, die den HUD-Editor öffnet - nur wenn eine Taste gewählt ist (von Haus aus keine). Eigene Funktion, keine der 26.3-Umstellung: Der 26.3-Schalter wird hier
     * bewusst nicht gefragt. Braucht keinen Ort: Wie der Befehl {@code /shoki hud} gilt sie auch außerhalb von SkyBlock.
     */
    public static boolean hudEditorKey() {
        return ModConfig.INSTANCE.hud.hasEditorKey();
    }

    /**
     * Inventory > Hunting Box value: die Preise und die Liste in der Hunting Box - nur wenn sie an ist. Eigene Funktion, keine der 26.3-Umstellung: Der 26.3-Schalter wird hier
     * bewusst nicht gefragt. Braucht keinen Ort, nur "in SkyBlock" (GameState.Server.isSkyblock).
     */
    public static boolean huntingBoxValue() {
        return ModConfig.INSTANCE.inventory.sacks.huntingBoxValue.enabled;
    }

    /**
     * Inventory > Book level: die Zahl mit der Stufe auf verzauberten Büchern - nur wenn sie an ist. Eigene Funktion, keine der 26.3-Umstellung: Der 26.3-Schalter wird hier
     * bewusst nicht gefragt. Wird beim Zeichnen jedes Platzes gefragt, darum nur ein Feldzugriff. Braucht keinen Ort (der Aufrufer fragt "in SkyBlock").
     */
    public static boolean bookLevel() {
        return ModConfig.INSTANCE.inventory.bookLevel.enabled;
    }

    /**
     * Inventory > Pet level number: die Zahl mit der Stufe auf Pets, die noch nicht fertig sind - nur wenn sie an ist. Eigene Funktion, keine der 26.3-Umstellung: Der 26.3-Schalter wird
     * hier bewusst nicht gefragt. Wird beim Zeichnen jedes Platzes gefragt, darum nur ein Feldzugriff. Braucht keinen Ort (der Aufrufer fragt "in SkyBlock").
     */
    public static boolean petLevel() {
        return ModConfig.INSTANCE.inventory.pets.petLevel.enabled;
    }

    /**
     * Inventory > Calendar real time: die Zeile mit dem Datum unter "Starts in:" im Kalender-Fenster - nur wenn sie an ist. Eigene Funktion, keine der 26.3-Umstellung: Der 26.3-Schalter
     * wird hier bewusst nicht gefragt. Wird beim Aufbau jeder Beschreibung gefragt, darum nur ein Feldzugriff. Braucht keinen Ort (der Aufrufer fragt "in SkyBlock").
     */
    public static boolean calendarRealTime() {
        return ModConfig.INSTANCE.inventory.calendarRealTime.enabled;
    }

    /**
     * Inventory > Sack value: die Liste neben dem Fenster eines Sacks - nur wenn sie an ist. Eigene Funktion, keine der 26.3-Umstellung: Der 26.3-Schalter wird hier bewusst
     * nicht gefragt. Braucht keinen Ort, nur "in SkyBlock" (GameState.Server.isSkyblock).
     */
    public static boolean sackValue() {
        return ModConfig.INSTANCE.inventory.sacks.sackValue.enabled;
    }

    /**
     * Inventory > Chest value: die Liste neben der Seite einer Enderchest oder eines Rucksacks - nur wenn sie an ist. Eigene Funktion, keine der 26.3-Umstellung: Der 26.3-Schalter
     * wird hier bewusst nicht gefragt. Braucht keinen Ort, nur "in SkyBlock" (GameState.Server.isSkyblock).
     */
    public static boolean chestValue() {
        return ModConfig.INSTANCE.inventory.sacks.chestValue.enabled;
    }

    /**
     * Inventory > Sack overview: die Liste der weiteren Posten im Tooltip von "Sell Sacks Now" und das Merken der geöffneten Säcke - nur wenn sie an ist. Eigene Funktion, keine der
     * 26.3-Umstellung: Der 26.3-Schalter wird hier bewusst nicht gefragt.
     */
    public static boolean sackOverview() {
        return ModConfig.INSTANCE.inventory.sacks.sackOverview.enabled;
    }

    /**
     * Inventory > Auction duration: der Knopf für die längste Zeit im Fenster "Auction Duration" und das Vorfüllen des Schildes - nur wenn sie an ist. Eigene Funktion, keine der
     * 26.3-Umstellung: Der 26.3-Schalter wird hier bewusst nicht gefragt.
     */
    public static boolean auctionDuration() {
        return ModConfig.INSTANCE.inventory.bazaarAuction.auctionDuration.enabled;
    }

    /**
     * Inventory > Search overlay: das Fenster statt des Suchschildes - nur wenn mindestens einer der drei Orte (Basar, Auktionshaus, Cosmetics-Auktionshaus) an ist; welcher Ort
     * es gerade ist, sagt erst der Titel des Fensters ({@code SearchOverlayRules.placeFor}). Eigene Funktion, keine der 26.3-Umstellung: Der 26.3-Schalter wird hier bewusst nicht
     * gefragt.
     */
    public static boolean searchOverlay() {
        ModConfig.SearchOverlayCategory c = ModConfig.INSTANCE.inventory.bazaarAuction.searchOverlay;
        return c.enableBazaar || c.enableAuctionHouse || c.enableIronmanAuctionHouse;
    }

    /**
     * Inventory > Quick search: die Knöpfe über dem Fenster des Basars und des Auktionshauses - nur wenn mindestens einer der beiden Orte an ist; welcher es gerade ist, sagt erst
     * der Titel des Fensters ({@code SearchOverlayRules.placeFor}). Eigene Funktion, keine der 26.3-Umstellung: Der 26.3-Schalter wird hier bewusst nicht gefragt.
     */
    public static boolean quickSearch() {
        ModConfig.QuickSearchCategory c = ModConfig.INSTANCE.inventory.bazaarAuction.quickSearch;
        return c.enableBazaar || c.enableAuctionHouse;
    }

    /**
     * Inventory > Heart perks: die farbigen Felder und die Stufen in den Fenstern Heart of the Mountain und Heart of the Forest - nur wenn sie an ist. Eigene Funktion, keine der
     * 26.3-Umstellung: Der 26.3-Schalter wird hier bewusst nicht gefragt.
     */
    public static boolean heartPerks() {
        return ModConfig.INSTANCE.inventory.heartPerks.enabled;
    }

    /**
     * Inventory > Stats tuning: die Punkte je Wert und die freien Punkte im Fenster "Stats Tuning" - nur wenn sie an ist. Eigene Funktion, keine der 26.3-Umstellung: Der 26.3-Schalter wird
     * hier bewusst nicht gefragt.
     */
    public static boolean statsTuning() {
        return ModConfig.INSTANCE.inventory.statsTuning.enabled;
    }

    /**
     * Inventory > Chocolate Factory: das Lesen des Fensters /cf und der Kasten mit den Zahlen - nur wenn sie an ist. Eigene Funktion, keine der 26.3-Umstellung: Der 26.3-Schalter wird hier
     * bewusst nicht gefragt.
     */
    public static boolean chocolateFactory() {
        return ModConfig.INSTANCE.inventory.chocolateFactory.enabled;
    }

    /**
     * Garden > Visitor chat: die Besucher-Sprechzeilen ausblenden, die Belohnungen in einer Zeile, die Coins je Copper - nur wenn sie an ist. Eigene Funktion, keine der 26.3-Umstellung: Der
     * 26.3-Schalter wird hier bewusst nicht gefragt.
     */
    public static boolean visitorChat() {
        return ModConfig.INSTANCE.garden.visitorChat.enabled;
    }

    /**
     * Inventory > Pet exp tooltip: die Zeilen mit der Erfahrung in der Beschreibung eines Pets - nur wenn sie an sind. Eigene Funktion, keine der 26.3-Umstellung: Der 26.3-Schalter
     * wird hier bewusst nicht gefragt. Braucht keinen Ort, nur "in SkyBlock" (GameState.Server.isSkyblock).
     */
    public static boolean petExpTooltip() {
        return ModConfig.INSTANCE.inventory.pets.petExpTooltip.enabled;
    }

    /**
     * Garden > Pest Timer: der Kasten, die Warnung und der eigene Cooldown - wenn einer von beiden (Kasten, Warnung) an ist; sie lesen die Chatzeilen und die Tab-Liste mit. Eigene
     * Funktion, keine der 26.3-Umstellung: Der 26.3-Schalter wird hier bewusst nicht gefragt.
     */
    public static boolean pestTimer() {
        ModConfig.GardenPestTimerCategory c = ModConfig.INSTANCE.garden.pestTimer;
        return c.enabled || c.alert;
    }

    /**
     * Garden > Farming HUD: die Schläge auf Ernteblöcke zählen, Winkel und Tempo lesen - nur wenn der Kasten an ist. Eigene Funktion, keine der 26.3-Umstellung: Der 26.3-Schalter wird
     * hier bewusst nicht gefragt. Braucht den Ort (nur im Garden, aus der Tab-Liste).
     */
    public static boolean farmingHud() {
        return ModConfig.INSTANCE.garden.farmingHud.enabled;
    }

    /**
     * Guild / Party > Party > Show party panel: der Kasten mit den Leuten der Party. Eigene Funktion, keine der 26.3-Umstellung. Braucht den Ort (nur in SkyBlock) und die Party aus dem Chat
     * ({@link #partyRoster()}).
     */
    public static boolean partyPanel() {
        return ModConfig.INSTANCE.guild.party.showPanel;
    }

    /** Odin > Hide Players > Only party members: nur mit Hide Players an. Braucht die Party aus dem Chat ({@link #partyRoster()}); einen Ort braucht es nicht */
    public static boolean hidePlayersOnlyParty() {
        ModConfig.OdinCategory o = ModConfig.INSTANCE.odin;
        return o.hidePlayers && o.hidePlayersOnlyParty;
    }

    /** Fishing > Frozen Blaze > Hide players > Only party members: nur mit Hide players an. Braucht die Party aus dem Chat ({@link #partyRoster()}) */
    public static boolean frozenBlazeOnlyParty() {
        ModConfig.FrozenBlazeCategory c = ModConfig.INSTANCE.fishing.frozenBlaze;
        return c.hidePlayers && c.hidePlayersOnlyParty;
    }

    /** Die Party aus den Chatzeilen lesen (Beitritt, Austritt, /party list) - für den Party-Kasten und für Only party members (Odin und Frozen Blaze). Liest nur die Party, nicht Gilde und Freunde */
    public static boolean partyRoster() {
        return partyPanel() || hidePlayersOnlyParty() || frozenBlazeOnlyParty();
    }

    /**
     * Guild / Party > Party > Read party on join: einmal selbst {@code /party list} schicken (und die Antwort ausblenden), wenn die Mod die Party nicht kennt - nur zusammen mit dem Kasten oder
     * "Only party members". Braucht SkyBlock und damit den Ort ({@link #location()}).
     */
    public static boolean partyAutoList() {
        return partyRoster() && ModConfig.INSTANCE.guild.party.autoList;
    }

    /** Add Friend im Rechtsklick-Menü des Party-Kastens braucht die Freundesliste aus dem Chat (/friend list, "You are now friends with ...") - nur mit Kasten und Menü */
    public static boolean partyFriends() {
        ModConfig.PartyInvitesCategory p = ModConfig.INSTANCE.guild.party;
        return p.showPanel && p.rightClickMenu;
    }

    /** Guild / Party > Party > Kick by role: "Player Kick" im Menü des Party-Kastens nur für Leiter und Moderatoren. Braucht Hypixels Mod API (PartyInfoApi) und den Ort */
    public static boolean partyKickByRole() {
        return ModConfig.INSTANCE.guild.party.kickByRole;
    }

    /** Braucht eine Funktion Hypixels Auskunft über die Party (Mod API)? Nur dann fragt die Mod. Keine 26.3-Funktion: der 26.3-Schalter ruht sie nicht */
    public static boolean partyInfoApi() {
        return partyKickByRole() || partySkipChat() || partyFromHypixel();
    }

    /**
     * Guild / Party > Party > Party from Hypixel: der Party-Kasten und "Only party members" lesen die Party aus Hypixels Mod API statt aus dem Chat (kein {@code /party list}). Nur zusammen mit etwas, das die
     * Party braucht ({@link #partyRoster()}). Braucht Hypixels Mod API (PartyInfoApi)
     */
    public static boolean partyFromHypixel() {
        return ModConfig.INSTANCE.guild.party.partyFromHypixel && partyRoster();
    }

    /** Guild / Party > Party > Skip party chat without party: Nachrichten der Mod an den Party-Chat (/pc) gehen nicht hinaus, solange Hypixel sagt, dass man in keiner Party ist. Braucht Hypixels Mod API (PartyInfoApi) */
    public static boolean partySkipChat() {
        return ModConfig.INSTANCE.guild.party.skipPartyChat;
    }

    /**
     * Inventory > Item search: die Taste für die Suche im Basar oder im Auktionshaus - nur wenn eine Taste gewählt ist (von Haus aus keine). Eigene Funktion, keine der
     * 26.3-Umstellung: Der 26.3-Schalter wird hier bewusst nicht gefragt. Braucht keinen Ort, nur "in SkyBlock" (GameState.Server.isSkyblock).
     */
    public static boolean itemSearch() {
        return ModConfig.INSTANCE.inventory.bazaarAuction.itemSearch.hasKey();
    }

    /** Misc > NPC Daily Limit Tracker: die Verkaufszeilen im Chat zählen - nur wenn er an ist. Braucht den Ort (nur in SkyBlock) */
    public static boolean npcDayLimit() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.misc.npcLimit.enabled;
    }

    /** Misc > Legion/Bobbin Overlay: Spieler und Haken ringsum zählen, die Rüstung lesen - nur wenn es an ist und mindestens eine der beiden Zeilen (Legion, Bobbin') an ist. Braucht den Ort (nur in SkyBlock) */
    public static boolean legionBobbin() {
        if (!update263()) return false;
        ModConfig.LegionBobbinCategory c = ModConfig.INSTANCE.misc.legionBobbin;
        return c.enabled && (c.showLegion || c.showBobbin);
    }

    /** Profit Tracker: die Seitenleiste lesen, ob man im Dungeon oder in Kuudra steht, damit die Uhr dort durchläuft - nur wenn der Tracker und "Run in Dungeons and Kuudra" an sind */
    public static boolean profitInstanceClock() {
        ModConfig.ProfitCategory c = ModConfig.INSTANCE.profit;
        return c.enabled && c.runInInstances;
    }

    /** Dojo: Master Taos Zeilen im Chat lesen (welcher Test läuft) - nur wenn mindestens ein Helfer an ist. Kommt mit jedem neuen Helfer eine Zeile dazu */
    public static boolean dojo() {
        return dojoDiscipline() || dojoForce() || dojoSwiftness() || dojoMastery() || dojoControl() || dojoTenacity() || dojoStamina();
    }

    /** Dojo > Force helper: die Zeit über jedem Zombie und der rote Umriss der Minus-Zombies. Braucht weder die Tab-Liste noch den Ort (26.3) */
    public static boolean dojoForce() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.dojo.force;
    }

    /** Dojo > Swiftness helper: der Kasten um den neuesten grünen Wollblock; liest die Block-Updates aus dem Paket-Bus. Braucht weder die Tab-Liste noch den Ort (26.3) */
    public static boolean dojoSwiftness() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.dojo.swiftness;
    }

    /** Dojo > Mastery helper: der Weg zu den grünen Blöcken und die Zeit zum Loslassen; liest die Block-Updates aus dem Paket-Bus und nimmt den Ping. Braucht weder die Tab-Liste noch den Ort (26.3) */
    public static boolean dojoMastery() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.dojo.mastery;
    }

    /** Dojo > Control helper: der Zielkasten am Wither-Skelett; misst alle drei Ticks und nimmt den Ping. Braucht weder die Tab-Liste noch den Ort (26.3) */
    public static boolean dojoControl() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.dojo.control;
    }

    /** Dojo > Tenacity helper: die Bahnen der Feuerbälle und ihre Einschlagblöcke; liest die Flammen-Partikel aus dem Paket-Bus. Braucht weder die Tab-Liste noch den Ort (26.3) */
    public static boolean dojoTenacity() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.dojo.tenacity;
    }

    /** Dojo > Stamina helper: die Löcher in den Wänden; liest alle drei Ticks die Blöcke rund um die Mitte der Arena. Braucht weder die Tab-Liste noch den Ort (26.3) */
    public static boolean dojoStamina() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.dojo.stamina;
    }

    /** Dojo > Discipline helper: die Zombies zum Schwert in der Hand umranden. Braucht weder die Tab-Liste noch den Ort (26.3) */
    public static boolean dojoDiscipline() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.dojo.discipline;
    }

    /** Misc: Warp-Befehle kürzen oder ersetzen - nur wenn einer der beiden Schalter an ist. Braucht den Ort (nur in SkyBlock) */
    public static boolean warpCommands() {
        if (!update263()) return false;
        ModConfig.MiscCategory c = ModConfig.INSTANCE.misc;
        return c.shortenWarp || c.replaceWarpIs;
    }

    /** Misc > Prevent early commands: Hypixels Sperrzeit-Antwort abfangen und den Befehl nachholen - nur wenn es an ist. Braucht den Ort nicht (die Antwort gibt es in jeder Lobby); keine 26.3-Funktion: ruht nie mit dem 26.3-Schalter */
    public static boolean preventEarlyCommands() {
        return ModConfig.INSTANCE.misc.preventEarlyCommands;
    }

    /** Misc > Transfer cooldown: /is, /warp, /hub und /warpforge kurz nach dem Serverwechsel halten - nur wenn es an ist. Braucht den Ort (nur in SkyBlock); keine 26.3-Funktion: ruht nie mit dem 26.3-Schalter */
    public static boolean transferCooldown() {
        return ModConfig.INSTANCE.misc.transferCooldown;
    }

    /** Misc > Fix item double clicks: jedes gesendete Block-Paket prüfen - nur wenn es an ist. Braucht den Ort (nur in SkyBlock) */
    public static boolean fixDoubleClicks() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.misc.fixDoubleClicks;
    }

    /**
     * UI & Visuals > Input Calculator: auf Zahlenschildern rechnen und das Ergebnis zeigen - nur wenn es an ist. Braucht den Ort (nur in SkyBlock): ohne den Eintrag in
     * {@link #location()} bliebe der Ort ungelesen, und die Mod rechnete auf keinem Server.
     */
    public static boolean inputCalculator() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.uiVisuals.inputCalculator.enabled;
    }

    /** Inventory > Estimated Item Value: den Gegenstand unter der Maus lesen und rechnen - nur wenn der Kasten, die Tooltip-Zeile oder eine Kleiderschrank-Summe an ist. Braucht den Ort (nur in SkyBlock) */
    public static boolean estimatedItemValue() {
        if (!update263()) return false;
        ModConfig.EstimatedItemValueCategory c = ModConfig.INSTANCE.inventory.itemValue;
        return c.enabled || c.showTooltip || c.armor || c.equipment;
    }

    /** Chat (Teil 1): greift irgendein Schalter in den Chat ein? Der Chat-Weg fragt das für jede Zeile als Erstes - ist es nein, kostet eine Zeile nichts weiter */
    public static boolean chatFilters() {
        if (!update263()) return false;
        // Fishing > Shorten Fishing Message / Compact Double Hook laufen über denselben Weg, auch wenn kein Schalter von Chat an ist
        return ModConfig.INSTANCE.chatTab.anyFilter() || fishingLines() || petRarity();
    }

    /**
     * Inventory > Pets > Pet Drop Rarity: die Seltenheit in die Meldung über einen Pet-Drop schreiben. Es läuft über die Chat-Umschreibung (eine Chatzeile wird neu gebaut),
     * steht aber nicht bei Chat: darum ein eigener Wert für den Chat-Weg, und er schaltet ihn und das Lesen des Ortes (nur in SkyBlock) mit ein (26.3)
     */
    public static boolean petRarity() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.inventory.pets.petRarity;
    }

    /** Chat (Teil 1): braucht ein eingeschalteter Schalter das Gebiet? Dann liest die Mod die Tab-Liste (in SkyBlock) */
    public static boolean chatFiltersLocation() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.chatTab.needsLocation() || petRarity();
    }

    /** Chat (Teil 1): fragt ein eingeschalteter Schalter, ob man in einem Dungeon steht? Dann liest {@code DungeonLauf} mit */
    public static boolean chatFiltersDungeon() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.chatTab.needsDungeon();
    }

    /** Chat (Teil 2): SkyBlock XP in Chat liest die Aktionsleiste - nur wenn es an ist. Braucht den Ort (nur in SkyBlock) */
    public static boolean skyblockXpInChat() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.chatTab.skyBlockXpInChat;
    }

    /** Chat (Teil 2): Muss der Tick des Chats laufen (Hide Far Deaths, Enchanting-Belohnungen, Jacob, Buchname, fehlende Buchmeldung)? Nur wenn einer davon an ist */
    public static boolean chatTick() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.chatTab.needsTick();
    }

    /** Chat > Hide Far Deaths: einmal in der Sekunde die Spieler in der Nähe lesen - nur wenn es an ist. Braucht den Ort (nur in SkyBlock) */
    public static boolean farDeaths() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.chatTab.hideFarDeaths;
    }

    /** Chat (Teil 3) > Peek Chat: eine Taste gewählt? Dann fragen die zwei Einsprünge des Chats, ob sie gehalten wird */
    public static boolean chatPeek() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.chatTab.hasPeekKey();
    }

    /** Chat (Teil 3) > Copy Chat: ein Rechtsklick im Chatfenster kopiert die Zeile - nur wenn es an ist */
    public static boolean copyChat() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.chatTab.copyChat;
    }

    /** Chat (Teil 3) > Current Chat Display: merkt, in welchem Chat man ist, und zeigt den Kasten - nur wenn es an ist. Braucht den Ort (der Kasten steht nur in SkyBlock) */
    public static boolean currentChatDisplay() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.chatTab.currentChatDisplay;
    }

    /** Chat (Teil 3) > Sound Responses: jede Chatzeile auf die Wörter der Tiere lesen - nur wenn es an ist und eine Art. Braucht den Ort (nur in SkyBlock) */
    public static boolean chatSoundResponses() {
        if (!update263()) return false;
        ModConfig.ChatSoundResponseCategory c = ModConfig.INSTANCE.chatTab.soundResponse;
        return c != null && c.enabled && c.anyType();
    }

    /** Chat (Teil 3) > Tab Complete: die Befehle führen nur aus, wenn einer der Schalter an ist. Braucht den Ort (nur in SkyBlock) */
    public static boolean chatTabComplete() {
        if (!update263()) return false;
        ModConfig.TabCompleteCategory c = ModConfig.INSTANCE.chatTab.tabComplete;
        return c != null && c.any();
    }

    /** Chat (Teil 3): Die Listen der Party, der Gilde und der Freunde aus den Chatzeilen lesen - für Tab Complete und für die Party-Zahl im Kasten Current Chat Display */
    public static boolean chatRosters() {
        return chatTabComplete() || currentChatDisplay();
    }

    /** Chat (Teil 4) > Player Messages: die Zeilen der Spieler neu zusammensetzen oder den Rang verbergen - nur wenn einer der beiden Schalter an ist. Braucht den Ort (nur in SkyBlock) */
    public static boolean chatPlayerMessages() {
        if (!update263()) return false;
        ModConfig.PlayerMessagesCategory c = ModConfig.INSTANCE.chatTab.playerMessages;
        return c != null && c.any();
    }

    /** Chat (Teil 4) > Translator: jede Spielerzeile bekommt den Klick zum Übersetzen - nur wenn "Translate On Click" an ist. Braucht den Ort (nur in SkyBlock) */
    public static boolean chatTranslator() {
        if (!update263()) return false;
        ModConfig.TranslatorCategory c = ModConfig.INSTANCE.chatTab.translator;
        return c != null && c.translateOnClick;
    }

    /**
     * Chat > Chat Tabs: die Leiste am Chat und der Filter nach Reiter - nur wenn sie an sind. Gehört zum Reiter Chat, also mit dem 26.3-Schalter. Braucht den Ort (nur in SkyBlock:
     * ChatTabs fragt es selbst)
     */
    public static boolean chatTabs() {
        if (!update263()) return false;
        ModConfig.ChatTabsCategory c = ModConfig.INSTANCE.chatTab.channelTabs;
        return c != null && c.enabled;
    }

    /** Die Kampfzeiten der Slayer-Bosse lesen alle fünf Ticks die Seitenleiste und den Chat - nur wenn eine der Zeilen an ist */
    public static boolean slayerKillTime() {
        return ModConfig.INSTANCE.slayer.bossKillTime || ModConfig.INSTANCE.slayer.questKillTime;
    }

    /** Der Alarm vor der Dark Auction schaut jeden Tick auf die Uhr - nur wenn er an ist */
    public static boolean darkAuction() {
        return ModConfig.INSTANCE.chat.reminder.darkAuctionAlert;
    }

    /** Der Zeitkasten der Dark Auction braucht den Ort (nur in SkyBlock) - nur wenn er an ist */
    public static boolean darkAuctionTimer() {
        return ModConfig.INSTANCE.chat.reminder.darkAuctionHud;
    }

    /** "Hide Players" nur im Dungeon muss wissen, wo man ist: Der Tab-Listen-Leser läuft nur, wenn der Ort gebraucht wird */
    public static boolean hidePlayersDungeon() {
        ModConfig.OdinCategory o = ModConfig.INSTANCE.odin;
        return o.hidePlayers && o.hidePlayersOnlyInDungeons;
    }

    /** Fire Veil Overlay (Reiter IQ): Wurf erkennen, Ring zeichnen, Partikel und Ton - nur wenn es an ist */
    public static boolean fireVeil() {
        return ModConfig.INSTANCE.iq.fireVeil;
    }

    /** Fire Veil Timer (Reiter IQ): nur der Zeitkasten und der Ton, ohne Ring und ohne verborgene Flammen - eine eigene Funktion, unabhängig vom Overlay */
    public static boolean fireVeilTimer() {
        return ModConfig.INSTANCE.iq.fireVeilTimer;
    }

    /** Muss der Wurf des Fire Veil Wand erkannt werden? Für das Overlay oder den Timer: wer eins von beiden an hat */
    public static boolean fireVeilCast() {
        return fireVeil() || fireVeilTimer();
    }

    /** Misc > Hotbar cooldowns: die Abklingzeit einer Fähigkeit als Zahl auf ihrem Platz der Leiste - eigene Funktion, nicht hinter dem 26.3-Schalter */
    public static boolean hotbarCooldown() {
        return ModConfig.INSTANCE.misc.hotbarCooldown;
    }

    /** Fishing > Nearby rare: die Mobs in der Nähe lesen - nur wenn es an ist. Braucht den Ort (nur in SkyBlock) */
    public static boolean nearbyRare() {
        return ModConfig.INSTANCE.fishing.nearby.enabled;
    }

    /** Mining > Corpse tracker: die Chatzeilen der Leichen lesen - nur wenn es an ist. Die Überschrift "UMBER CORPSE LOOT!" ist eindeutig, einen Ort braucht es nicht */
    public static boolean corpseTracker() {
        return ModConfig.INSTANCE.mining.corpseTracker.enabled;
    }

    /** Fishing > Frozen Blaze: Das Set wird nur erkannt, solange eine der Funktionen daraus an ist */
    public static boolean frozenBlaze() {
        ModConfig.FrozenBlazeCategory c = ModConfig.INSTANCE.fishing.frozenBlaze;
        return c.hidePlayers || c.hideLootshare || c.hideTribeMember || c.hideTradeRequests || c.hideDamage || c.auraTimer || c.quietSounds;
    }

    /**
     * Fishing > Frozen Blaze > Quiet other sounds: jeder Ton fragt nach, ob er leiser soll, solange die Blazing Aura wirkt - nur wenn es an ist. Braucht den Ort (nur in SkyBlock)
     * und das Set samt Aura-Uhr (FrozenBlaze, siehe {@link #frozenBlaze()}). Unabhängig von {@link #hookSounds()}, und - wie die ganze Kategorie - nicht im 26.3-Schalter.
     */
    public static boolean auraSounds() {
        return ModConfig.INSTANCE.fishing.frozenBlaze.quietSounds;
    }

    /** Fishing > Hooks: Die fremden Haken ausblenden - nur wenn an. Braucht den Ort (nur in SkyBlock, nicht dort, wo niemand angelt) */
    public static boolean hideOtherHooks() {
        return ModConfig.INSTANCE.fishing.hooks.hideOthers;
    }

    /** Fishing > Hook display: Jeden Tick die Rüstungsständer am eigenen Haken lesen - nur wenn es an ist. Braucht den Ort (nur in SkyBlock) */
    public static boolean hookDisplay() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.fishing.hookDisplay.enabled;
    }

    /** Fishing > Bait display: alle fünf Ticks den Köder in der Leiste lesen - nur wenn es an ist. Braucht den Ort (nur in SkyBlock) */
    public static boolean baitDisplay() {
        if (!update263()) return false;
        return ModConfig.INSTANCE.fishing.baitDisplay.enabled;
    }

    /** Fishing > Cocoon settings: die Chatzeile "CAUGHT! You cocooned ..." auswerten - nur wenn Titel oder Teilen an ist. Braucht den Ort (nur in SkyBlock) */
    public static boolean seaCocoon() {
        if (!update263()) return false;
        ModConfig.SeaCocoonCategory c = ModConfig.INSTANCE.fishing.cocoon;
        return c.warn || c.share;
    }

    /** Die Stummschaltung schaut bei jedem Ton nach - nur wenn mindestens einer der beiden Schalter an ist */
    public static boolean mute() {
        ModConfig.MuteCategory c = ModConfig.INSTANCE.fishing.mute;
        return c.jadeDragon || c.reindrakeGifts;
    }

    public static boolean location() {
        return forge() || forgeAlert() || funnyMap() || contest() || safari() || nearbyPanel() || rareLoot() || mobMarkers() || chatRules()
                || cakeReminder() || hotspots() || pestTraps() || pestTimer() || farmingHud() || partyRoster() || gardenVisitors() || visitorBook() || gardenPlots() || seaHp() || mute() || outOfAir() || coldAlert() || petHud() || deployableHud() || hotspotShare()
                // Die Kampfzeiten brauchen die Server-Kennung: Die Sitzung beginnt neu, wenn die Lobby wechselt
                || slayerSpawn() || slayerKillTime() || darkAuction() || darkAuctionTimer() || hidePlayersDungeon() || nearbyRare() || ModConfig.INSTANCE.effects.enabled || mineshaftAnnounce()
                // Die Dungeon-Funktionen fragen die Tab-Liste und die Seitenleiste (DungeonLauf, Funny Map): ohne diese Zeile stünde sie nur, solange eine der Funktionen oben an ist
                || roomScan() || iHateDoors() || dungeonLog() || leapMenu() || hideOtherHooks() || mineshaftKeys()
                || hookDisplay() || hookSounds() || auraSounds() || fishingLog() || baitDisplay() || seaCocoon() || slayerCocoon() || slayerSpawnParticles() || skillProgress() || auctionUnderbid() || bazaarHelpers()
                || auctionHighlights() || fishingLines() || lavaReplacement()
                || npcDayLimit() || legionBobbin() || warpCommands() || fixDoubleClicks() || estimatedItemValue() || inputCalculator()
                // Misc > Transfer cooldown: ob man in SkyBlock ist, entscheidet, ob ein Befehl gehalten wird
                || transferCooldown()
                // Hypixels Party-Auskunft (Mod API): gefragt wird nur in SkyBlock
                || partyInfoApi()
                // Chat (Teil 1): die Filter nach Ort (Dungeon, Garden, Bergbau, Foraging, Spider's Den, Crystal Hollows, Kuudra)
                // Chat (Teil 2): alles, was umschreibt, und SkyBlock XP in Chat gelten nur in SkyBlock (chatFiltersLocation schließt die umschreibenden ein)
                || chatFiltersLocation() || skyblockXpInChat()
                // Chat (Teil 3): Sound Responses, der Kasten Current Chat Display und Tab Complete gelten nur in SkyBlock
                || chatSoundResponses() || currentChatDisplay() || chatTabComplete()
                // Chat (Teil 4): Player Messages und der Klick zum Übersetzen gelten nur in SkyBlock (chatFiltersLocation schließt sie als umschreibende Funktionen schon ein)
                || chatPlayerMessages() || chatTranslator() || chatTabs();
    }
}
