package com.shokiteufel.shokimod.sprung;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** A presentation of the Leap Menu (grid, map, wheel), after {@code LeapMenuRenderer} from NoammAddons */
abstract class SprungDarstellung {

    /**
     * Draws the menu. The slots are in {@link SprungMenue#platz}.
     *
     * @param guiBreite GUI points of the window
     * @param mausX     pointer position in GUI points
     */
    abstract void zeichnen(GuiGraphicsExtractor g, Font font, int guiBreite, int guiHoehe, double mausX, double mausY);

    /** Which slot (0 to 3) is under the pointer, or null - calculated from the same measurements as the drawing */
    abstract Integer index(int guiBreite, int guiHoehe, double mausX, double mausY);
}
