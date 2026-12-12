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

/**
 * The pet log: its own file with everything the mod reads and decides about pets.
 *
 * The game log is too full for that, and whoever passes it on should not have to pick out the pet lines first.
 * The file lives next to latest.log: {@code logs/shokimod-pet.log} in the profile folder. For every pet switch
 * (autopet line with its hover text, tab list, pet menu) it states how the mod assigned it and
 * why - so that a wrong image or a wrong number can be traced next time instead of having
 * to guess it.
 *
 * Lines: CHAT (lines about the pet switch with color codes, hover text and click target, plus Hypixel's own level-up message),
 * ID (what the mod makes of it and what is shown in the box afterwards), TAB (the pet block of the tab list: after every event, for twenty
 * seconds, every new state with the milliseconds since the event, otherwise on change and once per minute), MENU,
 * LEVEL.
 *
 * Only what concerns the pets is stored: no chat lines from other players, no credentials. The file stays
 * below {@link #MAX_BYTES}; if it grows larger, the oldest half is dropped.
 */
public final class PetLog {

    private static final String FILE = "shokimod-pet.log";
    private static final long MAX_BYTES = 600_000L;
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");
    private static int writes = 0;
    private static boolean announced = false;

    private PetLog() {
    }

    /** Is the log on? Off by default (since 1.19.13); the toggle is in the hidden "Logs" tab - search word "log" */
    public static boolean enabled() {
        return ModConfig.INSTANCE.inventory.pets.petLog;
    }

    /** Where the file is - for the diagnostics */
    public static Path path() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("logs").resolve(FILE);
    }

    /** Write a line. Errors while writing stay silent: a log must not break anything */
    public static synchronized void line(String tag, String text) {
        if (!enabled()) return;
        try {
            Path file = path();
            Files.createDirectories(file.getParent());
            if (!announced) {
                announced = true;
                write(file, "---- " + LocalDateTime.now().format(STAMP) + " session start, ShokiMod pet log ----\n");
            }
            write(file, LocalDateTime.now().format(STAMP) + " " + tag + " " + text.replace('\n', ' ') + "\n");
            if (++writes % 100 == 0) trim(file);
        } catch (IOException | RuntimeException e) {
            ShokiMod.LOGGER.debug("[ShokiMod] pet log not written: {}", e.toString());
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
