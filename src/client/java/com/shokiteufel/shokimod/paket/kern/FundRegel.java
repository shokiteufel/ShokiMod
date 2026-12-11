package com.shokiteufel.shokimod.paket.kern;

/**
 * Wann ist ein Zugang ein Fund? Die einzige Regel, die aus den Ursachen des {@link Kern}s den Profit-Tracker speist.
 *
 * <p>Grundsatz: Ein Zugang ist ein Fund, wenn der Server ihn gegeben hat und kein eigener Schritt (Klick, Kauf, Befehl, Umzug, Wurf,
 * Rückgabe) ihn erklärt. Dann zählt er, auch wenn die Quelle unbekannt bleibt. Bei offenem Menü braucht es einen positiven Beleg
 * (Mob-Tod, Aufsammeln): dort ist die Antwort auf einen eigenen Klick nicht auszuschließen, ein Kauf oder eine Abholung darf kein Fund sein.
 */
public final class FundRegel {
    private FundRegel() {
    }

    /**
     * Was ein Dungeon-Lauf selbst verteilt: die Fähigkeiten der gewählten Klasse ("MAGE_DUNGEON_ABILITY_1", "_3") und die Dungeon-Tränke
     * ("POTION_DUNGEON;5"). Der Server legt sie zu Beginn und nach einer Wiederbelebung neu ins Inventar (ohne uuid, darum sieht es wie ein
     * neuer Zugang aus). Beute ist das nie. Gemessen am Dungeon-Lauf von Schiggy am 09.11. (Catacombs Floor V, ein Tod mit Revive Stone):
     * zwei Fähigkeiten und zwei Tränke standen als Fund im Profit-Tracker.
     */
    static boolean verteiltDerDungeonSelbst(String id) {
        return id != null && (id.contains("_DUNGEON_ABILITY_") || id.startsWith("POTION_DUNGEON"));
    }

    public static boolean istFund(Kern.Zugang z) {
        // Rüstung am Körper ist nie Beute, egal was der Kern als Ursache annimmt (nach einem Mob-Tod hätte ein Neusenden "Mob-Drop" geheißen).
        // Auch bei offenem Menü: Der Platz ist immer der des Spielerinventars, und die Container-Nummer nennt dann nur das Fenster, das offen ist
        // (Schiggy 09.11., 19:12: Magma Lord Chestplate/Leggings/Boots standen als "mob drop" im Tracker, weil der Wechsel des Sets bei offenem
        // Fenster 12 kam und gerade ein Mob starb)
        if (Kern.AUSRUESTUNGS_PLAETZE.contains(z.platz())) {
            return false;
        }
        if (verteiltDerDungeonSelbst(z.id())) {
            return false;
        }
        return switch (z.ursache()) {
            case MOB_DROP, MEHRERE_TODE, AUFGESAMMELT -> true;
            // Ein Pet Item ohne jeden Beleg ist fast immer das alte aus einem Tausch (kein Chat, kein Klick); echte Pet-Item-Beute meldet
            // Hypixel als Drop-Zeile, die der Profit-Tracker aus dem Chat nachträgt (siehe FundBuch), oder sie kommt von einem Mob-Tod
            case UNBEKANNT -> z.container() == 0 && !PetItems.ist(z.id());
            case KAUF, KLICK_ANTWORT, UMZUG, RUECKKEHR, WURF, RESYNC, MEHRDEUTIG -> false;
        };
    }

    /** Der Gebietsname der eigenen Insel, wie ihn die Area-Zeile der Tab-Liste nennt. */
    static final String EIGENE_INSEL = "Private Island";

    /**
     * Auf der eigenen Insel zählt nur, was ein Mob gibt. Was man dort aufhebt oder ohne erkennbare Quelle bekommt, ist die eigene Ware: ein
     * abgebauter Beacon V (74 Mio. Coins) landete als "RARE DROP" im Tracker und in der Gildenmeldung (Schiggy 11.12.), und Beacons fallen
     * von keinem Mob. Die Insel hat nichts zu verteilen: Boss und Beute gibt es dort nicht, nur den Mob, den man selbst herangeangelt hat.
     */
    public static boolean eigeneWare(Kern.Zugang z, String gebiet) {
        if (gebiet == null || !EIGENE_INSEL.equals(gebiet.trim())) {
            return false;
        }
        return z.ursache() == Kern.Ursache.AUFGESAMMELT || z.ursache() == Kern.Ursache.UNBEKANNT;
    }

    /** Wie {@link #istFund(Kern.Zugang)}, aber mit dem Gebiet: auf der eigenen Insel zählt nur ein Mob-Drop. */
    public static boolean istFund(Kern.Zugang z, String gebiet) {
        return istFund(z) && !eigeneWare(z, gebiet);
    }

    /** Ein kurzer Name für das Log und die Quelle im Profit-Tracker. */
    public static String quelle(Kern.Ursache u) {
        return switch (u) {
            case MOB_DROP -> "mob drop";
            case MEHRERE_TODE -> "mob drop (several kills)";
            case AUFGESAMMELT -> "picked up";
            case UNBEKANNT -> "server (source unknown)";
            default -> u.name().toLowerCase(java.util.Locale.ROOT);
        };
    }
}
