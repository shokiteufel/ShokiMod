package com.shokiteufel.shokimod.util;

import net.minecraft.core.BlockPos;

/**
 * Coordinates in the messages that the mod writes into party chat: one form for all.
 *
 * "x: -158, y: 10, z: -165" - with the letters and the commas. Skyblocker recognizes exactly this form in chat (ChatPositionShare,
 * GENERIC_COORDS_PATTERN) and then appends the clickable line "Click to display waypoint at x: y: z:"; without the commas
 * ("x: -158 y: 10 z: -165") it recognizes nothing. The hotspot suggestion already writes the same form (HotspotShare), and Skyblocker
 * itself shares positions this way.
 */
public final class ChatCoords {

    private ChatCoords() {
    }

    public static String format(int x, int y, int z) {
        return "x: " + x + ", y: " + y + ", z: " + z;
    }

    public static String format(BlockPos pos) {
        return format(pos.getX(), pos.getY(), pos.getZ());
    }
}
