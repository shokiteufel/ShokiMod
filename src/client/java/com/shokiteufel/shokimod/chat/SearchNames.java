package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.util.BazaarFlips;
import com.shokiteufel.shokimod.util.ItemNames;
import com.shokiteufel.shokimod.util.ItemValue;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.UnaryOperator;

/**
 * Die Namen hinter {@code /ahs} und {@code /bz} (Chat > Tab Complete > Item Search): Tippt man {@code /ahs glo}, soll die Liste die Gegenstaende nennen, die so heissen -
 * nicht nur Spieler, wie der Server es tut (Meldung des Users, 28.11.).
 *
 * <p>Zwei Listen, beide aus Daten, die die Mod ohnehin laedt - kein eigener Abruf, keine eigene Datei:
 * <ul>
 *   <li>{@link #auction()}: jeder Gegenstand der Item-Liste von Hypixel ({@link ItemNames}), unter seinem Anzeigenamen ("Glowstone Dust"), <b>ausser dem, was der Basar
 *       fuehrt</b> - Ware des Basars gibt es im Auktionshaus nicht (Meldung des Users, 6.12.: "im BZ soll man nur BZ finden und AH halt nur AH"); so sucht {@code /ahs}.</li>
 *   <li>{@link #bazaar()}: jede Ware des Basars ({@link ItemValue#BAZAAR}), unter dem Namen, den {@code /bz} versteht ({@link BazaarFlips#searchName}) - bei Buechern mit
 *       roemischer Zahl ("Sunset V"), derselbe Name, mit dem {@code ItemSearch} sucht.</li>
 * </ul>
 * Beide sind alphabetisch (Gross und Klein egal), ohne Doppelte und ohne Zeichen, die man nicht tippen kann. Eine Liste wird neu gebaut, wenn sich die Zahl der Eintraege in
 * ihren Quellen aendert (die Listen laden nach dem Start nach) - sonst gilt die zuletzt gebaute, denn die Vorschlaege werden bei jedem Tastendruck gefragt. Solange die
 * Quelle leer ist, ist es die Liste auch; der Befehl bekommt dann keine Vorschlaege der Mod, und die des Servers erscheinen wie sonst.
 */
public final class SearchNames {

    /** Eine gebaute Liste und woran man erkennt, dass sie noch stimmt (die Groesse der Quellen) */
    private record Built(long basis, List<String> names) {
    }

    private static volatile Built auction = new Built(-1, List.of());
    private static volatile Built bazaar = new Built(-1, List.of());

    private SearchNames() {
    }

    // ------------------------------------------------------------------ rein

    /** Ein Name, wie man ihn tippt: ohne Farbcodes, nur ASCII (Hypixel stellt manchen Namen ein Zeichen voran), einfache Leerzeichen, ohne Rand */
    static String clean(String name) {
        if (name == null) return "";
        return name.replaceAll("§.", "").replaceAll("[^\\x20-\\x7E]", "").replaceAll(" {2,}", " ").trim();
    }

    /**
     * Die Namen zu diesen Kennungen: gesaeubert, ohne leere, ohne Doppelte (Gross und Klein egal - bleibt die erste Schreibweise), alphabetisch (Gross und Klein egal).
     *
     * @param nameOf der Name zu einer Kennung, oder null, wo es keinen gibt (die Kennung wird dann uebergangen)
     */
    static List<String> namesOf(Collection<String> ids, UnaryOperator<String> nameOf) {
        TreeMap<String, String> byKey = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (String id : ids) {
            String name = clean(nameOf.apply(id));
            if (!name.isEmpty()) byKey.putIfAbsent(name, name);
        }
        return new ArrayList<>(byKey.values());
    }

    // ------------------------------------------------------------------ jetzt

    /**
     * Die Kennungen, die ins Auktionshaus gehoeren: alle der Item-Liste ausser denen, die der Basar fuehrt. Die Item-Liste von Hypixel kennt beides, Ware des Basars
     * (Enchanted Bone, Buecher, Shards ...) steht dort neben den Gegenstaenden der Auktionen; im Auktionshaus kann man sie nicht verkaufen.
     */
    static List<String> auctionIdsOf(Collection<String> ids, Collection<String> bazaarIds) {
        Set<String> sold = new HashSet<>(bazaarIds);
        List<String> out = new ArrayList<>(ids.size());
        for (String id : ids) {
            if (!sold.contains(id)) out.add(id);
        }
        return out;
    }

    /**
     * Die Namen hinter {@code /ahs}: die der Gegenstaende, die der Basar nicht fuehrt, ohne die Namen, die der Basar unter seinem Suchnamen kennt (Gross und Klein egal) -
     * so rutscht auch eine Ware nicht durch, deren Kennung in der Item-Liste anders heisst als im Basar.
     *
     * @param bazaarIds   die Kennungen des Basars; leer, solange seine Liste nicht geladen ist (dann laesst sich nichts abziehen)
     * @param bazaarNames die Namen hinter {@code /bz}
     */
    static List<String> auctionNamesOf(Collection<String> ids, Collection<String> bazaarIds, UnaryOperator<String> nameOf, Collection<String> bazaarNames) {
        Set<String> bazaarSet = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        bazaarSet.addAll(bazaarNames);
        List<String> out = new ArrayList<>();
        for (String name : namesOf(auctionIdsOf(ids, bazaarIds), nameOf)) {
            if (!bazaarSet.contains(name)) out.add(name);
        }
        return out;
    }

    /**
     * Die Namen hinter {@code /ahs}: alle Gegenstaende der Item-Liste von Hypixel, die der Basar nicht fuehrt; leer, solange die Item-Liste nicht geladen ist. Ist die Liste des
     * Basars noch nicht da, laesst sich nichts abziehen: dann steht die ganze Liste da, bis sie kommt (die Zahl ihrer Eintraege gehoert zur Pruefung, ob neu gebaut wird).
     */
    public static List<String> auction() {
        // Die Liste des Basars holt sich selbst nach; hier wird sie nur angefragt
        ItemValue.prefetch();
        Collection<String> ids = ItemNames.allIds();
        Collection<String> bazaarIds = ItemValue.BAZAAR.keys();
        long basis = ids.size() * 1_000_003L + bazaarIds.size();
        Built built = auction;
        if (built.basis() == basis) return built.names();
        // Auch eine leere Liste wird gemerkt: Solange die Quelle leer ist, gibt es nichts neu zu bauen
        Built fresh = new Built(basis, List.copyOf(auctionNamesOf(ids, bazaarIds, ItemNames::displayName, bazaar())));
        auction = fresh;
        return fresh.names();
    }

    /** Die Namen hinter {@code /bz}: alle Waren des Basars, unter ihrem Suchnamen; leer, solange die Liste des Basars nicht geladen ist */
    public static List<String> bazaar() {
        // Die Liste des Basars holt sich selbst nach; hier wird sie nur angefragt
        ItemValue.prefetch();
        Collection<String> ids = ItemValue.BAZAAR.keys();
        // Der Suchname haengt auch an der Item-Liste (ohne sie baut er ihn aus der Kennung): Aendert sich deren Groesse, aendern sich vielleicht die Namen
        long basis = ids.size() * 1_000_003L + ItemNames.allIds().size();
        Built built = bazaar;
        if (built.basis() == basis) return built.names();
        Built fresh = new Built(basis, List.copyOf(namesOf(ids, BazaarFlips::searchName)));
        bazaar = fresh;
        return fresh.names();
    }
}
