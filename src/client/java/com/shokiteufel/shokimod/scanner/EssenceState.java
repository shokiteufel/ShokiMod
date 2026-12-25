package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.ShokiMod;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How much Essence one has - read from the tab list.
 *
 * Essence is not an item. It is in the profile, not in the inventory and not in
 * a sack, and Hypixel does not write a chat line for it when mining either. The
 * inventory comparison on which the profit tracker and mineshaft summary depend therefore never
 * sees it - whoever mines bone blocks gets Fossil Essence and the box
 * shows nothing.
 *
 * The tab list, on the other hand, knows the amount as soon as the Essence widget is on:
 *
 * <pre>
 * Essence
 *  Fossil: 1,234
 *  Undead: 28,439
 * </pre>
 *
 * What is reported is not the amount but its increase: whoever goes from 1,200 to 1,234
 * has found 34. The first amount read never counts - otherwise on
 * login the whole profile would be in the box as a find.
 *
 * The mod makes the assignment of "Fossil" to ESSENCE_FOSSIL itself: the Bazaar lists
 * every type under ESSENCE_<NAME>, and so the line becomes a good with a price.
 *
 * Whoever does not have the widget on is counted anyway - then from the action bar, where
 * "+3 Fossil Essence" is shown above the hotbar when mining. That is the less accurate source:
 * the same segment stays for several seconds, so two gains of the same size
 * directly one after the other count as one. As soon as the widget delivers something, only it applies - two
 * sources at the same time would count the same find twice.
 */
public final class EssenceState {

    /** The heading of the widget */
    private static final Pattern HEADER = Pattern.compile("^\\s*Essence\\s*:?\\s*$", Pattern.CASE_INSENSITIVE);
    /**
     * A line below it: " Fossil: 1,234".
     *
     * Abbreviated numbers like "17k" fall through - they would have no precision, and
     * an increase derived from them would be guessed.
     */
    private static final Pattern LINE = Pattern.compile("^\\s*(?<type>[A-Za-z ]{3,20}):\\s*(?<amount>[\\d,.]+)\\s*$");
    /** No type is listed further than this many lines below the heading */
    private static final int MAX_LINES = 20;

    /**
     * An addition in the action bar: "+3 Fossil Essence".
     *
     * It is placed between health, defense and mana, so the whole line
     * is searched and it is not anchored at the start. A large gain is shortened there
     * ("+2.7k Crimson Essence" after a Kuudra chest): then the amount is only as exact as the bar writes it.
     */
    private static final Pattern BAR_GAIN = Pattern.compile(
            "\\+(?<amount>[\\d,]+(?:\\.\\d+)?[kKmM]?)\\s+(?<type>[A-Za-z]+(?: [A-Za-z]+)?)\\s+Essence\\b");
    /**
     * This long after the last look into the widget only the widget applies.
     *
     * The tab list changes constantly anyway - time of day, Powder, other players -, so
     * it is also read constantly. A minute of follow-up covers a pause and
     * still notices when someone switches the widget off.
     */
    private static final long WIDGET_TRUST_MILLIS = 60_000L;

    /** When the widget last yielded something */
    private static long widgetSeenAt;
    /** The last addition seen in the action bar per type, against the persisting segment */
    private static final Map<String, Integer> lastBarGain = new LinkedHashMap<>();

    /** The last read amount per type */
    private static final Map<String, Long> totals = new LinkedHashMap<>();

    /** Essence another path has booked already (a reward chest, read at the click): the widget and the action bar report the same gain a moment later */
    private static final List<long[]> booked = new java.util.ArrayList<>();
    private static final Map<long[], String> bookedId = new java.util.IdentityHashMap<>();
    /** This long a booking waits for its gain; the tab list follows within seconds */
    static final long BOOKED_MILLIS = 60_000L;

    /**
     * Safari Essence counts only from the reward summary at the end of a round ({@link #safariSummary}), not from the gains of the
     * single catches in the action bar or the tab list (user's request, 25.12.).
     */
    private static final String SAFARI = "ESSENCE_SAFARI";
    private static final String SUMMARY_HEADING = "SAFARI REWARD SUMMARY";
    private static final Pattern SUMMARY_ESSENCE = Pattern.compile("^\\+([\\d,]+) Safari Essence$");
    /** The lines of the summary arrive together */
    private static final long SUMMARY_MILLIS = 5_000L;
    private static long summaryAt;

    private EssenceState() {
    }

    /** The Safari Essence of the reward summary, read line by line from the chat (without colour codes); empty for every other line */
    public static Map<String, Integer> safariSummary(String line, long now) {
        if (line == null) return Map.of();
        String text = line.trim();
        if (text.equals(SUMMARY_HEADING)) {
            summaryAt = now;
            return Map.of();
        }
        Matcher m = SUMMARY_ESSENCE.matcher(text);
        if (summaryAt == 0L || now - summaryAt > SUMMARY_MILLIS || !m.matches()) return Map.of();
        summaryAt = 0L;
        return Map.of(SAFARI, barAmount(m.group(1)));
    }

    /** A reward chest has booked this much Essence: the next gain of the same type counts only with what goes beyond it (the bonus on top) */
    public static void booked(String itemId, int amount) {
        booked(itemId, amount, System.currentTimeMillis());
    }

    static void booked(String itemId, int amount, long now) {
        if (itemId == null || amount <= 0) return;
        long[] entry = {amount, now};
        booked.add(entry);
        bookedId.put(entry, itemId);
    }

    /** The gains without what was booked before; a type of which nothing is left drops out */
    static Map<String, Integer> withoutBooked(Map<String, Integer> gains, long now) {
        booked.removeIf(e -> {
            boolean old = now - e[1] > BOOKED_MILLIS || e[0] <= 0;
            if (old) bookedId.remove(e);
            return old;
        });
        if (booked.isEmpty() || gains.isEmpty()) return gains;
        Map<String, Integer> out = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> gain : gains.entrySet()) {
            int rest = gain.getValue();
            for (long[] e : booked) {
                if (rest <= 0 || e[0] <= 0 || !gain.getKey().equals(bookedId.get(e))) continue;
                int taken = (int) Math.min(e[0], rest);
                e[0] -= taken;
                rest -= taken;
            }
            if (rest < gain.getValue()) {
                ShokiMod.LOGGER.info("[Essence] {} x{}: {} of it was booked by a reward chest already", gain.getKey(), gain.getValue(), gain.getValue() - rest);
            }
            if (rest > 0) out.put(gain.getKey(), rest);
        }
        return out;
    }

    /** When the profile or the world changes, the next amount counts as the start again */
    public static void reset() {
        totals.clear();
        lastBarGain.clear();
        booked.clear();
        bookedId.clear();
        widgetSeenAt = 0L;
    }

    /** Is the widget currently delivering numbers? Then the action bar is not needed */
    public static boolean widgetInUse() {
        return widgetSeenAt > 0L && System.currentTimeMillis() - widgetSeenAt < WIDGET_TRUST_MILLIS;
    }

    /**
     * Read the action bar when the widget is off.
     *
     * The same segment arrives again in every tick as long as it is shown - so only
     * what has changed compared to the last time is counted. When it disappears,
     * the type is forgotten, so that the same amount counts again later.
     *
     * @return what has been added, as good and quantity
     */
    public static Map<String, Integer> processActionBar(String text) {
        if (text == null || text.isEmpty() || !text.contains("Essence")) {
            // No segment there anymore: the next addition of the same size counts again
            lastBarGain.clear();
            return Map.of();
        }
        // The widget is the more accurate source. Counting both would mean counting twice
        if (widgetInUse()) return Map.of();

        Map<String, Integer> gesehen = new LinkedHashMap<>();
        Matcher m = BAR_GAIN.matcher(text);
        while (m.find()) {
            try {
                int amount = barAmount(m.group("amount"));
                if (amount > 0) gesehen.merge(m.group("type").trim(), amount, Integer::sum);
            } catch (NumberFormatException e) {
                // A number that does not fit into an int is not Essence
            }
        }

        Map<String, Integer> zuwachs = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : gesehen.entrySet()) {
            Integer vorher = lastBarGain.put(entry.getKey(), entry.getValue());
            if (entry.getValue().equals(vorher)) continue;
            zuwachs.put(itemId(entry.getKey()), entry.getValue());
        }
        // Forget types whose segment is gone again
        lastBarGain.keySet().retainAll(gesehen.keySet());
        zuwachs.remove(SAFARI);

        if (!zuwachs.isEmpty()) ShokiMod.LOGGER.info("[Essence] action bar +{}", zuwachs);
        return com.shokiteufel.shokimod.handler.EssenceBonus.withoutSalvaged(withoutBooked(zuwachs, System.currentTimeMillis()));
    }

    /** "1,234" is 1234, "2.7k" is 2700, "1.2m" is 1200000 */
    static int barAmount(String text) {
        String t = text.replace(",", "").toLowerCase(Locale.ROOT);
        double factor = 1;
        if (t.endsWith("k")) factor = 1_000;
        else if (t.endsWith("m")) factor = 1_000_000;
        if (factor > 1) t = t.substring(0, t.length() - 1);
        double value = Double.parseDouble(t) * factor;
        if (value > Integer.MAX_VALUE) throw new NumberFormatException(text);
        return (int) Math.round(value);
    }

    /** The last read amount, for troubleshooting */
    public static Map<String, Long> totals() {
        return totals;
    }

    /**
     * Read the tab list and report the increase.
     *
     * @return what has been added since the last read, as good and quantity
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
            // Only upwards: whoever spends Essence has found nothing
            if (delta <= 0 || delta > Integer.MAX_VALUE) continue;
            zuwachs.put(itemId(entry.getKey()), (int) delta);
        }
        zuwachs.remove(SAFARI);
        if (!zuwachs.isEmpty()) ShokiMod.LOGGER.info("[Essence] gained {}", zuwachs);
        return com.shokiteufel.shokimod.handler.EssenceBonus.withoutSalvaged(withoutBooked(zuwachs, System.currentTimeMillis()));
    }

    /** "Fossil" becomes ESSENCE_FOSSIL - that is how the Bazaar lists it */
    static String itemId(String type) {
        return "ESSENCE_" + type.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
    }

    /** The lines below the heading, until something comes that is no longer a type */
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
