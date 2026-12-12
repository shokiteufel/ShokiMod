package com.shokiteufel.shokimod.sprung;

import com.shokiteufel.shokimod.data.ModConfig.LeapCustomType;
import com.shokiteufel.shokimod.data.ModConfig.LeapOrder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The order of the teammates in the Leap Menu, one to one after {@code LeapMenu.sortTeammates} and {@code odinSorting} from NoammAddons (CC0).
 * Pure calculation.
 */
public final class SprungSortierung {

    /** The places Odin provides for each own class: first the class at place 1, then the one at place 2 and so on */
    private static final Map<SprungKlasse, List<SprungKlasse>> ODIN = Map.of(
            SprungKlasse.ARCHER, List.of(SprungKlasse.MAGE, SprungKlasse.BERSERK, SprungKlasse.HEALER, SprungKlasse.TANK),
            SprungKlasse.MAGE, List.of(SprungKlasse.ARCHER, SprungKlasse.BERSERK, SprungKlasse.HEALER, SprungKlasse.TANK),
            SprungKlasse.BERSERK, List.of(SprungKlasse.ARCHER, SprungKlasse.MAGE, SprungKlasse.HEALER, SprungKlasse.TANK),
            SprungKlasse.HEALER, List.of(SprungKlasse.ARCHER, SprungKlasse.BERSERK, SprungKlasse.MAGE, SprungKlasse.TANK),
            SprungKlasse.TANK, List.of(SprungKlasse.ARCHER, SprungKlasse.BERSERK, SprungKlasse.HEALER, SprungKlasse.MAGE));

    private SprungSortierung() {
    }

    /**
     * @param spieler     who is to be sorted (stays unchanged)
     * @param modus       the "Leap Order" choice
     * @param eigene      your own class (for Odin), or null
     * @param typ         whether the custom order names names or classes
     * @param reihenfolge the custom order, in lower case (see {@link #liste})
     */
    public static List<SprungSpieler> sortieren(List<SprungSpieler> spieler, LeapOrder modus, SprungKlasse eigene, LeapCustomType typ,
                                                List<String> reihenfolge) {
        List<SprungSpieler> aus = new ArrayList<>(spieler);
        switch (modus) {
            case CLASS -> aus.sort(Comparator.<SprungSpieler>comparingInt(s -> s.klasse.ordinal()).thenComparing(s -> s.name));
            case NAME -> aus.sort(Comparator.comparing(s -> s.name));
            case ODIN -> {
                return odin(spieler, eigene);
            }
            case CUSTOM -> aus.sort(eigene(typ, reihenfolge));
            case NONE -> {
                // the order of the tab list
            }
        }
        return aus;
    }

    /**
     * The custom order: whoever is in the list comes before all others, in the list's order; whoever is equally far up (or not
     * in it at all), by name or class A-Z.
     */
    private static Comparator<SprungSpieler> eigene(LeapCustomType typ, List<String> reihenfolge) {
        boolean nachName = typ == LeapCustomType.NAME;
        return (a, b) -> {
            String ka = schluessel(a, nachName);
            String kb = schluessel(b, nachName);
            int ia = reihenfolge.indexOf(ka);
            int ib = reihenfolge.indexOf(kb);
            int pa = ia == -1 ? Integer.MAX_VALUE : ia;
            int pb = ib == -1 ? Integer.MAX_VALUE : ib;
            if (pa != pb) return Integer.compare(pa, pb);
            return ka.compareTo(kb);
        };
    }

    private static String schluessel(SprungSpieler s, boolean nachName) {
        return nachName ? s.name.toLowerCase(Locale.ROOT) : s.klasse.klein();
    }

    /**
     * Odin's order: the four places each belong to one class (according to your own class); whoever does not fit there, or whose place is already
     * taken, moves up into the free ones. Without a known own class it stays as it is.
     */
    static List<SprungSpieler> odin(List<SprungSpieler> spieler, SprungKlasse eigene) {
        List<SprungKlasse> noetig = eigene == null ? null : ODIN.get(eigene);
        if (noetig == null) return new ArrayList<>(spieler);

        SprungSpieler[] viertel = new SprungSpieler[4];
        List<SprungSpieler> zweite = new ArrayList<>();
        for (SprungSpieler s : spieler) {
            int bevorzugt = noetig.indexOf(s.klasse);
            if (bevorzugt != -1 && bevorzugt < 4 && viertel[bevorzugt] == null) {
                viertel[bevorzugt] = s;
            } else {
                zweite.add(s);
            }
        }
        for (int i = 0; i < viertel.length; i++) {
            if (viertel[i] == null && !zweite.isEmpty()) viertel[i] = zweite.remove(0);
        }
        List<SprungSpieler> aus = new ArrayList<>(spieler.size());
        for (SprungSpieler s : viertel) {
            if (s != null) aus.add(s);
        }
        aus.addAll(zweite);
        return aus;
    }

    /** The line "Anna, bob ,, Mage" as a list in lower case, without empty entries: [anna, bob, mage] */
    public static List<String> liste(String text) {
        List<String> aus = new ArrayList<>();
        if (text == null) return aus;
        for (String teil : text.split(",")) {
            String t = teil.strip().toLowerCase(Locale.ROOT);
            if (!t.isEmpty()) aus.add(t);
        }
        return aus;
    }
}
