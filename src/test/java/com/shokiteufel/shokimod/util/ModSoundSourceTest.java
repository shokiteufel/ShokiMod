package com.shokiteufel.shokimod.util;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guard: no sound of the mod may go into Minecraft's sound system bypassing {@link ModSound}. Otherwise the alarm from the bite sound takes it for a bite, and the
 * volume setting would turn it down (user requirement, 28.11.: ShokiMod's sounds should still be played).
 *
 * The mod's source code is searched for the ways to start a sound. They are only allowed in {@code ModSound} itself. Whoever needs a new sound uses
 * {@code ModSound.play} or {@code ModSound.playUi}; the mod's own audio files ({@code CustomSoundPlayer}) run through Java's audio and are not affected.
 */
class ModSoundSourceTest {

    private static final List<String> FORBIDDEN = List.of(".playSound(", ".playLocalSound(", "getSoundManager().play(", "SimpleSoundInstance.forUI(", "SimpleSoundInstance.forMusic(");

    @Test
    void everySoundOfTheModGoesThroughModSound() throws IOException {
        Path root = Path.of("src", "client", "java");
        Assumptions.assumeTrue(Files.isDirectory(root), "source code not present where the test runs: " + root.toAbsolutePath());

        List<String> offenders = new ArrayList<>();
        try (Stream<Path> files = Files.walk(root)) {
            for (Path file : (Iterable<Path>) files.filter(p -> p.toString().endsWith(".java"))::iterator) {
                if (file.getFileName().toString().equals("ModSound.java")) continue;
                List<String> lines = Files.readAllLines(file);
                for (int i = 0; i < lines.size(); i++) {
                    String line = lines.get(i).trim();
                    // Comments and documentation may talk about it
                    if (line.startsWith("*") || line.startsWith("//") || line.startsWith("/*")) continue;
                    for (String pattern : FORBIDDEN) {
                        if (line.contains(pattern)) offenders.add(file.getFileName() + ":" + (i + 1) + " " + line);
                    }
                }
            }
        }
        assertTrue(offenders.isEmpty(), "These places play a sound bypassing ModSound (use ModSound.play / ModSound.playUi):\n" + String.join("\n", offenders));
    }
}
