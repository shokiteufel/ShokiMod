package com.shokiteufel.shokimod.data;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a find from Hypixel's chat line.
 *
 * "RARE DROP! Enchanted Book (Flash I) (+289 Magic Find)" becomes: display name
 * "Flash I", count 1, context "+289 MF" and a list of possible IDs
 * under which the Bazaar or the Auction House might list the find. The
 * ID is not in the line; it is formed from the name and later
 * checked against the price lists - the first one with a price wins.
 *
 * Ported from Skysoft's RareLootChatParser, RareLootItemIds and
 * RareLootDisplayNames (LGPL-3.0, Akinsoft), without the pet resolution: that needs
 * an item repo which this mod does not carry.
 */
public final class RareLootParser {

    /** A recognized find */
    public record Drop(String displayName, int amount, String context, List<String> itemIdCandidates) {
    }

    private static final Pattern DUG_OUT = Pattern.compile(
            "^(?:(?:(?:VERY|CRAZY)\\s+)?RARE DROP!\\s+|Wow!\\s+)?You dug out(?: an? )?(?<drop>.+?)!(?: .*)?$",
            Pattern.CASE_INSENSITIVE);
    /**
     * A pet as loot: "PET DROP! COMMON Baby Yeti".
     *
     * Pets do not drop as "RARE DROP!" but under their own heading, and the
     * rarity stands as a word before the name. Feesh (Apache-2.0,
     * Sleepy-Panda) also reads this form in its RareDropsPublisher; here it is implemented independently. The
     * rarity is optional there as here - if it is missing, it stays open.
     */
    private static final Pattern PET_DROP = Pattern.compile(
            "^PET DROP!\\s+(?:(?<rarity>LEGENDARY|MYTHIC|EPIC|RARE|UNCOMMON|COMMON)\\s+)?(?<pet>.+?)\\s*$",
            Pattern.CASE_INSENSITIVE);
    private static final List<String> PET_TIERS = List.of(
            "COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC");
    private static final Pattern DIRECT = Pattern.compile(
            "^(?:(?:VERY|CRAZY)\\s+)?RARE DROP!\\s+(?<drop>.+)$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern CONTEXT = Pattern.compile(
            "^(?<drop>.+?)\\s+(?<context>\\([^)]*(?:Magic Find|MF)[^)]*\\))(?:\\s+.*)?$",
            Pattern.CASE_INSENSITIVE);
    /**
     * A bonus in parentheses after the name that does not mention Magic Find: "(+162.9)".
     *
     * Hypixel appends to the line what favored the find. In the Garden there is a number without the name "Magic Find"
     * ("RARE DROP! Slow and Groovy Vinyl (+162.9)"), and without this spot the parenthesis stayed in the name: from it came the
     * ID SLOW_AND_GROOVY_VINYL_162_9, which does not exist anywhere - no price, no match in the inventory, the same loot then appeared
     * a second time in the profit box. What is read is the form, not the content: a parenthesis that begins with a plus and
     * a number. A parenthesis that belongs to the name ("Enchanted Book (Flash I)") has no plus.
     */
    private static final Pattern BONUS = Pattern.compile(
            "^(?<drop>.+?)\\s*\\(\\s*\\+\\s*[0-9][^()]*\\)\\s*$");
    private static final Pattern AMOUNT = Pattern.compile(
            "^(?<amount>\\d+)\\s*x\\s+(?<drop>.+)$", Pattern.CASE_INSENSITIVE);
    /**
     * The amount after the name: "Enchanted Golden Carrot x10", also "x1,500".
     *
     * The space before it and the digit after it are decisive: "Wishing Compass x" and every word that ends in x
     * remain a name. Without this form "x10" became part of the ID (ENCHANTED_GOLDEN_CARROT_X10).
     */
    private static final Pattern TRAILING_AMOUNT = Pattern.compile(
            "^(?<drop>.+?)\\s+x(?<amount>[0-9][0-9,]*)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern ENCHANTED_BOOK = Pattern.compile(
            "^Enchanted Book \\((?<enchant>.+?) (?<level>\\d+|[IVXLCDM]+)\\)$", Pattern.CASE_INSENSITIVE);
    /**
     * A caught shard: "CHARM! You charmed the Ghost and received 3 Ghost Shards!"
     *
     * Hypixel's item list does not list shards as items, but the Bazaar lists them as the product
     * SHARD_<NAME>. So "Ghost Shard" becomes SHARD_GHOST, "Wiki Tiki Shard" becomes
     * SHARD_WIKI_TIKI - formed from the name without the word Shard.
     */
    private static final Pattern CHARM = Pattern.compile(
            "^CHARM!\\s+You charmed the .+? and received (?<amount>\\d+|an?) (?<shard>.+?) Shards?!?$",
            Pattern.CASE_INSENSITIVE);
    /**
     * What comes out of fishing.
     *
     * Hypixel reports every catch as "<GOOD> JUNK CATCH! You caught an Old Leather Boot!"
     * or with TREASURE instead of JUNK, sometimes followed by a counter in parentheses. That is
     * not a "RARE DROP!" line, and so the alert did not see a single catch until now -
     * it was reported on an Old Leather Boot that stayed silent.
     *
     * The word before CATCH is not enumerated: Hypixel has GOOD, GREAT, OUTSTANDING
     * and may have another one tomorrow. That is why "any word, then
     * CATCH!" is read - so the recognition also covers the tier that does not exist yet today.
     */
    private static final Pattern FISH_CATCH = Pattern.compile(
            // Before the word there may be a character from Hypixel's own font (the fishing symbol of the line); a name or a prefix of
            // letters before it, however, turns the line into a line of another channel ("Party > ...") - that one still falls through
            "^(?:[^A-Za-z0-9_\\s]\\s*)*(?:\\w+\\s+)?(?:JUNK|TREASURE)?\\s*CATCH!\\s+You caught (?:an?|the)\\s+(?<drop>.+?)!"
                    + "(?:\\s*\\(\\d+\\))?$",
            Pattern.CASE_INSENSITIVE);
    /**
     * A shard in the fishing catch: "GOOD CATCH! You caught a Stingray Shard x3!" (in treasure fishing; GOOD, GREAT and OUTSTANDING).
     *
     * The amount stands after the name, not before it as in "You caught x3 Timil Shards!". Without this recognition the line counted as an ordinary
     * catch with the ID STINGRAY_SHARD - the shards from treasure fishing ended up neither in the Profit Tracker nor in the hunting counter
     * (user 19.11.). What is read is the part that FISH_CATCH extracted as the catch.
     */
    private static final Pattern SHARD_CATCH = Pattern.compile(
            "^(?<shard>.+?) Shards?(?:\\s+x?(?<amount>[0-9][0-9,]*)x?)?$", Pattern.CASE_INSENSITIVE);

    /** The same shard, reported differently: "You caught x3 Timil Shards! (2)" */
    private static final Pattern CAUGHT = Pattern.compile(
            "^You caught (?:x(?<amount>\\d+) |an? )?(?<shard>.+?) Shards?!(?:\\s*\\(\\d+\\))?$",
            Pattern.CASE_INSENSITIVE);
    /**
     * The amount in a lootshare line.
     *
     * Hypixel does not always write it the same way: "2", "x2" (as in "You caught x3 Timil Shards!"), "2x" (as in the Safari line
     * "3x Rockmite Shard"), with a thousands comma ("1,234") and for a single shard as an article ("a", "an"). Whoever only knows the
     * digit loses every line in another spelling - without an error, it silently falls through, and the counter stands still.
     */
    private static final String SHARE_AMOUNT = "(?<amount>x?[0-9][0-9,]*x?|an?)";

    /**
     * Shared loot: "LOOT SHARE You received 3 Silkbreeze Shards for assisting Outyc!"
     *
     * For shards this line is the only message - no find of your own follows. Whoever
     * skips it loses the shards for the display and hunting counter.
     */
    private static final Pattern LOOT_SHARE = Pattern.compile(
            // The exclamation mark after "LOOT SHARE" is new and was the reason why
            // this line recently fell through
            "^LOOT SHARE!? +You received " + SHARE_AMOUNT + " (?<shard>.+?) Shards? "
                    + "for assisting [A-Za-z0-9_]{1,16}!?(?: *[(][0-9]+[)])?$",
            Pattern.CASE_INSENSITIVE);
    /**
     * The same loot, reported differently.
     *
     * "LOOT SHARE! You received a Doomspiral Shard from DatingPreposing catching a
     * Doomspiral!" - for catching it says "from ... catching", for killing "for
     * assisting". Whoever only knows the second form loses all caught loot from
     * the party.
     */
    private static final Pattern LOOT_SHARE_CATCH = Pattern.compile(
            "^LOOT SHARE!? +You received " + SHARE_AMOUNT + " (?<shard>.+?) Shards? "
                    + "from .+? catching .+?!?$",
            Pattern.CASE_INSENSITIVE);
    /**
     * The catch in the Safari: "CAPTURE! You caught a Bloodbat and gained 2x Bloodbat Shard! (3)".
     *
     * The shards only come through this line there: they silently move into the Hunting Box of the normal world, without any further message (user,
     * 11.11.) - whoever does not read the line loses every Safari catch in the Profit Tracker. The animal stands in front and does not belong to the shard; an
     * addition such as "SPARKLING" may stand before it. The number in parentheses at the end is not the amount.
     */
    private static final Pattern SAFARI_CAPTURE = Pattern.compile(
            "^CAPTURE!\\s+.*?You caught\\s+.+?\\s+and gained " + SHARE_AMOUNT + " (?<shard>.+?) Shards?!?(?:\\s*\\(\\d+\\))?$",
            Pattern.CASE_INSENSITIVE);
    private static final String SHARD_PREFIX = "SHARD_";

    /**
     * The dye message: "WOW! Shokiteufel found a Necron Dye!"
     *
     * Dyes do not drop as "RARE DROP!" but under their own heading - and
     * it goes to the whole server, not just to the finder. That is why the name
     * is part of the pattern: without it the mod would report every dye that drops anywhere on Hypixel,
     * and most of the time those were other people's.
     *
     * After the name there may be a running number ("#1,204") - it counts which one
     * of this dye it is on the server, and does not belong to the name.
     *
     * The pattern comes from Skyblocker (LGPL-3.0, hysky): there one could see how
     * Hypixel builds the line. The description of another party's line format is a
     * fact, not code - the implementation here is original work.
     */
    private static final Pattern DYE_DROP = Pattern.compile(
            // Since 22.11. there is a second form: "SUPER WOW! [MVP+] Name lootshared an Iceberg Dye!" - the finder shares the dye with the
            // party, and the heading is "SUPER WOW!" instead of "WOW!". Both apply to both verbs, so that "SUPER WOW! ... found"
            // and "WOW! ... lootshared" do not fall through either, should Hypixel mix them that way
            "^(?:SUPER\\s+)?WOW!\\s+(?:\\[[A-Za-z0-9+]{1,10}]\\s*)?"
                    // For many players there is a crest between rank and name -
                    // a character from Hypixel's own font that is not a letter.
                    // Without this spot the pattern did not match for exactly those who
                    // carry one, and that is most of them. It is not enumerated:
                    // which characters Hypixel uses for it changes, and a name
                    // consists only of letters, digits and underscore anyway -
                    // so everything before it can safely be dropped
                    + "(?:[^A-Za-z0-9_\\s]\\s*)*"
                    + "(?<player>[A-Za-z0-9_]{1,16})"
                    + " (?<verb>found|lootshared) (?:an?\\s+)?(?<dye>.+? Dye)(?:\\s*#[0-9,.]+)?!$",
            Pattern.CASE_INSENSITIVE);

    /**
     * The line that only the one gets with whom the dye was shared: "LOOT SHARE! Iceberg Dye".
     *
     * The message "SUPER WOW! ... lootshared an Iceberg Dye!" goes to the whole server; this line follows it only for those who
     * really received the dye. So it is the proof that the dye is in your own inventory - no matter who found it. The
     * lines "LOOT SHARE You received ... for assisting ..." (shards) never end in "Dye" and are not meant here.
     */
    private static final Pattern DYE_SHARE_RECEIPT = Pattern.compile(
            "^LOOT SHARE!?\\s+(?!You )(?<dye>[A-Za-z][A-Za-z' -]*? Dye)\\s*$", Pattern.CASE_INSENSITIVE);

    /**
     * Prismarine is not a hunting shard but ordinary material.
     *
     * Without this exception "Enchanted Prismarine Shard" would become SHARD_ENCHANTED_PRISMARINE
     * and thus end up in the hunting counter. With it, it gets its normal ID: the find
     * is still reported and valued, just not counted as hunting loot.
     */
    private static final java.util.Set<String> NOT_HUNTING = java.util.Set.of(
            "PRISMARINE", "ENCHANTED_PRISMARINE", "EARTH");

    private static final Pattern COLOUR_CODE = Pattern.compile("§.");
    private static final Pattern NOT_ID_CHARS = Pattern.compile("[^A-Z0-9]+");
    private static final Pattern NOT_ASCII = Pattern.compile("[^\\x20-\\x7E]");

    /** Hypixel names some items differently than their display name would suggest */
    private static final Map<String, String> ID_OVERRIDES = Map.of(
            "CARROT", "CARROT_ITEM",
            "CARROTS", "CARROT_ITEM",
            "POTATO", "POTATO_ITEM",
            "POTATOES", "POTATO_ITEM");

    private RareLootParser() {
    }

    /** The find from the line, or null if it is none */
    /**
     * The heading of the loot bundle from the Crystal Nucleus.
     *
     * There the find does not drop as a single "RARE DROP!" line but as a list:
     * one heading, then one line per item. Without this recognition the mod
     * never sees a find there, however valuable it may be.
     */
    private static final Pattern BUNDLE_START = Pattern.compile(
            "^(?:CRYSTAL NUCLEUS LOOT BUNDLE"
            // The corpses in the Glacite mineshafts report following the same pattern,
            // only with their own heading: "LAPIS CORPSE LOOT!". Before the word stands
            // the kind - Lapis, Tungsten, Umber, Vanguard -, and which ones there
            // will be in the future nobody knows today. That is why the kind is not
            // enumerated but left open
            + "|.{0,32} CORPSE LOOT!?"
            + ")$", Pattern.CASE_INSENSITIVE);
    /** The intermediate line above the list - not an item */
    private static final Pattern BUNDLE_HEADING = Pattern.compile(
            // "+1 bonus drop!" stands between heading and list for the corpses
            // and is not an item. Without this line here it ended up as a find in
            // the evaluation and searched in vain for a price
            "^(?:REWARDS|\\+\\d+ bonus drops?!?)$", Pattern.CASE_INSENSITIVE);
    /**
     * The symbol of the gemstone kind before the name. Instead of enumerating the twelve kinds,
     * every character from Hypixel's own character set is dropped - then the
     * recognition also covers a kind that does not exist yet today.
     */
    private static final Pattern BUNDLE_LEAD = Pattern.compile("^[\\uE000-\\uF8FF\\s]+");
    /**
     * The count at the end: "Flawed Ruby Gemstone x58", also "Mithril Powder x6,387".
     *
     * The space before the x is decisive - without it the line
     * "Fine Onyx Gemstone" would be cut apart in the middle of the name.
     */
    private static final Pattern BUNDLE_AMOUNT = Pattern.compile(
            "^(?<drop>.*?)\\s+x(?<amount>[0-9][0-9,.]*)$");
    /** What the bundle ends at: the separator line or the note below it */
    private static final Pattern BUNDLE_END = Pattern.compile(
            "^(?:[\\u25AC\\u2500-\\u257F=-]{4,}"
            + "|Pick it up near the Nucleus Vault!.*"
            // For the corpses, the profit message of other mods follows; it no longer
            // belongs to the bundle and ends it reliably
            + "|\\[SkyHanni\\].*"
            + ")$",
            Pattern.CASE_INSENSITIVE);
    /** An item name begins with a letter or a digit */
    private static final Pattern BUNDLE_NAME = Pattern.compile("^[A-Za-z0-9].*");

    /** Does the loot bundle from the Nucleus begin here? */
    public static boolean isBundleStart(String clean) {
        return BUNDLE_START.matcher(clean).matches();
    }

    /** Is this the line after which the bundle is definitely over? */
    public static boolean isBundleEnd(String clean) {
        return BUNDLE_END.matcher(clean).matches();
    }

    /**
     * A line from the bundle as a find - or null if it is none.
     *
     * The heading and the empty line in the middle return null, without the
     * bundle therefore being over; that is decided solely by the caller.
     */
    public static Drop parseBundleLine(String clean) {
        if (clean == null) return null;
        String rest = BUNDLE_LEAD.matcher(clean).replaceFirst("").trim();
        if (rest.isEmpty() || BUNDLE_HEADING.matcher(rest).matches()) return null;

        int amount = 1;
        Matcher counted = BUNDLE_AMOUNT.matcher(rest);
        if (counted.matches()) {
            try {
                amount = Integer.parseInt(counted.group("amount").replace(",", "").replace(".", ""));
            } catch (NumberFormatException e) {
                return null;
            }
            if (amount < 1) return null;
            rest = counted.group("drop").trim();
        }
        if (rest.length() < 3 || !BUNDLE_NAME.matcher(rest).matches()) return null;

        // Go the same way as a single find: that way the same IDs,
        // books and shard names apply here, without the rules being written down a second time
        Drop base = build(rest, null);
        if (base == null) return null;
        return amount == 1 ? base
                : new Drop(base.displayName(), amount, base.context(), base.itemIdCandidates());
    }

    /**
     * Who found which dye.
     *
     * @param shared whether the finder shared it with the party ("lootshared"): then others have it in their inventory too, and the
     *               proof of that is the line {@link #parseDyeShare}
     */
    public record DyeFind(String player, Drop drop, boolean shared) {
    }

    /**
     * Read the dye message - or null if the line is none.
     *
     * Separate from {@link #parse}, because the finder has to come along: whether the message
     * is one at all depends on who triggered it, and that is decided
     * not by the parser but by the setting.
     */
    public static DyeFind parseDye(String plain) {
        if (plain == null) return null;
        Matcher m = DYE_DROP.matcher(plain.trim());
        if (!m.matches()) return null;
        String name = m.group("dye").trim();
        Drop drop = build(name, null);
        return drop == null ? null : new DyeFind(m.group("player"), drop, "lootshared".equalsIgnoreCase(m.group("verb")));
    }

    /**
     * The proof line "LOOT SHARE! Iceberg Dye": the dye that was shared with you - or null if the line is none.
     */
    public static Drop parseDyeShare(String plain) {
        if (plain == null) return null;
        Matcher m = DYE_SHARE_RECEIPT.matcher(plain.trim());
        if (!m.matches()) return null;
        return build(m.group("dye").trim(), null);
    }

    public static Drop parse(String plain) {
        if (plain == null) return null;
        String clean = plain.trim();
        if (clean.isEmpty()) return null;

        Matcher charm = CHARM.matcher(clean);
        if (charm.matches()) return shardDrop(charm.group("amount"), charm.group("shard"));

        Matcher caught = CAUGHT.matcher(clean);
        if (caught.matches()) return shardDrop(caught.group("amount"), caught.group("shard"));

        Matcher safari = SAFARI_CAPTURE.matcher(clean);
        if (safari.matches()) return shardDrop(safari.group("amount"), safari.group("shard"));

        Matcher shared = LOOT_SHARE.matcher(clean);
        if (shared.matches()) return shardDrop(shared.group("amount"), shared.group("shard"));

        Matcher gefangen = LOOT_SHARE_CATCH.matcher(clean);
        if (gefangen.matches()) return shardDrop(gefangen.group("amount"), gefangen.group("shard"));

        Matcher dug = DUG_OUT.matcher(clean);
        if (dug.matches()) {
            String name = cleanDropName(dug.group("drop"));
            return name == null ? null : build(name, null);
        }

        // The catch while fishing. Comes after the shard lines, because "You caught x3 Timil
        // Shards!" has its own form and is already handled there
        Matcher fang = FISH_CATCH.matcher(clean);
        if (fang.matches()) {
            // A shard (treasure fishing) goes into the Hunting Box and has its own ID: SHARD_STINGRAY, not STINGRAY_SHARD
            Matcher shardFang = SHARD_CATCH.matcher(fang.group("drop").trim());
            if (shardFang.matches()) return shardDrop(shardFang.group("amount"), shardFang.group("shard"));
            String name = cleanDropName(fang.group("drop"));
            return name == null ? null : build(name, null);
        }

        Matcher pet = PET_DROP.matcher(clean);
        if (pet.matches()) return petDrop(pet.group("rarity"), pet.group("pet"));

        Matcher direct = DIRECT.matcher(clean);
        if (!direct.matches()) return null;

        String body = direct.group("drop").trim();
        String context = null;
        Matcher withContext = CONTEXT.matcher(body);
        if (withContext.matches() && withContext.group("context") != null) {
            body = withContext.group("drop").trim();
            context = normalizeContext(withContext.group("context"));
        }
        // What then still stands at the end in parentheses with a plus is a bonus without Magic Find and does not belong to the name.
        // It is not taken over as an addition: {mf} of the share line means Magic Find, and a number without that name would be
        // labelled wrongly there
        body = withoutBonus(body);

        String name = cleanDropName(body);
        return name == null ? null : build(name, context);
    }

    /** "Slow and Groovy Vinyl (+162.9)" becomes "Slow and Groovy Vinyl", even if several parentheses stand in a row */
    private static String withoutBonus(String body) {
        String text = body;
        Matcher bonus = BONUS.matcher(text);
        while (bonus.matches()) {
            text = bonus.group("drop").trim();
            bonus = BONUS.matcher(text);
        }
        return text;
    }

    /**
     * "Baby Yeti" and "COMMON" become BABY_YETI;0.
     *
     * That is what the pet is called in the inventory (SkyBlockItems.petId) and in the price lists - the
     * level after the semicolon is the rarity. Without a rarity in the line, all
     * levels come as candidates, the common one first.
     */
    private static Drop petDrop(String rarity, String petName) {
        // After the name there may be an appendix - "(+250 Magic Find)" or "(Lvl 1)" -, and
        // before it "[Lvl 1]". Neither belongs to the ID: otherwise the pet would be called
        // BABY_YETI_250_MAGIC_FIND and would be found nowhere
        String stripped = petName.trim();
        String previous;
        do {
            previous = stripped;
            stripped = stripped.replaceAll("\\s*[(\\[][^)\\]]*[)\\]]\\s*$", "").trim();
        } while (!stripped.equals(previous));
        stripped = stripped.replaceAll("^\\[Lvl\\s+\\d+\\]\\s*", "").trim();
        String name = cleanDropName(stripped);
        if (name == null) return null;
        String key = trimUnderscores(NOT_ID_CHARS.matcher(name.toUpperCase(Locale.US)).replaceAll("_"));
        if (key.isEmpty()) return null;

        List<String> candidates = new ArrayList<>(PET_TIERS.size());
        int tier = rarity == null ? -1 : PET_TIERS.indexOf(rarity.toUpperCase(Locale.US));
        if (tier >= 0) {
            candidates.add(key + ";" + tier);
        } else {
            for (int i = 0; i < PET_TIERS.size(); i++) candidates.add(key + ";" + i);
        }
        return new Drop(titleCase(name), 1, null, candidates);
    }

    private static Drop build(String name, String context) {
        int amount = 1;
        String displayName = name;
        Matcher counted = AMOUNT.matcher(name);
        if (counted.matches()) {
            try {
                amount = Math.max(1, Integer.parseInt(counted.group("amount")));
                displayName = counted.group("drop").trim();
            } catch (NumberFormatException ignored) {
                // then it is simply a name that begins with a number
            }
        } else {
            Matcher after = TRAILING_AMOUNT.matcher(name);
            if (after.matches()) {
                try {
                    amount = Math.max(1, Integer.parseInt(after.group("amount").replace(",", "")));
                    displayName = after.group("drop").trim();
                } catch (NumberFormatException ignored) {
                    // a number that does not fit into an int is not an amount - the name stays as it is
                }
            }
        }

        Matcher book = ENCHANTED_BOOK.matcher(displayName);
        if (book.matches()) {
            String enchant = book.group("enchant").trim();
            int level = parseLevel(book.group("level"));
            if (!enchant.isEmpty() && level > 0) {
                String key = NOT_ID_CHARS.matcher(enchant.toUpperCase(Locale.US)).replaceAll("_");
                key = trimUnderscores(key);
                List<String> candidates = new ArrayList<>(4);
                // If the book has a different name in the Bazaar than in the game ("Pyroclasm" is MAGMARIZER there), the Bazaar's ID comes first
                String inBazaar = com.shokiteufel.shokimod.util.BazaarIds.idKeyOfBook(key);
                if (!inBazaar.equals(key)) {
                    candidates.add("ENCHANTMENT_" + inBazaar + "_" + level);
                    candidates.add("ENCHANTMENT_ULTIMATE_" + inBazaar + "_" + level);
                }
                candidates.add("ENCHANTMENT_" + key + "_" + level);
                candidates.add("ENCHANTMENT_ULTIMATE_" + key + "_" + level);
                return new Drop(titleCase(enchant) + " " + roman(level), amount, context, candidates);
            }
        }

        List<String> candidates = new ArrayList<>(2);
        // Dyes are named the other way round at Hypixel: "Necron Dye" is listed as DYE_NECRON,
        // not as NECRON_DYE. Checked on all sixty-six dyes of the
        // item list - not a single exception. The rule is nevertheless only there as
        // an additional candidate: if no price is found under it, the
        // ordinary formation still applies
        String dye = dyeIdFor(displayName);
        if (dye != null) candidates.add(dye);
        String id = idFromDisplayName(displayName);
        if (id != null) candidates.add(id);
        return new Drop(displayName, amount, context, candidates);
    }

    /** "3" and "Ghost" become 3x "Ghost Shard" with the ID SHARD_GHOST */
    private static Drop shardDrop(String amountText, String shardName) {
        int amount = 1;
        // "2", "x2", "2x" and "1,234": only the digits count. "a" and "an" have none and stay at one
        String digits = amountText == null ? "" : amountText.replaceAll("[^0-9]", "");
        if (!digits.isEmpty()) {
            try {
                amount = Math.max(1, Integer.parseInt(digits));
            } catch (NumberFormatException ignored) {
                // A number that does not fit into an int is not an amount - it stays one
            }
        }
        String name = shardName.trim();
        String key = trimUnderscores(NOT_ID_CHARS.matcher(name.toUpperCase(Locale.US)).replaceAll("_"));
        List<String> candidates = new ArrayList<>(1);
        if (!key.isEmpty()) {
            // Prismarine gets its ordinary ID so that the hunting counter leaves it out
            candidates.add(NOT_HUNTING.contains(key) ? key + "_SHARD" : SHARD_PREFIX + key);
        }
        return new Drop(name + " Shard", amount, null, candidates);
    }

    /** Without exclamation mark, parentheses and article. Null for lines that are not a find */
    private static String cleanDropName(String text) {
        String clean = text.trim();
        if (clean.endsWith("!")) clean = clean.substring(0, clean.length() - 1).trim();
        if (clean.startsWith("(") && clean.endsWith(")")) clean = clean.substring(1, clean.length() - 1).trim();
        if (clean.regionMatches(true, 0, "a ", 0, 2)) clean = clean.substring(2).trim();
        else if (clean.regionMatches(true, 0, "an ", 0, 3)) clean = clean.substring(3).trim();

        if (clean.isBlank()) return null;
        // The Griffin line names a place, not a find
        if (clean.equalsIgnoreCase("Griffin Burrow")) return null;

        // Plain coins are not an item and have no price. Up to 1.7.13 everything with "coin" in it
        // was therefore dropped - and with it also the Rusty Coin, which you
        // fish up and which brings 20k in the Bazaar. Now only what is itself nothing
        // but coins is dropped: "2,000 Coins" yes, "Rusty Coin" no
        String ohneZahlen = clean.replaceAll("[\\d.,]", "").trim();
        if (ohneZahlen.equalsIgnoreCase("coin") || ohneZahlen.equalsIgnoreCase("coins")) return null;
        return clean;
    }

    /** "Necron Dye" becomes DYE_NECRON, everything else becomes null */
    public static String dyeIdFor(String displayName) {
        if (displayName == null) return null;
        String clean = COLOUR_CODE.matcher(displayName).replaceAll("").trim();
        if (clean.length() <= 4 || !clean.regionMatches(true, clean.length() - 4, " Dye", 0, 4)) {
            return null;
        }
        String rest = trimUnderscores(NOT_ID_CHARS.matcher(
                clean.substring(0, clean.length() - 4).toUpperCase(Locale.US)).replaceAll("_"));
        return rest.isEmpty() ? null : "DYE_" + rest;
    }

    /** "Enchanted Diamond" becomes ENCHANTED_DIAMOND - that is what it is called in the Bazaar */
    public static String idFromDisplayName(String displayName) {
        if (displayName == null) return null;
        String id = COLOUR_CODE.matcher(displayName).replaceAll("");
        id = NOT_ID_CHARS.matcher(id.toUpperCase(Locale.US)).replaceAll("_");
        id = trimUnderscores(id);
        if (id.isBlank()) return null;
        return ID_OVERRIDES.getOrDefault(id, id);
    }

    /** "(+289 Magic Find)" becomes "+289 MF", without parentheses and without special characters */
    private static String normalizeContext(String raw) {
        String text = raw.trim();
        if (text.startsWith("(")) text = text.substring(1);
        if (text.endsWith(")")) text = text.substring(0, text.length() - 1);
        text = text.replaceAll("(?i)Magic Find", "MF");
        // Hypixel's stars and other glyphs do not arrive cleanly in the chat
        text = NOT_ASCII.matcher(text).replaceAll("");
        return text.replaceAll("\\s+", " ").trim();
    }

    private static int parseLevel(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return romanToInt(text.toUpperCase(Locale.US));
        }
    }

    private static String trimUnderscores(String text) {
        int start = 0;
        int end = text.length();
        while (start < end && text.charAt(start) == '_') start++;
        while (end > start && text.charAt(end - 1) == '_') end--;
        return text.substring(start, end);
    }

    /** "ultimate wise" becomes "Ultimate Wise" */
    private static String titleCase(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (String word : text.toLowerCase(Locale.US).split("\\s+")) {
            if (word.isEmpty()) continue;
            if (!out.isEmpty()) out.append(' ');
            out.append(Character.toUpperCase(word.charAt(0))).append(word, 1, word.length());
        }
        return out.toString();
    }

    private static final int[] ROMAN_VALUES = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};
    private static final String[] ROMAN_SYMBOLS =
            {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};

    public static String roman(int value) {
        if (value <= 0) return String.valueOf(value);
        StringBuilder out = new StringBuilder();
        int rest = value;
        for (int i = 0; i < ROMAN_VALUES.length; i++) {
            while (rest >= ROMAN_VALUES[i]) {
                out.append(ROMAN_SYMBOLS[i]);
                rest -= ROMAN_VALUES[i];
            }
        }
        return out.toString();
    }

    private static int romanToInt(String text) {
        int total = 0;
        int previous = 0;
        for (int i = text.length() - 1; i >= 0; i--) {
            int value = switch (text.charAt(i)) {
                case 'I' -> 1;
                case 'V' -> 5;
                case 'X' -> 10;
                case 'L' -> 50;
                case 'C' -> 100;
                case 'D' -> 500;
                case 'M' -> 1000;
                default -> -1;
            };
            if (value < 0) return 0;
            total += value < previous ? -value : value;
            previous = value;
        }
        return total;
    }
}
