package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.mixin.AbstractSoundInstanceAccessor;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Where does this sound come from?
 *
 * When a sound plays for no apparent reason, guessing does not help: every sound the game
 * plays goes through {@code SoundManager.play}. Here, at that very moment, it is checked
 * who is playing it - the caller is in the call stack.
 *
 * <ul>
 *   <li>If {@code ClientPacketListener.handleSoundEvent} (or another
 *       {@code handle...}) is in the stack and no foreign code before it, the server sent it.</li>
 *   <li>If there is code before it that does not belong to Minecraft, it is a mod - with class, method,
 *       line and the name of the jar it was loaded from.</li>
 *   <li>Otherwise it is the game itself, for example a note block.</li>
 * </ul>
 *
 * It is written to the log, and if desired once per second into the chat. It is switched on
 * in the settings under the search term "bug"; the switch is not saved, every
 * start begins with "off".
 */
public final class SoundTracer {

    /** No more lines per second go into the log - an empty filter would otherwise flood it */
    private static final int LOG_PER_SECOND = 20;
    /** This many stack frames are put into the log for orientation */
    private static final int TRAIL_FRAMES = 6;
    /** The stack is searched at most this deep */
    private static final int MAX_DEPTH = 80;
    private static final long CHAT_GAP_MILLIS = 1_000L;

    /** The place a sound came from: kind ("server", "mod", "game") and a description */
    private record Origin(String kind, String where, String trail) {
        String label() {
            return kind + ": " + where;
        }
    }

    /** How often which source has played a filtered sound */
    private static final Map<String, Integer> counts = new LinkedHashMap<>();
    /** When the same source last played - for the timing */
    private static final Map<String, Long> lastAt = new LinkedHashMap<>();
    private static long secondStart = 0L;
    private static int loggedThisSecond = 0;
    private static int skippedThisSecond = 0;
    private static long lastChat = 0L;

    private SoundTracer() {
    }

    /** From the mixin on {@code SoundManager.play} - runs for every sound, so the cheap checks come first */
    public static void onPlay(SoundInstance sound) {
        ModConfig.BugHuntCategory cfg = ModConfig.INSTANCE.bugHunt;
        if (!cfg.soundTracer || sound == null) return;
        // A debugging tool must never crash the game itself
        try {
            trace(cfg, sound);
        } catch (RuntimeException | LinkageError e) {
            cfg.soundTracer = false;
            ShokiMod.LOGGER.warn("[SoundTrace] switched itself off after an error", e);
        }
    }

    private static void trace(ModConfig.BugHuntCategory cfg, SoundInstance sound) {
        String id = String.valueOf(sound.getIdentifier());
        String filter = cfg.soundFilter == null ? "" : cfg.soundFilter.trim().toLowerCase(Locale.ROOT);
        if (!filter.isEmpty() && !id.toLowerCase(Locale.ROOT).contains(filter)) return;

        Origin origin = originOfCaller();
        String made = settingsOf(sound);
        String instance = String.format(Locale.ROOT, "inst=%08x", System.identityHashCode(sound));
        long now = System.currentTimeMillis();
        boolean log;
        int total;
        String beat;
        synchronized (counts) {
            // With pitch and volume in the key: the same mod with two settings counts as
            // two sources, and that is exactly how you tell its features apart
            String key = id + " <- " + origin.label() + " | " + made;
            total = counts.merge(key, 1, Integer::sum);
            Long before = lastAt.put(key, now);
            beat = before == null ? "first" : String.format(Locale.ROOT, "+%.2fs", (now - before) / 1000.0);
            if (now - secondStart >= 1_000L) {
                if (skippedThisSecond > 0) {
                    ShokiMod.LOGGER.info("[SoundTrace] ... and {} more in that second", skippedThisSecond);
                }
                secondStart = now;
                loggedThisSecond = 0;
                skippedThisSecond = 0;
            }
            log = loggedThisSecond < LOG_PER_SECOND;
            if (log) loggedThisSecond++;
            else skippedThisSecond++;
        }

        if (log) {
            // The volume is deliberately missing: at the entry of play the sound is not yet resolved,
            // and getVolume() then has no value it could fall back on
            ShokiMod.LOGGER.info("[SoundTrace] {} source={} {} {} {} area={} <- {}  [{}]", id,
                    sound.getSource(), made, instance, beat, GameState.Server.map, origin.label(), origin.trail());
        }
        if (cfg.soundChat && now - lastChat >= CHAT_GAP_MILLIS) {
            lastChat = now;
            say(id, origin, made, beat, total);
        }
    }

    /** The summary since the last time: who and how often, the most frequent source first */
    public static void summary() {
        List<Map.Entry<String, Integer>> rows;
        synchronized (counts) {
            rows = new ArrayList<>(counts.entrySet());
            counts.clear();
        }
        rows.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));

        Minecraft client = Minecraft.getInstance();
        if (rows.isEmpty()) {
            tell(client, Component.literal("[ShokiMod] No sound traced yet - is the tracer on, and does the filter fit?")
                    .withStyle(ChatFormatting.YELLOW));
            return;
        }
        tell(client, Component.literal("[ShokiMod] Sound sources, most often first:").withStyle(ChatFormatting.DARK_AQUA));
        ShokiMod.LOGGER.info("[SoundTrace] summary:");
        int shown = 0;
        for (Map.Entry<String, Integer> row : rows) {
            ShokiMod.LOGGER.info("[SoundTrace]   {}x {}", row.getValue(), row.getKey());
            if (shown++ < 6) {
                tell(client, Component.literal(" " + row.getValue() + "x ").withStyle(ChatFormatting.GOLD)
                        .append(Component.literal(row.getKey()).withStyle(ChatFormatting.WHITE)));
            }
        }
    }

    private static void say(String id, Origin origin, String made, String beat, int total) {
        Component line = Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal(id).withStyle(ChatFormatting.WHITE))
                .append(Component.literal(" <- ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(origin.label()).withStyle(
                        "server".equals(origin.kind()) ? ChatFormatting.GREEN : ChatFormatting.GOLD))
                .append(Component.literal(" | " + made + " " + beat + " (x" + total + ")")
                        .withStyle(ChatFormatting.GRAY));
        tell(Minecraft.getInstance(), line);
    }

    /**
     * How the creator set up the sound: pitch and volume.
     *
     * The instance number is next to it in the log, but not in the key: a mod that builds its sound
     * once and plays it again and again always shows the same one, one that builds a new one every
     * time shows a different one each time - and both should count under one source.
     */
    private static String settingsOf(SoundInstance sound) {
        if (sound instanceof AbstractSoundInstance && sound instanceof AbstractSoundInstanceAccessor accessor) {
            try {
                return String.format(Locale.ROOT, "pitch=%.2f vol=%.2f",
                        accessor.shokimod$pitch(), accessor.shokimod$volume());
            } catch (RuntimeException | LinkageError e) {
                // Then just without the values
            }
        }
        return "pitch=? vol=?";
    }

    /** Onto the main thread: sounds can come from elsewhere, the chat cannot */
    private static void tell(Minecraft client, Component line) {
        client.execute(() -> {
            if (client.player != null) client.player.sendSystemMessage(line);
        });
    }

    // ------------------------------------------------------------------ Call stack

    /** The first frame that is neither the tool nor game internals, or the server frame before it */
    private static Origin originOfCaller() {
        List<StackWalker.StackFrame> frames;
        try {
            frames = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE)
                    .walk(stream -> stream.limit(MAX_DEPTH).toList());
        } catch (RuntimeException e) {
            return new Origin("unknown", "stack not readable", "");
        }

        List<String> trail = new ArrayList<>();
        Origin found = null;
        for (StackWalker.StackFrame frame : frames) {
            String cls = frame.getClassName();
            if (isNoise(cls)) continue;
            if (trail.size() < TRAIL_FRAMES) trail.add(shortName(cls) + "." + frame.getMethodName() + ":" + frame.getLineNumber());
            if (found != null) continue;

            if (cls.equals("net.minecraft.client.multiplayer.ClientPacketListener")
                    && frame.getMethodName().startsWith("handle")) {
                found = new Origin("server", "packet " + frame.getMethodName(), "");
            } else if (!isVanilla(cls)) {
                found = new Origin("mod", describeMod(frame), "");
            }
        }
        String trailText = String.join(" < ", trail);
        if (found == null) {
            found = new Origin("game", trail.isEmpty() ? "?" : trail.get(0), "");
        }
        return new Origin(found.kind(), found.where(), trailText);
    }

    /** Frames that are only the tool itself, the mixin and the machinery of the runtime system */
    private static boolean isNoise(String cls) {
        return cls.equals(SoundTracer.class.getName())
                || cls.equals("com.shokiteufel.shokimod.mixin.SoundManagerMixin")
                || cls.equals("net.minecraft.client.sounds.SoundManager")
                || cls.startsWith("org.spongepowered.")
                || cls.startsWith("java.") || cls.startsWith("jdk.") || cls.startsWith("sun.");
    }

    /** Minecraft itself and the loader: their name says nothing about who wanted the sound */
    private static boolean isVanilla(String cls) {
        return cls.startsWith("net.minecraft.") || cls.startsWith("com.mojang.")
                || cls.startsWith("net.fabricmc.");
    }

    /** "de.hysky.skyblocker.Foo.bar:42 (skyblocker-5.0.jar)" */
    private static String describeMod(StackWalker.StackFrame frame) {
        String jar = "";
        try {
            java.security.CodeSource source = frame.getDeclaringClass().getProtectionDomain().getCodeSource();
            if (source != null && source.getLocation() != null) {
                Path file = Path.of(source.getLocation().toURI()).getFileName();
                if (file != null) jar = " (" + file + ")";
            }
        } catch (Exception | LinkageError e) {
            // Without a jar name the class name remains - that usually gives away the mod just as well
        }
        return frame.getClassName() + "." + frame.getMethodName() + ":" + frame.getLineNumber() + jar;
    }

    private static String shortName(String cls) {
        int dot = cls.lastIndexOf('.');
        return dot < 0 ? cls : cls.substring(dot + 1);
    }
}
