package com.shokiteufel.shokimod.dungeonkarte;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.HidePlayers;
import com.shokiteufel.shokimod.paket.PaketBus;
import com.shokiteufel.shokimod.paket.PaketPhase;
import com.shokiteufel.shokimod.scanner.TabListScanner;
import com.shokiteufel.shokimod.util.DungeonLog;
import com.shokiteufel.shokimod.util.ScoreboardUtils;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundMapItemDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Funny Map: the whole dungeon on one map, from the first seconds on.
 *
 * In the dungeon four times per second: the {@link WeltScanner} reads the rooms and doors from the chunks that the server has already sent
 * into the {@link Raster} - until all chunks were there and nothing new came in, then it rests (as with NoammAddons); the map that Hypixel puts into
 * hotbar slot 9 supplies the state (discovered, cleared ...) and is only read when a map packet came in ({@link KartenTakt}).
 * Drawing happens in {@link FunnyKarteHud}. Nothing is requested and nothing is sent: only what is there anyway is read.
 *
 * The dungeon is detected as with "Hide Players" (tab list "Dungeon: Catacombs", sidebar "The Catacombs (F5)"); the floor
 * is in the parentheses of the sidebar. With NoammAddons its position and size are read (anew every 30 seconds, the file is small).
 */
public final class FunnyKarte {

    /** Outside this rectangle (blocks) you are no longer in the grid, but in the boss room or somewhere else */
    private static final int BOSS_GRENZE_MIN = Raster.START - 40;
    private static final int BOSS_GRENZE_MAX = Raster.START + 10 * (Raster.RAUM / 2) + 40;

    private static final Raster RASTER = new Raster();
    private static WeltScanner scanner = new WeltScanner(RaumTabelle.standard(), RASTER);
    private static Object letzteWelt;
    private static boolean imDungeon;
    private static boolean imBoss;
    private static Integer stockwerk;
    private static KartenLeser.Kalibrierung kalibrierung;
    private static volatile NoammLage.Lage noamm;
    /** The last {@link NoammLage#aenderung} (-1: not read yet) */
    private static long noammStand = -1L;
    private static int ticks;
    private static String zuletztGeloggt = "";

    private FunnyKarte() {
    }

    /** When Hypixel's map is read: when a map packet came in, otherwise only every few seconds to be safe */
    private static final KartenTakt KARTENTAKT = new KartenTakt();

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(FunnyKarte::tick);
        try {
            // After the game: then the new colors are already in the map data
            PaketBus.abonnieren(ClientboundMapItemDataPacket.class, PaketPhase.NACH, "Funny Map Karte", (p, k) -> {
                if (FeatureGate.roomScan()) {
                    KARTENTAKT.paket();
                    DungeonLog.zaehlen(DungeonLog.Zaehler.KARTENPAKETE);
                }
            });
        } catch (Throwable t) {
            ShokiMod.LOGGER.warn("[FunnyMap] could not listen for map packets, the map is read on a timer instead: {}", t.toString());
        }
    }

    // ------------------------------------------------------------------ for the display

    public static Raster raster() {
        return RASTER;
    }

    /** Is there something to draw? */
    public static boolean sichtbar() {
        if (!FeatureGate.funnyMap() || !imDungeon || RASTER.leer()) return false;
        return !(imBoss && einstellungen().janein(KartenOption.HIDE_IN_BOSS));
    }

    /** The settings of NoammAddons from its config (all values of the Dungeon Map), or null */
    private static volatile KartenEinstellungen noammEinst;
    /** The own settings, read from the fields once every half second (reading via fields is not free, drawing happens 60 times per second) */
    private static KartenEinstellungen eigene;
    private static long eigeneVon;

    /**
     * The settings that apply: with "Use NoammAddons' place" and a map in its config, its ones as they currently are there (checked every
     * second), otherwise the Funny Map's own.
     */
    public static KartenEinstellungen einstellungen() {
        // With sync, Noamm's values are already in the own fields; only if it cannot be reached does its file apply
        if (ModConfig.INSTANCE.ikohS.dungeon.funnyMap.followNoamm && !abgeglichen) {
            KartenEinstellungen n = noammEinst;
            if (n != null) return n;
        }
        long jetzt = System.nanoTime();
        if (eigene == null || jetzt - eigeneVon > 500_000_000L) {
            KartenEinstellungen neu = KartenEinstellungen.ausFeldern(ModConfig.INSTANCE.ikohS.dungeon.funnyMap);
            // Same values: keep the same object. Whoever remembers something computed from it (the map image) detects a change by identity
            if (eigene == null || !eigene.gleich(neu)) eigene = neu;
            eigeneVon = jetzt;
        }
        return eigene;
    }

    /** Are you in the boss room (outside the grid)? Only valid in the dungeon and while the scan is running */
    public static boolean imBoss() {
        return imDungeon && imBoss;
    }

    /** The name of the room in which this world position lies, or null (not in the dungeon, boss room, outside, not yet recognized) */
    public static String raumNameAn(double x, double z) {
        if (!imDungeon || imBoss) return null;
        int platz = SecretsLeiste.platz(x, z);
        if (platz < 0) return null;
        List<Raster.Raum> raeume = RASTER.raeume();
        for (int i = 0, n = raeume.size(); i < n; i++) {
            Raster.Raum raum = raeume.get(i);
            if (raum.plaetze().contains(platz)) return raum.daten().istUnbekannt() ? null : raum.daten().name();
        }
        return null;
    }

    /**
     * The slots of the room in which this world position lies (for the room rule of the star mobs), or null if the room is not known: not in the
     * dungeon, in the boss room, outside the grid or not yet recognized by the scan. The computation uses the remembered rooms of the grid.
     */
    public static java.util.List<Integer> raumPlaetzeAn(double x, double z) {
        if (!imDungeon || imBoss) return null;
        int platz = SecretsLeiste.platz(x, z);
        if (platz < 0) return null;
        List<Raster.Raum> raeume = RASTER.raeume();
        for (int i = 0, n = raeume.size(); i < n; i++) {
            List<Integer> plaetze = raeume.get(i).plaetze();
            if (plaetze.contains(platz)) return plaetze;
        }
        return null;
    }

    /** Where the grid begins in Hypixel's map (pixels), or null as long as the map in hotbar slot 9 could not be read yet */
    public static KartenLeser.Kalibrierung kalibrierung() {
        return kalibrierung;
    }

    /**
     * The position of the NoammAddons map, or null if it is not there or there is no map in its config. With sync, its values are
     * in the own fields (the same numbers as in its HUD editor, in its reference resolution).
     */
    public static NoammLage.Lage noamm() {
        if (abgeglichen) {
            ModConfig.FunnyMapCategory c = ModConfig.INSTANCE.ikohS.dungeon.funnyMap;
            // Same numbers: same object (the map asks every frame, a new object is only needed on a change)
            NoammLage.Lage l = abgeglicheneLage;
            if (l == null || l.x() != c.x || l.y() != c.y || l.scale() != c.scale || l.extraInfo() != c.extraLine) {
                l = new NoammLage.Lage(c.x, c.y, c.scale, c.extraLine);
                abgeglicheneLage = l;
            }
            return l;
        }
        return noamm;
    }

    private static NoammLage.Lage abgeglicheneLage;

    // ------------------------------------------------------------------ Sync with Noamm (both directions)

    /** Did the sync with the running NoammAddons run (not just the reading of its file)? */
    private static volatile boolean abgeglichen;
    private static KartenAbgleich.Stand letzterNoamm;
    private static KartenAbgleich.Stand letzterEigener;
    private static int abgleichTicks;

    private static KartenAbgleich.Stand eigenerStand(ModConfig.FunnyMapCategory c) {
        return new KartenAbgleich.Stand(KartenEinstellungen.ausFeldern(c), c.x, c.y, c.scale);
    }

    /**
     * Once per second: the map settings of Noamm and those of the Funny Map are synced. This always applies wherever they can be changed, also
     * outside a dungeon and with the map switched off. Without the bridge to its display it stays with reading its file (only in
     * a dungeon with the map switched on).
     */
    private static void abgleichTakt() {
        ModConfig.FunnyMapCategory c = ModConfig.INSTANCE.ikohS.dungeon.funnyMap;
        if (!c.followNoamm) {
            letzterNoamm = null;
            letzterEigener = null;
            abgeglichen = false;
            return;
        }
        KartenAbgleich.Stand noammJetzt = NoammBruecke.verfuegbar() ? NoammBruecke.lesen() : null;
        if (noammJetzt == null) {
            abgeglichen = false;
            if (FeatureGate.funnyMap()) noammPruefen();
            return;
        }
        KartenAbgleich.Stand eigenerJetzt = eigenerStand(c);
        switch (KartenAbgleich.entscheide(letzterNoamm, letzterEigener, noammJetzt, eigenerJetzt)) {
            case NOAMM_NACH_UNS -> {
                boolean geaendert = noammJetzt.einstellungen().inFelder(c);
                if (Math.abs(c.x - noammJetzt.x()) > 0.01f || Math.abs(c.y - noammJetzt.y()) > 0.01f || Math.abs(c.scale - noammJetzt.scale()) > 0.001f) {
                    c.x = noammJetzt.x();
                    c.y = noammJetzt.y();
                    c.scale = noammJetzt.scale();
                    geaendert = true;
                }
                letzterNoamm = noammJetzt;
                letzterEigener = eigenerStand(c);
                if (geaendert) {
                    ModConfig.INSTANCE.saveNow();
                    ShokiMod.LOGGER.info("[FunnyMap] map settings taken over from NoammAddons");
                }
            }
            case UNS_NACH_NOAMM -> {
                if (NoammBruecke.schreiben(eigenerJetzt)) {
                    KartenAbgleich.Stand nachher = NoammBruecke.lesen();
                    letzterNoamm = nachher != null ? nachher : noammJetzt;
                    letzterEigener = eigenerJetzt;
                    ShokiMod.LOGGER.info("[FunnyMap] map settings handed over to NoammAddons");
                }
            }
            default -> {
            }
        }
        abgeglichen = true;
    }

    // ------------------------------------------------------------------ Secrets per room

    /** How many secrets per room have already been found: the key is the smallest slot of the room; only increasing values count */
    private static final java.util.concurrent.ConcurrentHashMap<Integer, Integer> gefunden = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The action bar in the dungeon names the secrets of the room you are standing in ("0/1 Secrets"). The count is attributed to the room
     * whose grid slot lies at the player's position, and stays when you move on.
     */
    public static void onActionBar(String leiste) {
        if (!imDungeon || imBoss) return;
        SecretsLeiste.Stand stand = SecretsLeiste.lesen(leiste);
        if (stand == null) return;
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        int platz = SecretsLeiste.platz(client.player.getX(), client.player.getZ());
        if (platz < 0) return;
        for (Raster.Raum raum : RASTER.raeume()) {
            if (raum.plaetze().contains(platz)) {
                gefunden.merge(raum.plaetze().get(0), stand.gefunden(), Math::max);
                return;
            }
        }
    }

    /** How many secrets of this room have already been found, or -1 if you have never stood in it */
    public static int gefundenIn(Raster.Raum raum) {
        Integer g = gefunden.get(raum.plaetze().get(0));
        return g == null ? -1 : g;
    }

    // ------------------------------------------------------------------ Tick

    private static void zuruecksetzen() {
        Mitspieler.zuruecksetzen();
        NoammLage.gemerktesVergessen();
        gefunden.clear();
        RASTER.leeren();
        scanner = new WeltScanner(RaumTabelle.standard(), RASTER);
        kalibrierung = null;
        imBoss = false;
        stockwerk = null;
        zuletztGeloggt = "";
    }

    private static void tick(Minecraft client) {
        // The sync with Noamm only runs with the map switched on (off by default: then the Funny Map does nothing), but also outside
        // SkyBlock and outside a dungeon, where its settings can be changed
        if (client != null && client.level != null && FeatureGate.funnyMap() && ++abgleichTicks >= 20) {
            abgleichTicks = 0;
            try {
                abgleichTakt();
            } catch (RuntimeException e) {
                ShokiMod.LOGGER.warn("[FunnyMap] syncing with NoammAddons failed: {}", e.toString());
            }
        }
        if (!FeatureGate.roomScan()) {
            imDungeon = false;
            return;
        }
        if (client == null || client.level == null || client.player == null || !GameState.Server.isSkyblock()) {
            imDungeon = false;
            return;
        }
        // A new world (new run, different island) starts from scratch
        if (client.level != letzteWelt) {
            letzteWelt = client.level;
            zuruecksetzen();
        }
        ticks++;
        if (ticks % 10 == 0) pruefeDungeon(client);
        if (!imDungeon) return;

        double x = client.player.getX();
        double z = client.player.getZ();
        imBoss = x < BOSS_GRENZE_MIN || x > BOSS_GRENZE_MAX || z < BOSS_GRENZE_MIN || z > BOSS_GRENZE_MAX;

        if (ticks % 5 == 0) arbeiten(client);
    }

    /** Read the position of the Noamm map again if its config has been written since the last time; one line into the log if the position changes */
    private static void noammPruefen() {
        java.nio.file.Path ordner = FabricLoader.getInstance().getConfigDir();
        long stand = NoammLage.aenderungGemerkt(ordner);
        if (stand == noammStand) return;
        noammStand = stand;
        NoammLage.Lage neu = NoammLage.lesen(ordner);
        if (!java.util.Objects.equals(neu, noamm)) {
            ShokiMod.LOGGER.info("[FunnyMap] NoammAddons' map place: {}", neu == null
                    ? "not found (no NoammAddons config with a 'Dungeon Map' entry) - the place of this map counts" : neu);
        }
        noamm = neu;
        // Its map settings (colors, texts, players ...) also apply, as they currently are on its side
        KartenEinstellungen einst = NoammLage.einstellungenLesen(ordner);
        noammEinst = einst;
        ShokiMod.LOGGER.info("[FunnyMap] NoammAddons' map settings: {}", einst == null ? "not found - the settings of this map count" : "taken over");
    }

    private static void pruefeDungeon(Minecraft client) {
        List<String> seite = ScoreboardUtils.getSidebarLines(client);
        boolean war = imDungeon;
        imDungeon = HidePlayers.detectDungeon(TabListScanner.lastLines(), seite);
        if (!imDungeon) {
            if (war) zuruecksetzen();
            return;
        }
        for (String zeile : seite) {
            Integer f = Stockwerk.aus(ScoreboardUtils.stripColor(zeile));
            if (f != null) {
                stockwerk = f;
                break;
            }
        }
    }

    private static int letzteFragen;
    private static int letzterStand;

    private static void arbeiten(Minecraft client) {
        // The Dungeon log counts how often the scan runs and queries and how often the grid changes, and measures the work (without log: none of this)
        long messung = DungeonLog.beginn();
        ClientWelt welt = new ClientWelt(client.level);
        boolean neu = scanner.durchgang(welt) > 0;
        scanner.tuerenPruefen(welt);
        boolean gelesen = KARTENTAKT.lesen(PaketBus.ausgeschaltet());
        if (gelesen) karteLesen(client);
        if (neu || gelesen || ticks % 100 == 0) protokollieren();
        if (DungeonLog.aktiv()) {
            DungeonLog.zaehlen(DungeonLog.Zaehler.SCAN_DURCHGAENGE);
            DungeonLog.zaehlen(DungeonLog.Zaehler.SCAN_WELTFRAGEN, scanner.weltFragen() - letzteFragen);
            DungeonLog.zaehlen(DungeonLog.Zaehler.RASTER_AENDERUNGEN, RASTER.stand() - letzterStand);
        }
        letzteFragen = scanner.weltFragen();
        letzterStand = RASTER.stand();
        DungeonLog.ende(DungeonLog.Zeit.KARTE_ARBEITEN, messung);
    }

    /** The state of the Hypixel map goes into the grid as soon as the map is in hotbar slot 9 and can be calibrated */
    private static void karteLesen(Minecraft client) {
        DungeonLog.zaehlen(DungeonLog.Zaehler.KARTE_GELESEN);
        ItemStack karte = client.player.getInventory().getItem(8);
        MapId id = karte.get(DataComponents.MAP_ID);
        if (id == null) return;
        MapItemSavedData daten = client.level.getMapData(id);
        if (daten == null) return;
        if (kalibrierung == null) kalibrierung = KartenLeser.kalibriere(daten.colors, stockwerk);
        if (kalibrierung == null) return;
        RASTER.vonKarte(KartenLeser.lesen(daten.colors, kalibrierung));
        mitspielerLesen(client, daten);
    }

    /**
     * The teammates, also the far away ones: Hypixel puts all of them into the map as markers. The tab list says who is in the dungeon and who is dead; the
     * marker "player-N" belongs to the N-th living teammate (see {@link Mitspieler}). Reading only happens when the map has been read.
     */
    private static void mitspielerLesen(Minecraft client, MapItemSavedData daten) {
        Mitspieler.tabLesen(TabListScanner.lastLines(), client.getUser() == null ? null : client.getUser().getName());
        Map<String, Mitspieler.Marke> marken = new LinkedHashMap<>();
        for (Map.Entry<String, MapDecoration> e : daten.decorations.entrySet()) {
            MapDecoration d = e.getValue();
            boolean rahmen = d.type().value() == MapDecorationTypes.FRAME.value();
            marken.put(e.getKey(), new Mitspieler.Marke(rahmen, d.x(), d.y(), d.rot()));
        }
        Mitspieler.markenLesen(marken, kalibrierung, System.nanoTime());
    }

    /**
     * One line into the log when the state changes: how many rooms are recognized and which hashes the table does not know. This way
     * you can see after a run whether and which rooms are missing from the table.
     */
    private static void protokollieren() {
        int[] z = RASTER.zaehleRaeume();
        String stand = (stockwerk == null ? "?" : stockwerk) + "|" + z[0] + "|" + z[1] + "|" + scanner.alleChunksGeladen() + "|"
                + scanner.unbekannteKerne();
        if (stand.equals(zuletztGeloggt)) return;
        zuletztGeloggt = stand;
        ShokiMod.LOGGER.info("[FunnyMap] floor {}: {} rooms recognised, {} only on the map, all chunks loaded: {}, hashes the table does not know (grid place -> hash): {}",
                stockwerk == null ? "?" : stockwerk, z[0], z[1], scanner.alleChunksGeladen(), scanner.unbekannteKerne());
        // The same line into the Dungeon log (only during a run): so it records which rooms are missing from the table
        if (DungeonLog.aktiv()) {
            DungeonLog.ereignis("rooms: floor " + (stockwerk == null ? "?" : stockwerk) + ", " + z[0] + " recognised, " + z[1]
                    + " only on the map, all chunks loaded: " + scanner.alleChunksGeladen() + ", unknown hashes (grid place -> hash): " + scanner.unbekannteKerne());
        }
    }
}
