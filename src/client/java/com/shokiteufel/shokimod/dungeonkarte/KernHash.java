package com.shokiteufel.shokimod.dungeonkarte;

import java.util.Set;
import java.util.function.IntFunction;

/**
 * The core hash of a room: the block column at the center point of a tile, from y = 140 to 12, combined into one number.
 * Every block goes in with the hash of its registry name ({@code hash = hash * 31 + token}, start 1); chests, pistons, water, lava
 * and fire count as air (they differ per run or are movable), as do all planks ({@code *_planks}).
 *
 * This is how NoammAddons calculates, and exactly these numbers are in his room table. Recalculated on Schiggy's run: with the block names
 * of Minecraft 26.2, 27 of 36 grid slots hit an entry.
 */
public final class KernHash {

    /** Highest and lowest height of the column */
    public static final int OBEN = 140;
    public static final int UNTEN = 12;

    private static final Set<String> ALS_LUFT = Set.of(
            "minecraft:chest", "minecraft:trapped_chest",
            "minecraft:piston_head", "minecraft:moving_piston",
            "minecraft:water", "minecraft:lava",
            "minecraft:fire", "minecraft:soul_fire");

    private KernHash() {
    }

    /** The block with which a registry name goes into the hash: the excluded names become air */
    public static String bedeutung(String registername) {
        if (ALS_LUFT.contains(registername) || registername.endsWith("_planks")) return "minecraft:air";
        return registername;
    }

    /** The hash contribution of a block: {@link String#hashCode()} of {@link #bedeutung} */
    public static int token(String registername) {
        return bedeutung(registername).hashCode();
    }

    /** The hash of a column when the contribution per height is already there */
    public static int hashVonTokens(java.util.function.IntUnaryOperator tokenJeHoehe) {
        int hash = 1;
        for (int y = OBEN; y >= UNTEN; y--) {
            hash = hash * 31 + tokenJeHoehe.applyAsInt(y);
        }
        return hash;
    }

    /** The hash of a column from the registry names per height - for tests without a world */
    public static int hashVonNamen(IntFunction<String> nameJeHoehe) {
        return hashVonTokens(y -> token(nameJeHoehe.apply(y)));
    }
}
