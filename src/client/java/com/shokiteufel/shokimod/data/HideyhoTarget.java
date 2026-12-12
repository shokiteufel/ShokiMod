package com.shokiteufel.shokimod.data;

import java.util.Locale;

/**
 * The Hideyho finder: a fixed entry that is not in the mob list.
 *
 * Hideyhos hide; whoever looks for them wants outline and line, nothing else.
 * That is exactly what an entry "Hideyho" in "Your Mobs" with Highlight and
 * Line would do - just without having to create, color and maintain it. One
 * switch in the hidden section, done.
 *
 * Sparkling Hideyhos still belong to the Sparkling entry; it runs first
 * and catches them before this one here sees them.
 */
public final class HideyhoTarget implements MobVisual {

    public static final HideyhoTarget INSTANCE = new HideyhoTarget();

    private static final String NAME = "hideyho";
    private static final int COLOUR = 0x55FFFF;

    private HideyhoTarget() {
    }

    private static ModConfig.MobVisualsCategory cfg() {
        return ModConfig.INSTANCE.mobVisuals;
    }

    public static boolean enabled() {
        return cfg().masterEnabled && cfg().safari.hideyhoFinder;
    }

    /** A Hideyho by name - without the Sparkling version, which is reported elsewhere */
    public static boolean isHideyho(String rawName) {
        String clean = CustomMob.normalize(rawName).toLowerCase(Locale.ROOT);
        return clean.contains(NAME) && !SparklingTarget.isSparkling(rawName);
    }

    @Override
    public String label() {
        return "Hideyho";
    }

    @Override
    public int glowColorRGB() {
        return COLOUR;
    }

    @Override
    public boolean highlight() {
        return enabled();
    }

    @Override
    public boolean tracer() {
        return enabled();
    }

    @Override
    public boolean nameplate() {
        return false;
    }

    @Override
    public boolean box() {
        return enabled() && cfg().enableBox;
    }
}
