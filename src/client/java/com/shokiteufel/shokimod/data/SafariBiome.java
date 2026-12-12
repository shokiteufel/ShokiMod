package com.shokiteufel.shokimod.data;

/**
 * The four biomes of the Critter Safari.
 *
 * Order and colors as in crittermod, so that the displays speak the same language.
 */
public enum SafariBiome {

    FOREST("Forest", 0x55FF55, 0x55FF55),
    CAVERN("Cavern", 0xFFAA00, 0xFFAA00),
    ICY("Icy", 0x55FFFF, 0x55FFFF),
    // The dark violet of crittermod almost disappears on the dark box.
    // Hence Minecraft's light violet for the text, the bar keeps the original shade
    HAUNTED("Haunted", 0xAA00AA, 0xFF55FF);

    private final String displayName;
    private final int colour;
    private final int textColour;

    SafariBiome(String displayName, int colour, int textColour) {
        this.displayName = displayName;
        this.colour = colour;
        this.textColour = textColour;
    }

    /** Lighter version for text on a dark background */
    public int textColour() {
        return textColour;
    }

    public String displayName() {
        return displayName;
    }

    public int colour() {
        return colour;
    }
}
