package com.shokiteufel.shokimod.chat;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Where you are, as far as the chat filters need it. Exchangeable: {@link ChatFilters} reads the real place (tab list, dungeon state, sidebar),
 * the tests set a fixed one.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code IslandType}, {@code IslandTypeTag}). The groups come from there: mining islands, foraging islands and
 * the islands with their own trees. The names are those of the area line of the tab list ("Area: Dwarven Mines"). The implementation is our own work: Java,
 * a case-insensitive comparison instead of an enum type.
 */
public interface ChatPlace {

    /** Are you in SkyBlock? */
    boolean skyblock();

    /** The area from the tab list; {@code "Unknown"} as long as it has not been read */
    String area();

    /** Are you in a dungeon (Catacombs)? */
    boolean dungeon();

    /** Are you in Arachne's Sanctuary? The zone is in the sidebar; the real version only reads it when asked for */
    boolean sanctuary();

    /** Are you on Hypixel's Alpha network? */
    boolean alphaNetwork();

    // ---- Chat (part 2): what else the rewriting functions want to know from the game (each only when asked for) ----

    /** Was the Experimentation Table (or one of its games) open within the last three seconds, or is it still? */
    default boolean experimentTableRecent(long now) {
        return false;
    }

    /** The enchanted books in the inventory: their name with color codes ("§9Angler VI") and how many of them there are */
    default Map<String, Integer> enchantedBooks() {
        return Map.of();
    }

    /** Is a window (chest, menu) open? What enters the inventory then is mostly bought or moved, not a drop */
    default boolean menuOpen() {
        return false;
    }

    /** What multiplies Gemstone Powder, as far as the mod knows it */
    default PowderContext powderContext() {
        return PowderContext.NONE;
    }

    /**
     * The sources for "Show Actual Powder Gained": Sky Mall with more Powder, the level of the Scatha pet (legendary; -1 if it is not the active one), the name of the
     * item in the hand with color codes and its description without
     */
    record PowderContext(boolean skyMallExtraPowder, int scathaLevel, String heldNameLegacy, List<String> heldLore) {
        public static final PowderContext NONE = new PowderContext(false, -1, "", List.of());
    }

    // ---- Chat (part 4): what else Player Messages wants to know from the game (each only when asked for) ----

    /** Your own player name: your own line in chat has no color code before the colon, that is how it is recognized. Empty if it is not known */
    default String ownName() {
        return "";
    }

    /** Are you on a private island? Only there do the names carry the guest marker and the island's ranks */
    default boolean privateIsland() {
        return isPrivateIsland(area());
    }

    /** What the tab list knows about the players (Ironman, faction); the real version only reads it when asked for */
    default Map<String, TabPlayers.Extra> tabPlayers() {
        return Map.of();
    }

    /** A fixed place, for tests */
    static ChatPlace of(boolean skyblock, String area, boolean dungeon) {
        return new Fixed(skyblock, area, dungeon, false, false);
    }

    /** The same place, but in Arachne's Sanctuary */
    default ChatPlace inSanctuary() {
        return new Fixed(skyblock(), area(), dungeon(), true, alphaNetwork());
    }

    /** The same place, but on the Alpha network */
    default ChatPlace onAlpha() {
        return new Fixed(skyblock(), area(), dungeon(), sanctuary(), true);
    }

    /** A fixed place */
    record Fixed(boolean skyblock, String area, boolean dungeon, boolean sanctuary, boolean alphaNetwork) implements ChatPlace {
    }

    // ---- Areas (compared in lower case) ----

    Set<String> MINING = Set.of("gold mine", "deep caverns", "dwarven mines", "crystal hollows", "glacite mineshafts", "glacite mineshaft", "mineshaft");
    Set<String> FORAGING = Set.of("the park", "moonglade marsh", "torrhus canyon");
    Set<String> FORAGING_CUSTOM_TREES = Set.of("moonglade marsh", "torrhus canyon");
    Set<String> CATACOMBS = Set.of("catacombs", "dungeons", "dungeon");
    Set<String> KUUDRA = Set.of("kuudra's hollow", "kuudra");

    private static String key(String area) {
        return area == null ? "" : area.trim().toLowerCase(Locale.ROOT);
    }

    /** Has the area been read? A still unknown one does not count as outside for "outside of ..." */
    static boolean known(String area) {
        String k = key(area);
        return !k.isEmpty() && !k.equals("unknown");
    }

    static boolean isGarden(String area) {
        return key(area).equals("garden");
    }

    static boolean isMining(String area) {
        return MINING.contains(key(area));
    }

    static boolean isForaging(String area) {
        return FORAGING.contains(key(area));
    }

    static boolean isForagingCustomTrees(String area) {
        return FORAGING_CUSTOM_TREES.contains(key(area));
    }

    static boolean isMoonglade(String area) {
        return key(area).equals("moonglade marsh");
    }

    static boolean isSpiderDen(String area) {
        return key(area).equals("spider's den");
    }

    static boolean isCrystalHollows(String area) {
        return key(area).equals("crystal hollows");
    }

    static boolean isCatacombs(String area) {
        return CATACOMBS.contains(key(area));
    }

    static boolean isKuudra(String area) {
        return KUUDRA.contains(key(area));
    }

    static boolean isDarkAuction(String area) {
        return key(area).equals("dark auction");
    }

    /** The private island (also as a guest), not the Garden */
    static boolean isPrivateIsland(String area) {
        String k = key(area);
        return k.equals("private island") || k.equals("private island guest");
    }

    static boolean isCrimsonIsle(String area) {
        return key(area).equals("crimson isle");
    }
}
