package com.shokiteufel.shokimod.util;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Which SkyBlock item is actually lying here.
 *
 * A stack in the inventory carries its Hypixel identifier in the item's own
 * data ({@code custom_data}). There every SkyBlock item has a field "id" -
 * "ENCHANTED_DIAMOND", "SHARD_QUEEN_BEE", "DEEP_SEA_ORB". A stone from the world
 * has no such field; that is how you tell what belongs to SkyBlock and what does not.
 *
 * Five kinds do not carry their actual identifier in the field "id" but
 * next to it - there only the category is given:
 *
 * <ul>
 *   <li>ENCHANTED_BOOK: the book itself is worthless, the price depends on the
 *       enchantment. ENCHANTMENT_SHARPNESS_6 instead of ENCHANTED_BOOK.</li>
 *   <li>PET: type and rarity are in a JSON text next to it.</li>
 *   <li>RUNE, ATTRIBUTE_SHARD, POTION: name and level are in sublists.</li>
 * </ul>
 *
 * The breakdown corresponds to Skysoft's SkyBlockItemId (LGPL-3.0, Akinsoft); without it
 * all books, all pets and all potions each ended up in one heap.
 */
public final class SkyBlockItems {

    /** The colour and format codes of a description line; compiled once, because {@link #loreOf} runs for every line of every stack that a window reads */
    private static final java.util.regex.Pattern LORE_CODE = java.util.regex.Pattern.compile("§[0-9a-fk-or]");

    private SkyBlockItems() {
    }

    /**
     * The identifier of a stack, or null if it is not a SkyBlock item.
     *
     * Runs once per stack and tick - that is why there is no text parsing where a
     * look into the data is enough.
     */
    public static String idOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        return idOf(stack.get(DataComponents.CUSTOM_DATA));
    }

    /** The identifier from a stack's own data, or null if there is no data or no identifier in it */
    static String idOf(CustomData data) {
        return data == null ? null : read(data).id;
    }

    /**
     * The "uuid" from a stack's own data ("" if none is there) - from the same look into the data as the identifier.
     * Anyone who needs both (the packet hook per slot of a window) thus copies the data once instead of twice.
     */
    public static String uuidOf(CustomData data) {
        return data == null ? "" : read(data).uuid;
    }

    /**
     * What was read from a stack's own data. Holds the data itself only weakly: if the stack is no longer anywhere,
     * this entry releases it, and two short texts remain.
     */
    private static final class Read extends java.lang.ref.WeakReference<CustomData> {
        /** The identifier, or null if it is not a SkyBlock item */
        final String id;
        final String uuid;

        Read(CustomData data, String id, String uuid) {
            super(data);
            this.id = id;
            this.uuid = uuid;
        }
    }

    /** A power of two, so that the slot can be found with a mask. Inventory, open container and the armour of the players around fit in comfortably */
    private static final int READ_SLOTS = 1024;
    /**
     * What was last read per data object, recognised by identity.
     *
     * Minecraft 26.3 only hands out the own data as a copy ({@code copyTag()}, a deep copy; CustomData has no read access without
     * a copy there). But the identifier is asked for again and again for the same stack - per tick for the inventory,
     * per particle packet for the armour -, and CustomData is immutable: the same object always has the same content. So
     * it is copied and read once per object. No WeakHashMap: it would call equals() and hashCode(), and for CustomData those
     * go through all of the data.
     *
     * Fixed size, one entry per slot; if two objects hit the same slot, the new one displaces the old one and it simply gets
     * read again. It is queried by several threads (game, network): an entry no longer changes after being created, so in the
     * worst case one thread reads twice - never wrong.
     */
    private static final Read[] READS = new Read[READ_SLOTS];

    private static Read read(CustomData data) {
        int slot = System.identityHashCode(data) & (READ_SLOTS - 1);
        Read known = READS[slot];
        if (known != null && known.refersTo(data)) return known;

        CompoundTag tag = data.copyTag();
        Read fresh = new Read(data, idFromTag(tag), tag.getStringOr("uuid", ""));
        READS[slot] = fresh;
        return fresh;
    }

    /** The identifier from the own data, or null if there is none there. Pure: same data, same identifier */
    static String idFromTag(CompoundTag tag) {
        String id = tag.getStringOr("id", "");
        if (id.isEmpty()) return null;

        return switch (id) {
            case "ENCHANTED_BOOK" -> firstNotNull(enchantmentId(tag), id);
            case "PET" -> firstNotNull(petId(tag), id);
            case "RUNE" -> firstNotNull(runeId(tag), id);
            case "ATTRIBUTE_SHARD" -> firstNotNull(attributeShardId(tag), id);
            case "POTION" -> firstNotNull(potionId(tag), id);
            default -> id;
        };
    }

    /**
     * The colour in which the game writes the name of this item - or 0.
     *
     * SkyBlock colours every item name by its rarity; a blue name is
     * RARE, a purple one EPIC. That is the most accurate source there is: it comes from the
     * server itself and also applies to shards, pets and dyes that are not in any
     * list.
     */
    public static int nameColour(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        return colourOf(stack.getHoverName());
    }

    /** The first colour that occurs in a text - the name itself or one of its pieces */
    private static int colourOf(Component text) {
        if (text == null) return 0;
        TextColor colour = text.getStyle().getColor();
        if (colour != null) return 0xFF000000 | colour.getValue();
        for (Component sibling : text.getSiblings()) {
            int found = colourOf(sibling);
            if (found != 0) return found;
        }
        return 0;
    }

    /**
     * The colour of a rarity as it looks in the game.
     *
     * The mapping is Hypixel's own and can be seen in every menu: common
     * white, uncommon green, rare blue, epic purple, legendary gold.
     */
    public static int rarityColour(String tier) {
        if (tier == null) return 0;
        return switch (tier.toUpperCase(Locale.ROOT)) {
            case "COMMON" -> 0xFFFFFFFF;
            case "UNCOMMON" -> 0xFF55FF55;
            case "RARE" -> 0xFF5555FF;
            case "EPIC" -> 0xFFAA00AA;
            case "LEGENDARY" -> 0xFFFFAA00;
            case "MYTHIC" -> 0xFFFF55FF;
            case "DIVINE" -> 0xFF55FFFF;
            case "SPECIAL", "VERY_SPECIAL" -> 0xFFFF5555;
            case "SUPREME" -> 0xFFAA0000;
            default -> 0;
        };
    }

    /**
     * The colour in which a name appears in a chat line.
     *
     * Hypixel writes the colour codes into the line. What is searched for is the last code
     * before the name - that one applies to it. For shards this is the only opportunity
     * to learn their rarity: they wander into the Hunting Box and never show up
     * as an item.
     *
     * The last mention of the name is searched for, not the first. In the
     * CHARM line it appears twice - "You charmed the Wiki Tiki and received 3 Wiki
     * Tiki Shards!" -, and the first one is the creature, not the shard. Its colour is
     * that of the mob, and that then stood in red in the box.
     */
    public static int colourInLine(String formatted, String name) {
        if (formatted == null || name == null || name.isBlank()) return 0;
        int at = formatted.lastIndexOf(name);
        if (at < 0) return 0;

        for (int i = at - 2; i >= 0; i--) {
            if (formatted.charAt(i) != '\u00a7') continue;
            int colour = legacyColour(formatted.charAt(i + 1));
            if (colour != 0) return colour;
        }
        return 0;
    }

    /** The sixteen colour codes of the game */
    private static int legacyColour(char code) {
        return switch (Character.toLowerCase(code)) {
            case '0' -> 0xFF000000;
            case '1' -> 0xFF0000AA;
            case '2' -> 0xFF00AA00;
            case '3' -> 0xFF00AAAA;
            case '4' -> 0xFFAA0000;
            case '5' -> 0xFFAA00AA;
            case '6' -> 0xFFFFAA00;
            case '7' -> 0xFFAAAAAA;
            case '8' -> 0xFF555555;
            case '9' -> 0xFF5555FF;
            case 'a' -> 0xFF55FF55;
            case 'b' -> 0xFF55FFFF;
            case 'c' -> 0xFFFF5555;
            case 'd' -> 0xFFFF55FF;
            case 'e' -> 0xFFFFFF55;
            case 'f' -> 0xFFFFFFFF;
            default -> 0;
        };
    }

    /**
     * What to search the price with: the identifier itself and, where there is one, the
     * spelling of the other list.
     *
     * The Bazaar lists attribute shards without a level, the auction house with one. Anyone who
     * only knows one spelling will not find half of them.
     */
    public static List<String> priceCandidates(String itemId) {
        if (itemId == null || itemId.isEmpty()) return List.of();
        List<String> out = new ArrayList<>(3);
        // A book that is called differently in the game than in the Bazaar: first the Bazaar's identifier (ENCHANTMENT_PYROCLASM_6 is listed there as ENCHANTMENT_MAGMARIZER_6)
        String renamed = bazaarBookId(itemId);
        if (renamed != null) out.add(renamed);
        // Pets appear in the auction list as LVL_100_MYTHIC_ENDERMITE, not as ENDERMITE;5+100
        String pet = petAuctionKey(itemId);
        if (pet != null) out.add(pet);
        // A shard from the inventory is named after its attribute, the Bazaar goes by the name
        String shard = ShardIcons.bazaarIdOf(itemId);
        if (shard != null) out.add(shard);
        // A potion appears in the auction list as HARVEST_HARBINGER_POTION_5, not as POTION_HARVEST_HARBINGER;5
        String potion = potionAuctionKey(itemId);
        if (potion != null) out.add(potion);
        out.add(itemId);
        int semicolon = itemId.indexOf(';');
        if (semicolon > 0) out.add(itemId.substring(0, semicolon));
        return out;
    }

    private static final java.util.regex.Pattern BOOK_ID =
            java.util.regex.Pattern.compile("^ENCHANTMENT_(ULTIMATE_)?([A-Z0-9_]+?)_(\\d+)$");

    /** "ENCHANTMENT_PYROCLASM_6" becomes "ENCHANTMENT_MAGMARIZER_6"; a book that is not called differently in the Bazaar, and everything else: null */
    static String bazaarBookId(String itemId) {
        java.util.regex.Matcher m = BOOK_ID.matcher(itemId);
        if (!m.matches()) return null;
        String inBazaar = BazaarIds.idKeyOfBook(m.group(2));
        if (inBazaar.equals(m.group(2))) return null;
        return "ENCHANTMENT_" + (m.group(1) == null ? "" : m.group(1)) + inBazaar + "_" + m.group(3);
    }

    private static final java.util.regex.Pattern POTION_ID =
            java.util.regex.Pattern.compile("^POTION_([A-Z0-9_]+);(\\d+)((?:_ENHANCED|_EXTENDED|_SPLASH)*)$");

    /**
     * "POTION_HARVEST_HARBINGER;5" becomes "HARVEST_HARBINGER_POTION_5", with extras "POTION_SPEED;7_ENHANCED_SPLASH" becomes "SPEED_POTION_7_ENHANCED_SPLASH": that is how the auction list
     * (lowest BIN) lists the potions. Without a level (";0") and for any other identifier: null.
     */
    static String potionAuctionKey(String itemId) {
        java.util.regex.Matcher m = POTION_ID.matcher(itemId);
        if (!m.matches() || "0".equals(m.group(2))) return null;
        return m.group(1) + "_POTION_" + m.group(2) + m.group(3);
    }

    private static final java.util.regex.Pattern PET_ID =
            java.util.regex.Pattern.compile("^([A-Z_]+);([0-5])(?:\\+(\\d+))?$");
    private static final String[] PET_TIERS =
            {"COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC"};

    /** "ENDERMITE;5+100" becomes "LVL_100_MYTHIC_ENDERMITE"; without a level, level 1 counts. Otherwise null */
    static String petAuctionKey(String itemId) {
        java.util.regex.Matcher m = PET_ID.matcher(itemId);
        if (!m.matches()) return null;
        // "POTION_HARVEST_HARBINGER;5" looks like a pet with level 5, but is a potion
        if (m.group(1).startsWith("POTION_")) return null;
        String level = m.group(3) == null ? "1" : m.group(3);
        return "LVL_" + level + "_" + PET_TIERS[Integer.parseInt(m.group(2))] + "_" + m.group(1);
    }

    private static final java.util.regex.Pattern PET_AUCTION_KEY =
            java.util.regex.Pattern.compile("^LVL_\\d+_(COMMON|UNCOMMON|RARE|EPIC|LEGENDARY|MYTHIC)_([A-Z0-9_]+)$");

    /**
     * The way back from {@link #petAuctionKey}: "LVL_1_COMMON_BABY_YETI" becomes "BABY_YETI;0". Otherwise null.
     *
     * The price of a pet is found under its auction identifier, and the rare loot alert passes that on as the identifier of the find -
     * but the picture belongs to the identifier in the inventory. Without this way back "LVL_1_COMMON_BABY_YETI" was not a pet as far as the picture was concerned.
     */
    public static String petIdOfAuctionKey(String key) {
        if (key == null) return null;
        java.util.regex.Matcher m = PET_AUCTION_KEY.matcher(key);
        if (!m.matches()) return null;
        for (int tier = 0; tier < PET_TIERS.length; tier++) {
            if (PET_TIERS[tier].equals(m.group(1))) return m.group(2) + ";" + tier;
        }
        return null;
    }

    /**
     * ENCHANTED_DIAMOND becomes "Enchanted Diamond".
     *
     * For everything that Hypixel's own item list does not know - and those are exactly
     * the kinds that appear most often in the box: shards, books, pets and
     * dyes are missing there entirely. They are therefore written the way
     * they are called in the game: "Queen Bee Shard", not "Shard Queen Bee".
     */
    /**
     * The description of an item, line by line and without colour codes.
     *
     * Some information is only there: which dye is currently favoured is told by a
     * sign in the /dyes window and by nobody else.
     */
    public static List<String> loreOf(net.minecraft.world.item.ItemStack stack) {
        if (stack == null || stack.isEmpty()) return List.of();

        net.minecraft.world.item.component.ItemLore lore =
                stack.get(net.minecraft.core.component.DataComponents.LORE);
        if (lore == null) return List.of();

        List<String> out = new ArrayList<>();
        for (net.minecraft.network.chat.Component zeile : lore.lines()) {
            out.add(LORE_CODE.matcher(zeile.getString()).replaceAll("").trim());
        }
        return out;
    }

    public static String readableName(String itemId) {
        if (itemId == null || itemId.isEmpty()) return "";

        String rest = itemId;
        String tier = "";
        int semicolon = rest.indexOf(';');
        if (semicolon > 0) {
            tier = rest.substring(semicolon + 1);
            rest = rest.substring(0, semicolon);
        }

        // A book carries enchantment and level in the identifier
        // A book carries enchantment and level - nothing more is needed. "Sunset 1"
        // says the same as "Ultimate Sunset 1 Book" and fits in one line: the
        // "Ultimate" is already in the level, and it is a book anyway
        if (rest.startsWith("ENCHANTMENT_")) {
            String body = rest.substring("ENCHANTMENT_".length());
            if (body.startsWith("ULTIMATE_")) body = body.substring("ULTIMATE_".length());

            int underscore = body.lastIndexOf('_');
            if (underscore > 0) {
                String level = body.substring(underscore + 1);
                if (level.chars().allMatch(Character::isDigit)) {
                    // This is how the game writes the book: ENCHANTMENT_MAGMARIZER_6 is called "Pyroclasm" there
                    return words(BazaarIds.gameKeyOfBook(body.substring(0, underscore))) + " " + level;
                }
            }
            return words(body);
        }
        if (rest.startsWith("ATTRIBUTE_SHARD_")) {
            // The name in the game is that of the shard, not that of its attribute
            String bazaar = ShardIcons.bazaarIdOf(rest);
            if (bazaar != null) return words(bazaar.substring("SHARD_".length())) + " Shard";
            return words(rest.substring("ATTRIBUTE_SHARD_".length())) + " Shard";
        }
        if (rest.startsWith("SHARD_")) {
            return words(rest.substring("SHARD_".length())) + " Shard";
        }
        // The list of items does not know any essence - Hypixel treats it as a currency.
        // The Bazaar trades it anyway, so it needs its name here: "Fossil
        // Essence", as it also appears in the game, not "Essence Fossil"
        if (rest.startsWith("ESSENCE_")) {
            return words(rest.substring("ESSENCE_".length())) + " Essence";
        }
        if (rest.startsWith("POTION_")) {
            String name = words(rest.substring("POTION_".length())) + " Potion";
            // After the semicolon comes the level, for a potion with extras also "_ENHANCED_SPLASH"
            int flagsAt = tier.indexOf('_');
            String level = flagsAt < 0 ? tier : tier.substring(0, flagsAt);
            String flags = flagsAt < 0 ? "" : words(tier.substring(flagsAt + 1)).replace(" ", ", ");
            if (!level.isEmpty() && !"0".equals(level)) name += " " + level;
            return flags.isEmpty() ? name : name + " (" + flags + ")";
        }
        if (rest.endsWith("_RUNE")) {
            String name = words(rest.substring(0, rest.length() - "_RUNE".length())) + " Rune";
            return tier.isEmpty() ? name : name + " " + tier;
        }

        String name = words(rest);
        if (name.isEmpty()) return itemId;
        // What comes after the semicolon is, for a pet, the rarity
        String rarity = rarityName(tier);
        return rarity.isEmpty() ? name : name + " (" + rarity + ")";
    }

    /** GOLDEN_DRAGON becomes "Golden Dragon" */
    private static String words(String raw) {
        StringBuilder out = new StringBuilder(raw.length());
        for (String part : raw.toLowerCase(Locale.ROOT).split("_")) {
            if (part.isEmpty()) continue;
            if (!out.isEmpty()) out.append(' ');
            out.append(Character.toUpperCase(part.charAt(0))).append(part, 1, part.length());
        }
        return out.toString();
    }

    private static String rarityName(String tier) {
        return switch (tier) {
            case "0" -> "Common";
            case "1" -> "Uncommon";
            case "2" -> "Rare";
            case "3" -> "Epic";
            case "4" -> "Legendary";
            case "5" -> "Mythic";
            default -> "";
        };
    }

    private static String firstNotNull(String preferred, String fallback) {
        return preferred == null ? fallback : preferred;
    }

    /** A book with exactly one enchantment carries its identifier; books with several stay books */
    private static String enchantmentId(CompoundTag tag) {
        CompoundTag enchantments = tag.getCompoundOrEmpty("enchantments");
        if (enchantments.size() != 1) return null;
        String name = enchantments.keySet().iterator().next();
        int level = enchantments.getInt(name).orElse(0);
        if (level <= 0) return null;
        return "ENCHANTMENT_" + name.toUpperCase(Locale.ROOT) + "_" + level;
    }

    /** {"type":"GOLDEN_DRAGON","tier":"LEGENDARY", ...} becomes GOLDEN_DRAGON;4 */
    private static String petId(CompoundTag tag) {
        String info = tag.getStringOr("petInfo", "");
        if (info.isEmpty()) return null;
        try {
            JsonObject pet = JsonParser.parseString(info).getAsJsonObject();
            if (!pet.has("type")) return null;
            String type = pet.get("type").getAsString().toUpperCase(Locale.ROOT);
            String tier = pet.has("tier") ? pet.get("tier").getAsString() : "COMMON";
            return type + ";" + tierIndex(tier);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The same order that the price lists use as well */
    private static int tierIndex(String tier) {
        return switch (tier == null ? "" : tier.toUpperCase(Locale.ROOT)) {
            case "UNCOMMON" -> 1;
            case "RARE" -> 2;
            case "EPIC" -> 3;
            case "LEGENDARY" -> 4;
            case "MYTHIC" -> 5;
            default -> 0;
        };
    }

    private static String runeId(CompoundTag tag) {
        CompoundTag runes = tag.getCompoundOrEmpty("runes");
        if (runes.size() != 1) return null;
        String name = runes.keySet().iterator().next();
        int level = runes.getInt(name).orElse(0);
        if (level <= 0) return null;
        return name.toUpperCase(Locale.ROOT) + "_RUNE;" + level;
    }

    private static String attributeShardId(CompoundTag tag) {
        CompoundTag attributes = tag.getCompoundOrEmpty("attributes");
        if (attributes.size() != 1) return null;
        String name = attributes.keySet().iterator().next();
        if (name.isEmpty()) return null;
        return "ATTRIBUTE_SHARD_" + name.toUpperCase(Locale.ROOT) + ";1";
    }

    /** The extras of a potion, in the order in which the auction list writes them after the level */
    private static final String[] POTION_FLAGS = {"enhanced", "extended", "splash"};

    /**
     * The extras a potion carries, as a suffix of the identifier ("_ENHANCED_SPLASH"), otherwise empty. An enhanced, extended or splash potion costs something different from the
     * plain one; without the suffix it would have the same identifier and get its price. Applies when the field is there and not zero (Hypixel writes it as 1b).
     */
    static String potionFlags(CompoundTag tag) {
        StringBuilder out = new StringBuilder();
        for (String flag : POTION_FLAGS) {
            if (tag.get(flag) != null && tag.getInt(flag).orElse(1) != 0) out.append('_').append(flag.toUpperCase(Locale.ROOT));
        }
        return out.toString();
    }

    private static String potionId(CompoundTag tag) {
        int level = tag.getInt("potion_level").orElse(0);
        String flags = potionFlags(tag);
        String name = tag.getStringOr("potion_name", "");
        if (!name.isEmpty()) return "POTION_" + name.replace(' ', '_').toUpperCase(Locale.ROOT) + ";" + level + flags;

        String potion = tag.getStringOr("potion", "");
        if (!potion.isEmpty()) return "POTION_" + potion.toUpperCase(Locale.ROOT) + ";" + level + flags;

        String type = tag.getStringOr("potion_type", "");
        if (!type.isEmpty()) return "POTION_" + type.toUpperCase(Locale.ROOT);
        return "WATER_BOTTLE";
    }
}
