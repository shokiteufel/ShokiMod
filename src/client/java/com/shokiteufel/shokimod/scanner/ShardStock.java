package com.shokiteufel.shokimod.scanner;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The shards in storage, read from the open Hunting Box.
 *
 * This is remembered beyond closing: whoever wants to know which fusion they can
 * afford right now does not have the box open at that moment. The stock is thus as
 * fresh as the last look inside - and that is exactly what the display says.
 *
 * <p><b>Why by name and not by ID:</b> The fusion data lists shards under their
 * name ("Sun Fish"), and that is visibly there in the slot. The SkyBlock ID, on the
 * other hand, is in hidden data whose structure can change with every
 * Hypixel update.
 *
 * <p>The count can be in two places: as the stack size, or as a line in the
 * description. Both are searched, because which of the two Hypixel uses cannot be
 * guessed from outside - the diagnostic report therefore states what was found.
 */
public final class ShardStock {

    /**
     * The windows in which shards lie - as Hypixel names them.
     *
     * A page indication may stand before the name: "(2/3) Hunting Box". It is the
     * most valuable information in the whole window, because it shows how many pages
     * there are at all - and thus whether you have already seen everything.
     */
    private static final Pattern TITLE = Pattern.compile(
            "^(?:\\((?<page>\\d+)/(?<pages>\\d+)\\)\\s*)?"
            + "(?<name>Hunting Box|Attribute Menu|Fusion Box|Oddities\\s*.\\s*Shards)\\s*$",
            Pattern.CASE_INSENSITIVE);
    /**
     * The name of a shard, without the level behind it.
     *
     * The slot says "Abyssal Miner IV" - the name and behind it the level as a Roman
     * numeral. Whoever leaves it there searches the fusion data for "Abyssal Miner IV"
     * and finds nothing; that is exactly why the kinds that could not be matched
     * failed.
     */
    private static final Pattern SHARD_NAME = Pattern.compile(
            "^(?<name>.+?)\\s+(?<tier>[IVXL]+)$");
    /**
     * The count in the description: "Owned: 157 Shards".
     *
     * That is how Hypixel writes it in the Hunting Box. For a long time the word was not in
     * this list, and because no other matched, counting fell back to the
     * stack size - which is always one there. Eighty-seven kinds with
     * one piece each, and not a single fusion came about, because each needs
     * five.
     *
     * The other words stay: other windows write it differently, and
     * one word too many in the pattern costs nothing.
     */
    private static final Pattern LORE_AMOUNT = Pattern.compile(
            "^(?:owned|stored|amount|quantity|total)\\s*:?\\s*(?<n>[0-9][0-9,.]*)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern COLOUR_CODE = Pattern.compile("§.");
    /** Looking into the open window more often than this is not worth it */
    private static final long GAP_MILLIS = 500L;
    /**
     * This long a look counts as belonging to the same session.
     *
     * The box has several pages. Whoever flips through opens, from the game's point of view,
     * a new window every time - and if each page replaces the previous one, only the last
     * remains in the end. Thirty of sixty kinds were reported, so exactly
     * one page. Within this span, entries are therefore added instead of replaced.
     */
    private static final long SESSION_MILLIS = 60_000L;

    private static final Map<String, Integer> counts = new HashMap<>();
    private static volatile long seenAt = 0L;
    private static volatile String lastTitle = "";
    private static volatile int lastSlots = 0;
    private static volatile String howCounted = "";
    /**
     * Name and description of a slot, as they really are.
     *
     * Only for the diagnostic report. Where Hypixel writes the count cannot
     * be guessed from outside - and without knowing it, any assumption
     * about an empty stock list is guesswork.
     */
    private static volatile String sampleLore = "";
    private static volatile int pages = 0;
    private static volatile int slotsSeen = 0;
    /**
     * What lay on which page at the last look there.
     *
     * The total stock is built from this; reading a page anew replaces its
     * contribution entirely. Only that way can a shard also disappear again.
     */
    private static final Map<Integer, Map<String, Integer>> perPage =
            java.util.Collections.synchronizedMap(new java.util.TreeMap<>());
    /** How many pages the box has, according to its own title */
    private static volatile int totalPages = 0;
    private static long lastLook = 0L;
    /** Counts every change to the stock; whoever builds texts from it only rebuilds them on a new state */
    private static volatile int stand;
    /** The window for which {@link #inBox} last computed, and the answer - the title of a window does not change */
    private static Object boxFenster;
    private static boolean boxAntwort;

    private ShardStock() {
    }

    /** The whole stock, in lower case - for matching against the fusions */
    public static java.util.Map<String, Integer> counts() {
        return java.util.Collections.unmodifiableMap(counts);
    }

    /** How many of this shard are in storage, or 0 */
    public static int have(String shardName) {
        if (shardName == null || shardName.isBlank()) return 0;
        Integer n = counts.get(key(shardName));
        return n == null ? 0 : n;
    }

    /**
     * Is a shard box currently open?
     *
     * Asked while drawing, so in every frame - therefore only a look at the
     * title of the open window and no counting.
     */
    public static boolean inBox() {
        Minecraft client = Minecraft.getInstance();
        if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) return false;
        // The title of a window is fixed: check once per window, not in every frame (get the string, remove color codes, pattern)
        if (screen != boxFenster) {
            boxAntwort = TITLE.matcher(clean(screen.getTitle().getString())).matches();
            boxFenster = screen;
        }
        return boxAntwort;
    }

    /** The state of the stock: changes as soon as something has been read or forgotten */
    public static int stand() {
        return stand;
    }

    /** Has it been looked into once already? */
    public static boolean known() {
        return seenAt > 0 && !counts.isEmpty();
    }

    /** How many different shards were counted */
    public static int kinds() {
        return counts.size();
    }

    /** Forget everything - in case the state is obviously no longer right */
    public static void forget() {
        perPage.clear();
        counts.clear();
        totalPages = 0;
        pages = 0;
        slotsSeen = 0;
        seenAt = 0L;
        stand++;
    }

    /**
     * How many different pages were read.
     *
     * Only what is in the window is read. Whoever opens the box and does not
     * flip through has exactly one page - and this number tells them so.
     */
    public static int pages() {
        return perPage.size();
    }

    /** How many pages the box has, according to its title. 0 means: unknown */
    public static int totalPages() {
        return totalPages;
    }

    /** Is a page still missing? */
    public static boolean incomplete() {
        return totalPages > 1 && pages() < totalPages;
    }

    /** "Page 2 of 3 read" - or empty if the box does not reveal it */
    public static String pageNote() {
        if (totalPages <= 1) return "";
        return pages() + "/" + totalPages + " pages read";
    }

    /** How long ago the last look was, in words */
    public static String age() {
        if (seenAt == 0L) return "";
        long seconds = Math.max(0, (System.currentTimeMillis() - seenAt) / 1000L);
        if (seconds < 60) return "just now";
        if (seconds < 3600) return (seconds / 60) + " minutes ago";
        long stunden = seconds / 3600;
        return stunden == 1 ? "1 hour ago" : stunden + " hours ago";
    }

    /**
     * The look into the open window. Called at the game's tick rate.
     *
     * Counting goes into a separate store and is only taken over at the end: a half-read
     * window - for instance while Hypixel is still filling the slots - would otherwise
     * report a stock that is only just coming into being.
     */
    public static void tick(Minecraft client) {
        if (client == null || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
        long now = System.currentTimeMillis();
        if (now - lastLook < GAP_MILLIS) return;
        lastLook = now;

        String title = clean(screen.getTitle().getString());
        Matcher kopf = TITLE.matcher(title);
        if (!kopf.matches()) return;
        // If there is a page indication in the title, the mod knows how much is still missing
        int dieseSeite = kopf.group("page") == null ? 1 : parse(kopf.group("page"));
        int seitenGesamt = kopf.group("pages") == null ? 1 : parse(kopf.group("pages"));

        // A page that has already been counted once must not count twice -
        // otherwise whoever flips back would have double the amount in storage
        Map<String, Integer> gefunden = new LinkedHashMap<>();
        int felder = 0;
        boolean ausStapel = false;
        boolean ausText = false;

        // An open window carries both inventories: the box on top, your own
        // backpack below. Whoever reads all slots counts their equipment too -
        // the report listed "Fabled Flaming Flay" and a Gemstone Gauntlet as
        // shard kinds, and neither was ever in the box. The slot knows where it
        // belongs; the split is made by that
        net.minecraft.world.Container eigenes = client.player.getInventory();
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container == eigenes) continue;
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            String name = clean(stack.getHoverName().getString());
            if (name.isEmpty()) continue;
            // "Abyssal Miner IV" -> "Abyssal Miner". The level belongs to the state
            // of the shard, not to its name - the fusion data only knows the latter
            Matcher ohneStufe = SHARD_NAME.matcher(name);
            if (ohneStufe.matches()) name = ohneStufe.group("name");
            // The box also holds equipment. What the fusion list does not know as a shard
            // does not belong in the stock - otherwise "Fabled Flaming Flay" stands
            // as a kind in the report and distorts every number about it
            if (!com.shokiteufel.shokimod.util.ShardProfitData.isShard(name)) continue;
            // The buttons of the window carry no amounts and no shard names;
            // they drop out on their own when matching against the fusion data
            int menge = amountOf(stack);
            if (menge <= 0) continue;
            // Keep the first slot of a page as a sample - no more is needed
            // to see how Hypixel writes an amount
            if (felder == 0) sampleLore = describe(stack, name);
            if (stack.getCount() > 1) ausStapel = true;
            if (menge != stack.getCount()) ausText = true;
            gefunden.merge(key(name), menge, Integer::sum);
            felder++;
        }

        if (gefunden.isEmpty()) return;

        // Within a session entries are added, afterwards it starts anew. Otherwise
        // a storage state from yesterday would remain that has long ceased to exist
        if (now - seenAt > SESSION_MILLIS) {
            perPage.clear();
            totalPages = 0;
        }

        // Each page on its own, and another look replaces it completely.
        //
        // Formerly the pages were merged and the larger number was kept - that
        // held everything together while flipping, but never let anything disappear. Whoever
        // moved their Miner shards from the box into the inventory and looked in again
        // kept getting them offered: the old number was larger than the new zero and
        // won. Replaced page by page, a shard can also be gone again.
        perPage.put(dieseSeite, gefunden);
        if (seitenGesamt > 0) totalPages = seitenGesamt;

        // The total stock is the sum of the pages. Added, not maxed: the same
        // shard can well lie on two pages
        counts.clear();
        int felderGesamt = 0;
        for (Map<String, Integer> seite : perPage.values()) {
            for (Map.Entry<String, Integer> e : seite.entrySet()) {
                counts.merge(e.getKey(), e.getValue(), Integer::sum);
            }
            felderGesamt += seite.size();
        }
        pages = perPage.size();
        slotsSeen = felderGesamt;
        seenAt = now;
        stand++;
        lastTitle = clean(screen.getTitle().getString());
        lastSlots = slotsSeen;
        howCounted = ausText ? (ausStapel ? "lore and stack size" : "lore") : "stack size";
    }

    /**
     * How many units a slot represents.
     *
     * A storage rarely shows the amount as stack size - more than sixty-four
     * do not fit there. If there is a number in the description, that one applies.
     */
    private static int amountOf(ItemStack stack) {
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore != null) {
            for (Component zeile : lore.lines()) {
                Matcher m = LORE_AMOUNT.matcher(clean(zeile.getString()));
                if (m.find()) {
                    int n = parse(m.group("n"));
                    if (n > 0) return n;
                }
            }
        }
        return stack.getCount();
    }

    private static int parse(String raw) {
        try {
            return Integer.parseInt(raw.replace(",", "").replace(".", "").trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * The name in the form in which the fusion data recognizes it again.
     *
     * In the game the slot is called "Abyssal Miner Shard", the fusion data lists
     * "Abyssal Miner". Whoever compares both raw never finds anything - forty-six
     * kinds in the box and zero hits in the list looked exactly like this. Both
     * sides therefore go through the same function.
     */
    private static String key(String name) {
        return com.shokiteufel.shokimod.util.ShardProfitData.normalize(name);
    }

    private static String clean(String text) {
        return COLOUR_CODE.matcher(text == null ? "" : text).replaceAll("").trim();
    }

    /** Name, stack size and description of a slot, for the diagnostic report */
    private static String describe(ItemStack stack, String name) {
        StringBuilder out = new StringBuilder();
        out.append('"').append(name).append("\" stack=").append(stack.getCount());
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null) {
            out.append(" (no lore)");
            return out.toString();
        }
        int n = 0;
        for (Component zeile : lore.lines()) {
            String text = clean(zeile.getString());
            if (text.isEmpty()) continue;
            // Show everything, not just the beginning: the count - if there is one
            // at all - experience shows stands at the bottom, after family,
            // description and ability
            if (n++ >= 20) {
                out.append(" | ...");
                break;
            }
            out.append(" | ").append(text);
        }
        return out.toString();
    }

    /** What a slot of the box really looks like - for the diagnostic report */
    public static String sample() {
        return sampleLore.isEmpty() ? "(nothing read yet)" : sampleLore;
    }

    /** One line for the diagnostic report */
    public static String status() {
        if (seenAt == 0L) {
            return "shard stock: never looked into a shard window yet";
        }
        return "shard stock: " + counts.size() + " kinds from " + lastSlots + " box slots over "
                + pages() + (totalPages > 0 ? "/" + totalPages : "") + " page(s) of \""
                + lastTitle + "\", counted by " + howCounted + ", seen " + age();
    }

    /**
     * How the amounts are distributed.
     *
     * The decisive question with an empty stock filter: are the counts read
     * correctly at all? If there are ones everywhere, something is wrong with the reading
     * - a fusion mostly needs five per ingredient, and with nothing but ones none ever
     * comes about.
     */
    public static String amounts() {
        if (counts.isEmpty()) return "(nothing)";
        int eins = 0;
        int bisVier = 0;
        int abFuenf = 0;
        int groesste = 0;
        long summe = 0;
        for (int n : counts.values()) {
            if (n <= 1) eins++;
            else if (n < 5) bisVier++;
            else abFuenf++;
            groesste = Math.max(groesste, n);
            summe += n;
        }
        return "amounts: " + eins + "x one, " + bisVier + "x two-to-four, "
                + abFuenf + "x five or more, largest " + groesste
                + ", total " + summe;
    }

    /** The first entries in plain text - so that what was read can be checked */
    public static String sample(int howMany) {
        if (counts.isEmpty()) return "(nothing)";
        StringBuilder out = new StringBuilder();
        int n = 0;
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            if (n++ >= howMany) break;
            if (n > 1) out.append(", ");
            out.append(e.getKey()).append(" x").append(e.getValue());
        }
        return out.toString();
    }
}
