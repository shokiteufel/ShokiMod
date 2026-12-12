package com.shokiteufel.shokimod.data;

/**
 * The Slayer minibosses: a fixed entry that is not in the mob list.
 *
 * Whoever collects kills for a Slayer encounters stronger enemies now and then - with the Revenant
 * for example the Sycophant and the Champion. They have a name of their own by which they can be recognized; they
 * belong to no player, so this applies to all that are in sight. SkyHanni and Skyblocker use
 * the same names.
 *
 * Shown are the outline and, if wanted, a line to the nearest miniboss.
 */
public final class SlayerMinibossTarget implements MobVisual {

    public static final SlayerMinibossTarget INSTANCE = new SlayerMinibossTarget();

    /** For each Slayer from the smallest tier to the largest; the names are the same in both mods */
    private static final String[] NAMES = {
            // Revenant Horror
            "Revenant Sycophant", "Revenant Champion", "Deformed Revenant", "Atoned Champion", "Atoned Revenant",
            // Tarantula Broodfather
            "Tarantula Vermin", "Tarantula Beast", "Mutant Tarantula", "Primordial Jockey", "Primordial Viscount",
            // Sven Packmaster
            "Pack Enforcer", "Sven Follower", "Sven Alpha",
            // Voidgloom Seraph
            "Voidling Devotee", "Voidling Radical", "Voidcrazed Maniac",
            // Inferno Demonlord
            "Flare Demon", "Kindleheart Demon", "Burningsoul Demon"};

    private SlayerMinibossTarget() {
    }

    /** Should the minibosses be outlined? */
    public static boolean enabled() {
        return ModConfig.INSTANCE.slayer.highlightMinibosses;
    }

    /** Do they have to be searched for at all - for the outline or the line? */
    public static boolean scanning() {
        return ModConfig.INSTANCE.slayer.highlightMinibosses || ModConfig.INSTANCE.slayer.lineToMinibosses;
    }

    /**
     * Is this the line "SLAYER MINIBOSS" that Hypixel puts above every miniboss (seen like this on images)? It names no name,
     * but also shows a miniboss that is not in any list - a new one, for example.
     */
    public static boolean isLabel(String rawName) {
        if (rawName == null) return false;
        return "SLAYER MINIBOSS".equals(COLOUR_CODE.matcher(rawName).replaceAll("").trim());
    }

    /** Does the name tag carry the name of a Slayer miniboss? Level and health before and after it do not matter */
    public static boolean matches(String rawName) {
        if (rawName == null) return false;
        String clean = COLOUR_CODE.matcher(rawName).replaceAll("");
        for (int i = 0; i < NAMES.length; i++) {
            if (clean.contains(NAMES[i])) return true;
        }
        return false;
    }

    @Override
    public String label() {
        return "Slayer miniboss";
    }

    @Override
    public int glowColorRGB() {
        return ModConfig.INSTANCE.slayer.minibossColourRGB();
    }

    @Override
    public boolean highlight() {
        return enabled();
    }

    @Override
    public boolean tracer() {
        return ModConfig.INSTANCE.slayer.lineToMinibosses;
    }

    @Override
    public boolean nameplate() {
        return false;
    }

    @Override
    public boolean box() {
        return false;
    }
}
