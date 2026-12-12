package com.shokiteufel.shokimod.paket.zustand;

import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;

/**
 * Text without color codes. Hypixel writes color codes partly as the style of the component, partly as literal text
 * ("§aYou have ..."); {@link Component#getString()} removes only the former, so the latter are removed here.
 */
public final class Klartext {
    private static final Pattern FARBCODE = Pattern.compile("§.");

    private Klartext() {
    }

    public static String von(Component komponente) {
        return komponente == null ? "" : entfernen(komponente.getString());
    }

    public static String entfernen(String text) {
        return text == null ? "" : text.indexOf('§') < 0 ? text : FARBCODE.matcher(text).replaceAll("");
    }
}
