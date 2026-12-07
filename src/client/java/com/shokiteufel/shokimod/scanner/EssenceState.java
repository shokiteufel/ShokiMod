package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.ShokiMod;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Wie viel Essence man hat - abgelesen aus der Tab-Liste.
 *
 * Essence ist kein Gegenstand. Sie liegt im Profil, nicht im Inventar und nicht in
 * einem Sack, und Hypixel schreibt beim Abbauen auch keine Chatzeile dazu. Der
 * Inventar-Vergleich, an dem Profit-Tracker und Schacht-Bilanz hängen, sieht sie
 * deshalb nie - wer Knochenblöcke abbaut, bekommt Fossil Essence und im Kasten
 * steht nichts.
 *
 * Die Tab-Liste kennt den Stand dagegen, sobald das Essence-Widget an ist:
 *
 * <pre>
 * Essence
 *  Fossil: 1,234
 *  Undead: 28,439
 * </pre>
 *
 * Gemeldet wird nicht der Stand, sondern sein Zuwachs: Wer von 1.200 auf 1.234 geht,
 * hat 34 gefunden. Der erste gelesene Stand zählt nie mit - sonst stünde beim
 * Einloggen das ganze Profil als Fund im Kasten.
 *
 * Die Zuordnung "Fossil" zu ESSENCE_FOSSIL macht die Mod selbst: Der Basar führt
 * jede Sorte unter ESSENCE_<NAME>, und so wird aus der Zeile eine Ware mit Preis.
 *
 * Wer das Widget nicht anhat, wird trotzdem gezählt - dann aus der Action Bar, wo beim
 * Abbauen "+3 Fossil Essence" über der Hotbar steht. Das ist die ungenauere Quelle:
 * Dasselbe Segment steht mehrere Sekunden, also zählen zwei gleich große Gewinne
 * direkt hintereinander als einer. Sobald das Widget etwas liefert, gilt nur es - zwei
 * Quellen gleichzeitig würden denselben Fund zweimal zählen.
 */
public final class EssenceState {

    /** Die Überschrift des Widgets */
    private static final Pattern HEADER = Pattern.compile("^\\s*Essence\\s*:?\\s*$", Pattern.CASE_INSENSITIVE);
    /**
     * Eine Zeile darunter: " Fossil: 1,234".
     *
     * Abgekürzte Zahlen wie "17k" fallen durch - sie hätten keine Genauigkeit, und
     * ein Zuwachs daraus wäre geraten.
     */
    private static final Pattern LINE = Pattern.compile("^\\s*(?<type>[A-Za-z ]{3,20}):\\s*(?<amount>[\\d,.]+)\\s*$");
    /** Weiter als so viele Zeilen unter der Überschrift steht keine Sorte mehr */
    private static final int MAX_LINES = 20;

    /**
     * Ein Zugang in der Action Bar: "+3 Fossil Essence".
     *
     * Er steht zwischen Leben, Abwehr und Mana, deshalb wird überall in der Zeile
     * gesucht und nicht am Anfang verankert.
     */
    private static final Pattern BAR_GAIN = Pattern.compile(
            "\\+(?<amount>[\\d,]+)\\s+(?<type>[A-Za-z]+(?: [A-Za-z]+)?)\\s+Essence\\b");
    /**
     * So lange nach dem letzten Blick in das Widget gilt nur das Widget.
     *
     * Die Tab-Liste ändert sich ohnehin dauernd - Uhrzeit, Powder, Mitspieler -, also
     * wird darin auch dauernd gelesen. Eine Minute Nachlauf deckt eine Pause ab und
     * merkt trotzdem, wenn jemand das Widget abschaltet.
     */
    private static final long WIDGET_TRUST_MILLIS = 60_000L;

    /** Wann das Widget zuletzt etwas hergab */
    private static long widgetSeenAt;
    /** Der letzte in der Action Bar gesehene Zugang je Sorte, gegen das Dauer-Segment */
    private static final Map<String, Integer> lastBarGain = new LinkedHashMap<>();

    /** Der zuletzt gelesene Stand je Sorte */
    private static final Map<String, Long> totals = new LinkedHashMap<>();

    private EssenceState() {
    }

    /** Beim Wechsel des Profils oder der Welt gilt der nächste Stand wieder als Anfang */
    public static void reset() {
        totals.clear();
        lastBarGain.clear();
        widgetSeenAt = 0L;
    }

    /** Liefert das Widget gerade Zahlen? Dann ist die Action Bar nicht nötig */
    public static boolean widgetInUse() {
        return widgetSeenAt > 0L && System.currentTimeMillis() - widgetSeenAt < WIDGET_TRUST_MILLIS;
    }

    /**
     * Die Action Bar lesen, wenn das Widget aus ist.
     *
     * Dasselbe Segment kommt in jedem Tick wieder an, solange es steht - gezählt wird
     * deshalb nur, was sich gegenüber dem letzten Mal geändert hat. Verschwindet es,
     * wird die Sorte vergessen, damit derselbe Betrag später wieder zählt.
     *
     * @return was dazugekommen ist, als Ware und Stückzahl
     */
    public static Map<String, Integer> processActionBar(String text) {
        if (text == null || text.isEmpty() || !text.contains("Essence")) {
            // Kein Segment mehr da: Der nächste gleich große Zugang zählt wieder
            lastBarGain.clear();
            return Map.of();
        }
        // Das Widget ist die genauere Quelle. Beides zählen hiesse doppelt zählen
        if (widgetInUse()) return Map.of();

        Map<String, Integer> gesehen = new LinkedHashMap<>();
        Matcher m = BAR_GAIN.matcher(text);
        while (m.find()) {
            try {
                int amount = Integer.parseInt(m.group("amount").replace(",", ""));
                if (amount > 0) gesehen.merge(m.group("type").trim(), amount, Integer::sum);
            } catch (NumberFormatException e) {
                // Eine Zahl, die nicht in einen int passt, ist keine Essence
            }
        }

        Map<String, Integer> zuwachs = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : gesehen.entrySet()) {
            Integer vorher = lastBarGain.put(entry.getKey(), entry.getValue());
            if (entry.getValue().equals(vorher)) continue;
            zuwachs.put(itemId(entry.getKey()), entry.getValue());
        }
        // Sorten, deren Segment weg ist, wieder vergessen
        lastBarGain.keySet().retainAll(gesehen.keySet());

        if (!zuwachs.isEmpty()) ShokiMod.LOGGER.info("[Essence] action bar +{}", zuwachs);
        return zuwachs;
    }

    /** Der zuletzt gelesene Stand, für die Fehlersuche */
    public static Map<String, Long> totals() {
        return totals;
    }

    /**
     * Die Tab-Liste lesen und den Zuwachs melden.
     *
     * @return was seit dem letzten Lesen dazugekommen ist, als Ware und Stückzahl
     */
    public static Map<String, Integer> processTabList(List<String> lines) {
        Map<String, Long> gelesen = read(lines);
        if (gelesen.isEmpty()) return Map.of();
        widgetSeenAt = System.currentTimeMillis();

        Map<String, Integer> zuwachs = new LinkedHashMap<>();
        for (Map.Entry<String, Long> entry : gelesen.entrySet()) {
            Long vorher = totals.put(entry.getKey(), entry.getValue());
            if (vorher == null) continue;

            long delta = entry.getValue() - vorher;
            // Nur nach oben: Wer Essence ausgibt, hat nichts gefunden
            if (delta <= 0 || delta > Integer.MAX_VALUE) continue;
            zuwachs.put(itemId(entry.getKey()), (int) delta);
        }
        if (!zuwachs.isEmpty()) ShokiMod.LOGGER.info("[Essence] gained {}", zuwachs);
        return zuwachs;
    }

    /** "Fossil" wird zu ESSENCE_FOSSIL - so führt der Basar sie */
    static String itemId(String type) {
        return "ESSENCE_" + type.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
    }

    /** Die Zeilen unter der Überschrift, bis etwas kommt, das keine Sorte mehr ist */
    static Map<String, Long> read(List<String> lines) {
        Map<String, Long> out = new LinkedHashMap<>();
        for (int i = 0; i < lines.size(); i++) {
            if (!HEADER.matcher(lines.get(i)).matches()) continue;

            for (int j = i + 1; j < lines.size() && j <= i + MAX_LINES; j++) {
                Matcher m = LINE.matcher(lines.get(j));
                if (!m.matches()) break;

                try {
                    long amount = Long.parseLong(m.group("amount").replace(",", "").replace(".", ""));
                    out.put(m.group("type").trim(), amount);
                } catch (NumberFormatException e) {
                    break;
                }
            }
            break;
        }
        return out;
    }
}
