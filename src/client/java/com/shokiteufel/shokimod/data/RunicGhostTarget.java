package com.shokiteufel.shokimod.data;

/**
 * The Runic Ghosts in the Mist (Dwarven Mines): a fixed entry that is not in the mob list.
 *
 * The Ghosts of the Mist are creepers without a name tag. The word "Runic" does not occur in anything the server sends (recording by Schiggy,
 * 09.11., 13:16 to 14:01) - only the health allows telling them apart: a Ghost has 1,000,000, three creepers had 4,000,000
 * (13:17:13, 13:22:18, 13:22:29), so four times as much. Whoever has shown more than {@link #RUNIC_ABOVE} health counts as Runic - and stays
 * so, even if it is beaten down afterwards ({@code EntityHighlightManager} remembers the mob itself, not the number).
 *
 * Own switches, without the main switch of the mob markings (as with the pests). Off by default.
 */
public final class RunicGhostTarget implements MobVisual {

    public static final RunicGhostTarget INSTANCE = new RunicGhostTarget();

    private static final int COLOUR = 0xAA55FF;

    /** The health of an ordinary Ghost in the Mist (recording 09.11.) */
    static final float NORMAL_HEALTH = 1_000_000f;
    /** From here on a Ghost counts as Runic: one and a half times the health of an ordinary one - the Runics seen had four times as much */
    static final float RUNIC_ABOVE = 1.5f * NORMAL_HEALTH;

    /** The body of a Ghost: a creeper (the ID of the type, without needing the class of the version) */
    private static final String GHOST_BODY = "entity.minecraft.creeper";

    private RunicGhostTarget() {
    }

    private static ModConfig.MistCategory cfg() {
        return ModConfig.INSTANCE.ikohS.mist;
    }

    public static boolean enabled() {
        return cfg().runicGhosts;
    }

    /** Is the pass through the mobs worthwhile: on, and in SkyBlock (the Mist is in the Dwarven Mines, the map itself is not asked) */
    public static boolean scanning() {
        return enabled() && GameState.Server.isSkyblock();
    }

    /** Is this the type a Ghost consists of? */
    public static boolean isGhostBody(String typeId) {
        return GHOST_BODY.equals(typeId);
    }

    /**
     * Should an entity of this type be drawn visibly although Hypixel makes it invisible? Yes for a creeper, if the switch
     * "Show Ghosts" is on and you are in SkyBlock. It is asked for every invisible entity in every frame: the switch comes first.
     */
    public static boolean showGhosts(String typeId) {
        return cfg().showGhosts && isGhostBody(typeId) && GameState.Server.isSkyblock();
    }

    /** Does this health indicate a Runic Ghost? */
    public static boolean isRunicHealth(float health) {
        return health > RUNIC_ABOVE;
    }

    @Override
    public String label() {
        return "Runic ghost";
    }

    @Override
    public int glowColorRGB() {
        return COLOUR;
    }

    // Own switches, not those of the mob list
    @Override
    public boolean highlight() {
        return enabled();
    }

    @Override
    public boolean tracer() {
        return enabled() && cfg().runicGhostsLine;
    }

    @Override
    public boolean nameplate() {
        return false;
    }

    @Override
    public boolean box() {
        return enabled() && cfg().runicGhostsBox;
    }
}
