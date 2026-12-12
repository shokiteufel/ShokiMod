package com.shokiteufel.shokimod.data;

/**
 * Your own Slayer boss: a fixed entry that is not in the mob list.
 *
 * How your own boss is recognized is described in EntityHighlightManager.markOwnSlayerBoss. Hypixel used to hang a line
 * "Spawned by: <Name>" below every Slayer boss; today it is mainly the ordinary mobs of the quest that carry it, and on your own
 * boss there is only "SLAYER BOSS" and the remaining time. The line is therefore only read next to the tag of a boss, and
 * if it is missing, the sidebar decides ("Slay the boss!"). SkyHanni and Skyblocker read the same line.
 *
 * Shown are the outline and, if wanted, a line to the boss. Box and name tag are not part of it.
 */
public final class SlayerBossTarget implements MobVisual {

    public static final SlayerBossTarget INSTANCE = new SlayerBossTarget();

    private static final String MARKER = "Spawned by:";

    /**
     * The names of the Slayer bosses. Only they make a tag the tag of a boss: the skull in front of it is on every
     * undead, also on the ordinary mobs of the quest, and those likewise carry "Spawned by: <me>"
     * (seen like this: "Crypt Ghoul" with the player's line).
     *
     * <p>"Packmaster Soul" is the boss of tier 5 of Sven (Alpha server, 21.11.): tag "[Lv487] ☠ Packmaster Soul 13.1M/40M❤". It
     * stands there in five forms - the real boss and four doubles that carry the same owner ("Name's SLAYER BOSS") but
     * their own names and levels ("[Lv356] ☠ Ranger Wolf ..."). So the owner does not distinguish them, the name does: only the tag
     * of the real boss names "Packmaster Soul", those of the doubles carry other names and drop out of the search.
     */
    private static final String[] BOSS_NAMES = {
            "Revenant Horror", "Atoned Horror", "Tarantula Broodfather", "Conjoined Brood", "Sven Packmaster", "Packmaster Soul",
            "Voidgloom Seraph", "Inferno Demonlord", "Riftstalker Bloodfiend", "Bloodfiend"};

    private SlayerBossTarget() {
    }

    /** Does the text name a Slayer boss? The skull alone says nothing: it is on every undead */
    public static boolean isBossName(String text) {
        if (text == null) return false;
        for (int n = 0; n < BOSS_NAMES.length; n++) {
            if (text.contains(BOSS_NAMES[n])) return true;
        }
        return false;
    }

    /** Should the boss be outlined? */
    public static boolean enabled() {
        return ModConfig.INSTANCE.slayer.highlightOwnBoss;
    }

    /** Does it have to be searched for at all - for the outline, the line or the Sven T5 Helper? */
    public static boolean scanning() {
        return ModConfig.INSTANCE.slayer.highlightOwnBoss || ModConfig.INSTANCE.slayer.lineToBoss || SvenT5.helper();
    }

    /** "SchiggyMobil's SLAYER BOSS": that is how the owner is shown above their boss today */
    private static final java.util.regex.Pattern OWNER_LINE =
            java.util.regex.Pattern.compile("^(?:\\[[^\\]]*\\]\\s*)?([A-Za-z0-9_]{1,16})(?:['’]s|['’])\\s+SLAYER BOSS$");

    /**
     * The owner from a line "Name's SLAYER BOSS" or "Spawned by: Name" - without color codes and without a rank in square brackets.
     * Null if the line is not such a line.
     */
    public static String owner(String rawName) {
        if (rawName == null) return null;
        String clean = COLOUR_CODE.matcher(rawName).replaceAll("");
        java.util.regex.Matcher line = OWNER_LINE.matcher(clean.trim());
        if (line.matches()) return line.group(1);
        int at = clean.indexOf(MARKER);
        if (at < 0) return null;

        String name = clean.substring(at + MARKER.length()).trim();
        // A rank does not belong to the name: "[MVP+] Name"
        while (name.startsWith("[")) {
            int close = name.indexOf(']');
            if (close < 0) break;
            name = name.substring(close + 1).trim();
        }
        // Player names have no space; what comes after it is extra
        int space = name.indexOf(' ');
        if (space > 0) name = name.substring(0, space);
        return name.isEmpty() ? null : name;
    }

    /** Does the owner line belong to the player with this name? */
    public static boolean isOwn(String rawName, String ownName) {
        if (ownName == null || ownName.isEmpty()) return false;
        String owner = owner(rawName);
        return owner != null && owner.equalsIgnoreCase(ownName);
    }

    /** Pure: what the lines at a boss say about the owner */
    public static SlayerOwnBoss.Owner ownerOf(java.util.List<String> lines, String ownName) {
        boolean other = false;
        for (String line : lines) {
            if (isOwn(line, ownName)) return SlayerOwnBoss.Owner.MINE;
            if (owner(line) != null) other = true;
        }
        return other ? SlayerOwnBoss.Owner.OTHER : SlayerOwnBoss.Owner.UNKNOWN;
    }

    @Override
    public String label() {
        return "Own Slayer boss";
    }

    @Override
    public int glowColorRGB() {
        return ModConfig.INSTANCE.slayer.highlightColourRGB();
    }

    @Override
    public boolean highlight() {
        return enabled();
    }

    @Override
    public boolean tracer() {
        return ModConfig.INSTANCE.slayer.lineToBoss;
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
