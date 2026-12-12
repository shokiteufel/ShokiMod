package com.shokiteufel.shokimod;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The MoulConfig version in the jar must match the game version (user 17.11.: "on 26.3 the game freezes when you use /shoki").
 *
 * The cause was: The 26.3.x branch shipped {@code modern-26.2}. That one calls {@code InputConstants.isKeyDown(Window, int)}, which does not exist on
 * 26.3 (SDL instead of GLFW) - {@code NoSuchMethodError} in every frame as soon as the settings window is open. This does not show when building or
 * launching, only when opening the window. This test reads the build file and the version file and compares
 * "major.minor" of the game version with the name of the MoulConfig version ({@code modern-26.3} with {@code minecraft_version=26.3}).
 */
class MoulConfigFassungTest {

    private static final Pattern FASSUNG = Pattern.compile("org\\.notenoughupdates\\.moulconfig:modern-(\\d+\\.\\d+):");
    private static final Pattern SPIELVERSION = Pattern.compile("^minecraft_version=(\\d+\\.\\d+)", Pattern.MULTILINE);

    private static String lesen(String datei) throws IOException {
        return Files.readString(Path.of(datei));
    }

    private static List<String> fassungen(String baudatei) {
        List<String> gefunden = new ArrayList<>();
        Matcher m = FASSUNG.matcher(baudatei);
        while (m.find()) gefunden.add(m.group(1));
        return gefunden;
    }

    @Test
    void theBundledMoulConfigBelongsToTheGameVersion() throws IOException {
        Matcher spiel = SPIELVERSION.matcher(lesen("gradle.properties"));
        assertTrue(spiel.find(), "minecraft_version not found");
        String version = spiel.group(1);

        List<String> fassungen = fassungen(lesen("build.gradle"));
        assertFalse(fassungen.isEmpty(), "no MoulConfig dependency found");
        for (String f : fassungen) {
            assertEquals(version, f, "MoulConfig modern-" + f + " does not match Minecraft " + version
                    + " - the settings window crashes/freezes there");
        }
    }

    @Test
    void implementationAndIncludeNameTheSameVersion() throws IOException {
        List<String> fassungen = fassungen(lesen("build.gradle"));
        assertEquals(2, fassungen.size(), "expected: implementation and include, once each");
        assertEquals(fassungen.get(0), fassungen.get(1), "implementation and include must name the same version");
    }
}
