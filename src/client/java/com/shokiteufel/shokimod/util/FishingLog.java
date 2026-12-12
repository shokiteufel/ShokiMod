package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.ModConfig;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

/**
 * The fishing log: its own file with whatever stands around your own hook and what the hook display makes of it.
 *
 * The file lives next to latest.log: {@code logs/shokimod-fishing.log} in the profile folder. Reason (28.11.2026): the time above the hook was
 * sometimes missing from the overlay although the hook showed it - without knowing what Hypixel writes there during the gap, the bug cannot be
 * narrowed down. Lines: STATE (what the hook display is doing right now or why not: toggle, world, hook, rod), SCENE (all named armor stands and
 * other named things within six blocks around the hook - with text including color codes, distance, whether they are in the search area, whether the mod reads them and
 * why not), GAP (like SCENE, but the overlay is empty although something time-like stands at the hook - the lines that matter) and OVERLAY (when the
 * overlay appears and disappears, with the duration of the previous state).
 *
 * A line is only added when something has changed ({@link #lineIfChanged}); otherwise every tick would be in there. The file stays below {@link #MAX_BYTES};
 * if it grows larger, the oldest half is dropped.
 */
public final class FishingLog {

    private static final String FILE = "shokimod-fishing.log";
    private static final long MAX_BYTES = 1_000_000L;
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");
    private static int writes = 0;
    private static boolean announced = false;
    /** The last signature per slot - only a new one produces a line */
    private static final Map<String, String> LAST = new HashMap<>();

    private FishingLog() {
    }

    /** Is the log on? Off by default; the toggle is in the hidden "Logs" tab - search word "log" */
    public static boolean enabled() {
        return ModConfig.INSTANCE.logs.fishingLog;
    }

    /** Where the file is - for the diagnostics */
    public static Path path() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("logs").resolve(FILE);
    }

    /**
     * Has the signature of a slot changed since last time? Remembers the new one. The first call per slot counts as a change.
     * Pure - the map is passed in, so that this can be tested without the game.
     */
    static boolean changed(Map<String, String> last, String slot, String signature) {
        String before = last.put(slot, signature);
        return !signature.equals(before);
    }

    /** Forget what was written last - after switching off, so that the next run starts with a line */
    public static synchronized void forget() {
        if (!LAST.isEmpty()) LAST.clear();
    }

    /** Write a line, but only if the signature of the slot has changed. Returns whether something was written */
    public static synchronized boolean lineIfChanged(String slot, String signature, String tag, String text) {
        if (!enabled()) return false;
        if (!changed(LAST, slot, signature)) return false;
        line(tag, text);
        return true;
    }

    /** Write a line. Errors while writing stay silent: a log must not break anything */
    public static synchronized void line(String tag, String text) {
        if (!enabled()) return;
        try {
            Path file = path();
            Files.createDirectories(file.getParent());
            if (!announced) {
                announced = true;
                write(file, "---- " + LocalDateTime.now().format(STAMP) + " session start, ShokiMod fishing log ----\n");
            }
            write(file, LocalDateTime.now().format(STAMP) + " " + tag + " " + text.replace('\n', ' ') + "\n");
            if (++writes % 100 == 0) trim(file);
        } catch (IOException | RuntimeException e) {
            ShokiMod.LOGGER.debug("[ShokiMod] fishing log not written: {}", e.toString());
        }
    }

    private static void write(Path file, String text) throws IOException {
        Files.writeString(file, text, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    /** Too big: drop the older half, starting at the next line start */
    private static void trim(Path file) throws IOException {
        if (Files.size(file) <= MAX_BYTES) return;
        String all = Files.readString(file, StandardCharsets.UTF_8);
        int cut = all.indexOf('\n', all.length() / 2);
        if (cut < 0) return;
        Files.writeString(file, "---- (older lines cut) ----\n" + all.substring(cut + 1), StandardCharsets.UTF_8);
    }
}
