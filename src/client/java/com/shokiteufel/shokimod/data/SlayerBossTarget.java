package com.shokiteufel.shokimod.data;

/**
 * Der eigene Slayer-Boss: ein fester Eintrag, der nicht in der Mob-Liste steht.
 *
 * Woran der eigene Boss erkannt wird, steht in EntityHighlightManager.markOwnSlayerBoss. Hypixel hängte früher unter jeden
 * Slayer-Boss eine Zeile "Spawned by: <Name>"; heute tragen sie vor allem die gewöhnlichen Mobs der Quest, und beim eigenen
 * Boss steht nur "SLAYER BOSS" und die Restzeit da. Die Zeile wird deshalb nur noch neben dem Schild eines Bosses gelesen, und
 * fehlt sie, entscheidet die Seitenleiste ("Slay the boss!"). SkyHanni und Skyblocker lesen dieselbe Zeile.
 *
 * Gezeigt wird der Umriss und, wenn man will, eine Linie zum Boss. Kasten und Namensschild gehören nicht dazu.
 */
public final class SlayerBossTarget implements MobVisual {

    public static final SlayerBossTarget INSTANCE = new SlayerBossTarget();

    private static final String MARKER = "Spawned by:";

    /**
     * Die Namen der Slayer-Bosse. Nur sie machen ein Schild zum Schild eines Bosses: Der Totenkopf davor steht auf jedem
     * Untoten, auch auf den gewöhnlichen Mobs der Quest, und die tragen ebenfalls "Spawned by: <ich>"
     * (so gesehen: "Crypt Ghoul" mit der Zeile des Spielers).
     *
     * <p>"Packmaster Soul" ist der Boss der Stufe 5 von Sven (Alpha-Server, 21.11.): Schild "[Lv487] ☠ Packmaster Soul 13.1M/40M❤". Er
     * steht in fünf Gestalten da - dem echten Boss und vier Doppelgängern, die denselben Besitzer ("Name's SLAYER BOSS") tragen, aber
     * eigene Namen und Stufen ("[Lv356] ☠ Ranger Wolf ..."). Der Besitzer unterscheidet sie also nicht, der Name tut es: Nur das Schild
     * des echten Bosses nennt "Packmaster Soul", die der Doppelgänger tragen andere Namen und fallen aus der Suche.
     */
    private static final String[] BOSS_NAMES = {
            "Revenant Horror", "Atoned Horror", "Tarantula Broodfather", "Conjoined Brood", "Sven Packmaster", "Packmaster Soul",
            "Voidgloom Seraph", "Inferno Demonlord", "Riftstalker Bloodfiend", "Bloodfiend"};

    private SlayerBossTarget() {
    }

    /** Nennt der Text einen Slayer-Boss? Der Totenkopf allein sagt nichts: Er steht auf jedem Untoten */
    public static boolean isBossName(String text) {
        if (text == null) return false;
        for (int n = 0; n < BOSS_NAMES.length; n++) {
            if (text.contains(BOSS_NAMES[n])) return true;
        }
        return false;
    }

    /** Soll der Boss umrissen werden? */
    public static boolean enabled() {
        return ModConfig.INSTANCE.slayer.highlightOwnBoss;
    }

    /** Muss überhaupt nach ihm gesucht werden - für den Umriss, die Linie oder den Sven T5 Helper? */
    public static boolean scanning() {
        return ModConfig.INSTANCE.slayer.highlightOwnBoss || ModConfig.INSTANCE.slayer.lineToBoss || SvenT5.helper();
    }

    /** "SchiggyMobil's SLAYER BOSS": so steht der Besitzer heute über seinem Boss */
    private static final java.util.regex.Pattern OWNER_LINE =
            java.util.regex.Pattern.compile("^(?:\\[[^\\]]*\\]\\s*)?([A-Za-z0-9_]{1,16})(?:['’]s|['’])\\s+SLAYER BOSS$");

    /**
     * Der Besitzer aus einer Zeile "Name's SLAYER BOSS" oder "Spawned by: Name" - ohne Farbcodes und ohne einen Rang in eckigen Klammern.
     * Null, wenn die Zeile keine solche ist.
     */
    public static String owner(String rawName) {
        if (rawName == null) return null;
        String clean = COLOUR_CODE.matcher(rawName).replaceAll("");
        java.util.regex.Matcher line = OWNER_LINE.matcher(clean.trim());
        if (line.matches()) return line.group(1);
        int at = clean.indexOf(MARKER);
        if (at < 0) return null;

        String name = clean.substring(at + MARKER.length()).trim();
        // Ein Rang gehört nicht zum Namen: "[MVP+] Name"
        while (name.startsWith("[")) {
            int close = name.indexOf(']');
            if (close < 0) break;
            name = name.substring(close + 1).trim();
        }
        // Spielernamen haben kein Leerzeichen; was dahinter steht, ist Beiwerk
        int space = name.indexOf(' ');
        if (space > 0) name = name.substring(0, space);
        return name.isEmpty() ? null : name;
    }

    /** Gehört die Besitzerzeile dem Spieler mit diesem Namen? */
    public static boolean isOwn(String rawName, String ownName) {
        if (ownName == null || ownName.isEmpty()) return false;
        String owner = owner(rawName);
        return owner != null && owner.equalsIgnoreCase(ownName);
    }

    /** Rein: Was die Zeilen bei einem Boss über den Besitzer sagen */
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
