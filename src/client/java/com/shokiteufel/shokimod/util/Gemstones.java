package com.shokiteufel.shokimod.util;

import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.StainedGlassBlock;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Locale;

/**
 * Which block is which gemstone.
 *
 * A gemstone vein stands in the mineshaft as stained glass - as a block or as
 * a pane - and the color tells the kind: red is Ruby, purple Amethyst, light blue
 * Sapphire. This is a fact about Hypixel, looked up in SkyHanni's OreBlock
 * (AGPL), from which no code has been taken - the mapping of color to stone is not
 * an invention but a reading.
 *
 * The mineshaft layout names its stone right along with it: an AMET shaft holds
 * Amethyst. That is why the mod can know what it is looking for without third-party point lists.
 */
public final class Gemstones {

    public enum Kind {
        RUBY("Ruby", DyeColor.RED),
        AMBER("Amber", DyeColor.ORANGE),
        AMETHYST("Amethyst", DyeColor.PURPLE),
        JADE("Jade", DyeColor.LIME),
        SAPPHIRE("Sapphire", DyeColor.LIGHT_BLUE),
        TOPAZ("Topaz", DyeColor.YELLOW),
        JASPER("Jasper", DyeColor.MAGENTA),
        OPAL("Opal", DyeColor.WHITE),
        AQUAMARINE("Aquamarine", DyeColor.BLUE),
        CITRINE("Citrine", DyeColor.BROWN),
        ONYX("Onyx", DyeColor.BLACK),
        PERIDOT("Peridot", DyeColor.GREEN);

        private final String label;
        private final DyeColor color;

        Kind(String label, DyeColor color) {
            this.label = label;
            this.color = color;
        }

        public String label() {
            return label;
        }

        public DyeColor color() {
            return color;
        }

        /**
         * The color of the marker.
         *
         * The color of the block is used - an Amethyst marker is purple. Only Onyx
         * gets a light gray: nobody reads black text in a dark cave,
         * and a marker you cannot see is not a marker.
         */
        public int argb() {
            if (color == DyeColor.BLACK) return 0xFFAAAAAA;
            return 0xFF000000 | (color.getTextureDiffuseColor() & 0xFFFFFF);
        }
    }

    private Gemstones() {
    }

    /**
     * The gemstone of a layout, or null.
     *
     * The sidebar shortens to four letters: AMET, SAPP, PERI. Titanium, Tungsten,
     * Umber, Fairy and Little carry no gemstone in their name - for those null is returned,
     * and the caller simply shows nothing instead of inventing something.
     */
    public static Kind ofShaft(String shaft) {
        if (shaft == null || shaft.length() < 4) return null;
        String head = shaft.toUpperCase(Locale.ROOT).substring(0, 4);
        for (Kind kind : Kind.values()) {
            if (kind.name().startsWith(head)) return kind;
        }
        return null;
    }

    /** The gemstone of a block, or null if it is not one */
    public static Kind of(BlockState state) {
        if (state == null) return null;

        DyeColor color;
        if (state.getBlock() instanceof StainedGlassBlock glass) {
            color = glass.getColor();
        } else if (state.getBlock() instanceof StainedGlassPaneBlock pane) {
            color = pane.getColor();
        } else {
            return null;
        }
        for (Kind kind : Kind.values()) {
            if (kind.color == color) return kind;
        }
        return null;
    }
}
