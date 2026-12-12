package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.chat.ChatFilters;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.garden.VisitorBook;
import com.shokiteufel.shokimod.garden.VisitorOffer;
import com.shokiteufel.shokimod.util.BazaarIds;
import com.shokiteufel.shokimod.util.ItemNames;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Visitor chat (Garden > Visitor chat, since 2.10.2): hide the visitors' spoken lines, show the block after "OFFER ACCEPTED" as one short line and put behind the Copper value
 * how many coins you paid per Copper.
 *
 * <p>User's request (4 Dec, screenshot of the chat with "OFFER ACCEPTED with Jacobus (UNCOMMON)", "REWARDS", +15 Garden Experience, +5.7k Farming XP, +27 Copper, +14 Bits): "in SH there was a
 * feature to hide visitor messages and to get the reward listed more briefly, please copy it, so that you can set that behind the Copper value it says how many coins
 * you paid per Copper (selectable between material price NPC or Insta Buy, NPC as the base)". Following the user's hint (screenshot of the "Accept Offer" window): what the visitor demands is in the
 * tooltip of the button - the mod reads it there ({@link #offerSeen}, called by the visitor window every time it reads the offer) and does not need the visitor book for this.
 *
 * <p>Origin: SkyHanni ({@code GardenVisitorChat}: {@code hideChat}, {@code GardenVisitorCompactChat}: {@code compactRewardChat}, {@code VisitorPriceCalculator.calculatePricePerCopper}). The rule
 * comes from there: the lines "OFFER ACCEPTED with ...", "REWARDS" and the reward lines (four spaces in front) are blocked and sent as one line: "OFFER ACCEPTED w/Name!" and
 * the rewards separated by commas; for Copper, Farming XP, Garden Experience and Bits only the number is shown, for everything else number and name; the original lines are there as hover text. Here
 * the price per Copper is added. The implementation is own work: Java.
 *
 * <p><b>Coins per Copper:</b> the sum of the demanded items ("Items Required" in the tooltip of "Accept Offer"), each times its price, divided by the Copper of this offer. The price comes from
 * the setting: <b>NPC</b> (default) is the price an NPC pays for the item (Hypixel's item list); if the item has none (an enchanted item, for instance), the
 * Bazaar price applies to it. <b>Insta Buy</b> is the price you pay in the Bazaar for an instant purchase. If no list knows the price of a demanded item, nothing is shown behind the Copper - better
 * no number than a wrong one. The rewards are not deducted. The number is only in the short line.
 *
 * <p><b>Spoken lines:</b> "[NPC] Name: ..." is hidden if Name is a visitor (the one of the open window or one from the visitor book); Jacob and other fixed NPCs stay.
 * SkyHanni exempts a list of visitors whose long conversations you want to read; there is none here.
 *
 * <p>Its own feature, not one of the 26.3 migration ({@link FeatureGate#visitorChat()}), off by default.
 */
public final class VisitorChat {

    /** "[NPC] Jacobus: A recipe has no soul." (without color codes) */
    static final Pattern SPEECH = Pattern.compile("^\\[NPC] ([^:]+): .*$");
    /** "OFFER ACCEPTED with Jacobus (UNCOMMON)" */
    static final Pattern ACCEPTED = Pattern.compile("^OFFER ACCEPTED with (.+?) \\(([A-Z ]+)\\)$");
    /** A reward without the four spaces in front: "+27 Copper", "+5.7k Farming XP", "+2x Gold Essence", "Fine Flour x3", "Dead Bush" */
    static final Pattern REWARD = Pattern.compile("^\\+?(?:(?<amount>\\d[\\d,]*(?:\\.\\d+)?k?)x? )?(?<reward>.+?)(?: x(?<alt>\\d+))?$");
    /** For these rewards only the number is shown, the name is known */
    static final Set<String> AMOUNT_ONLY = Set.of("brass", "copper", "farming xp", "farming experience", "garden experience", "bits");
    /** This long after the last reward line it waits before the short line is sent */
    private static final long FLUSH_MILLIS = 250L;
    /**
     * This long it waits after "OFFER ACCEPTED" for the line "REWARDS". Until 2.10.2 only 250 ms applied here too: if "REWARDS" came later (user's report 4 Dec, screenshot: "OFFER ACCEPTED w/ Jamie!" alone,
     * the rewards below it unchanged), the short line went out without rewards, and the rest stayed there.
     */
    private static final long REWARDS_WAIT_MILLIS = 3_000L;

    /** A reward: number (or null), name, the second number behind the name (or null) and the color code in which it appeared in chat */
    record Reward(String amount, String name, String alt, String colour) {
    }

    private static boolean collecting = false;
    /** Is the line "REWARDS" already there? Only then does the short waiting time after the last line apply */
    private static boolean rewardsSeen = false;
    private static String visitor = "";
    private static String visitorColour = "§7";
    private static final List<Reward> rewards = new ArrayList<>();
    private static final List<String> original = new ArrayList<>();
    private static long lastLineAt = 0L;

    private static String offerVisitor = null;
    private static VisitorOffer.Parsed offer = null;

    private VisitorChat() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> tick());
    }

    private static ModConfig.GardenVisitorChatCategory cfg() {
        return ModConfig.INSTANCE.garden.visitorChat;
    }

    // ------------------------------------------------------------------ pure

    /** Pure: a reward line (without the indentation) as a reward, or null; the color code is still white */
    static Reward parseReward(String line) {
        if (line == null) return null;
        Matcher m = REWARD.matcher(line.trim());
        if (!m.matches()) return null;
        String name = m.group("reward").trim();
        // A name without a letter or a digit ("+") is not a reward
        if (name.isEmpty() || !name.matches(".*[A-Za-z0-9].*")) return null;
        return new Reward(m.group("amount"), name, m.group("alt"), "§f");
    }

    /** Pure: does the reward only have to show the number (Copper, Farming XP, Garden Experience, Bits)? */
    static boolean isAmountOnly(String name) {
        return name != null && AMOUNT_ONLY.contains(name.trim().toLowerCase(Locale.ROOT));
    }

    /** Is this the Garden currency? Since 08 Dec it is called Brass, before that Copper */
    static boolean isCopper(Reward reward) {
        if (reward == null || reward.name() == null) return false;
        String name = reward.name().trim();
        return name.equalsIgnoreCase("Brass") || name.equalsIgnoreCase("Copper");
    }

    /** Pure: the number of a reward as an integer: "27" -> 27, "1,241" -> 1241, "5.7k" -> 5700; -1 if none can be read */
    static int parseCount(String amount) {
        if (amount == null || amount.isBlank()) return -1;
        String text = amount.replace(",", "").trim().toLowerCase(Locale.ROOT);
        try {
            if (text.endsWith("k")) return (int) Math.round(Double.parseDouble(text.substring(0, text.length() - 1)) * 1000.0);
            return (int) Math.round(Double.parseDouble(text));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Pure: a number with thousands comma */
    static String number(long n) {
        return String.format(Locale.ROOT, "%,d", n);
    }

    /** Pure: the text of a reward in the short line (with color code); {@code suffix} (or null) is placed behind it - for the Copper */
    static String rewardText(Reward reward, String suffix) {
        String amount = reward.amount();
        String extra = suffix == null ? "" : suffix;
        if (isAmountOnly(reward.name())) return reward.colour() + (amount == null ? reward.name() : amount) + extra;
        String lead = amount != null ? amount + " " : reward.alt() != null ? reward.alt() + " " : "";
        return reward.colour() + lead + reward.name() + extra;
    }

    /** Pure: the short line: "OFFER ACCEPTED w/ Name! 15, 5.7k, 27 (6,543 coins/copper), 14" */
    static String compactLine(String nameColour, String name, List<String> parts) {
        return "§6§lOFFER ACCEPTED §7w/ " + (nameColour == null || nameColour.isBlank() ? "§7" : nameColour) + name + "§6§l!§r " + String.join("§7, ", parts);
    }

    /** Pure: what the demanded items cost together, or -1 if there are none or one has no price */
    static double costOf(Map<String, Integer> required, ToDoubleFunction<String> unitPrice) {
        if (required == null || required.isEmpty()) return -1.0;
        double sum = 0.0;
        for (Map.Entry<String, Integer> item : required.entrySet()) {
            double unit = unitPrice.applyAsDouble(item.getKey());
            if (!(unit > 0)) return -1.0;
            sum += unit * Math.max(1, item.getValue() == null ? 1 : item.getValue());
        }
        return sum;
    }

    /** Pure: coins per Copper, rounded; -1 if cost or Copper are missing. A cost of zero (the extra items are worth as much as the demanded ones) gives zero coins per Copper */
    static long perCopper(double cost, int copper) {
        return cost >= 0 && copper > 0 ? Math.round(cost / copper) : -1L;
    }

    /**
     * Pure: the value of the additional items of the reward (Honey Jar, Gold Essence ... - everything that is not Garden Experience, Farming XP, Copper or Bits). Per item price times
     * quantity (the number in front of the name, otherwise the one behind the name, otherwise one); an item without a price does not count.
     */
    static double extraValue(List<Reward> rewards, ToDoubleFunction<String> unitPrice) {
        double sum = 0.0;
        if (rewards == null) return sum;
        for (Reward reward : rewards) {
            if (kindOf(reward.name()) != Kind.EXTRA) continue;
            double unit = unitPrice.applyAsDouble(reward.name());
            if (!(unit > 0)) continue;
            int count = parseCount(reward.amount());
            if (count <= 0) count = parseCount(reward.alt());
            if (count <= 0) count = 1;
            sum += unit * count;
        }
        return sum;
    }

    /** Pure: the cost minus the value of the extra items, never below zero; unknown cost (below zero) stays unknown */
    static double netCost(double cost, double extra) {
        return cost < 0 ? cost : Math.max(0.0, cost - extra);
    }

    /** Pure: the addition behind the number of Copper: " (6,543 coins/copper)" in gold and gray; null without a number */
    static String perCopperSuffix(long perCopper) {
        return perCopper < 0 ? null : " §8(§6" + number(perCopper) + " §7coins/brass§8)";
    }

    /** The color of the reward: that of the name; if that is gray (as with the XP lines), that of the number */
    static String rewardColour(Component line, Reward reward) {
        String byName = SackOverview.nameColourOf(line, reward.name());
        if (!"§7".equals(byName)) return byName;
        return reward.amount() == null ? "§f" : SackOverview.nameColourOf(line, reward.amount());
    }

    // ------------------------------------------------------------------ Which reward appears in the short line

    /** The kinds of rewards that can be switched on and off individually */
    enum Kind { GARDEN_EXP, FARMING_XP, COPPER, BITS, EXTRA }

    /** Pure: which kind a reward belongs to: the four known ones by name, everything else is additional items */
    static Kind kindOf(String name) {
        String n = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
        return switch (n) {
            case "garden experience" -> Kind.GARDEN_EXP;
            case "farming xp", "farming experience" -> Kind.FARMING_XP;
            case "brass", "copper" -> Kind.COPPER;
            case "bits" -> Kind.BITS;
            default -> Kind.EXTRA;
        };
    }

    /** Pure: does this kind appear in the short line according to the setting? */
    static boolean shown(Kind kind, ModConfig.GardenVisitorChatCategory c) {
        return switch (kind) {
            case GARDEN_EXP -> c.showGardenExp;
            case FARMING_XP -> c.showFarmingXp;
            case COPPER -> c.showCopper;
            case BITS -> c.showBits;
            default -> c.showExtraItems;
        };
    }

    /**
     * Pure: is it time to send the short line? Before the line "REWARDS" only after three seconds (the rewards sometimes come late), after it a quarter of a second after the last line.
     */
    static boolean shouldFlush(boolean rewardsSeen, long now, long lastLineAt) {
        return now - lastLineAt >= (rewardsSeen ? FLUSH_MILLIS : REWARDS_WAIT_MILLIS);
    }

    // ------------------------------------------------------------------ Rate in the tooltip of "Accept Offer"

    /** The line with the Copper in the tooltip of the button (without color codes): "+43 Copper" */
    private static final Pattern COPPER_LINE = Pattern.compile("^\\s*\\+?[\\d,.]+k?x? (?:Brass|Copper)\\s*$");

    /** Pure: the position of the Copper line in the lines of the tooltip (without color codes), or -1 */
    static int copperLineIndex(List<String> plain) {
        if (plain == null) return -1;
        for (int i = 0; i < plain.size(); i++) {
            String line = plain.get(i);
            if (line != null && COPPER_LINE.matcher(line).matches()) return i;
        }
        return -1;
    }

    /** Pure: what is appended to the Copper line: " (6,543)" - the rate that the lock also calculates with; null without a rate */
    static String rateSuffix(int perCopper) {
        return perCopper > 0 ? " §8(§6" + number(perCopper) + "§8)" : null;
    }

    // ------------------------------------------------------------------ Prices

    /** The price an NPC pays for the item, or -1 if Hypixel's list knows none */
    static double npcPrice(String name) {
        for (String id : BazaarIds.candidates(name)) {
            if (id == null || id.isBlank()) continue;
            double price = ItemNames.npcSellPrice(id);
            if (price > 0) return price;
        }
        return -1.0;
    }

    /** The price per piece according to the setting: NPC (if the item has none, the Bazaar price) or Insta Buy */
    static ToDoubleFunction<String> priceOf(ModConfig.VisitorPriceSource source) {
        if (source == ModConfig.VisitorPriceSource.INSTA_BUY) return VisitorPrices::buyPrice;
        return name -> {
            double npc = npcPrice(name);
            return npc > 0 ? npc : VisitorPrices.buyPrice(name);
        };
    }

    // ------------------------------------------------------------------ Offer

    /** Called by the visitor window when it has read the tooltip of "Accept Offer": the chat remembers what the visitor demands and which Copper they offer for "OFFER ACCEPTED" */
    public static void offerSeen(String visitorName, VisitorOffer.Parsed parsed) {
        offerVisitor = visitorName;
        offer = parsed;
    }

    private static VisitorOffer.Parsed offerOf(String name) {
        return offer != null && offerVisitor != null && offerVisitor.trim().equalsIgnoreCase(name == null ? "" : name.trim()) ? offer : null;
    }

    // ------------------------------------------------------------------ Chat

    private static boolean isVisitor(String name) {
        String clean = name == null ? "" : name.trim();
        if (clean.isEmpty()) return false;
        if (offerVisitor != null && offerVisitor.trim().equalsIgnoreCase(clean)) return true;
        return VisitorBook.INSTANCE.get(clean) != null;
    }

    /**
     * Called from the chat path (after all readers have seen the line): returns true if the line should not be displayed - a spoken line of a visitor or a line of the block
     * after "OFFER ACCEPTED", which is sent as one line.
     *
     * <p>The block: "OFFER ACCEPTED with ..." starts it, then it waits for "REWARDS" (up to three seconds; other lines in between pass through normally), after that all lines with
     * four spaces in front belong to it. Another line after "REWARDS" or a quarter of a second without a line ends it.
     */
    public static boolean onChatMessage(Component message, String plain) {
        if (plain == null || !FeatureGate.visitorChat()) return false;
        ModConfig.GardenVisitorChatCategory c = cfg();
        String trimmed = plain.trim();
        boolean indented = plain.startsWith("    ") && !trimmed.isEmpty();
        if (collecting) {
            if (trimmed.equals("REWARDS")) {
                rewardsSeen = true;
                original.add(plain);
                lastLineAt = System.currentTimeMillis();
                return true;
            }
            if (indented && rewardsSeen) {
                original.add(plain);
                lastLineAt = System.currentTimeMillis();
                Reward reward = parseReward(trimmed);
                if (reward != null) rewards.add(new Reward(reward.amount(), reward.name(), reward.alt(), rewardColour(message, reward)));
                return true;
            }
            // After "REWARDS" every other line is the end of the block: the short line comes before it. Before that we keep waiting; a new acceptance ends the old block
            if (rewardsSeen || ACCEPTED.matcher(trimmed).matches()) flush();
        }
        if (c.compactRewards) {
            Matcher accepted = ACCEPTED.matcher(trimmed);
            if (accepted.matches()) {
                collecting = true;
                rewardsSeen = false;
                visitor = accepted.group(1);
                visitorColour = SackOverview.nameColourOf(message, visitor);
                rewards.clear();
                original.clear();
                original.add(plain);
                lastLineAt = System.currentTimeMillis();
                return true;
            }
        }
        if (c.hideChat) {
            Matcher speech = SPEECH.matcher(trimmed);
            if (speech.matches() && isVisitor(speech.group(1))) return true;
        }
        return false;
    }

    private static void tick() {
        if (collecting && shouldFlush(rewardsSeen, System.currentTimeMillis(), lastLineAt)) flush();
    }

    /** Write the short line into the chat and forget the block */
    private static void flush() {
        if (!collecting) return;
        collecting = false;
        rewardsSeen = false;
        ModConfig.GardenVisitorChatCategory c = cfg();
        String suffix = null;
        if (c.coinsPerCopper) {
            VisitorOffer.Parsed parsed = offerOf(visitor);
            if (parsed != null) {
                int copper = 0;
                for (Reward reward : rewards) {
                    if (isCopper(reward)) copper = Math.max(copper, parseCount(reward.amount()));
                }
                if (copper <= 0) copper = parsed.copper();
                ToDoubleFunction<String> price = priceOf(c.priceSource);
                double cost = costOf(parsed.required(), price);
                // Copper and extra items together: what the additional items of the reward are worth is deducted from the cost (user's request, 4 Dec)
                if (c.valueExtraItems) cost = netCost(cost, extraValue(rewards, price));
                suffix = perCopperSuffix(perCopper(cost, copper));
            }
        }
        List<String> parts = new ArrayList<>();
        for (Reward reward : rewards) {
            if (shown(kindOf(reward.name()), c)) parts.add(rewardText(reward, isCopper(reward) ? suffix : null));
        }
        Component hover = Component.literal(String.join("\n", original));
        Component line = Component.literal(compactLine(visitorColour, visitor, parts)).withStyle(Style.EMPTY.withHoverEvent(new HoverEvent.ShowText(hover)));
        rewards.clear();
        original.clear();
        Minecraft client = Minecraft.getInstance();
        if (client != null && client.player != null) ChatFilters.say(line);
    }
}
