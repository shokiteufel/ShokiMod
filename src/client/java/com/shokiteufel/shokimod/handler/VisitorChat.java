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
 * Visitor chat (Garden > Visitor chat, seit 2.10.2): die Sprechzeilen der Besucher ausblenden, den Block nach "OFFER ACCEPTED" als eine kurze Zeile zeigen und hinter den Copper-Wert setzen,
 * wie viele Coins man je Copper bezahlt hat.
 *
 * <p>Wunsch des Users (4.12., Bild des Chats mit "OFFER ACCEPTED with Jacobus (UNCOMMON)", "REWARDS", +15 Garden Experience, +5.7k Farming XP, +27 Copper, +14 Bits): "bei SH gab es eine
 * Funktion, Visitor-Nachrichten auszublenden und den Reward kürzer aufgelistet zu bekommen, bitte kopieren, so dass man einstellen kann, dass hinter dem Copper-Wert steht, wie viele Coins
 * man pro Copper bezahlt hat (einstellbar auf Material-Preis NPC oder Insta Buy, Basis NPC)". Auf den Hinweis des Users (Bild des Fensters "Accept Offer"): Was der Besucher verlangt, steht im
 * Tooltip des Knopfes - die Mod liest es dort ({@link #offerSeen}, vom Besucher-Fenster bei jedem Lesen des Angebots gerufen) und braucht dafür nicht das Besucherbuch.
 *
 * <p>Herkunft: SkyHanni ({@code GardenVisitorChat}: {@code hideChat}, {@code GardenVisitorCompactChat}: {@code compactRewardChat}, {@code VisitorPriceCalculator.calculatePricePerCopper}). Von dort
 * stammt die Regel: Die Zeilen "OFFER ACCEPTED with ...", "REWARDS" und die Belohnungszeilen (vier Leerzeichen davor) werden gesperrt und als eine Zeile gesendet: "OFFER ACCEPTED w/Name!" und
 * die Belohnungen mit Komma; bei Copper, Farming XP, Garden Experience und Bits steht nur die Zahl, bei allem anderen Zahl und Name; die Originalzeilen stehen als Text beim Zeigen. Hier
 * gibt es dazu den Preis je Copper. Die Umsetzung ist eigene Arbeit: Java.
 *
 * <p><b>Coins je Copper:</b> die Summe der verlangten Gegenstände ("Items Required" im Tooltip von "Accept Offer"), jeder mal seinem Preis, durch die Copper dieses Angebots. Der Preis kommt aus
 * der Einstellung: <b>NPC</b> (Vorgabe) ist der Preis, den ein NPC für den Gegenstand zahlt (Hypixels Item-Liste); hat der Gegenstand keinen (ein verzauberter Gegenstand etwa), gilt für ihn der
 * Basarpreis. <b>Insta Buy</b> ist der Preis, den man im Basar für den sofortigen Kauf zahlt. Kennt keine Liste den Preis eines verlangten Gegenstands, steht nichts hinter dem Copper - lieber
 * keine Zahl als eine falsche. Die Belohnungen werden nicht abgezogen. Die Zahl steht nur in der kurzen Zeile.
 *
 * <p><b>Sprechzeilen:</b> "[NPC] Name: ..." wird ausgeblendet, wenn Name ein Besucher ist (der des offenen Fensters oder einer aus dem Besucherbuch); Jacob und andere feste NPCs bleiben.
 * SkyHanni nimmt dazu eine Liste von Besuchern aus, deren lange Gespräche man lesen will; die gibt es hier nicht.
 *
 * <p>Eigene Funktion, keine der 26.3-Umstellung ({@link FeatureGate#visitorChat()}), von Haus aus aus.
 */
public final class VisitorChat {

    /** "[NPC] Jacobus: A recipe has no soul." (ohne Farbcodes) */
    static final Pattern SPEECH = Pattern.compile("^\\[NPC] ([^:]+): .*$");
    /** "OFFER ACCEPTED with Jacobus (UNCOMMON)" */
    static final Pattern ACCEPTED = Pattern.compile("^OFFER ACCEPTED with (.+?) \\(([A-Z ]+)\\)$");
    /** Eine Belohnung ohne die vier Leerzeichen davor: "+27 Copper", "+5.7k Farming XP", "+2x Gold Essence", "Fine Flour x3", "Dead Bush" */
    static final Pattern REWARD = Pattern.compile("^\\+?(?:(?<amount>\\d[\\d,]*(?:\\.\\d+)?k?)x? )?(?<reward>.+?)(?: x(?<alt>\\d+))?$");
    /** Bei diesen Belohnungen steht nur die Zahl, der Name ist bekannt */
    static final Set<String> AMOUNT_ONLY = Set.of("brass", "copper", "farming xp", "farming experience", "garden experience", "bits");
    /** So lange nach der letzten Belohnungszeile wird gewartet, bevor die kurze Zeile gesendet wird */
    private static final long FLUSH_MILLIS = 250L;
    /**
     * So lange wird nach "OFFER ACCEPTED" auf die Zeile "REWARDS" gewartet. Bis 2.10.2 galten auch hier nur 250 ms: Kam "REWARDS" später (Meldung des Users 4.12., Bild: "OFFER ACCEPTED w/ Jamie!" allein,
     * darunter die Belohnungen unverändert), ging die kurze Zeile ohne Belohnungen los, und der Rest blieb stehen.
     */
    private static final long REWARDS_WAIT_MILLIS = 3_000L;

    /** Eine Belohnung: Zahl (oder null), Name, die zweite Zahl hinter dem Namen (oder null) und der Farbcode, in dem sie im Chat stand */
    record Reward(String amount, String name, String alt, String colour) {
    }

    private static boolean collecting = false;
    /** Ist die Zeile "REWARDS" schon da? Erst dann gilt die kurze Wartezeit nach der letzten Zeile */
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

    // ------------------------------------------------------------------ rein

    /** Rein: Eine Belohnungszeile (ohne die Einrückung) als Belohnung, oder null; der Farbcode ist noch weiß */
    static Reward parseReward(String line) {
        if (line == null) return null;
        Matcher m = REWARD.matcher(line.trim());
        if (!m.matches()) return null;
        String name = m.group("reward").trim();
        // Ein Name ohne einen Buchstaben oder eine Ziffer ("+") ist keine Belohnung
        if (name.isEmpty() || !name.matches(".*[A-Za-z0-9].*")) return null;
        return new Reward(m.group("amount"), name, m.group("alt"), "§f");
    }

    /** Rein: Hat die Belohnung nur die Zahl zu zeigen (Copper, Farming XP, Garden Experience, Bits)? */
    static boolean isAmountOnly(String name) {
        return name != null && AMOUNT_ONLY.contains(name.trim().toLowerCase(Locale.ROOT));
    }

    /** Ist das die Garden-Währung? Seit dem 08.12. heißt sie Brass, vorher Copper */
    static boolean isCopper(Reward reward) {
        if (reward == null || reward.name() == null) return false;
        String name = reward.name().trim();
        return name.equalsIgnoreCase("Brass") || name.equalsIgnoreCase("Copper");
    }

    /** Rein: Die Zahl einer Belohnung als Ganzzahl: "27" -> 27, "1,241" -> 1241, "5.7k" -> 5700; -1, wenn keine zu lesen ist */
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

    /** Rein: Eine Zahl mit Tausenderkomma */
    static String number(long n) {
        return String.format(Locale.ROOT, "%,d", n);
    }

    /** Rein: Der Text einer Belohnung in der kurzen Zeile (mit Farbcode); {@code suffix} (oder null) steht dahinter - für die Copper */
    static String rewardText(Reward reward, String suffix) {
        String amount = reward.amount();
        String extra = suffix == null ? "" : suffix;
        if (isAmountOnly(reward.name())) return reward.colour() + (amount == null ? reward.name() : amount) + extra;
        String lead = amount != null ? amount + " " : reward.alt() != null ? reward.alt() + " " : "";
        return reward.colour() + lead + reward.name() + extra;
    }

    /** Rein: Die kurze Zeile: "OFFER ACCEPTED w/ Name! 15, 5.7k, 27 (6,543 coins/copper), 14" */
    static String compactLine(String nameColour, String name, List<String> parts) {
        return "§6§lOFFER ACCEPTED §7w/ " + (nameColour == null || nameColour.isBlank() ? "§7" : nameColour) + name + "§6§l!§r " + String.join("§7, ", parts);
    }

    /** Rein: Was die verlangten Gegenstände zusammen kosten, oder -1, wenn es keine gibt oder einer keinen Preis hat */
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

    /** Rein: Coins je Copper, gerundet; -1, wenn Kosten oder Copper fehlen. Kosten von null (die Extra-Items sind so viel wert wie die verlangten) ergeben null Coins je Copper */
    static long perCopper(double cost, int copper) {
        return cost >= 0 && copper > 0 ? Math.round(cost / copper) : -1L;
    }

    /**
     * Rein: Der Wert der zusätzlichen Gegenstände der Belohnung (Honey Jar, Gold Essence ... - alles, was nicht Garden Experience, Farming XP, Copper oder Bits ist). Je Gegenstand Preis mal
     * Menge (die Zahl vor dem Namen, sonst die hinter dem Namen, sonst eins); ein Gegenstand ohne Preis zählt nicht.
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

    /** Rein: Die Kosten abzüglich des Wertes der Extra-Items, nie unter null; unbekannte Kosten (unter null) bleiben unbekannt */
    static double netCost(double cost, double extra) {
        return cost < 0 ? cost : Math.max(0.0, cost - extra);
    }

    /** Rein: Der Zusatz hinter der Zahl der Copper: " (6,543 coins/copper)" in Gold und Grau; null ohne Zahl */
    static String perCopperSuffix(long perCopper) {
        return perCopper < 0 ? null : " §8(§6" + number(perCopper) + " §7coins/brass§8)";
    }

    /** Die Farbe der Belohnung: die des Namens; ist der grau (wie bei den XP-Zeilen), die der Zahl */
    static String rewardColour(Component line, Reward reward) {
        String byName = SackOverview.nameColourOf(line, reward.name());
        if (!"§7".equals(byName)) return byName;
        return reward.amount() == null ? "§f" : SackOverview.nameColourOf(line, reward.amount());
    }

    // ------------------------------------------------------------------ Welche Belohnung steht in der kurzen Zeile

    /** Die Arten von Belohnungen, die man einzeln an- und abschalten kann */
    enum Kind { GARDEN_EXP, FARMING_XP, COPPER, BITS, EXTRA }

    /** Rein: Zu welcher Art gehört eine Belohnung: die vier bekannten nach dem Namen, alles andere sind zusätzliche Gegenstände */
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

    /** Rein: Steht diese Art nach der Einstellung in der kurzen Zeile? */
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
     * Rein: Ist es Zeit, die kurze Zeile zu senden? Vor der Zeile "REWARDS" erst nach drei Sekunden (die Belohnungen kommen manchmal spät), danach eine Viertelsekunde nach der letzten Zeile.
     */
    static boolean shouldFlush(boolean rewardsSeen, long now, long lastLineAt) {
        return now - lastLineAt >= (rewardsSeen ? FLUSH_MILLIS : REWARDS_WAIT_MILLIS);
    }

    // ------------------------------------------------------------------ Kurs im Tooltip von "Accept Offer"

    /** Die Zeile mit den Copper im Tooltip des Knopfes (ohne Farbcodes): "+43 Copper" */
    private static final Pattern COPPER_LINE = Pattern.compile("^\\s*\\+?[\\d,.]+k?x? (?:Brass|Copper)\\s*$");

    /** Rein: Der Platz der Copper-Zeile in den Zeilen des Tooltips (ohne Farbcodes), oder -1 */
    static int copperLineIndex(List<String> plain) {
        if (plain == null) return -1;
        for (int i = 0; i < plain.size(); i++) {
            String line = plain.get(i);
            if (line != null && COPPER_LINE.matcher(line).matches()) return i;
        }
        return -1;
    }

    /** Rein: Das Angehängte an die Copper-Zeile: " (6,543)" - der Kurs, mit dem auch die Sperre rechnet; null ohne Kurs */
    static String rateSuffix(int perCopper) {
        return perCopper > 0 ? " §8(§6" + number(perCopper) + "§8)" : null;
    }

    // ------------------------------------------------------------------ Preise

    /** Der Preis, den ein NPC für den Gegenstand zahlt, oder -1, wenn Hypixels Liste keinen kennt */
    static double npcPrice(String name) {
        for (String id : BazaarIds.candidates(name)) {
            if (id == null || id.isBlank()) continue;
            double price = ItemNames.npcSellPrice(id);
            if (price > 0) return price;
        }
        return -1.0;
    }

    /** Der Preis je Stück nach der Einstellung: NPC (hat der Gegenstand keinen, der Basarpreis) oder Insta Buy */
    static ToDoubleFunction<String> priceOf(ModConfig.VisitorPriceSource source) {
        if (source == ModConfig.VisitorPriceSource.INSTA_BUY) return VisitorPrices::buyPrice;
        return name -> {
            double npc = npcPrice(name);
            return npc > 0 ? npc : VisitorPrices.buyPrice(name);
        };
    }

    // ------------------------------------------------------------------ Angebot

    /** Vom Besucher-Fenster gerufen, wenn es den Tooltip von "Accept Offer" gelesen hat: Was der Besucher verlangt und welche Copper er bietet, merkt sich der Chat für "OFFER ACCEPTED" */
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
     * Vom Chatweg gerufen (nachdem alle Leser die Zeile gesehen haben): Gibt true zurück, wenn die Zeile nicht angezeigt werden soll - eine Sprechzeile eines Besuchers oder eine Zeile des Blocks
     * nach "OFFER ACCEPTED", der als eine Zeile gesendet wird.
     *
     * <p>Der Block: "OFFER ACCEPTED with ..." beginnt ihn, dann wird auf "REWARDS" gewartet (bis zu drei Sekunden; fremde Zeilen dazwischen laufen ganz normal durch), danach gehören alle Zeilen mit
     * vier Leerzeichen davor dazu. Eine andere Zeile nach "REWARDS" oder eine Viertelsekunde ohne Zeile beendet ihn.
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
            // Nach "REWARDS" ist jede andere Zeile das Ende des Blocks: die kurze Zeile kommt vor dieser. Davor warten wir weiter; eine neue Annahme beendet den alten Block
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

    /** Die kurze Zeile in den Chat schreiben und den Block vergessen */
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
                // Copper und Extra-Items zusammen: Was die zusätzlichen Gegenstände der Belohnung wert sind, geht von den Kosten ab (Wunsch des Users, 4.12.)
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
