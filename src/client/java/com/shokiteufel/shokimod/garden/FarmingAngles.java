package com.shokiteufel.shokimod.garden;

import java.util.Locale;

/**
 * Yaw und Pitch fuer das Farming HUD (Garden > Farming HUD), so gelesen wie bei SkyHanni ({@code GardenYawAndPitch}, {@code LocationUtils.calculatePlayerYaw}).
 *
 * <p>Der Yaw ist die Blickrichtung seitlich: Das Spiel zaehlt ihn ueber 360 hinaus weiter, SkyHanni rechnet ihn auf den Bereich von -180 bis 180 zurueck (bei genau 180 bleibt 180, nicht
 * -180 wie bei {@code Mth.wrapDegrees}). Der Pitch ist die Neigung (-90 oben bis 90 unten) und braucht keine Umrechnung. Gezeigt werden beide mit einer festen Zahl von Nachkommastellen: Wer
 * einen Winkel nachstellt (Farm-Anleitungen geben ihn auf eine oder zwei Stellen an), will Stellen sehen, nicht ein "-45" einmal und ein "-45.0004" beim naechsten Bild.
 */
public final class FarmingAngles {

    private FarmingAngles() {
    }

    /** Rein: Der Yaw im Bereich -180 bis 180 (SkyHanni: Rest durch 360, negativ plus 360, ueber 180 minus 360) */
    public static float wrapYaw(float yRot) {
        float yaw = yRot % 360f;
        if (yaw < 0f) yaw += 360f;
        if (yaw > 180f) yaw -= 360f;
        return yaw;
    }

    /** Rein: Ein Winkel mit {@code decimals} Nachkommastellen (0 bis 6); nie "-0.00" */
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
