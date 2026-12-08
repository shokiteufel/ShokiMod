package com.shokiteufel.shokimod.util;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Die offenen Kaufaufträge einer Ware (Hypixels {@code sell_summary}, höchster Preis zuerst, höchstens 30 Zeilen) und was der Sofortverkauf damit für eine Menge bringt.
 *
 * <p>Bis 2.13.16 stand als Sofortverkauf {@code quick_status.sellPrice} da. Das ist kein Preis, den man bekommt, sondern ein Mittel über einen festen Anteil der gesamten nachgefragten
 * Menge: Liegt unter wenigen teuren Aufträgen ein großer billiger, zieht der das Mittel weit nach unten. Beim Packmaster Shard waren es 235.381, während die obersten Aufträge bei
 * 4.330.852 standen (Meldung des Users 8.12.: "nimmt den preis nicht richtig"). Verkauft wird von oben nach unten durch die Aufträge - genau so wird hier gerechnet. Der oberste Preis
 * allein wäre das andere Extrem: Wer tausend Stück hat, bekommt ihn nur für die ersten.
 */
public final class BazaarBook {

    private final double[] prices;
    private final long[] amounts;
    /** Preis für die Stücke, die über die gelieferten Zeilen hinausgehen */
    private final double beyond;

    private BazaarBook(double[] prices, long[] amounts, double beyond) {
        this.prices = prices;
        this.amounts = amounts;
        this.beyond = beyond;
    }

    /**
     * Rein: Das Buch aus den Zeilen, höchster Preis zuerst; Zeilen ohne Preis oder Menge fallen weg. Null, wenn keine bleibt. Was über die Zeilen hinausgeht, zählt zum Preis der letzten
     * Zeile, höchstens aber zum Mittel der Schnittstelle ({@code average}, 0 wenn unbekannt): Darunter liegen nur noch billigere Aufträge.
     */
    static BazaarBook of(double[] linePrices, long[] lineAmounts, double average) {
        int count = Math.min(linePrices.length, lineAmounts.length);
        double[] prices = new double[count];
        long[] amounts = new long[count];
        int kept = 0;
        for (int i = 0; i < count; i++) {
            if (!(linePrices[i] > 0) || lineAmounts[i] <= 0) continue;
            prices[kept] = linePrices[i];
            amounts[kept] = lineAmounts[i];
            kept++;
        }
        if (kept == 0) return null;
        double last = prices[kept - 1];
        return new BazaarBook(java.util.Arrays.copyOf(prices, kept), java.util.Arrays.copyOf(amounts, kept), average > 0 ? Math.min(last, average) : last);
    }

    /** Die Kaufaufträge eines Eintrags der Basar-Antwort, oder null ohne Aufträge */
    static BazaarBook read(JsonObject product, double average) {
        JsonElement summary = product.get("sell_summary");
        if (summary == null || !summary.isJsonArray()) return null;
        JsonArray lines = summary.getAsJsonArray();
        double[] prices = new double[lines.size()];
        long[] amounts = new long[lines.size()];
        for (int i = 0; i < lines.size(); i++) {
            if (!lines.get(i).isJsonObject()) continue;
            JsonObject line = lines.get(i).getAsJsonObject();
            JsonElement price = line.get("pricePerUnit");
            JsonElement amount = line.get("amount");
            if (price == null || amount == null) continue;
            prices[i] = price.getAsDouble();
            amounts[i] = amount.getAsLong();
        }
        return of(prices, amounts, average);
    }

    /** Der höchste Kaufauftrag */
    public double top() {
        return prices[0];
    }

    /** Was ein Stück im Mittel bringt, wenn man {@code amount} Stück sofort verkauft; bei höchstens einem Stück der höchste Auftrag */
    public double perUnit(long amount) {
        if (amount <= 1) return prices[0];
        long left = amount;
        double sum = 0;
        for (int i = 0; i < prices.length && left > 0; i++) {
            long take = Math.min(left, amounts[i]);
            sum += take * prices[i];
            left -= take;
        }
        sum += left * beyond;
        return sum / amount;
    }
}
