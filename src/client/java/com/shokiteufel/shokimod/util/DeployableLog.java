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
 * The log of the deployables: a separate file with what the mod reads on the armor stands and makes of it.
 *
 * The file is next to latest.log: {@code logs/shokimod-deployables.log} in the profile folder. Lines: USE (a right click
 * with a deployable in hand), STAND (a stand that looks like a deployable - its text, whether it is read, whether it
 * counts as your own and why), TEXT (a text nearby that the mod does not understand), TIME (the number of a stand has
 * changed, with the milliseconds since the last change), GONE (a stand is gone), STATUS (what the box currently
 * knows and why it is empty).
 *
 * Only what concerns the deployables is stored. The file stays below {@link #MAX_BYTES}; if it gets bigger, the
 * older half is dropped.
 */
public final class DeployableLog {

    private static final String FILE = "shokimod-deployables.log";
    private static final long MAX_BYTES = 400_000L;
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");
    private static int writes = 0;
    private static boolean announced = false;

    private DeployableLog() {
    }

    /** Is the log on? Off by default; the switch is in the hidden "Logs" tab - search word "log" */
    public static boolean enabled() {
        return ModConfig.INSTANCE.logs.deployableLog;
    }

    /** Where the file is - for diagnostics */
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
                write(file, "---- " + LocalDateTime.now().format(STAMP) + " session start, ShokiMod deployable log ----\n");
            }
            write(file, LocalDateTime.now().format(STAMP) + " " + tag + " " + text.replace('\n', ' ') + "\n");
            if (++writes % 100 == 0) trim(file);
        } catch (IOException | RuntimeException e) {
            ShokiMod.LOGGER.debug("[ShokiMod] deployable log not written: {}", e.toString());
        }
    }

    private static void write(Path file, String text) throws IOException {
        Files.writeString(file, text, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    /** Too big: remove the older half, from the next line start on */
    private static void trim(Path file) throws IOException {
        if (Files.size(file) <= MAX_BYTES) return;
        String all = Files.readString(file, StandardCharsets.UTF_8);
        int cut = all.indexOf('\n', all.length() / 2);
        if (cut < 0) return;
        Files.writeString(file, "---- (older lines cut) ----\n" + all.substring(cut + 1), StandardCharsets.UTF_8);
    }
}
