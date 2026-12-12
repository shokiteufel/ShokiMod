package com.shokiteufel.shokimod.util;

import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.stream.Stream;

/**
 * Where this mod stores its files.
 *
 * <p>Until the renaming, everything was in {@code config/gankura}. Having its own folder is mandatory
 * as soon as the original GanKura sits alongside - otherwise both mods write to the same files
 * and overwrite each other's settings.
 *
 * <p>So that nothing is lost in the process, the old folder is copied once on first access,
 * not moved: the original afterwards finds its settings unchanged.
 * The two files with the old name get the new name in the process.
 */
public final class ModPaths {

    private static final Logger LOGGER = LoggerFactory.getLogger("ShokiModPaths");

    private static final String DIRECTORY = "shokimod";
    private static final String LEGACY_DIRECTORY = "gankura";

    private static Path directory;

    private ModPaths() {
    }

    /** The folder of this mod. On the first call an old GanKura folder is taken over. */
    public static synchronized Path configDir() {
        if (directory != null) return directory;

        Path root = FabricLoader.getInstance().getConfigDir();
        Path target = root.resolve(DIRECTORY);
        if (!Files.exists(target)) {
            adoptLegacy(root.resolve(LEGACY_DIRECTORY), target);
        }
        try {
            Files.createDirectories(target);
        } catch (IOException e) {
            LOGGER.error("[ShokiTeufel] Could not create {}", target, e);
        }
        directory = target;
        return target;
    }

    public static Path resolve(String first, String... more) {
        Path path = configDir().resolve(first);
        for (String part : more) path = path.resolve(part);
        return path;
    }

    private static void adoptLegacy(Path legacy, Path target) {
        if (!Files.isDirectory(legacy)) return;

        try (Stream<Path> entries = Files.walk(legacy)) {
            for (Path source : entries.toList()) {
                Path copy = target.resolve(legacy.relativize(source).toString());
                if (Files.isDirectory(source)) {
                    Files.createDirectories(copy);
                } else {
                    Files.createDirectories(copy.getParent());
                    Files.copy(source, renamed(copy), StandardCopyOption.REPLACE_EXISTING);
                }
            }
            LOGGER.info("[ShokiTeufel] Took over the settings from {}", legacy);
        } catch (IOException e) {
            LOGGER.error("[ShokiTeufel] Could not take over {}", legacy, e);
        }
    }

    /** The two files that carry the old mod name in their file name */
    private static Path renamed(Path copy) {
        String name = copy.getFileName().toString();
        if (!name.startsWith(LEGACY_DIRECTORY + "_")) return copy;
        return copy.resolveSibling(DIRECTORY + name.substring(LEGACY_DIRECTORY.length()));
    }
}
