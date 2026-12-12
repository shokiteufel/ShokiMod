package com.shokiteufel.shokimod.data;

import java.util.regex.Pattern;

/**
 * Which kind of mob is behind a Slayer name tag.
 *
 * The mob belonging to a tag is searched for nearby, and there are often several entities walking around - in a
 * Slayer area especially mobs of the same species that have nothing to do with the boss. The kind narrows down the
 * choice: the Revenant is a zombie, the Tarantula a spider, Sven a wolf, the Voidgloom an enderman, the
 * Inferno a blaze. Skyblocker likewise searches for the boss by kind; the mapping is own code.
 *
 * It is only a preference, not a filter: if none nearby matches, the nearest one applies, because the mapping
 * of the minibosses to a mob (for example the Primordial Jockey, a skeleton on a spider) is not certain.
 */
public enum SlayerMobKind {
    ZOMBIE, SPIDER, WOLF, ENDERMAN, BLAZE,
    /** Cannot be told - then any mob is fine */
    UNKNOWN;

    private static final Pattern COLOUR_CODE = Pattern.compile("§.");

    /** The kind for a name tag or the name of a boss. Null and unknown give UNKNOWN */
    public static SlayerMobKind of(String rawName) {
        if (rawName == null) return UNKNOWN;
        String name = COLOUR_CODE.matcher(rawName).replaceAll("");
        // Revenant Horror, Atoned Horror and their minibosses (Sycophant, Champion, Deformed Revenant ...)
        if (name.contains("Revenant") || name.contains("Atoned")) return ZOMBIE;
        // Tarantula Broodfather, Conjoined Brood and the minibosses (Vermin, Beast, Mutant Tarantula, Primordial ...)
        if (name.contains("Tarantula") || name.contains("Conjoined Brood") || name.contains("Primordial")) return SPIDER;
        // Sven Packmaster, Pack Enforcer, Sven Follower, Sven Alpha
        if (name.contains("Sven") || name.contains("Pack Enforcer")) return WOLF;
        // Voidgloom Seraph, Voidling Devotee and Radical, Voidcrazed Maniac
        if (name.contains("Voidgloom") || name.contains("Voidling") || name.contains("Voidcrazed")) return ENDERMAN;
        // Inferno Demonlord, Flare Demon, Kindleheart Demon, Burningsoul Demon
        if (name.contains("Inferno") || name.contains("Flare Demon") || name.contains("Kindleheart")
                || name.contains("Burningsoul")) {
            return BLAZE;
        }
        return UNKNOWN;
    }
}
