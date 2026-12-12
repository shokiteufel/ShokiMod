package com.shokiteufel.shokimod.data;

import java.util.Locale;
import java.util.Set;

/**
 * The pests in the Garden: a fixed entry that is not in the mob list.
 *
 * Like the Hideyho finder, only for all pests at once and without the main switch of the mobs: an outline and a line to every one that appears in the
 * Garden. The entries of the own list ("Mite", "Cricket" ...) only draw one line to the nearest mob per entry; here
 * every pest gets its own.
 *
 * Recognition is by name, exact and without color codes, health display and parentheses: "Rat" is a pest, "Rat Catcher" is not. The names are
 * those of the pests in the game (wiki and SkyHanni: PestType). The name alone is not enough: a pest comes with a silverfish or a bat
 * nearby - your own pet "Mosquito" has the same name but has neither (EntityHighlightManager.markPests).
 */
public final class PestTarget implements MobVisual {

    public static final PestTarget INSTANCE = new PestTarget();

    private static final int COLOUR = 0xFF5555;

    /** The names of the pests, in lower case */
    private static final Set<String> NAMES = Set.of(
            "beetle", "cricket", "earthworm", "field mouse", "fly", "locust", "lunar moth", "mite", "mosquito", "moth", "rat", "slug",
            "praying mantis", "firefly", "dragonfly");

    private PestTarget() {
    }

    private static ModConfig.GardenPestsCategory cfg() {
        return ModConfig.INSTANCE.garden.pests;
    }

    public static boolean enabled() {
        return cfg().enabled;
    }

    /** Are you in the Garden? The area comes from the tab list ("Area: Garden") */
    public static boolean inGarden() {
        if (!GameState.Server.isSkyblock()) return false;
        String area = GameState.Server.map;
        if (area == null) return false;
        String lower = area.toLowerCase(Locale.ROOT);
        return lower.equals("garden") || lower.equals("the garden");
    }

    /** Does the line go to every pest (default) - or only to the nearest one? */
    public static boolean lineToAll() {
        return cfg().lineMode != ModConfig.PestLineMode.NEAREST;
    }

    /** Is the pass through the mobs worthwhile: on, in the Garden, and at least one display chosen */
    public static boolean scanning() {
        return enabled() && INSTANCE.anyEnabled() && inGarden();
    }

    /**
     * The plots of the garden: a grid of 5 x 5 fields of 96 blocks each, from -240 to 240 (SkyHanni calculates it this way too, GardenPlotApi).
     * The center of the grid is the yard with the barn; it is a field like the others.
     */
    private static final double PLOT_SIZE = 96.0;
    private static final double GRID_MIN = -240.0;
    private static final double GRID_MAX = 240.0;
    private static final int GRID_LAST = 4;

    /** The field of the grid in which this coordinate lies (0 to 4); -1 if it lies outside the garden */
    public static int plotCell(double v) {
        if (v < GRID_MIN || v > GRID_MAX) return -1;
        return Math.min(GRID_LAST, (int) Math.floor((v - GRID_MIN) / PLOT_SIZE));
    }

    /**
     * Does a pest at this position belong to the marking? Only if it is on the plot you are standing on yourself - the range is always
     * the current plot and not adjustable (that is how the request wanted it; 2.0.13 to 2.0.16 had a selection for it). If you stand outside
     * the grid, there is no plot of your own - then every one counts, instead of swallowing all of them. Height does not count: a plot is a
     * column.
     */
    public static boolean inRange(double playerX, double playerZ, double x, double z) {
        int mineX = plotCell(playerX);
        int mineZ = plotCell(playerZ);
        if (mineX < 0 || mineZ < 0) return true;
        return plotCell(x) == mineX && plotCell(z) == mineZ;
    }

    /** The name the game gives the pest, without extras ("Mite", not "§cMite 100/100") */
    public static String displayName(String rawName) {
        return CustomMob.cleanPattern(rawName);
    }

    /** Is this the name of a pest? Exactly: "Rat" yes, "Rat Catcher" no */
    public static boolean isPest(String rawName) {
        return NAMES.contains(displayName(rawName).toLowerCase(Locale.ROOT));
    }

    @Override
    public String label() {
        return "Pest";
    }

    @Override
    public int glowColorRGB() {
        return COLOUR;
    }

    // Own switches, not those of the mob list
    @Override
    public boolean highlight() {
        return enabled() && cfg().highlight;
    }

    @Override
    public boolean tracer() {
        return enabled() && cfg().line;
    }

    @Override
    public boolean nameplate() {
        return enabled() && cfg().nameplate;
    }

    @Override
    public boolean box() {
        return enabled() && cfg().box;
    }
}
