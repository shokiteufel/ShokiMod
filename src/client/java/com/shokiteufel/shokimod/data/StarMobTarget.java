package com.shokiteufel.shokimod.data;

import java.util.Set;

/**
 * The star mobs in the dungeon: a fixed entry that is not in the mob list. The recognition follows NoammAddons (CC0, {@code StarMobESP.kt}).
 *
 * <p>Three kinds of star mobs:
 * <ul>
 *   <li><b>With name tag:</b> The mobs a room really guards carry a star before the name and end in the red heart
 *       ("✯ Zombie Soldier 240k❤", recording by Schiggy 09.11., Floor V). Hypixel hangs the tag as its own armor stand above the mob,
 *       the body stands below it (the search is done by {@code EntityHighlightManager}). An enderman below it is a Fel: pink.</li>
 *   <li><b>Without tag, by name in the player list:</b> Shadow Assassin, Lost Adventurer, Diamond Guy and King Midas are player figures without
 *       a star tag; they always count as star mobs - except in the rooms in which the same names are only figures on the sidelines
 *       ({@link #raumErlaubt}).</li>
 *   <li><b>Bats:</b> those of the dungeon (health 100, 200, 400 or 800), if wanted, green.</li>
 * </ul>
 * The outline (glow) is the vanilla outline and is drawn through walls - also for an invisible mob such as the Shadow Assassin; in addition, if
 * wanted, a line and a box. Without a dungeon the star means nothing, so the search only happens there, and not in the boss room.
 */
public final class StarMobTarget implements MobVisual {

    public static final StarMobTarget INSTANCE = new StarMobTarget();
    /** Fels: endermen below a star tag - own color (in Noamm "Fel Color", pink) */
    public static final MobVisual FEL = new Variante(false);
    /** The bats of the dungeon: outline only, green */
    public static final MobVisual BAT = new Variante(true);

    /** The character before the name: U+272F, a black star with an outline */
    private static final char STAR = '✯';
    private static final char HEART = '❤';

    /** Player figures that are always star mobs, even without a tag (player list, as in Noamm) */
    static final Set<String> NAMED_STARS = Set.of("Shadow Assassin", "Lost Adventurer", "Diamond Guy", "King Midas");
    /**
     * Rooms in which these names are only figures on the sidelines (Noamm: {@code fakeMiniRooms}, "thanks clear sim"); in "Stairs" only those above
     * height 80.
     */
    static final Set<String> FAKE_MINI_ROOMS = Set.of("Duncan", "Balcony", "Wizard", "Pit", "Waterfall", "Atlas", "Chambers", "Layers",
            "Perch", "Golden Oasis");
    /** The health points of the dungeon's bats (Noamm: {@code batHealths}) */
    private static final Set<Float> BAT_HEALTHS = Set.of(100f, 200f, 400f, 800f);

    /** Set by the tick of the marker: read twice a second whether you are in the Catacombs */
    private static volatile boolean inDungeon = false;

    private StarMobTarget() {
    }

    private static ModConfig.StarMobsCategory cfg() {
        return ModConfig.INSTANCE.ikohS.dungeon.starMobs;
    }

    /** Is the feature on? Own switch under ikohS, without the main switch of the mob markings (as with the pests and the Runic Ghosts) */
    public static boolean enabled() {
        return cfg().enabled;
    }

    /** Only the star mobs of the room you are in? */
    public static boolean onlyCurrentRoom() {
        return enabled() && cfg().onlyCurrentRoom;
    }

    /** Should the bats of the dungeon glow too? */
    public static boolean highlightBats() {
        return enabled() && cfg().highlightBats;
    }

    /** Is the pass through the mobs worthwhile: on, in the dungeon and not in the boss room (there are no star mobs there) */
    public static boolean scanning() {
        return enabled() && inDungeon && !com.shokiteufel.shokimod.dungeonkarte.FunnyKarte.imBoss();
    }

    public static void setInDungeon(boolean value) {
        inDungeon = value;
    }

    /** Does the name carry the star of a star mob? (Only the star; the tag of a mob additionally ends in the heart: {@link #isStarTag}) */
    public static boolean isStar(String rawName) {
        return rawName != null && rawName.indexOf(STAR) >= 0;
    }

    /**
     * The tag of a star mob: star in the name and the heart at the end ("✯ Zombie Soldier 240k❤"). As in Noamm ({@code name.endsWith("§c❤") &&
     * name.contains("✯")}); without the heart at the end it is a different armor stand.
     */
    public static boolean isStarTag(String rawName) {
        if (!isStar(rawName)) return false;
        String s = rawName.stripTrailing();
        return !s.isEmpty() && s.charAt(s.length() - 1) == HEART;
    }

    /** Is the player figure named such that it is always a star mob (name from the player list)? */
    public static boolean isNamedStar(String profileName) {
        return profileName != null && NAMED_STARS.contains(profileName);
    }

    /**
     * Does a named figure count as a star mob in this room? Not in the rooms in which the same names are only figures on the sidelines; in "Stairs"
     * only below height 80. {@code raumName} is null if the room is not known: then it counts.
     */
    public static boolean raumErlaubt(String raumName, double y) {
        if (raumName == null) return true;
        if (FAKE_MINI_ROOMS.contains(raumName)) return false;
        return !("Stairs".equals(raumName) && y > 80);
    }

    /** Are these the health points of a dungeon bat? */
    public static boolean isDungeonBatHealth(float maxHealth) {
        return BAT_HEALTHS.contains(maxHealth);
    }

    /**
     * By how much the ID of the mob is smaller than the ID of the name tag: 1, for the Withermancer 3 (its wither skulls are in between).
     * Measured on Schiggy's recording (09.11.): it was correct for all 46 tags of the run.
     */
    public static int bodyIdOffset(String rawName) {
        return rawName != null && rawName.toUpperCase(java.util.Locale.ROOT).contains("WITHERMANCER") ? 3 : 1;
    }

    @Override
    public String label() {
        return "Star mob";
    }

    @Override
    public int glowColorRGB() {
        return ColourText.rgb(cfg().starColour, 0xFFFF00);
    }

    // Own switches, not those of the mob list
    @Override
    public boolean highlight() {
        return enabled();
    }

    @Override
    public boolean tracer() {
        return enabled() && cfg().line;
    }

    @Override
    public boolean nameplate() {
        return false;
    }

    @Override
    public boolean box() {
        return enabled() && cfg().box;
    }

    /** The same switches as the star mobs, only a different color (Fel: with line and box) - or only the outline (bats) */
    private static final class Variante implements MobVisual {
        private final boolean fledermaus;

        Variante(boolean fledermaus) {
            this.fledermaus = fledermaus;
        }

        @Override
        public String label() {
            return fledermaus ? "Dungeon bat" : "Fel";
        }

        @Override
        public int glowColorRGB() {
            return fledermaus ? ColourText.rgb(cfg().batColour, 0x00FF00) : ColourText.rgb(cfg().felColour, 0xFFAFAF);
        }

        @Override
        public boolean highlight() {
            return fledermaus ? highlightBats() : enabled();
        }

        @Override
        public boolean tracer() {
            return !fledermaus && enabled() && cfg().line;
        }

        @Override
        public boolean nameplate() {
            return false;
        }

        @Override
        public boolean box() {
            return !fledermaus && enabled() && cfg().box;
        }
    }
}
