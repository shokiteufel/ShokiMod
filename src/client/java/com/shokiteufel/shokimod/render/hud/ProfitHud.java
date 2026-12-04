package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.ProfitTracker;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.ItemValue.SellMode;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;

import java.util.ArrayList;
import java.util.List;

/**
 * Der Kasten des Profit-Trackers: die Funde, darunter die Summe.
 *
 * Die Reihenfolge ist Absicht. Oben steht, was gerade faellt - das aendert sich
 * staendig und wird am haeufigsten angesehen. Die Summe darunter ist der Abschluss
 * und steht dort, wo man sie am Ende einer Liste erwartet; so wie es auch andere
 * Tracker halten.
 *
 * Jeder Name traegt die Farbe seiner Seltenheit, wie sie im Spiel aussieht: gruen
 * ungewoehnlich, blau selten, lila episch. Hinter der Stueckzahl steht die
 * Verkaufsart - aber nur, wenn sie von der Voreinstellung abweicht. Wer fuer alles
 * Sofortverkauf gewaehlt hat und nur beim Deep Sea Orb abweicht, soll genau das eine
 * Mal etwas dastehen sehen.
 *
 * Bei offenem Fenster stehen vor jeder Zeile zwei Knoepfe. Der Kasten zeigt, was
 * gezaehlt wurde, nicht was gefallen ist; geht einmal etwas daneben, zieht man es
 * damit gerade, statt alles zurueckzusetzen. Mit gedrueckter Umschalttaste in
 * Zehnerschritten.
 */
public final class ProfitHud {

    private static final int TITLE_COLOUR = HudColours.GOLD;
    private static final int LABEL_COLOUR = HudColours.WHITE;
    /**
     * Coins in der Farbe der Ueberschrift.
     *
     * Gold ist im Spiel die Farbe des Geldes - die Muenzzeile im Menue, die Preise im
     * Basar, die Purse. Gruen stand vorher da und sah aus wie ein Haken: gut, richtig,
     * erledigt. Es ist aber ein Betrag.
     */
    private static final int VALUE_COLOUR = HudColours.GOLD;
    private static final int TIME_COLOUR = HudColours.AQUA;

    /** Die beiden Knoepfe vor einer Zeile, in der Reihenfolge, in der sie stehen */
    private static final String MINUS = "[-]";
    private static final String PLUS = "[+]";
    /**
     * Der Knopf zum Loeschen einer Ware.
     *
     * Rot, weil er als Einziger etwas wegnimmt - und mit einer Rueckfrage im Chat, weil
     * ein Klick daneben sonst einen Zaehlstand kostet. Das Ende setzt die Farbe der
     * Zeile wieder ein, sonst stuende auch der Name in Rot.
     */
    private static final String CROSS = "§c[X]§r";
    private static final String GAP = " ";

    /**
     * Welche Ware in welcher Zeile steht - fuer den Klick.
     *
     * Wird bei jedem Bau gefuellt und ist damit so aktuell wie der Kasten selbst. Der
     * Klick fragt denselben gepufferten Kasten ab, den er auch sieht.
     */
    private static List<String> rowIds = new ArrayList<>();

    /** Die Zeile "Negative:" - fuer den Tooltip */
    private static int negativeRow = -1;

    public static int negativeRow() {
        return negativeRow;
    }

    /** Die Zeile "+N more" (oder -1) und die Waren, die sie zusammenfasst - fuer den Wert dahinter und den Tooltip beim Daraufzeigen */
    private static int moreRow = -1;
    private static List<ProfitTracker.Row> hiddenRows = List.of();

    public static int moreRow() {
        return moreRow;
    }

    public static List<ProfitTracker.Row> hiddenRows() {
        return hiddenRows;
    }

    /** Eine Zeile im Tooltip ueber "+N more": links der Name mit der Menge, rechts der Wert; {@code itemId} bestimmt die Farbe des Namens (null: grau); bei {@code negative} steht der Wert in Rot */
    record RestLine(String name, String value, String itemId, boolean negative) {
    }

    /**
     * Rein: Die Waren, die "+N more" zusammenfasst: alles ab Platz {@code limit} der Liste, aber OHNE die Minusposten (verbrauchte Koeder, Schluessel, Truhen-Coins; Wert unter null). Die haben ihre
     * eigene Zeile "Negative:" (mit Aufschluesselung im Tooltip). Sie standen bis 2.10.12 in "+N more" und zogen dessen Wert herunter: "+52 more" zeigte 3,2m, obwohl allein die ersten 25 Waren im
     * Tooltip darunter rund 10,9m wert waren - der Rest, ein paar Millionen an verbrauchten Koedern, stand ganz hinten unter "+27 more" (Meldung des Users 4.12.: "der Others-Preis stimmt nicht").
     * So ergeben die Zeile und der Tooltip dasselbe, und Liste, "+N more" und "Negative:" zusammen sind die Summe (Total).
     */
    static List<ProfitTracker.Row> restOf(List<ProfitTracker.Row> rows, int limit) {
        List<ProfitTracker.Row> out = new ArrayList<>();
        if (rows == null) return out;
        for (int i = Math.max(0, limit); i < rows.size(); i++) {
            ProfitTracker.Row row = rows.get(i);
            if (row.value() < 0) continue;
            out.add(row);
        }
        return out;
    }

    /** Rein: Der Wert der Waren, die "+N more" zusammenfasst; nur Waren mit Preis zaehlen */
    static double restValue(List<ProfitTracker.Row> rest) {
        double sum = 0.0;
        if (rest == null) return sum;
        for (ProfitTracker.Row row : rest) {
            if (row.priced()) sum += row.value();
        }
        return sum;
    }

    /**
     * Rein: Die Zeilen des Tooltips ueber "+N more": jede Ware mit Menge und Wert, in der Reihenfolge der Liste (die wertvollsten zuerst), hoechstens {@code max}; bleibt mehr uebrig, steht als
     * letzte Zeile "+N more". Eine Ware ohne Preis hat ein Fragezeichen statt des Wertes.
     */
    static List<RestLine> restLines(List<ProfitTracker.Row> rest, int max) {
        List<RestLine> out = new ArrayList<>();
        if (rest == null || rest.isEmpty()) return out;
        int shown = Math.min(rest.size(), Math.max(1, max));
        for (int i = 0; i < shown; i++) {
            ProfitTracker.Row row = rest.get(i);
            out.add(new RestLine(row.name() + " x" + HudNumbers.amount(row.count()), row.priced() ? ItemValue.format(row.value()) : "?", row.itemId(), row.priced() && row.value() < 0));
        }
        if (rest.size() > shown) out.add(new RestLine("+" + (rest.size() - shown) + " more", "", null, false));
        return out;
    }

    private ProfitHud() {
    }

    public static HudPanel build() {
        HudPanel panel = new HudPanel();
        ModConfig.ProfitCategory cfg = ModConfig.INSTANCE.profit;
        List<ProfitTracker.Row> rows = ProfitTracker.rows();
        // Die Start-Kosten eines Slayers haben unten eine eigene Zeile
        rows.removeIf(r -> ProfitTracker.SPAWN_COINS.equals(r.itemId()));
        List<String> ids = new ArrayList<>();
        boolean clickable = NearbyOverlay.interactive();
        moreRow = -1;
        hiddenRows = List.of();

        // Der Zeitraum steht in der Ueberschrift, weil er alles darunter bestimmt, unterstrichen,
        // weil man ihn anklicken kann - und dahinter der Reset-Knopf, wie beim Sea-Creature-Tracker
        panel.title(titleText(), TITLE_COLOUR);
        ids.add(null);
        // Im Auswahlmodus steht hier, was zu tun ist - an der Stelle der Leerzeile, damit sich keine Zeilennummer verschiebt
        if (com.shokiteufel.shokimod.handler.InventoryPick.active()) {
            panel.line(HINT, LABEL_COLOUR);
        } else {
            panel.blank();
        }
        ids.add(null);

        if (rows.isEmpty()) {
            panel.line(cfg.selection == ModConfig.ProfitSelection.PICKED
                    ? "Nothing picked yet - open Items" : "Waiting for the first find", LABEL_COLOUR);
            ids.add(null);
        } else {
            int limit = Math.max(1, cfg.maxRows);
            for (int i = 0; i < rows.size() && i < limit; i++) {
                ProfitTracker.Row row = rows.get(i);
                String worth = row.priced() ? ItemValue.format(row.value()) : "?";
                // Ein verbrauchter Koeder steht im Minus - und in Rot, damit man es
                // nicht fuer einen Fund haelt
                panel.pair(prefix(clickable) + row.name() + " x" + HudNumbers.amount(row.count())
                                + mark(row.itemId(), row.mode()),
                        worth, ProfitTracker.colourOf(row.itemId()),
                        row.value() < 0 ? HudColours.RED : VALUE_COLOUR).boldValue();
                ids.add(row.itemId());
            }
            if (rows.size() > limit) {
                if (cfg.showRestValue) {
                    // Der Wert der Waren, die nicht in der Liste stehen, und beim Zeigen darauf (Inventar offen) welche es sind - Wunsch des Users, 4.12.
                    // Ohne die Minusposten: die stehen in "Negative:" (restOf)
                    List<ProfitTracker.Row> rest = restOf(rows, limit);
                    if (!rest.isEmpty()) {
                        moreRow = ids.size();
                        hiddenRows = rest;
                        double restValue = restValue(rest);
                        panel.pair("+" + rest.size() + " more", ItemValue.format(restValue), LABEL_COLOUR, restValue < 0 ? HudColours.RED : VALUE_COLOUR).boldValue();
                        ids.add(null);
                    }
                } else {
                    panel.pair("+" + (rows.size() - limit) + " more", "", LABEL_COLOUR, LABEL_COLOUR);
                    ids.add(null);
                }
            }
        }

        panel.blank();
        ids.add(null);
        // Was bisher abgezogen wurde; die Aufschluesselung steht im Tooltip (NearbyOverlay)
        negativeRow = ids.size();
        // Je einmal gerechnet und dann nur noch gelesen: Jede Summe geht sonst durch alle Zeilen
        double negative = ProfitTracker.negativeTotal();
        // Die Betraege rechts sind fett (HUD > Bold numbers), die Zeiten und Namen nicht
        panel.pair("Negative:", ItemValue.format(negative), LABEL_COLOUR,
                negative < 0 ? HudColours.RED : VALUE_COLOUR).boldValue();
        ids.add(null);
        // Nur, wenn im gezeigten Zeitraum schon ein Boss bezahlt wurde
        if (ProfitTracker.spawnCost() < 0) {
            panel.pair("Spawn cost:", ItemValue.format(ProfitTracker.spawnCost()), LABEL_COLOUR, HudColours.RED).boldValue();
            ids.add(null);
        }
        double total = ProfitTracker.total();
        panel.pair("Total:", ItemValue.format(total), LABEL_COLOUR,
                total < 0 ? HudColours.RED : VALUE_COLOUR).boldValue();
        ids.add(null);
        // Beide Zeilen einzeln: Wer nur wissen will, wie lange er schon dran ist,
        // braucht die Coins je Stunde nicht daneben
        if (cfg.timerEnabled && cfg.showPerHour) {
            panel.pair("Profit/h:", ItemValue.format(ProfitTracker.perHour(total)), LABEL_COLOUR, VALUE_COLOUR).boldValue();
            ids.add(null);
        }
        if (cfg.timerEnabled && cfg.showTime) {
            // "Active Time", nicht "Time": Die Uhr zaehlt nur, solange etwas hereinkommt,
            // und die Wartezeit vor einer Pause wird wieder abgezogen
            panel.pair("Active Time:", clock(ProfitTracker.uptimeMillis()), LABEL_COLOUR, TIME_COLOUR);
            ids.add(null);
        }

        rowIds = ids;
        return panel;
    }

    private static final String RESET_LABEL = "§c[Reset]";
    private static final String ADD_LABEL = "§a[Add]";
    private static final String CANCEL_LABEL = "§e[Cancel]";
    private static final String HINT = "§eClick an item in your inventory  §7Shift: one piece";

    /**
     * "Profit Tracker Session [Reset]" - der Zeitraum unterstrichen, dahinter der Reset-Knopf.
     *
     * Den Knopf gibt es nur im laufenden Lauf: Tag und Gesamtstand laufen von selbst weiter, ein Knopf,
     * der sie leert, gehoert nicht in den Kasten. Vorher stand er als eigene Zeile "[ Reset ]" ganz unten.
     */
    private static String titleText() {
        boolean session = ProfitTracker.view() == ModConfig.ProfitView.SESSION;
        return "Profit Tracker §n" + ProfitTracker.view() + "§r" + addButton() + (session ? "  " + RESET_LABEL : "")
                + (ProfitTracker.isPaused() ? " (paused)" : "");
    }

    /**
     * "[Add]" hinter dem Zeitraum - nur bei offenem Inventar, denn nur dort laesst sich ein Item anklicken. Im Auswahlmodus steht
     * dort "[Cancel]".
     */
    private static String addButton() {
        if (!NearbyOverlay.interactive()) return "";
        return "  " + (com.shokiteufel.shokimod.handler.InventoryPick.active() ? CANCEL_LABEL : ADD_LABEL);
    }

    /** Liegt ein Klick in der Ueberschrift auf "[Add]" (oder "[Cancel]")? Gleiches Mass wie bei resetAt */
    public static boolean addAt(Font font, double localX) {
        if (!NearbyOverlay.interactive()) return false;
        int start = font.width("Profit Tracker " + ProfitTracker.view() + "  ");
        String label = com.shokiteufel.shokimod.handler.InventoryPick.active() ? CANCEL_LABEL : ADD_LABEL;
        return localX >= start && localX < start + font.width(label);
    }

    /**
     * Liegt ein Klick in der Ueberschrift auf dem Reset-Knopf?
     *
     * @param localX Abstand vom linken Rand der Schrift, in den Massen des Kastens
     */
    public static boolean resetAt(Font font, double localX) {
        if (ProfitTracker.view() != ModConfig.ProfitView.SESSION) return false;
        // Alles, was vor dem Knopf steht: die Ueberschrift, und bei offenem Inventar "[Add]" mit seinem Abstand
        int start = font.width("Profit Tracker " + ProfitTracker.view() + addButton() + "  ");
        return localX >= start && localX < start + font.width(RESET_LABEL);
    }

    /** Die drei Knoepfe stehen nur da, wo man sie auch druecken kann */
    private static String prefix(boolean clickable) {
        return clickable ? MINUS + GAP + PLUS + GAP + CROSS + GAP : "";
    }

    /** Die Ware in dieser Zeile, oder null wenn dort keine steht */
    public static String itemAt(int row) {
        return row >= 0 && row < rowIds.size() ? rowIds.get(row) : null;
    }

    /**
     * Welcher Knopf sitzt an dieser Stelle? -1 fuer weniger, +1 fuer mehr, 0 fuer keiner.
     *
     * @param localX der Abstand vom linken Rand der Schrift, in den Massen des Kastens
     */
    /**
     * Welcher Knopf sitzt an dieser Stelle?
     *
     * @return -1 fuer [-], 1 fuer [+], 2 fuer [X], 0 fuer keinen
     */
    public static int buttonAt(Font font, double localX) {
        return buttonAt(font.width(MINUS), font.width(PLUS), font.width(CROSS), font.width(GAP), localX);
    }

    /**
     * Dasselbe, nur mit Breiten statt einer Schrift.
     *
     * Getrennt, damit die Rechnung ohne laufendes Spiel nachvollziehbar ist: Wer hier
     * danebengreift, loescht im schlimmsten Fall einen Zaehlstand.
     */
    static int buttonAt(int minusWidth, int plusWidth, int crossWidth, int gapWidth, double localX) {
        if (localX < 0) return 0;
        if (localX < minusWidth) return -1;

        int plusAnfang = minusWidth + gapWidth;
        int plusEnde = plusAnfang + plusWidth;
        if (localX >= plusAnfang && localX < plusEnde) return 1;

        int kreuzAnfang = plusEnde + gapWidth;
        return localX >= kreuzAnfang && localX < kreuzAnfang + crossWidth ? 2 : 0;
    }

    /** Ein Kuerzel hinter der Stueckzahl, wenn dieses Item eine eigene Verkaufsart hat */
    private static String mark(String itemId, SellMode mode) {
        if (!ProfitTracker.hasOwnMode(itemId)) return "";
        return switch (mode) {
            case INSTANT_SELL -> " (insta)";
            case SELL_ORDER -> " (order)";
            case NPC_SELL -> " (npc)";
            // Ohne eingetragene Zahl gilt weiter der Markt, und dann steht hier auch nichts
            case CUSTOM -> ProfitTracker.customPrice(itemId) > 0 ? " (own)" : "";
        };
    }

    /** Millisekunden als h:mm:ss, ohne fuehrende Stunde wenn noch keine voll ist */
    private static String clock(long millis) {
        long seconds = Math.max(0L, millis / 1000L);
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        long rest = seconds % 60;
        return hours > 0
                ? String.format("%d:%02d:%02d", hours, minutes, rest)
                : String.format("%d:%02d", minutes, rest);
    }
}
