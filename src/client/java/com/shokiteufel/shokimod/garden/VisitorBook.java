package com.shokiteufel.shokimod.garden;

import com.shokiteufel.shokimod.data.ModConfig;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;

/**
 * The book of the visitors in the Garden: who is currently there, what they demand and what they offer.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code VisitorApi}, {@code GardenVisitorTooltip}, {@code GardenVisitorShoppingList}). From there come the rules: the names of the
 * visitors are in the widget "Visitors: (n)" of the tab list; whoever is missing there is gone. What a visitor demands is only certain once one has opened their window -
 * until then they are "new". Whoever was accepted or refused no longer counts. The price of the items is the purchase price, the value of the Copper is the price of Green
 * Thumb I divided by 1500; the price of the offer is that of the demanded items minus the rewards (never below zero). The implementation is original work: Java,
 * pure state without Minecraft (prices come in as a function), the visitor is tracked by their name without color codes.
 */
public final class VisitorBook {

    /** The stages of a visitor */
    public enum Status {
        /** In the tab list, their window has not been open yet */
        NEW,
        /** Window seen, something is missing */
        WAITING,
        /** Window seen, "Click to give!" was there */
        READY,
        ACCEPTED,
        REFUSED
    }

    /** A visitor */
    public static final class Entry {
        private final String name;
        private Status status = Status.NEW;
        private final Map<String, Integer> required = new LinkedHashMap<>();
        private List<String> rewardNames = List.of();
        private List<VisitorReward> warned = List.of();
        private boolean rewardsKnown = false;
        private int offersAccepted = -1;
        private boolean hasCopper = false;
        private boolean pricesKnown = false;
        private int pricePerCopper = 0;
        private double totalPrice = 0.0;
        private double totalReward = 0.0;
        private boolean ignored = false;
        private VisitorDecision.BlockReason block = null;
        private List<String> lastLore = List.of();

        Entry(String name) {
            this.name = name;
        }

        public String name() {
            return name;
        }

        public Status status() {
            return status;
        }

        public void status(Status status) {
            this.status = status;
        }

        /** The demanded items, read only */
        public Map<String, Integer> required() {
            return java.util.Collections.unmodifiableMap(required);
        }

        /** Has one already seen their window - so does one know what they demand? */
        public boolean known() {
            return !required.isEmpty();
        }

        public List<String> rewardNames() {
            return rewardNames;
        }

        /** The selected rewards that are in their offer */
        public List<VisitorReward> warned() {
            return warned;
        }

        public int offersAccepted() {
            return offersAccepted;
        }

        /** How many offers one has already fulfilled for this visitor (-1: unknown) */
        public void offersAccepted(int count) {
            this.offersAccepted = count;
        }

        /** Are all prices of the demanded items and the value of the Copper known? Only then do the price rules apply ({@link VisitorDecision}) */
        public boolean pricesKnown() {
            return pricesKnown;
        }

        public boolean hasCopper() {
            return hasCopper;
        }

        public int pricePerCopper() {
            return pricePerCopper;
        }

        public double totalPrice() {
            return totalPrice;
        }

        public double totalReward() {
            return totalReward;
        }

        public boolean ignored() {
            return ignored;
        }

        public void ignored(boolean ignored) {
            this.ignored = ignored;
        }

        /** Why the button is locked, or null */
        public VisitorDecision.BlockReason block() {
            return block;
        }

        /** Does the visitor still count (neither accepted nor refused)? */
        public boolean active() {
            return status != Status.ACCEPTED && status != Status.REFUSED;
        }

        /** The facts for {@link VisitorDecision#decide} */
        public VisitorDecision.Facts facts() {
            return new VisitorDecision.Facts(!warned.isEmpty(), offersAccepted, hasCopper && pricesKnown, pricePerCopper, totalPrice, totalReward);
        }

        /** Recalculate the lock (the rules can change between two readings) */
        public void decide(VisitorDecision.Rules rules) {
            this.block = VisitorDecision.decide(rules, facts());
        }

        /**
         * Take over the offer from the window.
         *
         * @param lore         the description of "Accept Offer" (without color codes) - unchanged since last time: nothing to do
         * @param offer        what was read
         * @param unitPrice    purchase price of an item by name, or a number below zero if it is unknown
         * @param copperValue  value of one Copper in coins
         * @param chosen       the setting of the rewards
         * @return the rewards that appeared for the first time this time (for "Notify in Chat"); empty if nothing new was added
         */
        public List<VisitorReward> applyOffer(List<String> lore, VisitorOffer.Parsed offer, ToDoubleFunction<String> unitPrice, double copperValue,
                                              ModConfig.GardenRewardWarningCategory chosen) {
            if (lore != null && lore.equals(lastLore)) {
                // The same offer - but the selection of rewards may have changed since the last reading: whoever only enabled a reward after
                // the visitor had been read used to wait until the text changed (often until the visitor left), and nothing was locked. Matching the
                // remembered names against the selection costs a handful of comparisons; nothing is reported anew in the process
                warned = List.copyOf(VisitorDecision.warnedRewards(rewardNames, chosen));
                return List.of();
            }
            lastLore = lore == null ? List.of() : List.copyOf(lore);

            required.clear();
            required.putAll(offer.required());
            // Whoever is already accepted or refused does not become a waiting one again through a later reading
            if (active()) status = offer.readyToGive() ? Status.READY : Status.WAITING;

            double price = 0.0;
            boolean allPriced = copperValue > 0;
            for (Map.Entry<String, Integer> item : offer.required().entrySet()) {
                double part = pricePart(unitPrice, item.getKey(), item.getValue());
                if (part <= 0) allPriced = false;
                price += part;
            }
            pricesKnown = allPriced && !offer.required().isEmpty();
            List<String> names = new ArrayList<>();
            for (VisitorOffer.ItemAmount reward : offer.rewards()) {
                names.add(reward.name());
                price -= pricePart(unitPrice, reward.name(), reward.amount());
            }
            totalPrice = Math.max(0.0, price);
            hasCopper = offer.hasCopper();
            pricePerCopper = hasCopper && offer.copper() > 0 ? (int) (totalPrice / offer.copper()) : 0;
            totalReward = hasCopper ? offer.copper() * copperValue : 0.0;
            rewardNames = List.copyOf(names);

            List<VisitorReward> now = VisitorDecision.warnedRewards(names, chosen);
            List<VisitorReward> fresh = new ArrayList<>();
            // It is reported once: when the rewards become known for the first time
            if (!rewardsKnown && !names.isEmpty()) {
                rewardsKnown = true;
                fresh.addAll(now);
            }
            warned = List.copyOf(now);
            return fresh;
        }

        private static double pricePart(ToDoubleFunction<String> unitPrice, String name, int amount) {
            double unit = unitPrice == null ? -1.0 : unitPrice.applyAsDouble(name);
            return unit > 0 ? unit * amount : 0.0;
        }
    }

    /** The book that the mod keeps in the game */
    public static final VisitorBook INSTANCE = new VisitorBook();

    private final Map<String, Entry> entries = new LinkedHashMap<>();
    /** Names that the player has removed from the list (click on the name); they survive the leaving and returning of the visitor */
    private final Set<String> ignoredNames = new LinkedHashSet<>();

    public VisitorBook() {
    }

    /** Who is currently in the book, in the order in which they came */
    public Collection<Entry> entries() {
        return entries.values();
    }

    public Entry get(String name) {
        return name == null ? null : entries.get(name);
    }

    public int size() {
        return entries.size();
    }

    /** How many visitors still count */
    public int activeCount() {
        int n = 0;
        for (Entry e : entries.values()) {
            if (e.active()) n++;
        }
        return n;
    }

    public void clear() {
        entries.clear();
    }

    /** Get the visitor, creating them anew if needed (their window can open before the widget of the tab list) */
    public Entry getOrCreate(String name) {
        Entry entry = entries.get(name);
        if (entry == null) {
            entry = new Entry(name);
            entry.ignored = ignoredNames.contains(name);
            entries.put(name, entry);
        }
        return entry;
    }

    /**
     * Take over the widget of the tab list: new names are added, missing ones leave.
     *
     * @param complete whether the list is complete (as many names as the header line says): only then does a missing name count as gone. A list in the middle of
     *                 being built adds names but takes none away - otherwise what one has read about a visitor would be lost with a half picture
     * @return whether something has changed
     */
    public boolean sync(List<String> namesInTab, boolean complete) {
        boolean changed = false;
        Set<String> inTab = new LinkedHashSet<>(namesInTab);
        for (String name : inTab) {
            if (!entries.containsKey(name)) {
                getOrCreate(name);
                changed = true;
            }
        }
        if (complete && entries.keySet().removeIf(name -> !inTab.contains(name))) changed = true;
        return changed;
    }

    /** Remove the visitors from the list or put them back in (click on the name) */
    public void toggleIgnored(String name) {
        Entry entry = entries.get(name);
        boolean now = !(entry != null ? entry.ignored : ignoredNames.contains(name));
        if (now) ignoredNames.add(name);
        else ignoredNames.remove(name);
        if (entry != null) entry.ignored = now;
    }

    /** All demanded items of the visitors who still count and have not been removed from the list, summed by name */
    public Map<String, Integer> shoppingTotals() {
        Map<String, Integer> totals = new LinkedHashMap<>();
        for (Entry e : entries.values()) {
            if (!e.active() || e.ignored) continue;
            for (Map.Entry<String, Integer> item : e.required.entrySet()) {
                totals.merge(item.getKey(), item.getValue(), Integer::sum);
            }
        }
        return totals;
    }
}
