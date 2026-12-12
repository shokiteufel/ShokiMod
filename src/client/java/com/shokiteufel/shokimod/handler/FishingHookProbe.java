package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.mixin.AbstractSoundInstanceAccessor;
import com.shokiteufel.shokimod.util.FishingLog;
import com.shokiteufel.shokimod.util.ScoreboardUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * The Fishing log ({@link FishingLog}) for the Hook display: what is around the hook and why the overlay is empty.
 *
 * Reading only happens while the log is on (the {@link FishingHookDisplay} asks first). Everything that can be checked without the game - the lines, the signature
 * of a scene, the question whether there is a gap, the reason why a name is not read - is pure and has a test.
 *
 * <p>Kept terse since 2.6.16: the first version wrote every mob name, every damage number and every sound individually and reached the file's 1 MB limit after about
 * 30 seconds - then the older half was dropped, and precisely the start of the session was missing. Now a scene only contains the things that could be
 * a timer; mob names and damage numbers count only as a number of items. Sounds are only listed individually if they are note block sounds (the pling on a bite); all others
 * come as one "SOUNDS" line per cast with count, pitch and volume.
 */
final class FishingHookProbe {

    /** How far around the hook named things are searched for - more than the search area of the Hook display (2 blocks), so that stands that are too far away show up too */
    static final double LOG_RANGE = 6.0;
    /** At most this many things per line, the nearest first */
    private static final int MAX_SEEN = 12;
    /** At most this many sound types per "SOUNDS" line */
    private static final int MAX_SOUND_KINDS = 25;

    private static final Pattern PLAIN_NUMBER = Pattern.compile("\\d+(?:[.,]\\d+)?");
    /** A damage number: digits, commas and the stars of critical hits, nothing else */
    private static final Pattern DAMAGE_NUMBER = Pattern.compile("[\\d,✧✦\\s]+");
    private static final Pattern COLOUR_CODES = Pattern.compile("(?i)§[0-9A-FK-OR]");

    /** For this long after the last tick with a hook, sounds are still recorded (reeling in makes a sound when the hook is already gone) */
    private static final long SOUND_GRACE_MS = 2000L;

    private static String lastOverlay = "none";
    private static long overlaySince = 0L;
    private static int hookId = -1;
    private static long hookSince = 0L;
    private static long hookSeenAt = 0L;
    private static double hookX, hookY, hookZ;
    /** The sounds of this cast that are not recorded individually */
    private static final Map<String, SoundStat> SOUNDS = new TreeMap<>();

    private FishingHookProbe() {
    }

    /** A named thing near the hook */
    record Seen(int id, String type, String legacy, double distance, double up, boolean inSearch, boolean chosen, boolean invisible, boolean nameVisible,
                FishingHookDisplay.Reading reading) {
    }

    /** How often a sound type was heard during a cast, and in which ranges of pitch and volume */
    static final class SoundStat {
        private final String id;
        private int count = 0;
        private float minPitch = Float.MAX_VALUE, maxPitch = -Float.MAX_VALUE, minVolume = Float.MAX_VALUE, maxVolume = -Float.MAX_VALUE;

        SoundStat(String id) {
            this.id = id;
        }

        void add(float pitch, float volume) {
            count++;
            if (!Float.isNaN(pitch)) {
                minPitch = Math.min(minPitch, pitch);
                maxPitch = Math.max(maxPitch, pitch);
            }
            if (!Float.isNaN(volume)) {
                minVolume = Math.min(minVolume, volume);
                maxVolume = Math.max(maxVolume, volume);
            }
        }

        int count() {
            return count;
        }

        /** "entity.generic.swim x7 (pitch 0.86-1.03, vol 0.03-0.07)" - without a range if all were the same */
        String describe() {
            boolean hasPitch = minPitch <= maxPitch;
            boolean hasVolume = minVolume <= maxVolume;
            StringBuilder out = new StringBuilder(id).append(" x").append(count);
            if (hasPitch || hasVolume) {
                out.append(" (");
                if (hasPitch) out.append("pitch ").append(span(minPitch, maxPitch));
                if (hasPitch && hasVolume) out.append(", ");
                if (hasVolume) out.append("vol ").append(span(minVolume, maxVolume));
                out.append(')');
            }
            return out.toString();
        }

        private static String span(float min, float max) {
            return min == max ? String.format(Locale.ROOT, "%.2f", min) : String.format(Locale.ROOT, "%.2f-%.2f", min, max);
        }
    }

    // ------------------------------------------------------------------ pure

    /** "time" or "alert" if the mod reads the name; otherwise null */
    static String kindOf(FishingHookDisplay.Reading reading) {
        if (reading == null) return null;
        return reading.alert() ? "alert" : "time";
    }

    /** The text without color codes */
    static String plain(String legacy) {
        return legacy == null ? "" : COLOUR_CODES.matcher(legacy).replaceAll("");
    }

    /** Why the mod does not read this name - the wording for the log; for a name that is read, "read" */
    static String whyNotRead(String legacy) {
        if (legacy == null) return "no name";
        if (FishingHookDisplay.read(legacy) != null) return "read";
        String plain = plain(legacy).trim();
        if (plain.isEmpty()) return "empty text";
        if (PLAIN_NUMBER.matcher(plain).matches()) return "a number, but not yellow and bold (the filter wants the codes §e§l in front)";
        if (plain.contains("!!!")) return "has !!! but not alone (the filter wants only the three bangs, in any colour)";
        return "other text";
    }

    /**
     * Does the name look like a timer of the hook, whether or not the mod reads it? The timer is a number WITH a decimal point ("2.4") or "!!!";
     * a whole number is a damage number (up to 2.6.15 those counted too, and every hit on a mob was a false gap).
     */
    static boolean looksLikeTimer(String legacy) {
        String why = whyNotRead(legacy);
        if (why.equals("read")) return true;
        if (why.startsWith("a number")) return plain(legacy).contains(".");
        return why.startsWith("has !!!");
    }

    /** Is this just incidental stuff that is never a timer: the name of a mob with health ("... 20,625/25,000❤") or a damage number? Then it is only in the log as a count */
    static boolean isNoise(Seen s) {
        if (s.reading() != null || !s.type().equals("armor_stand")) return false;
        String p = plain(s.legacy()).trim();
        if (p.isEmpty() || p.contains("❤")) return true;
        return DAMAGE_NUMBER.matcher(p).matches();
    }

    /** One line per thing: ID, type, text with color codes, what the mod reads from it, distance, search area */
    static String describe(Seen s) {
        StringBuilder out = new StringBuilder();
        out.append("id=").append(s.id()).append(' ').append(s.type()).append(" \"").append(s.legacy()).append("\" -> ");
        if (s.reading() == null) {
            out.append("not read: ").append(s.type().equals("armor_stand") ? whyNotRead(s.legacy()) : "not an armor stand");
        } else if (s.reading().alert()) {
            out.append("read as the alert");
        } else {
            out.append(String.format(Locale.ROOT, "read as time %.1f s", s.reading().seconds()));
        }
        out.append(String.format(Locale.ROOT, " | %.1f blocks from the hook, %+.1f up | ", s.distance(), s.up()));
        out.append(s.inSearch() ? "inside the search area" : "OUTSIDE the search area");
        if (s.chosen()) out.append(" | USED");
        if (s.invisible()) out.append(" | invisible");
        if (!s.nameVisible()) out.append(" | name not visible");
        return out.toString();
    }

    /**
     * The signature of a scene: if it changes, a new line is written. The text of a timer that is read only goes in as its type ("time"), otherwise
     * every tenth-of-a-second step of the number would produce a line; the text of one that is NOT read goes in completely - in the gap you see every step.
     */
    static String signatureOf(List<Seen> seen, String overlayKind) {
        StringBuilder out = new StringBuilder("overlay=").append(overlayKind == null ? "none" : overlayKind);
        for (Seen s : seen) {
            out.append(';').append(s.id()).append('|');
            out.append(s.reading() != null ? kindOf(s.reading()) : s.legacy());
            out.append('|').append(s.inSearch()).append('|').append(s.chosen());
        }
        return out.toString();
    }

    /** Is there a gap: the overlay is empty, but there is something at the hook that looks like a timer? */
    static boolean isGap(List<Seen> seen, String overlayKind) {
        if (overlayKind != null) return false;
        for (Seen s : seen) {
            if (s.type().equals("armor_stand") && (s.reading() != null || looksLikeTimer(s.legacy()))) return true;
        }
        return false;
    }

    /**
     * The text of a scene: all things that could be a timer, the nearest first.
     *
     * @param hidden how many mob names and damage numbers were left out (only counted)
     */
    static String sceneText(List<Seen> seen, int hidden, String overlayKind, String overlayText) {
        StringBuilder out = new StringBuilder();
        out.append("overlay ").append(overlayKind == null ? "EMPTY" : "shows " + overlayKind + " \"" + overlayText + "\"");
        out.append(" | ").append(seen.size()).append(" candidates within ").append((int) LOG_RANGE).append(" blocks");
        if (hidden > 0) out.append(" (+").append(hidden).append(" mob names and damage numbers left out)");
        for (Seen s : seen) out.append(" || ").append(describe(s));
        return out.toString();
    }

    /**
     * The line for a sound that is recorded individually.
     *
     * @param id        the ID with namespace ("minecraft:block.note_block.pling")
     * @param values    pitch and volume as set by the producer
     * @param where     where the sound is played (distance to the hook, or "relative" for one that is not tied to a location)
     * @param hookAgeMs how long the hook has been out already (since the cast)
     * @param hookOut   whether the hook is still out (otherwise the sound came shortly after reeling in)
     * @param overlay   the state of the overlay ("none", "time", "alert")
     * @param overlayMs how long the overlay has been in this state already, or a number below zero if there has been no change yet
     */
    static String soundText(String id, String values, String where, long hookAgeMs, boolean hookOut, String overlay, long overlayMs) {
        return id + " " + values + " | " + where + " | " + (hookOut ? "hook out for " : "hook gone, it was out for ") + hookAgeMs + " ms | overlay " + overlay
                + (overlayMs < 0 ? "" : " for " + overlayMs + " ms");
    }

    /** Is this sound listed individually in the log? Only note block sounds (the pling on a bite and whatever resembles it out of turn); everything else is counted per cast */
    static boolean soundIsDetailed(String id) {
        return id != null && id.contains("note_block");
    }

    /** The "SOUNDS" line for a cast: the most frequent sound types first; null if nothing was heard */
    static String soundSummary(Map<String, SoundStat> sounds, long hookMs) {
        if (sounds.isEmpty()) return null;
        List<SoundStat> sorted = new ArrayList<>(sounds.values());
        sorted.sort(Comparator.<SoundStat>comparingInt(SoundStat::count).reversed().thenComparing(s -> s.id));
        StringBuilder out = new StringBuilder("while the hook was out (").append(hookMs).append(" ms): ");
        int shown = 0;
        for (SoundStat s : sorted) {
            if (shown > 0) out.append(", ");
            if (shown == MAX_SOUND_KINDS) {
                out.append("+").append(sorted.size() - shown).append(" more kinds");
                break;
            }
            out.append(s.describe());
            shown++;
        }
        return out.toString();
    }

    // ------------------------------------------------------------------ game

    /** Every tick while the log is on: remembers the hook, so that the sounds know how long it has been out, and finishes the sound line of a cast */
    static void watch(Minecraft client) {
        FishingHook hook = OwnHook.of(client.player);
        long now = System.currentTimeMillis();
        if (hook == null || hook.isRemoved()) {
            if (hookSeenAt != 0L && now - hookSeenAt > SOUND_GRACE_MS) flushSounds();
            return;
        }
        if (hook.getId() != hookId || now - hookSeenAt > SOUND_GRACE_MS) {
            flushSounds();
            hookId = hook.getId();
            hookSince = now;
        }
        hookSeenAt = now;
        hookX = hook.getX();
        hookY = hook.getY();
        hookZ = hook.getZ();
    }

    /** Write the counted sounds of the last cast as one line and start over */
    private static void flushSounds() {
        if (SOUNDS.isEmpty()) return;
        String line = soundSummary(SOUNDS, hookSeenAt - hookSince);
        SOUNDS.clear();
        if (line != null) FishingLog.line("SOUNDS", line);
    }

    /** A sound has started (from the mixin on {@code SoundManager.play}): record or count it as long as a hook is out or was just out */
    static void sound(SoundInstance sound, boolean own) {
        long now = System.currentTimeMillis();
        if (hookSeenAt == 0L || now - hookSeenAt > SOUND_GRACE_MS) return;
        Minecraft client = Minecraft.getInstance();
        FishingHook ownHook = OwnHook.of(client.player);
        boolean out = ownHook != null && !ownHook.isRemoved();

        float pitch = Float.NaN, volume = Float.NaN;
        if (sound instanceof AbstractSoundInstance && sound instanceof AbstractSoundInstanceAccessor accessor) {
            try {
                pitch = accessor.shokimod$pitch();
                volume = accessor.shokimod$volume();
            } catch (RuntimeException | LinkageError e) {
                // Then without the values
            }
        }
        String id = String.valueOf(sound.getIdentifier());
        if (!soundIsDetailed(id)) {
            // Sounds of the mod itself (ModSound) are listed separately, so that they are not mistaken for the server's
            SOUNDS.computeIfAbsent(own ? "(ShokiMod) " + id : id, SoundStat::new).add(pitch, volume);
            return;
        }
        String values = Float.isNaN(pitch) ? "pitch=? vol=?" : String.format(Locale.ROOT, "pitch=%.2f vol=%.2f", pitch, volume);
        String where;
        if (sound.isRelative()) {
            where = "relative (not at a place)";
        } else {
            double dx = sound.getX() - hookX, dy = sound.getY() - hookY, dz = sound.getZ() - hookZ;
            where = String.format(Locale.ROOT, "%.1f blocks from the hook", Math.sqrt(dx * dx + dy * dy + dz * dz));
        }
        FishingLog.line("SOUND", soundText(id, values, where, (out ? now : hookSeenAt) - hookSince, out, lastOverlay,
                overlaySince == 0L ? -1L : now - overlaySince) + (own ? " | ShokiMod's own sound" : ""));
    }

    /** What the Hook display is doing right now, or why not - one line when the reason changes */
    static void state(String signature, String text) {
        FishingLog.lineIfChanged("state", signature, "STATE", text);
    }

    /**
     * Read the scene around the hook and write it to the log.
     *
     * @param chosen  the armor stand the Hook display chose, or null
     * @param reading what the mod reads from its name, or null
     * @param shown   the text shown in the overlay, or null
     */
    static void scene(Minecraft client, FishingHook hook, ArmorStand chosen, FishingHookDisplay.Reading reading, String shown) {
        AABB search = hook.getBoundingBox().inflate(FishingHookDisplay.SEARCH_RANGE);
        List<Seen> seen = new ArrayList<>();
        int hidden = 0;
        for (Entity e : client.level.getEntitiesOfClass(Entity.class, hook.getBoundingBox().inflate(LOG_RANGE))) {
            if (e == hook || e == client.player || e instanceof Player) continue;
            Component name = e.getCustomName();
            if (name == null) continue;
            boolean stand = e instanceof ArmorStand;
            String legacy = ScoreboardUtils.toLegacyString(name);
            String type = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath();
            FishingHookDisplay.Reading read = stand ? FishingHookDisplay.read(legacy) : null;
            Seen one = new Seen(e.getId(), type, legacy, Math.sqrt(e.distanceToSqr(hook)), e.getY() - hook.getY(),
                    e.getBoundingBox().intersects(search), chosen != null && e.getId() == chosen.getId(), e.isInvisible(), e.isCustomNameVisible(), read);
            if (isNoise(one)) {
                hidden++;
            } else {
                seen.add(one);
            }
        }
        seen.sort(Comparator.comparingDouble(Seen::distance));
        if (seen.size() > MAX_SEEN) seen = new ArrayList<>(seen.subList(0, MAX_SEEN));

        String kind = shown == null ? null : kindOf(reading);
        overlay(kind, shown, chosen == null ? -1 : chosen.getId());
        boolean gap = isGap(seen, kind);
        FishingLog.lineIfChanged("scene", signatureOf(seen, kind), gap ? "GAP" : "SCENE", sceneText(seen, hidden, kind, shown));
    }

    /** The overlay appears or disappears: one line with the duration of the previous state */
    private static void overlay(String kind, String shown, int standId) {
        String now = kind == null ? "none" : kind;
        long at = System.currentTimeMillis();
        if (!FishingLog.lineIfChanged("overlay", now, "OVERLAY",
                (kind == null ? "gone" : "now shows " + kind + " \"" + shown + "\" (stand id=" + standId + ")")
                        + (overlaySince == 0L ? "" : String.format(Locale.ROOT, ", the previous state (%s) lasted %d ms", lastOverlay, at - overlaySince)))) {
            return;
        }
        lastOverlay = now;
        overlaySince = at;
    }
}
