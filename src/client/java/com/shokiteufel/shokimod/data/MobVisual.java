package com.shokiteufel.shokimod.data;

/**
 * A mob type that can be highlighted - as an outline (Highlight), as a line
 * from the crosshair (Tracer) and as a name tag.
 *
 * This is implemented by {@link CustomMob} for mobs added by the user and by
 * {@link SparklingTarget} for rare critters. The three global switches are in
 * the settings; each type may additionally impose its own conditions.
 *
 * The label carries color codes directly in the text, because the lists in the
 * settings window use toString() for display. The color is needed twice:
 * as RGB for the glow outline and as ARGB for the tracer line.
 */
public interface MobVisual {

    /** Color codes in the label */
    java.util.regex.Pattern COLOUR_CODE = java.util.regex.Pattern.compile("§.");

    String label();

    int glowColorRGB();

    /** Display name without color codes, for places that set the color themselves */
    default String plainLabel() {
        return COLOUR_CODE.matcher(label()).replaceAll("");
    }

    default int tracerColorARGB() {
        return 0xFF000000 | glowColorRGB();
    }

    default boolean highlight() {
        return master() && ModConfig.INSTANCE.mobVisuals.enableHighlight;
    }

    default boolean tracer() {
        return master() && ModConfig.INSTANCE.mobVisuals.enableTracer;
    }

    default boolean nameplate() {
        return master() && ModConfig.INSTANCE.mobVisuals.enableNameplate;
    }

    /** A box around the hitbox - the second highlight besides the glow */
    default boolean box() {
        return master() && ModConfig.INSTANCE.mobVisuals.enableBox;
    }

    /** The main switch of the tab. Off means: none of it, without losing anything */
    static boolean master() {
        return ModConfig.INSTANCE.mobVisuals.masterEnabled;
    }

    /** Only if at least one display is on is searching worthwhile at all */
    default boolean anyEnabled() {
        return highlight() || tracer() || nameplate() || box();
    }
}
