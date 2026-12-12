package com.shokiteufel.shokimod.data;

import java.util.Locale;
import java.util.Set;

/**
 * Target dedicated to Sparkling (rare individuals).
 *
 * Hypixel gives only rare individuals a prefixed name such as "Sparkling Rockmite".
 * Normal ones have no name and can only be told apart by color etc., but Sparkling ones are reliably known by name.
 *
 * The prefix alone is not enough. Hypixel also names the Critterdex progress hologram
 * "SPARKLING ... Critterdex Progress:", and that is not a mob.
 * As in crittermod, we also verify that what follows the prefix is an actual species name.
 * The species names are built from the Safari enums, so adding supported species updates this automatically.
 *
 * It is treated as a permanent target that is not put in the user's list,
 * so targets() returns only itself and visibility is decided directly from the config.
 */
public final class SparklingTarget implements MobVisual {

    public static final String PREFIX = "Sparkling";
    public static final SparklingTarget INSTANCE = new SparklingTarget();

    private SparklingTarget() {
    }

    private static ModConfig.MobVisualsCategory visuals() {
        return ModConfig.INSTANCE.mobVisuals;   // Global toggle
    }

    private static ModConfig.SafariCategory cfg() {
        return ModConfig.INSTANCE.safari;    // Settings specific to Sparkling
    }

    /**
     * Die 37 Arten des Critterdex.
     *
     * Hypixel benennt seltene Exemplare "Sparkling <Art>". Ohne diese Liste würde auch die
     * Fortschrittsanzeige "SPARKLING ... Critterdex Progress:" als Fund durchgehen, denn die
     * beginnt genauso. Abgeglichen mit crittermods Artenliste - beide Sätze sind deckungsgleich.
     */
    private static final Set<String> SPECIES = Set.of(
            "areita", "billygoat", "bloodbat", "bluebird", "cavernfish", "chuckwalla",
            "doomspiral", "driftling", "duplico", "flitter", "fluffling", "foxtrot",
            "gazer", "gemzie", "gimmiegold", "hideonfloor", "hideonwall", "hideyho",
            "honeybug", "litterbug", "macaw", "mantis shrimp", "nozzlenose", "parakeet",
            "polaris", "rockmite", "scrappy", "shuddersquid", "shyworm", "snoozle",
            "solsnatcher", "strongarm", "tepid", "treefrog", "troodon", "woodchucker",
            "wumpa");

    /**
     * The species name following the prefix. null if not Sparkling.
     *
     * A health display may follow, so check that it starts with the species name rather than matching exactly.
     */
    public static String species(String rawName) {
        String clean = CustomMob.normalize(rawName);
        if (clean.length() <= PREFIX.length()) return null;
        if (!clean.substring(0, PREFIX.length()).equalsIgnoreCase(PREFIX)) return null;

        String rest = clean.substring(PREFIX.length()).trim().toLowerCase(Locale.ROOT);
        for (String name : SPECIES) {
            if (rest.startsWith(name)) return name;
        }
        return null;
    }

    /** Whether the name refers to a Sparkling individual. Strip color codes and icons before passing it in */
    public static boolean isSparkling(String rawName) {
        return species(rawName) != null;
    }

    /** The nameplate shows the species too. Extra trailing parts such as the health display are dropped */
    public static String displayName(String rawName) {
        String name = species(rawName);
        if (name == null) return CustomMob.normalize(rawName);
        return PREFIX + " " + Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    @Override
    public String label() {
        return PREFIX;
    }

    @Override
    public int glowColorRGB() {
        return cfg().sparklingColorRGB();
    }

    // No area check or caught check is used, so decide from the config alone without going through shown()
    @Override
    public boolean highlight() {
        return MobVisual.master() && cfg().sparklingEnabled && visuals().enableHighlight;
    }

    @Override
    public boolean tracer() {
        return MobVisual.master() && cfg().sparklingEnabled && visuals().enableTracer;
    }

    @Override
    public boolean nameplate() {
        return MobVisual.master() && cfg().sparklingEnabled && visuals().enableNameplate;
    }

    @Override
    public boolean box() {
        return MobVisual.master() && cfg().sparklingEnabled && visuals().enableBox;
    }
}
