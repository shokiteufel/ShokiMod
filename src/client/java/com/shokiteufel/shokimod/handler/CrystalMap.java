package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.chat.LegacyChat;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.CrystalMapCategory;
import com.shokiteufel.shokimod.data.ModConstants;
import com.shokiteufel.shokimod.util.CrystalPlaces;
import com.shokiteufel.shokimod.util.CrystalPlaces.Place;
import com.shokiteufel.shokimod.util.ScoreboardUtils;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Mining > Map: die Orte der Crystal Hollows, die man gefunden hat - Zustand, Erkennung und Befehle.
 *
 * <p>Wunsch des Users (30.11.): eine Karte der Crystal Hollows unter Mining > Map, dazu "Mark your own founds" und "Get Structure Coordinates from Chat", mit denselben Farben wie
 * in Skyblocker. Die Idee und die Wege sind die von Skyblockers {@code CrystalsLocationsManager} (LGPL-3.0, am 30.11.2026 gelesen): Die Zone in der Seitenleiste ist ein Fund, eine
 * Chatzeile eines NPCs oder eines Kristalls bestaetigt ihn und setzt ihn auf die eigene Stelle, und ein Ort, der schon dasteht, wird nicht mehr verschoben. Die Umsetzung ist eigenes
 * Java. Anders als dort geht nichts an einen Server: Die Orte stehen nur hier, bis man die Lobby wechselt (jede Lobby hat ihre eigenen).
 *
 * <p>Die Orte liegen in einer Tabelle je Ort; was die Bilder und Beschriftungen jedes Bild brauchen ({@link #snapshot}), liegt fertig in einem Feld und wird nur bei einer
 * Aenderung neu gebaut. Die Beschriftung mit der Entfernung wird alle halbe Sekunde neu geschrieben, nicht in jedem Bild.
 */
public final class CrystalMap {

    /** Alle 2 Sekunden: steht in der Seitenleiste ein Ort? */
    static final int ZONE_TICKS = 40;
    /** Alle halbe Sekunde: die Entfernung in den Beschriftungen */
    static final int LABEL_TICKS = 10;
    /** Ein "Unknown" naeher als so viele Bloecke an einem benannten Ort ist derselbe Ort und faellt weg */
    static final double UNKNOWN_NEAR = 50.0;
    /** Zwischen zwei Zeilen im Party-Chat vergehen so viele Ticks (1,5 Sekunden): Hypixel bremst, wer zu schnell schreibt */
    static final int SHARE_GAP_TICKS = 30;

    /** Ein gefundener Ort. Position, Farbe und Block liegen fertig, die Beschriftung wird alle halbe Sekunde erneuert */
    public static final class Found {
        public final Place place;
        public final int x;
        public final int y;
        public final int z;
        public final BlockPos pos;
        /** Die Farbe mit Deckkraft */
        public final int argb;
        /** Durch eine Chatzeile bestaetigt (dann steht er auf der Stelle, an der man war) */
        public final boolean verified;
        private String label;

        Found(Place place, int x, int y, int z, boolean verified) {
            this.place = place;
            this.x = x;
            this.y = y;
            this.z = z;
            this.pos = new BlockPos(x, y, z);
            this.argb = 0xFF000000 | place.rgb;
            this.verified = verified;
            this.label = place.label;
        }

        /** Der Text in der Welt: der Name, dahinter die Entfernung */
        public String label() {
            return label;
        }
    }

    private static final Map<Place, Found> FOUND = new EnumMap<>(Place.class);
    /** Die Orte als Feld, fertig fuer jeden, der in jedem Bild liest; neu gebaut bei jeder Aenderung */
    private static Found[] snapshot = new Found[0];
    private static String lobby = "";
    private static int ticks = 0;
    /** Die Zeilen, die noch in den Party-Chat gehen sollen */
    private static final ArrayDeque<String> OUTBOX = new ArrayDeque<>();
    /** Ticks seit der letzten Zeile im Party-Chat, bis {@link #SHARE_GAP_TICKS}; zaehlt immer, auch bei leerer Schlange - so gilt der Abstand auch zwischen zwei Befehlen */
    private static int sendWait = SHARE_GAP_TICKS;

    private CrystalMap() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(CrystalMap::tick);
    }

    private static CrystalMapCategory cfg() {
        return ModConfig.INSTANCE.mining.map;
    }

    /** Steht man in den Crystal Hollows? */
    public static boolean inHollows() {
        return GameState.Server.isSkyblock() && ModConstants.MAP_CRYSTAL_HOLLOWS.equals(GameState.Server.map);
    }

    /** Die gefundenen Orte als Feld - nicht veraendern. Gebaut bei jeder Aenderung, nicht bei jedem Aufruf */
    public static Found[] snapshot() {
        return snapshot;
    }

    /** Sollen die Namen in der Welt stehen? Nur in den Crystal Hollows und nur, wenn es etwas anzuschreiben gibt */
    public static boolean worldNames() {
        return snapshot.length > 0 && cfg().worldNames && inHollows();
    }

    // ------------------------------------------------------------------ Tick

    private static void tick(Minecraft client) {
        onLobby(GameState.Server.id);
        String next = pollShare();
        if (next != null && client.getConnection() != null) client.getConnection().sendCommand("pc " + next);
        if (client.player == null || !inHollows()) return;
        ticks++;
        if (snapshot.length > 0 && ticks % LABEL_TICKS == 0) {
            refreshLabels(client.player.getX(), client.player.getY(), client.player.getZ());
        }
        if (ticks % ZONE_TICKS == 0 && cfg().markOwnFinds) {
            Place zone = zoneOf(ScoreboardUtils.getSidebarLines(client));
            if (zone != null) markZone(zone, client.player.getBlockX(), client.player.getBlockY(), client.player.getBlockZ());
        }
    }

    /**
     * Die Lobby, in der man jetzt ist: Jede Lobby hat ihre eigenen Orte, ein Wechsel (auch zu einer unbekannten Kennung) vergisst, was gefunden war.
     *
     * @return ob dabei etwas vergessen wurde
     */
    static boolean onLobby(String id) {
        String now = id == null ? "" : id;
        if (now.equals(lobby)) return false;
        lobby = now;
        // Was noch in den Party-Chat sollte, gehoerte zur alten Lobby
        OUTBOX.clear();
        if (FOUND.isEmpty()) return false;
        clear();
        return true;
    }

    /** Der Ort, dessen Namen die Zeile mit dem Ortszeichen in der Seitenleiste nennt; null, wenn keiner (oder ein Ort, den die Karte nicht kennt) */
    static Place zoneOf(List<String> sidebarLines) {
        for (String raw : sidebarLines) {
            String line = ScoreboardUtils.stripColor(raw);
            if (!SoundMute.hasZoneSymbol(line)) continue;
            return CrystalPlaces.placeOfZone(line);
        }
        return null;
    }

    /** Ein Ort, in dessen Zone man steht: gemerkt auf der eigenen Stelle, aber nur, wenn er noch fehlt - sonst wuerde ein gemerkter Ort wandern. @return ob er neu war */
    static boolean markZone(Place zone, int x, int y, int z) {
        if (FOUND.containsKey(zone)) return false;
        add(zone, x, y, z, false);
        return true;
    }

    // ------------------------------------------------------------------ Chat

    /**
     * Eine Chatzeile (ohne Farbcodes) - vom NetworkHandler. Mit "Mark your own founds": Sagt sie, dass man bei einem Ort ist, wird er auf die eigene Stelle gesetzt. Mit "Get Structure
     * Coordinates from Chat": Nennt sie Koordinaten in den Crystal Hollows, wird der Ort gemerkt oder ein Menue gezeigt.
     */
    public static void onChatMessage(String plain) {
        if (plain == null || !inHollows()) return;
        CrystalMapCategory c = cfg();
        if (!c.markOwnFinds && !c.fromChat) return;
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        if (c.markOwnFinds) verifyFromLine(plain, client.player.getBlockX(), client.player.getBlockY(), client.player.getBlockZ());
        if (c.fromChat) fromChat(plain);
    }

    /** Was eine Chatzeile mit Koordinaten bewirkt hat */
    enum ChatOutcome {
        /** Keine Koordinaten in den Crystal Hollows, nicht von einem Spieler, oder der genannte Ort ist schon gemerkt */
        NOTHING,
        /** Die Nachricht nannte den Ort: er ist gemerkt */
        ADDED,
        /** Die Nachricht nannte nur Zahlen: eine Zeile mit Knoepfen fragt, was es ist */
        MENU
    }

    /**
     * Koordinaten aus dem Chat. Nennt die Nachricht den Ort, wird er gleich gemerkt - aber nur, wenn er noch fehlt: ein gemerkter Ort wandert nie, damit er nicht durch eine
     * spaetere Nachricht verschoben wird. Nennt sie nur Zahlen, erscheint eine Zeile "Mark (x y z) as: [Ort] [Ort] ..." mit einem Knopf je Ort, der noch fehlt (wie in Skyblocker, auch
     * mit "Unknown"); fehlt keiner mehr, bleibt es still.
     */
    static ChatOutcome fromChat(String plain) {
        CrystalPlaces.ChatRead read = CrystalPlaces.readChat(plain);
        if (read == null) return ChatOutcome.NOTHING;
        int x = read.coords().x();
        int y = read.coords().y();
        int z = read.coords().z();
        Place place = read.place();
        if (place != null) {
            if (FOUND.containsKey(place)) return ChatOutcome.NOTHING;
            add(place, x, y, z, false);
            say(prefix().append(LegacyChat.of("§7Marked ")).append(Component.literal(place.label).withColor(place.rgb))
                    .append(LegacyChat.of("§7 at " + x + " " + y + " " + z + " (from chat).")));
            return ChatOutcome.ADDED;
        }
        List<Place> open = missing(true);
        if (open.isEmpty()) return ChatOutcome.NOTHING;
        say(menu("§7Mark (" + x + " " + y + " " + z + ") as: ", open, p -> addCommand(x, y, z, p), "Mark as"));
        return ChatOutcome.MENU;
    }

    /**
     * Eine Zeile, die einen Ort belegt (ein NPC spricht, ein Kristall wird gemeldet): Der Ort steht von da an auf der eigenen Stelle - genauer, als wenn nur die Zone gelesen
     * wurde. Ein Ort, der schon so bestaetigt ist, bleibt, wo er ist. @return ob sich etwas geaendert hat
     */
    static boolean verifyFromLine(String plain, int x, int y, int z) {
        for (Place place : Place.values()) {
            if (!CrystalPlaces.linkedLine(place, plain)) continue;
            Found existing = FOUND.get(place);
            if (existing != null && existing.verified) return false;
            add(place, x, y, z, true);
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ Zustand

    /** Einen Ort setzen (oder ersetzen). Ein benannter Ort nimmt ein "Unknown" in seiner Naehe mit: Es war derselbe */
    static void add(Place place, int x, int y, int z, boolean verified) {
        FOUND.put(place, new Found(place, x, y, z, verified));
        if (place.real()) removeUnknownNear(x, y, z);
        changed();
    }

    private static void removeUnknownNear(int x, int y, int z) {
        Found unknown = FOUND.get(Place.UNKNOWN);
        if (unknown == null) return;
        double dx = unknown.x - x;
        double dy = unknown.y - y;
        double dz = unknown.z - z;
        if (Math.sqrt(dx * dx + dy * dy + dz * dz) < UNKNOWN_NEAR) FOUND.remove(Place.UNKNOWN);
    }

    /** Einen Ort vergessen. @return ob er da war */
    static boolean remove(Place place) {
        boolean had = FOUND.remove(place) != null;
        if (had) changed();
        return had;
    }

    /** Alles vergessen */
    static void clear() {
        FOUND.clear();
        changed();
    }

    private static void changed() {
        snapshot = FOUND.values().toArray(new Found[0]);
    }

    /** Die Beschriftungen neu schreiben: der Name und die Entfernung zur eigenen Stelle in Bloecken */
    static void refreshLabels(double px, double py, double pz) {
        for (Found found : snapshot) {
            double dx = found.x + 0.5 - px;
            double dy = found.y - py;
            double dz = found.z + 0.5 - pz;
            found.label = found.place.label + " (" + (int) Math.sqrt(dx * dx + dy * dy + dz * dz) + "m)";
        }
    }

    /** Die Orte, die noch fehlen, in der Reihenfolge der Liste */
    static List<Place> missing(boolean withUnknown) {
        List<Place> out = new ArrayList<>();
        for (Place place : Place.values()) {
            if (!withUnknown && !place.real()) continue;
            if (!FOUND.containsKey(place)) out.add(place);
        }
        return out;
    }

    /** Die gefundenen Orte in der Reihenfolge der Liste */
    static List<Place> found() {
        return new ArrayList<>(FOUND.keySet());
    }

    // ------------------------------------------------------------------ Teilen

    /**
     * Die Zeilen fuer den Party-Chat: eine je gemerktem Ort, kurz und so, dass eine Mod den Namen und die Zahlen wieder herauslesen kann ("Jungle Temple: 500, 70, 400") - die Mod liest
     * sie mit "Get Structure Coordinates from Chat", Skyblocker erkennt sie auch. In der Reihenfolge der Liste, ohne "Unknown" (ein Ort ohne Namen sagt niemandem etwas).
     *
     * @param only nur dieser Ort; null: alle
     */
    static List<String> shareLines(Place only) {
        List<String> out = new ArrayList<>();
        for (Found found : snapshot) {
            if (!found.place.real()) continue;
            if (only != null && found.place != only) continue;
            out.add(CrystalPlaces.shareText(found.place, found.x, found.y, found.z));
        }
        return out;
    }

    /** Zeilen in die Warteschlange zum Party-Chat legen. Sie gehen im Takt von {@link #SHARE_GAP_TICKS} Ticks hinaus, auch nach einem frueheren Befehl. @return wie viele es sind */
    static int enqueue(List<String> lines) {
        OUTBOX.addAll(lines);
        return lines.size();
    }

    /**
     * Jeden Tick: ist die naechste Zeile an der Reihe? Dann steht sie hier; sonst null. Zwischen zwei Zeilen liegen {@link #SHARE_GAP_TICKS} Ticks, und die Uhr laeuft auch, wenn nichts
     * wartet: Wer den Befehl kurz nach einem frueheren noch einmal tippt, bekommt keine Zeile ohne Abstand hinterher.
     */
    static String pollShare() {
        if (sendWait < SHARE_GAP_TICKS) {
            sendWait++;
            return null;
        }
        if (OUTBOX.isEmpty()) return null;
        sendWait = 0;
        return OUTBOX.poll();
    }

    /** Die Namen der gemerkten Orte, ohne "Unknown" - als Vorschlaege fuer {@code /shoki sharechwaypoints <Ort>} */
    public static List<String> foundLabels() {
        List<String> out = new ArrayList<>();
        for (Found found : snapshot) if (found.place.real()) out.add(found.place.label);
        return out;
    }

    /**
     * {@code /shoki sharechwaypoints [Ort]}: die gemerkten Orte in den Party-Chat, einer je Zeile mit 1,5 Sekunden Abstand (zu schnell, und Hypixel bremst). Ohne Namen alle, mit
     * Namen nur dieser.
     */
    public static void commandShare(String name) {
        Place only = null;
        if (name != null && !name.isBlank()) {
            only = CrystalPlaces.byLabel(name);
            if (only == null) {
                sayLegacy("§cNo place called '" + name + "'.");
                return;
            }
        }
        List<String> lines = shareLines(only);
        if (lines.isEmpty()) {
            sayLegacy(only == null ? "§cNothing is marked yet." : "§cThat place is not marked.");
            return;
        }
        int n = enqueue(lines);
        sayLegacy("§7Sending " + n + (n == 1 ? " place" : " places") + " to your party chat.");
    }

    /** Nur fuer Tests: den Zustand vergessen, die Lobby eingeschlossen */
    static void forgetForTests() {
        OUTBOX.clear();
        sendWait = SHARE_GAP_TICKS;
        FOUND.clear();
        snapshot = new Found[0];
        lobby = "";
        ticks = 0;
    }

    // ------------------------------------------------------------------ Befehle und Menues

    private static MutableComponent prefix() {
        return LegacyChat.of("§3[ShokiMod] ");
    }

    private static void say(Component component) {
        Minecraft client = Minecraft.getInstance();
        if (client != null && client.player != null) client.player.sendSystemMessage(component);
    }

    private static void sayLegacy(String legacy) {
        say(prefix().append(LegacyChat.of(legacy)));
    }

    /**
     * Eine Chatzeile mit einem Knopf je Ort: der Name in der Farbe des Ortes in eckigen Klammern, ein Klick fuehrt den Befehl aus, den {@code command} fuer den Ort nennt. Wie die Zeile in
     * Skyblocker ("Mark (x y z) as: [Jungle Temple] [Mines of Divan] ...").
     *
     * @param intro Text vor den Knoepfen, mit Farbcodes
     * @param hover der Text, der beim Zeigen auf einen Knopf erscheint
     */
    static MutableComponent menu(String intro, List<Place> places, Function<Place, String> command, String hover) {
        MutableComponent out = prefix().append(LegacyChat.of(intro));
        boolean first = true;
        for (Place place : places) {
            if (!first) out.append(Component.literal(" "));
            first = false;
            String run = command.apply(place);
            out.append(Component.literal("[" + place.label + "]").withColor(place.rgb).withStyle(style -> style
                    .withClickEvent(new ClickEvent.RunCommand(run))
                    .withHoverEvent(new HoverEvent.ShowText(Component.literal(hover).withColor(place.rgb)))));
        }
        return out;
    }

    /** Der Befehl, den ein Knopf "als diesen Ort markieren" ausfuehrt */
    static String addCommand(int x, int y, int z, Place place) {
        return "/shoki chwaypoint add " + x + " " + y + " " + z + " " + place.label;
    }

    /** Der Befehl, den ein Knopf "diesen Ort entfernen" ausfuehrt */
    static String removeCommand(Place place) {
        return "/shoki chwaypoint remove " + place.label;
    }

    /** {@code /shoki chwaypoint add}: ein Menue, als was die eigene Stelle gemerkt werden soll */
    public static void commandAddHere() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        if (!inHollows()) {
            sayLegacy("§cYou are not in the Crystal Hollows.");
            return;
        }
        int x = client.player.getBlockX();
        int y = client.player.getBlockY();
        int z = client.player.getBlockZ();
        List<Place> open = missing(false);
        if (open.isEmpty()) {
            sayLegacy("§cYou have no more places left to mark.");
            return;
        }
        say(menu("§7Mark here (" + x + " " + y + " " + z + ") as: ", open, place -> addCommand(x, y, z, place), "Mark here"));
    }

    /** {@code /shoki chwaypoint add <x> <y> <z> <Ort>}: den Ort an diese Stelle setzen (auch ein Klick auf einen Knopf der Menues kommt hierher) */
    public static void commandAdd(int x, int y, int z, String name) {
        Place place = CrystalPlaces.byLabel(name);
        if (place == null) {
            sayLegacy("§cNo place called '" + name + "'.");
            return;
        }
        if (!CrystalPlaces.inHollows(x, y, z)) {
            sayLegacy("§cThose coordinates are not in the Crystal Hollows.");
            return;
        }
        add(place, x, y, z, false);
        say(prefix().append(LegacyChat.of("§7Marked ")).append(Component.literal(place.label).withColor(place.rgb))
                .append(LegacyChat.of("§7 at " + x + " " + y + " " + z + ".")));
    }

    /** {@code /shoki chwaypoint remove}: ein Menue mit den Orten, die man gemerkt hat */
    public static void commandRemoveMenu() {
        List<Place> have = found();
        if (have.isEmpty()) {
            sayLegacy("§cNothing is marked yet.");
            return;
        }
        say(menu("§7Remove: ", have, CrystalMap::removeCommand, "Remove this place"));
    }

    /** {@code /shoki chwaypoint remove <Ort>} */
    public static void commandRemove(String name) {
        Place place = CrystalPlaces.byLabel(name);
        if (place == null || !remove(place)) {
            sayLegacy("§cThat place is not marked.");
            return;
        }
        say(prefix().append(LegacyChat.of("§7Removed ")).append(Component.literal(place.label).withColor(place.rgb)).append(LegacyChat.of("§7.")));
    }
}
