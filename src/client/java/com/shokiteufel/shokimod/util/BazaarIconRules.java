package com.shokiteufel.shokimod.util;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Inventory > Bazaar > Custom icons: die Regeln, welcher Knopf im Fenster des Basars ein anderes Bild bekommt - rein, ohne Minecraft-Typen.
 *
 * <p>Wunsch des Users (5.12., zwei Bilder: eine Produktseite "Shards -> Abyssal Miner Shard" und die Kategorie "Bazaar -> Farming"): Die zwei Knoepfe rechts neben dem Produkt - links
 * "Create Buy Order" (eine gefuellte Karte), rechts "Create Sell Offer" (eine leere Karte) - sollen ein Zettel mit "Buy" und ein Zettel mit "Sell" sein, "damit man es besser erkennt",
 * bei jedem Produkt; und die Karte in der unteren Reihe links von der Fackel soll ein passenderes Bild fuer "Historie" bekommen.
 *
 * <p>Die Namen "Create Buy Order" und "Create Sell Offer" stehen so bei Skyblocker ({@code BazaarOrderTracker}). Wie die Karte neben der Fackel heisst, ist nicht belegt (am Spiel
 * nicht gesehen): Sie wird am Namen erkannt, wenn er "History" enthaelt, sonst an der Lage - eine Karte, hinter der in derselben Reihe eine Fackel liegt.
 */
public final class BazaarIconRules {

    /** Welches Bild ein Platz bekommt */
    public enum Kind {
        /** Nichts aendert sich */
        NONE,
        /** Create Buy Order: ein Zettel mit "Buy" */
        BUY,
        /** Create Sell Offer: ein Zettel mit "Sell" */
        SELL,
        /** Die Karte neben der Fackel: ein Bild fuer die Historie */
        HISTORY
    }

    /** Ein belegter Platz des Fensters, so wie die Suche ihn braucht: Nummer, ist es eine Karte?, ist es eine Fackel?, Name (mit Farbcodes) */
    public record Info(int index, boolean map, boolean torch, String name) {
    }

    static final String BUY_NAME = "Create Buy Order";
    static final String SELL_NAME = "Create Sell Offer";
    private static final int COLUMNS = 9;

    private BazaarIconRules() {
    }

    /** Ein Name ohne Farbcodes und ohne Rand */
    static String clean(String name) {
        return name == null ? "" : name.replaceAll("§.", "").trim();
    }

    /**
     * Ist das ein Fenster des Basars? Alle seine Seiten tragen " ➜ " im Titel (die Kategorie "Bazaar -> Farming", die Produktseite "Shards -> Abyssal Miner Shard"); die Hauptseite
     * heisst "Bazaar". Auch die Auftragsliste ("Your Bazaar Orders") enthaelt das Wort.
     */
    public static boolean isBazaarTitle(String title) {
        String clean = clean(title);
        return clean.contains(" ➜ ") || clean.contains("Bazaar");
    }

    /** Was der Name allein sagt: "Create Buy Order" ist BUY, "Create Sell Offer" SELL, ein Name mit "History" HISTORY; sonst NONE */
    public static Kind kindOfName(String name) {
        String clean = clean(name);
        if (clean.equalsIgnoreCase(BUY_NAME)) return Kind.BUY;
        if (clean.equalsIgnoreCase(SELL_NAME)) return Kind.SELL;
        if (clean.toLowerCase(Locale.ROOT).contains("history")) return Kind.HISTORY;
        return Kind.NONE;
    }

    /**
     * Welcher Platz bekommt welches Bild? Zuerst der Name; hat er nichts zu sagen, gilt eine Karte, hinter der in derselben Reihe eine Fackel liegt, als Historie (die Karte links von der
     * Fackel in der unteren Reihe). Eine Karte am Ende der Reihe hat keinen Platz mehr rechts neben sich.
     *
     * @param slots die belegten Plaetze des Fensters (ohne das Inventar des Spielers)
     * @return Nummer des Platzes -> Bild; nur Plaetze, die ein anderes Bild bekommen
     */
    public static Map<Integer, Kind> kinds(List<Info> slots) {
        Map<Integer, Kind> out = new HashMap<>();
        if (slots == null) return out;
        Set<Integer> torches = new HashSet<>();
        for (Info slot : slots) if (slot != null && slot.torch()) torches.add(slot.index());
        for (Info slot : slots) {
            if (slot == null) continue;
            Kind byName = kindOfName(slot.name());
            if (byName != Kind.NONE) {
                out.put(slot.index(), byName);
            } else if (slot.map() && (slot.index() + 1) % COLUMNS != 0 && torches.contains(slot.index() + 1)) {
                out.put(slot.index(), Kind.HISTORY);
            }
        }
        return out;
    }
}
