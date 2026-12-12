package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.DeployableEndingsCategory;
import com.shokiteufel.shokimod.data.ModConfig.DeployablesCategory;
import com.shokiteufel.shokimod.data.ModConfig.UmberellaCategory;
import com.shokiteufel.shokimod.render.DropBanner;
import com.shokiteufel.shokimod.util.AlertVolume;
import com.shokiteufel.shokimod.util.CustomSoundPlayer;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reports when one of your deployables disappears: Power Orb, Flare, Umberella, lantern, Totem of
 * Corruption or Black Hole.
 *
 * <p>The lines that Hypixel itself writes into the chat are read - "Your Plasmaflux Power Orb
 * despawned." or "Your Umberella despawned." (expired), "Your previous X was removed!" (replaced by a
 * new one) and "Your flare disappeared because you were too far away!" (too far away). They only
 * come for your own deployable. Someone else's orb nearby that expires is not listed there, and you
 * do not have to replace that one either.
 *
 * <p><b>How other mods do it.</b> SkyHanni (Deployable.kt), Riccio's Fishing Utils and SkyCubed
 * read the name of the armor stand above the deployable ("Umberella 298s", "Plasmaflux 28s") and
 * calculate the remaining time themselves. That is good for a remaining-time display, but for "has expired" it is
 * the detour: the stand is only there as long as it is rendered - whoever has walked on loses it,
 * and someone else's deployable within range looks exactly like your own (which is why SkyHanni asks about
 * the distance). The chat line states the moment at which your own deployable actually disappears,
 * and nothing else. Feesh also knows the two lines "previous ... removed" and "too far away"
 * (DeployablesTimer.kt, Apache 2.0); both are texts from Hypixel.
 *
 * <p><b>The warning beforehand.</b> The chat line only comes once the deployable is gone. The warning before that
 * (ten seconds by default) needs the remaining time, and {@link DeployableCountdown} reads that from the
 * stands in the world. If it has warned, the "despawned" line produces no message of its own; it only
 * steps in if there was no warning - the deployable was not within range, or the warning is off (0).
 *
 * <p><b>No alarm on a map change.</b> Whoever changes island leaves behind everything they have
 * placed - and Hypixel writes its lines about it. That is not an expiry. Whether the line comes before or
 * after the change is not known, so both apply: if it comes shortly after a change, it is
 * not reported; and every message waits a few seconds and lapses if the world
 * changes during this time. A change is when the client's world object changes - every island, every
 * lobby, every server switch creates a new one.
 *
 * <p><b>The kinds.</b> Which ones you want to hear about is in the settings. The Umberella is only for
 * Trophy Fishing and therefore has its own tab with its own switch, sound and banner. A name
 * that no kind knows is not reported, but is mentioned once in the log - that way you notice when Hypixel
 * brings out a new deployable.
 *
 * <p><b>Hiding.</b> Hypixel's own lines can be hidden (individually per tab, off). This
 * also works with the alarm switched off, and the message sees the line beforehand.
 */
public final class DeployableReminder {

    /** "Your Plasmaflux Power Orb despawned." - without color codes */
    private static final Pattern DESPAWNED = Pattern.compile("^Your (.+) despawned\\.$");
    private static final Pattern REPLACED = Pattern.compile("^Your previous (.+) was removed!$");
    private static final Pattern FLARE_TOO_FAR = Pattern.compile(
            "^Your flare disappeared because you were too far away!$");
    private static final int UNKNOWN_LIMIT = 50;
    /** For this long after a change of world no message comes */
    static final long QUIET_MILLIS = 10_000L;
    /** For this long a message waits to see whether the world is about to change */
    static final long DELAY_MILLIS = 3_000L;

    /** For this long after an advance warning the "despawned" line of that kind stays silent */
    static final long DEDUPE_MILLIS = 75_000L;
    /** For this long the same kind cannot warn in advance twice (two orbs that run out at the same time) */
    static final long EARLY_COOLDOWN_MILLIS = 15_000L;

    private static final Set<String> unknownLogged = new HashSet<>();
    private static final Map<Kind, Long> warnedAt = new EnumMap<>(Kind.class);
    private static final List<Pending> pending = new ArrayList<>();

    /** The world object from the last tick - a different one means: map change */
    private static Object lastLevel;
    private static long changedAt = 0L;

    /** For the line that runs through twice: once for reporting, once for hiding */
    private static String lastText;
    private static Hit lastHit;

    /** The kinds to choose from. The color is that of the banner */
    public enum Kind {
        POWER_ORB(0xFF55FF),
        FLARE(0xFF5555),
        UMBERELLA(0x5555FF),
        LANTERN(0xFFAA00),
        TOTEM(0xAA00AA),
        BLACK_HOLE(0xAAAAAA);

        final int rgb;

        Kind(int rgb) {
            this.rgb = rgb;
        }
    }

    /** How it disappeared */
    enum Ending {
        /** The time is about to run out - the advance warning, read from the stand */
        SOON,
        /** The time is up */
        RAN_OUT,
        /** A new one was placed */
        REPLACED,
        /** The flare was left behind */
        TOO_FAR
    }

    /**
     * What is reported: which kind, under which name, how it disappears or disappeared, and -
     * for the advance warning - how many seconds are left.
     */
    record Hit(Kind kind, String name, Ending ending, int seconds) {
    }

    /** How it is reported: the switches of the tab that belongs to the message */
    record Style(boolean banner, boolean chatLine, boolean sound, String soundFile, String design) {
    }

    private record Pending(Hit hit, Style style, long fireAt) {
    }

    private DeployableReminder() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(DeployableReminder::tick);
    }

    private static DeployablesCategory cfg() {
        return ModConfig.INSTANCE.deployables;
    }

    // ==========================================
    // Reading lines
    // ==========================================

    /**
     * What the line reports - or null if it has nothing to do with deployables or no kind
     * knows the name.
     */
    static Hit read(String message) {
        String text = message == null ? "" : message.trim();
        if (text.isEmpty()) return null;

        if (FLARE_TOO_FAR.matcher(text).matches()) return new Hit(Kind.FLARE, "Flare", Ending.TOO_FAR, 0);

        Ending ending = Ending.RAN_OUT;
        Matcher m = DESPAWNED.matcher(text);
        if (!m.matches()) {
            m = REPLACED.matcher(text);
            if (!m.matches()) return null;
            ending = Ending.REPLACED;
        }

        String name = m.group(1).trim();
        Kind kind = kindOf(name);
        if (kind == null) {
            if (unknownLogged.size() < UNKNOWN_LIMIT && unknownLogged.add(name)) {
                ShokiMod.LOGGER.info("[Deployables] \"{}\" ({}) - no kind knows that name, so it is not reported", name, ending);
            }
            return null;
        }
        return new Hit(kind, name, ending, 0);
    }

    private static Hit readCached(String message) {
        if (message == null) return null;
        if (!message.equals(lastText)) {
            lastText = message;
            lastHit = read(message);
        }
        return lastHit;
    }

    /** The kind for a name like "Plasmaflux Power Orb", "Glacite Lantern" or "Umberella" */
    static Kind kindOf(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.contains("power orb") || n.contains("radiant") || n.contains("flux")) return Kind.POWER_ORB;
        if (n.contains("flare")) return Kind.FLARE;
        if (n.contains("umberella") || n.contains("umbrella")) return Kind.UMBERELLA;
        if (n.contains("lantern") || n.contains("will-o")) return Kind.LANTERN;
        if (n.contains("totem")) return Kind.TOTEM;
        if (n.contains("black hole")) return Kind.BLACK_HOLE;
        return null;
    }

    // ==========================================
    // Who is reported, and how
    // ==========================================

    /**
     * Do you want to hear about this kind? The Umberella is decided by its own tab, all others by the
     * main switch and the kind's checkbox.
     */
    static boolean kindOn(Kind kind) {
        DeployablesCategory c = cfg();
        return switch (kind) {
            case UMBERELLA -> c.umberellaAlert.alert;
            case POWER_ORB -> c.enabled && c.powerOrbs;
            case FLARE -> c.enabled && c.flares;
            case LANTERN -> c.enabled && c.lanterns;
            case TOTEM -> c.enabled && c.totem;
            case BLACK_HOLE -> c.enabled && c.blackHole;
        };
    }

    static Style mainStyle() {
        DeployablesCategory c = cfg();
        return new Style(c.banner, c.chatLine, c.sound, c.soundFile, c.bannerDesign);
    }

    static Style umberellaStyle() {
        UmberellaCategory u = cfg().umberellaAlert;
        return new Style(u.banner, u.chatLine, u.sound, u.soundFile, u.bannerDesign);
    }

    static Style endingsStyle() {
        DeployableEndingsCategory e = cfg().endings;
        return new Style(e.banner, e.chatLine, e.sound, e.soundFile, e.bannerDesign);
    }

    /** How this line is reported - or null if it gets no message */
    static Style styleFor(Hit hit) {
        if (!kindOn(hit.kind())) return null;

        DeployableEndingsCategory e = cfg().endings;
        return switch (hit.ending()) {
            case SOON, RAN_OUT -> hit.kind() == Kind.UMBERELLA ? umberellaStyle() : mainStyle();
            case REPLACED -> e.replacedAlert ? endingsStyle() : null;
            case TOO_FAR -> e.farAwayAlert ? endingsStyle() : null;
        };
    }

    // ==========================================
    // Chat, map change, tick
    // ==========================================

    /** A chat line, without color codes */
    public static void onChatMessage(String message) {
        onChatMessage(message, System.currentTimeMillis());
    }

    static void onChatMessage(String message, long now) {
        if (!GameState.Server.isSkyblock()) return;

        // The timer box follows Hypixel's lines even when no alarm is on: a replaced or left-behind deployable is no longer there
        if (FeatureGate.deployableHud()) {
            Hit ended = readCached(message);
            if (ended != null) DeployableTimers.ended(ended.kind(), ended.ending(), now);
        }
        if (!FeatureGate.deployables()) return;

        Hit hit = readCached(message);
        if (hit == null) return;
        Style style = styleFor(hit);
        if (style == null) return;

        if (hit.ending() == Ending.RAN_OUT && warnedRecently(hit.kind(), now)) {
            ShokiMod.LOGGER.info("[Deployables] {} ran out - already warned, no second alert", hit.name());
            return;
        }
        if (now - changedAt < QUIET_MILLIS) {
            ShokiMod.LOGGER.info("[Deployables] {} ({}) right after a map change - no alert", hit.name(), hit.ending());
            return;
        }
        pending.add(new Pending(hit, style, now + DELAY_MILLIS));
    }

    /**
     * Should Hypixel's own line disappear? One switch per tab, all off. This also applies with the
     * alarm switched off - whoever only wants to get rid of the red line does not need it.
     */
    public static boolean hides(String message) {
        DeployablesCategory c = cfg();
        if (!c.hideLine && !c.umberellaAlert.hideLine && !c.endings.hideLines) return false;
        if (!GameState.Server.isSkyblock()) return false;

        Hit hit = readCached(message);
        if (hit == null) return false;
        return switch (hit.ending()) {
            case SOON, RAN_OUT -> hit.kind() == Kind.UMBERELLA ? c.umberellaAlert.hideLine : c.hideLine;
            case REPLACED, TOO_FAR -> c.endings.hideLines;
        };
    }

    /** Remembers the change of world and discards what is still waiting */
    static void track(Object level, long now) {
        if (level == lastLevel) return;
        lastLevel = level;
        changedAt = now;
        warnedAt.clear();
        DeployableCountdown.reset();
        if (!pending.isEmpty()) {
            ShokiMod.LOGGER.info("[Deployables] map change - {} waiting alert(s) dropped", pending.size());
            pending.clear();
        }
    }

    /** Delivers the messages whose waiting time is up */
    static void due(long now) {
        if (pending.isEmpty()) return;
        for (Iterator<Pending> it = pending.iterator(); it.hasNext(); ) {
            Pending p = it.next();
            if (now < p.fireAt()) continue;
            it.remove();
            fire(p.hit(), p.style());
        }
    }

    private static void tick(Minecraft client) {
        long now = System.currentTimeMillis();
        track(client.level, now);
        due(now);
        DeployableCountdown.tick(client, now);
    }

    /** The advance warning: read from the stand, comes immediately and needs no waiting time */
    static boolean early(Kind kind, String name, int seconds, long now) {
        Long last = warnedAt.get(kind);
        if (last != null && now - last < EARLY_COOLDOWN_MILLIS) return false;

        Hit hit = new Hit(kind, name, Ending.SOON, seconds);
        Style style = styleFor(hit);
        if (style == null) return false;

        warnedAt.put(kind, now);
        fire(hit, style);
        return true;
    }

    private static boolean warnedRecently(Kind kind, long now) {
        Long last = warnedAt.get(kind);
        return last != null && now - last < DEDUPE_MILLIS;
    }

    /** For the probe: how many messages are currently waiting */
    static int waiting() {
        return pending.size();
    }

    // ==========================================
    // Message
    // ==========================================

    private static void fire(Hit hit, Style style) {
        String headline;
        String where;
        String chatText;
        switch (hit.ending()) {
            case SOON -> {
                headline = "Deployable ending";
                where = hit.seconds() + " s left";
                chatText = " ends in " + hit.seconds() + " s.";
            }
            case REPLACED -> {
                headline = "Deployable replaced";
                where = "a new one took its place";
                chatText = " was replaced by a new one.";
            }
            case TOO_FAR -> {
                headline = "Flare vanished";
                where = "you were too far away";
                chatText = " vanished - you were too far away.";
            }
            default -> {
                headline = "Deployable ran out";
                where = "place a new one";
                chatText = " ran out.";
            }
        }
        if (style.banner()) {
            DropBanner.show(ModConfig.INSTANCE.chat.banner.designOrDefault(style.design()),
                    headline, hit.name(), where, hit.kind().rgb, ItemStack.EMPTY);
        }

        // Chat and sound need a world
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        if (style.chatLine()) {
            client.player.sendSystemMessage(Component.literal("[ShokiMod] ")
                    .withStyle(ChatFormatting.DARK_AQUA)
                    .append(Component.literal(hit.name()).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(chatText).withStyle(ChatFormatting.YELLOW)));
        }
        sound(client, style);
        ShokiMod.LOGGER.info("[Deployables] {} - {}", hit.name(), hit.ending());
    }

    /**
     * The sound: the chosen file, otherwise the built-in pling.
     *
     * If the chosen file is missing (renamed, deleted), it falls back to the pling - a message
     * that stays silent is worse than one with the wrong sound.
     */
    private static void sound(Minecraft client, Style style) {
        if (!style.sound()) return;

        String file = style.soundFile();
        if (file != null && !file.isBlank() && GardenReminder.soundExists(file.trim())) {
            CustomSoundPlayer.play(file.trim(), AlertVolume.factor(), DeployableReminder.class);
            return;
        }
        com.shokiteufel.shokimod.util.ModSound.play(client.player, SoundEvents.NOTE_BLOCK_PLING.value(), AlertVolume.factor(), 0.8f);
    }

    /** Button in the settings: demonstrate once, with a Plasmaflux Power Orb */
    public static void test() {
        fire(new Hit(Kind.POWER_ORB, "Plasmaflux Power Orb", Ending.SOON, Math.max(1, cfg().warnSeconds)), mainStyle());
    }

    /** Button in the Umberella tab */
    public static void testUmberella() {
        fire(new Hit(Kind.UMBERELLA, "Umberella", Ending.SOON, Math.max(1, cfg().umberellaAlert.warnSeconds)), umberellaStyle());
    }

    /** Button in the Other endings tab: a flare that was too far away */
    public static void testEndings() {
        fire(new Hit(Kind.FLARE, "Flare", Ending.TOO_FAR, 0), endingsStyle());
    }
}
