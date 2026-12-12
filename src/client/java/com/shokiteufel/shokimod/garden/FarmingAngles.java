package com.shokiteufel.shokimod.garden;

import java.util.Locale;

/**
 * Yaw and pitch for the Farming HUD (Garden > Farming HUD), read the way SkyHanni does it ({@code GardenYawAndPitch}, {@code LocationUtils.calculatePlayerYaw}).
 *
 * <p>The yaw is the sideways view direction: the game keeps counting it beyond 360, SkyHanni converts it back to the range from -180 to 180 (at exactly 180 it stays 180, not
 * -180 as with {@code Mth.wrapDegrees}). The pitch is the inclination (-90 up to 90 down) and needs no conversion. Both are shown with a fixed number of decimal places: whoever
 * reproduces an angle (farm guides give it to one or two places) wants to see places, not a "-45" once and a "-45.0004" in the next frame.
 */
public final class FarmingAngles {

    private FarmingAngles() {
    }

    /** Pure: the yaw in the range -180 to 180 (SkyHanni: remainder by 360, if negative plus 360, if above 180 minus 360) */
    public static float wrapYaw(float yRot) {
        float yaw = yRot % 360f;
        if (yaw < 0f) yaw += 360f;
        if (yaw > 180f) yaw -= 360f;
        return yaw;
    }

    /** Pure: an angle with {@code decimals} decimal places (0 to 6); never "-0.00" */
    public static String format(float value, int decimals) {
        int places = Math.max(0, Math.min(6, decimals));
        if (Float.isNaN(value) || Float.isInfinite(value)) return "-";
        String text = String.format(Locale.US, "%." + places + "f", value);
        if (text.startsWith("-") && isZero(text)) text = text.substring(1);
        return text;
    }

    private static boolean isZero(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '1' && c <= '9') return false;
        }
        return true;
    }
}
