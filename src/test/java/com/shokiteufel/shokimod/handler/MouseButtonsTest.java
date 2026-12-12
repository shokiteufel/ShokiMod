package com.shokiteufel.shokimod.handler;

import com.mojang.blaze3d.platform.InputConstants;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The mouse buttons on 26.3: the game numbers them as SDL does (left = 1, middle = 2, right = 3), no longer as GLFW does (left = 0, right = 1). Up to 2.5.18
 * Copy Chat and the HUD editor had "button() == 1" for right - there it hit the LEFT button.
 */
class MouseButtonsTest {

    @Test
    void thisGameVersionCountsTheButtonsTheSdlWay() {
        // The anchor: if a future version changes the numbers again, this test should stand out before a click goes wrong
        assertEquals(1, InputConstants.MOUSE_BUTTON_LEFT);
        assertEquals(2, InputConstants.MOUSE_BUTTON_MIDDLE);
        assertEquals(3, InputConstants.MOUSE_BUTTON_RIGHT);
    }

    @Test
    void rightIsTheRightButtonAndNotTheLeftOne() {
        assertTrue(MouseButtons.isRight(InputConstants.MOUSE_BUTTON_RIGHT));
        assertFalse(MouseButtons.isRight(InputConstants.MOUSE_BUTTON_LEFT), "button 1 is the left one on 26.3");
        assertFalse(MouseButtons.isRight(InputConstants.MOUSE_BUTTON_MIDDLE));
    }

    @Test
    void leftIsTheLeftButtonAndNotTheRightOne() {
        assertTrue(MouseButtons.isLeft(InputConstants.MOUSE_BUTTON_LEFT));
        assertFalse(MouseButtons.isLeft(InputConstants.MOUSE_BUTTON_RIGHT));
        assertFalse(MouseButtons.isLeft(InputConstants.MOUSE_BUTTON_MIDDLE));
        assertFalse(MouseButtons.isLeft(0), "0 was left with GLFW and is not here");
    }

    @Test
    void sideButtonsAndNonsenseAreNeitherLeftNorRight() {
        for (int button : new int[] {0, 4, 5, 8, -1, Integer.MIN_VALUE, Integer.MAX_VALUE}) {
            assertFalse(MouseButtons.isRight(button), "Taste " + button);
            assertFalse(MouseButtons.isLeft(button), "Taste " + button);
        }
    }

    /**
     * Makes sure that no place in the mod compares a mouse button as a number again ("button() == 1", "!= 0" ...): that silently went wrong during the
     * switch to SDL. Whoever needs the button asks MouseButtons.
     */
    @Test
    void noPlaceInTheModComparesAMouseButtonWithANumber() throws IOException {
        Path root = Path.of("src", "client", "java");
        assumeTrue(Files.isDirectory(root), "source code not there (test is running outside the project)");
        Pattern raw = Pattern.compile("\\.button\\(\\)\\s*[=!<>]=?\\s*-?\\d");
        List<String> found = new ArrayList<>();
        try (Stream<Path> files = Files.walk(root)) {
            for (Path file : (Iterable<Path>) files.filter(p -> p.toString().endsWith(".java"))::iterator) {
                List<String> lines = Files.readAllLines(file);
                for (int i = 0; i < lines.size(); i++) {
                    String line = lines.get(i);
                    if (!line.trim().startsWith("//") && !line.trim().startsWith("*") && raw.matcher(line).find()) {
                        found.add(file + ":" + (i + 1) + "  " + line.trim());
                    }
                }
            }
        }
        assertTrue(found.isEmpty(), "mouse button compared as a number (use MouseButtons.isLeft/isRight): " + found);
    }
}
