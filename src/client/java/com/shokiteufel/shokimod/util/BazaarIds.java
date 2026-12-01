package com.shokiteufel.shokimod.util;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Aus dem Namen einer Ware im Basar die Kennungen, unter denen der Basar sie fuehrt.
 *
 * Die Liste der Items bei Hypixel ({@link ItemNames}) kennt die meisten Waren beim Namen - "Enchanted Brown Mushroom" ist
 * ENCHANTED_BROWN_MUSHROOM. Drei Sorten stehen dort nicht, der Basar fuehrt sie aber: die Shards ("Sprawl Shard" ist SHARD_SPRAWL), die Essenzen
 * ("Gold Essence" ist ESSENCE_GOLD) und die verzauberten Buecher ("Sharpness VI" ist ENCHANTMENT_SHARPNESS_6, "Wisdom V" ist
 * ENCHANTMENT_ULTIMATE_WISDOM_5 - bei den Ultimates fehlt das ULTIMATE im Namen). In den Auftragslisten des Basars tragen die Stuecke keine Kennung in sich;
 * ohne diese Ableitung fanden Order helper und Preiszeilen dort keinen Preis, gerade bei diesen dreien.
 *
 * <p>Die Ableitung raet: Sie nennt alle Kennungen, die der Name ergeben kann. Welche es im Basar wirklich gibt, entscheidet der, der sie benutzt -
 * er nimmt die erste mit einem Preis.
 */
public final class BazaarIds {

    /** Ein Name, der auf eine Stufe endet: "Sharpness VI", "Turbo-Wheat V" (grosse roemische Zahl oder bis zu zwei Ziffern) */
    private static final Pattern LEVEL = Pattern.compile("^(.+?)\\s+([IVXLC]+|\\d{1,2})$");

    /**
     * Buecher, die im Spiel anders heissen als im Basar: Hypixel hat den Namen geaendert, die Kennung ist geblieben. "Pyroclasm VI" liegt im Basar als
     * ENCHANTMENT_MAGMARIZER_6 (Skyblocker schreibt zu "magmarizer" ebenfalls "Pyroclasm"). Ebenso "Looting VII": Hypixel hat Looting ersetzt, die Stufen 6 und 7 handelt der Basar
     * als ENCHANTMENT_LOOTING_NEW_6 und _7 (die alten ENCHANTMENT_LOOTING_1 bis _7 stehen noch in seiner Liste, ohne Preis). Schluessel: der Name im Spiel, Wert: der Name in der
     * Kennung. Eine Stufe, die es unter dem neuen Namen nicht gibt (Looting V), faellt bei der Preissuche auf die alte Kennung zurueck: Die Ableitung nennt beide, der Preis entscheidet.
     */
    private static final Map<String, String> RENAMED_BOOKS = Map.of("PYROCLASM", "MAGMARIZER", "LOOTING", "LOOTING_NEW");

    private BazaarIds() {
    }

    /** Der Name, den die Kennung im Basar fuer ein Buch traegt: "PYROCLASM" ist MAGMARIZER, alles andere bleibt, wie es ist ({@code key} gross, mit Unterstrichen) */
    public static String idKeyOfBook(String key) {
        if (key == null) return "";
        String id = RENAMED_BOOKS.get(key);
        return id == null ? key : id;
    }

    /** Der Rueckweg: der Name im Spiel zu einem Namen aus der Kennung ("MAGMARIZER" ist PYROCLASM), sonst derselbe */
    public static String gameKeyOfBook(String key) {
        if (key == null) return "";
        for (Map.Entry<String, String> entry : RENAMED_BOOKS.entrySet()) {
            if (entry.getValue().equals(key)) return entry.getKey();
        }
        return key;
    }

    /**
     * Wie der Basar einen Namen schreibt: gross, ohne Hochkomma, jede Folge von Zeichen, die keine Buchstaben und Ziffern sind, als ein Unterstrich
     * ("Turbo-Wheat" wird TURBO_WHEAT, "Jerry's Stick" wird JERRYS_STICK).
     */
    static String key(String name) {
        if (name == null) return "";
        String s = name.replace("'", "").replace("’", "").toUpperCase(Locale.ROOT);
        s = s.replaceAll("[^A-Z0-9]+", "_");
        int from = 0;
        int to = s.length();
        while (from < to && s.charAt(from) == '_') from++;
        while (to > from && s.charAt(to - 1) == '_') to--;
        return s.substring(from, to);
    }

    /** Die Kennungen, die sich allein aus dem Schreiben des Namens ergeben (ohne die Liste der Items). Ohne Farbcodes, ohne Doppelte, die wahrscheinlichste zuerst */
    static List<String> derived(String name) {
        if (name == null) return List.of();
        String clean = name.replaceAll("§.", "").trim();
        if (clean.isEmpty()) return List.of();
        Set<String> out = new LinkedHashSet<>();

        if (clean.endsWith(" Shard")) {
            String base = key(clean.substring(0, clean.length() - " Shard".length()));
            if (!base.isEmpty()) {
                out.add("SHARD_" + base);
                out.add(base + "_SHARD");
            }
        }
        if (clean.endsWith(" Essence")) {
            String base = key(clean.substring(0, clean.length() - " Essence".length()));
            if (!base.isEmpty()) out.add("ESSENCE_" + base);
        }
        Matcher m = LEVEL.matcher(clean);
        if (m.matches()) {
            int level = SkillLevels.romanToDecimal(m.group(2));
            String base = key(m.group(1));
            if (level > 0 && !base.isEmpty()) {
                // Heisst das Buch im Basar anders als im Spiel, steht die Kennung des Basars vorn
                String inBazaar = idKeyOfBook(base);
                if (!inBazaar.equals(base)) {
                    out.add("ENCHANTMENT_" + inBazaar + "_" + level);
                    out.add("ENCHANTMENT_ULTIMATE_" + inBazaar + "_" + level);
                }
                out.add("ENCHANTMENT_" + base + "_" + level);
                out.add("ENCHANTMENT_ULTIMATE_" + base + "_" + level);
            }
        }
        String plain = key(clean);
        if (!plain.isEmpty()) out.add(plain);
        return List.copyOf(out);
    }

    /** Alle Kennungen zu einem Namen: erst die der Liste der Items, dann die abgeleiteten. Leer nur bei einem leeren Namen */
    public static List<String> candidates(String name) {
        return candidates(name, ShardProfitData::bazaarIdOfName);
    }

    /**
     * Wie {@link #candidates(String)}, mit der Frage nach den Shard-Daten von aussen (fuer die Pruefung). Bei einem Namen auf " Shard" steht die Kennung aus den Shard-Daten an erster
     * Stelle: Der Basar fuehrt manche Shards noch unter ihrem alten Namen ("Bogged Shard" ist SHARD_SEA_ARCHER), und das raet keine Ableitung aus dem Namen.
     */
    static List<String> candidates(String name, UnaryOperator<String> shardIdOfName) {
        Set<String> out = new LinkedHashSet<>();
        String known = shardDataId(name, shardIdOfName);
        if (known != null) out.add(known);
        out.addAll(ItemNames.idsFor(name));
        out.addAll(derived(name));
        return List.copyOf(out);
    }

    /** Rein: Die Kennung aus den Shard-Daten zu einem Namen auf " Shard" ("Bogged Shard" -> SHARD_SEA_ARCHER), oder null - bei einem anderen Namen oder einem, den die Daten nicht kennen */
    static String shardDataId(String name, UnaryOperator<String> shardIdOfName) {
        if (name == null) return null;
        String clean = name.replaceAll("§.", "").trim();
        if (!clean.endsWith(" Shard")) return null;
        String known = shardIdOfName.apply(clean.substring(0, clean.length() - " Shard".length()).trim());
        return known == null || known.isBlank() ? null : known;
    }
}
