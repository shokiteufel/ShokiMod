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
 * Mining > Map: the places in the Crystal Hollows that have been found - state, detection and commands.
 *
 * <p>Request from the user (30.11.): a map of the Crystal Hollows under Mining > Map, plus "Mark your own founds" and "Get Structure Coordinates from Chat", with the same colours as
 * in Skyblocker. The idea and the approaches are those of Skyblocker's {@code CrystalsLocationsManager} (LGPL-3.0, read on 30.11.2026): the zone in the sidebar is a find, a
 * chat line from an NPC or a crystal confirms it and sets it to your own position, and a place that is already there is no longer moved. The implementation is our own
 * Java. Unlike there, nothing goes to a server: the places exist only here, until you change lobby (every lobby has its own).
 *
 * <p>The places are in a table per place; what the images and labels need every frame ({@link #snapshot}) is ready in a field and is only rebuilt on a
 * change. The label with the distance is rewritten every half second, not in every frame.
 */
public final class CrystalMap {

    /** Every 2 seconds: is there a place in the sidebar? */
    static final int ZONE_TICKS = 40;
    /** Every half second: the distance in the labels */
    static final int LABEL_TICKS = 10;
    /** An "Unknown" closer than this many blocks to a named place is the same place and is dropped */
    static final double UNKNOWN_NEAR = 50.0;
    /** This many ticks (1.5 seconds) pass between two lines in party chat: Hypixel throttles whoever writes too fast */
    static final int SHARE_GAP_TICKS = 30;

    /** A found place. Position, colour and block are ready, the label is renewed every half second */
    public static final class Found {
        public final Place place;
        public final int x;
        public final int y;
        public final int z;
        public final BlockPos pos;
        /** The colour with opacity */
        public final int argb;
        /** Confirmed by a chat line (then it is at the position where you were) */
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

        /** The text in the world: the name, followed by the distance */
        public String label() {
            return label;
        }
    }

    private static final Map<Place, Found> FOUND = new EnumMap<>(Place.class);
    /** The places as an array, ready for anyone reading in every frame; rebuilt on every change */
    private static Found[] snapshot = new Found[0];
    private static String lobby = "";
    private static int ticks = 0;
    /** The lines that still have to go into party chat */
    private static final ArrayDeque<String> OUTBOX = new ArrayDeque<>();
    /** Ticks since the last line in party chat, up to {@link #SHARE_GAP_TICKS}; always counts, even with an empty queue - so the gap also applies between two commands */
    private static int sendWait = SHARE_GAP_TICKS;

    private CrystalMap() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(CrystalMap::tick);
    }

    private static CrystalMapCategory cfg() {
        return ModConfig.INSTANCE.mining.map;
    }

    /** Are you in the Crystal Hollows? */
    public static boolean inHollows() {
        return GameState.Server.isSkyblock() && ModConstants.MAP_CRYSTAL_HOLLOWS.equals(GameState.Server.map);
    }

    /** The found places as an array - do not modify. Built on every change, not on every call */
    public static Found[] snapshot() {
        return snapshot;
    }

    /** Should the names be shown in the world? Only in the Crystal Hollows and only if there is something to label */
    public static boolean worldNames() {
        return snapshot.length > 0 && cfg().worldNames && inHollows();
    }

    // ------------------------------------------------------------------ Tick

    private static void tick(Minecraft client) {
        onLobby(GameState.Server.id);
        String next = pollShare();
        if (next != null) PartyChat.send(client.getConnection(), next);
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
     * The lobby you are in now: every lobby has its own places, a change (also to an unknown ID) forgets what had been found.
     *
     * @return whether something was forgotten in the process
     */
    static boolean onLobby(String id) {
        String now = id == null ? "" : id;
        if (now.equals(lobby)) return false;
        lobby = now;
        // What still had to go into party chat belonged to the old lobby
        OUTBOX.clear();
        if (FOUND.isEmpty()) return false;
        clear();
        return true;
    }

    /** The place whose name is given by the line with the location symbol in the sidebar; null if none (or a place the map does not know) */
    static Place zoneOf(List<String> sidebarLines) {
        for (String raw : sidebarLines) {
            String line = ScoreboardUtils.stripColor(raw);
            if (!SoundMute.hasZoneSymbol(line)) continue;
            return CrystalPlaces.placeOfZone(line);
        }
        return null;
    }

    /** A place in whose zone you are standing: remembered at your own position, but only if it is still missing - otherwise a remembered place would wander. @return whether it was new */
    static boolean markZone(Place zone, int x, int y, int z) {
        if (FOUND.containsKey(zone)) return false;
        add(zone, x, y, z, false);
        return true;
    }

    // ------------------------------------------------------------------ Chat

    /**
     * A chat line (without colour codes) - from the NetworkHandler. With "Mark your own founds": if it says that you are at a place, it is set to your own position. With "Get Structure
     * Coordinates from Chat": if it names coordinates in the Crystal Hollows, the place is remembered or a menu is shown.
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

    /** What a chat line with coordinates has brought about */
    enum ChatOutcome {
        /** No coordinates in the Crystal Hollows, not from a player, or the named place is already remembered */
        NOTHING,
        /** The message named the place: it is remembered */
        ADDED,
        /** The message only named numbers: a line with buttons asks what it is */
        MENU
    }

    /**
     * Coordinates from chat. If the message names the place, it is remembered right away - but only if it is still missing: a remembered place never wanders, so that it is not moved by a
     * later message. If it only names numbers, a line "Mark (x y z) as: [Place] [Place] ..." appears with one button per place that is still missing (as in Skyblocker, also
     * with "Unknown"); if none is missing any more, nothing happens.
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
     * A line that proves a place (an NPC speaks, a crystal is reported): from then on the place is at your own position - more accurate than if only the zone had been
     * read. A place already confirmed this way stays where it is. @return whether something changed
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

    // ------------------------------------------------------------------ State

    /** Set (or replace) a place. A named place takes an "Unknown" near it with it: it was the same one */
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

    /** Forget a place. @return whether it was there */
    static boolean remove(Place place) {
        boolean had = FOUND.remove(place) != null;
        if (had) changed();
        return had;
    }

    /** Forget everything */
    static void clear() {
        FOUND.clear();
        changed();
    }

    private static void changed() {
        snapshot = FOUND.values().toArray(new Found[0]);
    }

    /** Rewrite the labels: the name and the distance to your own position in blocks */
    static void refreshLabels(double px, double py, double pz) {
        for (Found found : snapshot) {
            double dx = found.x + 0.5 - px;
            double dy = found.y - py;
            double dz = found.z + 0.5 - pz;
            found.label = found.place.label + " (" + (int) Math.sqrt(dx * dx + dy * dy + dz * dz) + "m)";
        }
    }

    /** The places still missing, in the order of the list */
    static List<Place> missing(boolean withUnknown) {
        List<Place> out = new ArrayList<>();
        for (Place place : Place.values()) {
            if (!withUnknown && !place.real()) continue;
            if (!FOUND.containsKey(place)) out.add(place);
        }
        return out;
    }

    /** The found places in the order of the list */
    static List<Place> found() {
        return new ArrayList<>(FOUND.keySet());
    }

    // ------------------------------------------------------------------ Sharing

    /**
     * The lines for party chat: one per remembered place, short and such that a mod can read the name and the numbers back out ("Jungle Temple: 500, 70, 400") - the mod reads
     * them with "Get Structure Coordinates from Chat", Skyblocker recognises them too. In the order of the list, without "Unknown" (a place without a name tells nobody anything).
     *
     * @param only only this place; null: all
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

    /** Put lines into the queue for party chat. They go out at intervals of {@link #SHARE_GAP_TICKS} ticks, also after an earlier command. @return how many there are */
    static int enqueue(List<String> lines) {
        OUTBOX.addAll(lines);
        return lines.size();
    }

    /**
     * Every tick: is the next line due? Then it is returned here; otherwise null. {@link #SHARE_GAP_TICKS} ticks lie between two lines, and the clock runs even when nothing
     * is waiting: whoever types the command again shortly after an earlier one does not get a line without a gap right behind it.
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

    /** The names of the remembered places, without "Unknown" - as suggestions for {@code /shoki sharechwaypoints <Ort>} */
    public static List<String> foundLabels() {
        List<String> out = new ArrayList<>();
        for (Found found : snapshot) if (found.place.real()) out.add(found.place.label);
        return out;
    }

    /**
     * {@code /shoki sharechwaypoints [Ort]}: the remembered places into party chat, one per line with a 1.5 second gap (too fast, and Hypixel throttles). Without a name all, with a
     * name only that one.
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

    /** Only for tests: forget the state, including the lobby */
    static void forgetForTests() {
        OUTBOX.clear();
        sendWait = SHARE_GAP_TICKS;
        FOUND.clear();
        snapshot = new Found[0];
        lobby = "";
        ticks = 0;
    }

    // ------------------------------------------------------------------ Commands and menus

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
     * A chat line with one button per place: the name in the colour of the place in square brackets, a click runs the command that {@code command} gives for the place. Like the line in
     * Skyblocker ("Mark (x y z) as: [Jungle Temple] [Mines of Divan] ...").
     *
     * @param intro text before the buttons, with colour codes
     * @param hover the text that appears when hovering over a button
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

    /** The command run by a "mark as this place" button */
    static String addCommand(int x, int y, int z, Place place) {
        return "/shoki chwaypoint add " + x + " " + y + " " + z + " " + place.label;
    }

    /** The command run by a "remove this place" button */
    static String removeCommand(Place place) {
        return "/shoki chwaypoint remove " + place.label;
    }

    /** {@code /shoki chwaypoint add}: a menu asking what your own position should be remembered as */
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

    /** {@code /shoki chwaypoint add <x> <y> <z> <Ort>}: set the place to this position (a click on a button of the menus also ends up here) */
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

    /** {@code /shoki chwaypoint remove}: a menu with the places you have remembered */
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
