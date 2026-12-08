package com.shokiteufel.shokimod.util;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Was ein Stück über einen Kaufauftrag wirklich kostet.
 *
 * <p>Der höchste offene Auftrag ist nur dann ein Preis, wenn auch jemand in die Aufträge verkauft. Beim Enchanted Ink Puddle (Meldung des Users, 08.12.) stand er bei 2,1m, in sieben Tagen
 * ging aber kein einziges Stück hinein, und aus 160 Enchanted Ink Sacs herstellen kostet rund 31m - die Rechnung "16,8m für acht Stück" war nie zu haben. Deshalb: Ging in der Woche
 * weniger in die Aufträge, als gebraucht wird, zählt der günstigere Weg aus Selbstherstellen (Handwerkstisch, die Zutaten nach derselben Regel) und Sofortkauf.
 */
public final class BuyOrderPrice {

    /** Woher der Preis stammt */
    public enum Via {
        /** Der Kaufauftrag selbst (oder, wo der Basar nichts führt, das niedrigste BIN) */
        MARKET,
        /** Der Sofortkauf, weil kein Auftrag bedient würde */
        OFFER,
        /** Selbst hergestellt, weil kein Auftrag bedient würde */
        CRAFT
    }

    /** Der Preis je Stück (0: keiner) und woher er stammt */
    public record Price(long unit, Via via) {
    }

    /** Ein Rezept des Handwerkstisches: die Zutaten mit ihrer Anzahl, und wie viele Stück dabei herauskommen */
    public record Craft(String[] ids, int[] counts, int amount) {
    }

    /** Was die Rechnung wissen muss - zum Austauschen im Test */
    public interface Market {
        /** Was ein Kaufauftrag heute kostet, sonst das niedrigste BIN; 0: unbekannt */
        long bid(String id);

        /** Was der Sofortkauf kostet; 0: nichts im Angebot */
        long offer(String id);

        /** Wie viele Stück in sieben Tagen in die Kaufaufträge verkauft wurden; -1: unbekannt oder kein Basar */
        long weekSold(String id);

        /** Die Rezepte, die dieses Stück ergeben */
        List<Craft> crafts(String id);
    }

    /** So tief geht die Rechnung durch Rezepte von Zutaten - tiefer verschachtelt ist im Handwerk nichts, was sich lohnt */
    static final int MAX_DEPTH = 4;

    private BuyOrderPrice() {
    }

    /** Der Preis je Stück, wenn man {@code amount} Stück braucht */
    public static Price of(String id, long amount, Market market) {
        return of(id, Math.max(1L, amount), market, new HashSet<>(), 0);
    }

    private static Price of(String id, long amount, Market market, Set<String> path, int depth) {
        long bid = market.bid(id);
        long sold = market.weekSold(id);
        if (sold < 0 || sold >= amount) return new Price(bid, Via.MARKET);
        long offer = market.offer(id);
        long craft = craftCost(id, amount, market, path, depth);
        if (craft > 0 && (offer <= 0 || craft < offer)) return new Price(craft, Via.CRAFT);
        if (offer > 0) return new Price(offer, Via.OFFER);
        // Nichts anderes bekannt: der Auftrag ist dann die einzige Zahl, die es gibt
        return new Price(bid, Via.MARKET);
    }

    /** Was ein Stück selbst hergestellt kostet (aufgerundet), das günstigste Rezept; 0: kein Rezept, oder eine Zutat ohne Preis */
    private static long craftCost(String id, long amount, Market market, Set<String> path, int depth) {
        // Ein Rezept, das über Umwege sich selbst braucht (Blöcke und ihr Zerlegen), führt zu nichts
        if (depth >= MAX_DEPTH || !path.add(id)) return 0L;
        long best = 0L;
        for (Craft craft : market.crafts(id)) {
            if (craft.amount() <= 0 || craft.ids().length == 0) continue;
            long times = (amount + craft.amount() - 1) / craft.amount();
            long sum = 0L;
            boolean complete = true;
            for (int i = 0; i < craft.ids().length && complete; i++) {
                long unit = of(craft.ids()[i], Math.max(1L, craft.counts()[i] * times), market, path, depth + 1).unit();
                if (unit <= 0) complete = false;
                else sum += unit * craft.counts()[i];
            }
            if (!complete || sum <= 0) continue;
            long each = (sum + craft.amount() - 1) / craft.amount();
            if (best == 0L || each < best) best = each;
        }
        path.remove(id);
        return best;
    }
}
