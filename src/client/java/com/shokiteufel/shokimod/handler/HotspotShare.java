package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.AlertVolume;
import com.shokiteufel.shokimod.util.ScoreboardUtils;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Offers to share a found hotspot with the party or with everyone - with one click.
 *
 * <p>Recreated from Feesh (Apache 2.0, Sleepy-Panda/Feesh, {@code features/chat/HotspotFoundMessage.kt} and
 * {@code utils/HotspotUtils.kt}): Anyone standing with a fishing rod in the hotbar in a world with hotspots gets, as soon
 * as they come within ten blocks of a hotspot, a line "You found +15% Fishing Speed Hotspot." and below it two
 * clickable spots, "[Share to PARTY chat]" and "[Share to ALL chat]". A click sends a line like
 * "x: 123, y: 64, z: -45 | +15% Fishing Speed Hotspot at Torrhus Springs" to the party or - with an identifier
 * behind it, so that Hypixel does not discard it as a duplicate - to everyone.
 *
 * <p>Each hotspot is offered once. The last two are remembered, so that walking back and forth between
 * two nearby hotspots does not make it come up again and again.
 *
 * <p>In addition there is a key (Feesh's "Share hotspot"): it sends the nearest hotspot within ten blocks to the party, as
 * if one had clicked "[Share to PARTY chat]" - without opening the chat. It needs no fishing rod and no
 * previous suggestion; the hotspot that is nearest right now always counts.
 *
 * <p>It is found as in Feesh: an armor stand with the name "HOTSPOT", and the bonus is written on the
 * stand just below it (same X and Z, up to one block lower, same tilt angle). This is a different
 * way from that of the hotspot circles ({@link HotspotTracker}), which looks for the bonus stand - so the suggestion
 * also runs when the circles are off.
 */
public final class HotspotShare {

    /** This is how close one has to be - Feesh's value */
    static final double RANGE = 10.0;
    private static final int SCAN_TICKS = 10;
    /** The worlds with hotspots - Feesh's list */
    private static final Set<String> WORLDS = Set.of("Backwater Bayou", "Spider's Den", "Hub", "Jerry's Workshop",
            "Lotus Atoll", "The Park", "Crimson Isle", "Torrhus Canyon");
    private static final String ID_CHARS = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final Pattern CODE = Pattern.compile("§.");

    /** A found hotspot; the bonus is null if there is no stand below it */
    record Found(UUID id, double x, double y, double z, String perk) {
    }

    private static final List<UUID> foundIds = new ArrayList<>();
    private static UUID lastClosest = null;
    private static Object lastLevel = null;
    private static int ticks = 0;

    /** There is at least this much pause between two sends of the key - it is a shortcut, not rapid fire */
    private static final long KEY_GAP_MILLIS = 400L;
    private static boolean keyWasDown = false;
    private static long lastKeySent = 0L;

    private HotspotShare() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(HotspotShare::tick);
    }

    /** Are there hotspots in this world? */
    static boolean applies(String map) {
        return map != null && WORLDS.contains(map);
    }

    private static void tick(Minecraft client) {
        if (!FeatureGate.hotspotShare()) return;
        // A new world forgets what has already been offered
        if (client.level != lastLevel) {
            lastLevel = client.level;
            foundIds.clear();
            lastClosest = null;
        }
        if (client.player == null || !GameState.Server.isSkyblock()) {
            // The key state keeps being tracked outside as well, so that a held key does not count as a press on entering
            keyWasDown = shareKey() > 0 && ShortcutHandler.isDown(shareKey());
            return;
        }
        boolean keyPressed = pressedNow(client);
        if (!applies(GameState.Server.map)) {
            if (keyPressed) chat(client, "There are no hotspots in this area.");
            return;
        }
        if (keyPressed) shareToParty(client);

        if (!ModConfig.INSTANCE.fishing.hotspot.offerShare || !hasRod(client.player)) return;

        if (++ticks < SCAN_TICKS) return;
        ticks = 0;
        try {
            Found found = findClosest(client);
            if (found != null && due(found.id())) announce(client, found, true);
        } catch (RuntimeException e) {
            ShokiMod.LOGGER.warn("[HotspotShare] scan failed: {}", e.toString());
        }
    }

    // ---- The key ----

    /** The chosen key, a GLFW code; 0 means: none (a mouse button also counts as none here) */
    private static int shareKey() {
        ModConfig.HotspotCategory c = ModConfig.INSTANCE.fishing.hotspot;
        return c.hasShareKey() ? c.shareKey : 0;
    }

    /**
     * The moment the key arrives in the down state: down now, not in the previous tick, and sending is allowed.
     * The key state is carried forward in any case - also with a window open - so that a key still being held
     * does not count as a new press on closing.
     */
    static boolean pressed(boolean down, boolean canFire) {
        boolean fire = down && !keyWasDown && canFire;
        keyWasDown = down;
        return fire;
    }

    /** Was the key pressed in this tick? Only if the game holds the mouse and is in the foreground */
    private static boolean pressedNow(Minecraft client) {
        int key = shareKey();
        if (key <= 0) {
            keyWasDown = false;
            return false;
        }
        boolean canFire = client.mouseHandler.isMouseGrabbed() && client.isWindowActive();
        return pressed(ShortcutHandler.isDown(key), canFire);
    }

    /** For the test: forget the key state */
    static void resetKeyForTest() {
        keyWasDown = false;
        lastKeySent = 0L;
    }

    /** The command that goes to the party: "pchat" and the line, without identifier and without the slash */
    static String partyCommand(Found found, String zone) {
        return "pchat " + shareMessage(found.x(), found.y(), found.z(), found.perk(), zone, false);
    }

    /** Send the nearest hotspot to the party - like a click on "[Share to PARTY chat]" */
    private static void shareToParty(Minecraft client) {
        long time = System.currentTimeMillis();
        if (time - lastKeySent < KEY_GAP_MILLIS) return;
        try {
            Found found = findClosest(client);
            if (found == null) {
                chat(client, "No Hotspot found nearby, move closer to be in " + (int) RANGE + " blocks range!");
                return;
            }
            if (client.getConnection() == null) return;
            lastKeySent = time;
            client.getConnection().sendCommand(partyCommand(found, zone(client)));
        } catch (RuntimeException e) {
            ShokiMod.LOGGER.warn("[HotspotShare] share key failed: {}", e.toString());
        }
    }

    private static void chat(Minecraft client, String text) {
        if (client.player == null) return;
        client.player.sendSystemMessage(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal(text).withStyle(ChatFormatting.WHITE)));
    }

    /** The zone from the sidebar; null in the Backwater Bayou, because it has only one */
    private static String zone(Minecraft client) {
        return "Backwater Bayou".equals(GameState.Server.map)
                ? null
                : SoundMute.zoneOf(ScoreboardUtils.getSidebarLines(client));
    }

    /** A fishing rod in the hotbar - only then is one there to fish and not just passing through */
    private static boolean hasRod(Player player) {
        for (int i = 0; i < 9; i++) {
            if (player.getInventory().getItem(i).is(Items.FISHING_ROD)) return true;
        }
        return false;
    }

    /**
     * Should this hotspot be offered now? Remembers it in the process.
     *
     * As in Feesh: if it is among the last two, no. Otherwise yes - unless it is the one that was the nearest
     * last time.
     */
    static boolean due(UUID id) {
        if (foundIds.contains(id)) return false;
        boolean offer = lastClosest == null || !lastClosest.equals(id);
        if (offer) {
            foundIds.add(0, id);
            if (foundIds.size() > 2) foundIds.remove(foundIds.size() - 1);
        }
        lastClosest = id;
        return offer;
    }

    /** For the test: clear the memory */
    static void resetForTest() {
        foundIds.clear();
        lastClosest = null;
        lastLevel = null;
        ticks = 0;
    }

    // ---- Finding the nearest hotspot ----

    /** A named armor stand, as the search needs it; the bonus text is only fetched when it is needed */
    record Stand(UUID id, double x, double y, double z, float xRot, String name, Supplier<String> formatted) {
    }

    /** The nearest hotspot within ten blocks, including bonus - or null */
    private static Found findClosest(Minecraft client) {
        double limit = RANGE * RANGE;
        List<Stand> near = new ArrayList<>();
        for (Entity entity : client.level.entitiesForRendering()) {
            if (entity instanceof ArmorStand stand && stand.getCustomName() != null
                    && stand.distanceToSqr(client.player) <= limit) {
                Component label = stand.getCustomName();
                near.add(new Stand(stand.getUUID(), stand.getX(), stand.getY(), stand.getZ(), stand.getXRot(),
                        label.getString(), () -> SeaCreatureHp.legacy(label)));
            }
        }
        return pick(near, client.player.getX(), client.player.getY(), client.player.getZ());
    }

    /**
     * Pick out the nearest hotspot and its bonus from the stands nearby.
     *
     * The hotspot is the stand that is called "HOTSPOT". Its bonus is on a stand just below:
     * same X and Z, at most one block lower, same tilt angle - as in Feesh.
     */
    static Found pick(List<Stand> stands, double px, double py, double pz) {
        double limit = RANGE * RANGE;
        Stand hotspot = null;
        double best = Double.MAX_VALUE;
        for (Stand stand : stands) {
            if (!"HOTSPOT".equals(clean(stand.name()))) continue;
            double distance = square(stand.x() - px) + square(stand.y() - py) + square(stand.z() - pz);
            if (distance <= limit && distance < best) {
                best = distance;
                hotspot = stand;
            }
        }
        if (hotspot == null) return null;

        String perk = null;
        for (Stand stand : stands) {
            if (stand == hotspot) continue;
            if (stand.x() == hotspot.x() && stand.z() == hotspot.z() && stand.y() < hotspot.y()
                    && hotspot.y() - stand.y() <= 1.0 && stand.xRot() == hotspot.xRot()) {
                perk = stand.formatted().get();
                break;
            }
        }
        return new Found(hotspot.id(), hotspot.x(), hotspot.y(), hotspot.z(), perk);
    }

    private static double square(double value) {
        return value * value;
    }

    private static String clean(String text) {
        return text == null ? "" : CODE.matcher(text).replaceAll("").trim();
    }

    // ---- The suggestion ----

    /**
     * The line that gets shared: "x: 123, y: 64, z: -45 | +15% Fishing Speed Hotspot at Torrhus Springs".
     *
     * @param perk   the bonus, with or without color codes; null if there is none
     * @param zone   the zone from the sidebar; null leaves out the "at ..."
     * @param withId whether an identifier follows - for the message to everyone, so that Hypixel does not
     *               discard it as a duplicate
     */
    static String shareMessage(double x, double y, double z, String perk, String zone, boolean withId) {
        String location = "x: " + Math.round(x) + ", y: " + Math.round(y) + ", z: " + Math.round(z);
        String perkText = perk == null || clean(perk).isEmpty() ? "" : clean(perk) + " ";
        String zoneText = zone == null || zone.isBlank() ? "" : " at " + zone.trim();
        return location + " | " + perkText + "Hotspot" + zoneText + (withId ? " | " + messageId() : "");
    }

    /** "@" and ten random characters - Hypixel does not let the same line through twice */
    static String messageId() {
        StringBuilder id = new StringBuilder("@");
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < 10; i++) id.append(ID_CHARS.charAt(random.nextInt(ID_CHARS.length())));
        return id.toString();
    }

    /**
     * The two lines in chat.
     *
     * @param live whether the spots are clickable. The test button only shows them: a click on a sample line
     *             should not send anything to the party.
     */
    static List<Component> offer(String perk, String partyMessage, String allMessage, boolean live) {
        MutableComponent found = Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal("You found ").withStyle(ChatFormatting.WHITE));
        if (perk != null && !clean(perk).isEmpty()) {
            found.append(Component.literal(perk + " ").withStyle(ChatFormatting.WHITE));
        }
        found.append(Component.literal("Hotspot").withStyle(ChatFormatting.LIGHT_PURPLE))
                .append(Component.literal(".").withStyle(ChatFormatting.WHITE));

        MutableComponent party = share("PARTY", ChatFormatting.BLUE, "/pchat " + partyMessage, live);
        MutableComponent all = share("ALL", ChatFormatting.YELLOW, "/achat " + allMessage, live);
        MutableComponent choice = Component.empty().append(party)
                .append(Component.literal(" or ").withStyle(ChatFormatting.GRAY))
                .append(all);
        return List.of(found, choice);
    }

    /** "[Share to PARTY chat]" - white and bold, the word in its color; a click runs the command */
    private static MutableComponent share(String where, ChatFormatting colour, String command, boolean live) {
        MutableComponent text = Component.empty()
                .append(Component.literal("[Share to ").withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD))
                .append(Component.literal(where + " ").withStyle(colour, ChatFormatting.BOLD))
                .append(Component.literal("chat]").withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD));
        String hover = live ? "Click to share to " + where + " chat" : "Test - nothing is sent";
        return text.withStyle(style -> live
                ? style.withClickEvent(new ClickEvent.RunCommand(command)).withHoverEvent(new HoverEvent.ShowText(Component.literal(hover)))
                : style.withHoverEvent(new HoverEvent.ShowText(Component.literal(hover))));
    }

    private static void announce(Minecraft client, Found found, boolean live) {
        if (client.player == null) return;
        String zone = zone(client);
        String party = shareMessage(found.x(), found.y(), found.z(), found.perk(), zone, false);
        String all = shareMessage(found.x(), found.y(), found.z(), found.perk(), zone, true);
        for (Component line : offer(found.perk(), party, all, live)) client.player.sendSystemMessage(line);
        if (ModConfig.INSTANCE.fishing.hotspot.shareSound) {
            com.shokiteufel.shokimod.util.ModSound.play(client.player, SoundEvents.EXPERIENCE_ORB_PICKUP, AlertVolume.factor(), 1.0f);
        }
        ShokiMod.LOGGER.info("[HotspotShare] offered {}", party);
    }

    /** The button in the settings: an example at one's own position - not clickable */
    public static void test() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        Found sample = new Found(UUID.randomUUID(), client.player.getX(), client.player.getY(), client.player.getZ(),
                "§b+15% Fishing Speed");
        announce(client, sample, false);
    }
}
