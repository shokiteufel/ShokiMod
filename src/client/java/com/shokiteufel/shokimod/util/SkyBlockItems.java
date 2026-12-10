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
 * Welches SkyBlock-Item hier eigentlich liegt.
 *
 * Ein Stapel im Inventar trägt seine Hypixel-Kennung in den eigenen Daten des
 * Items ({@code custom_data}). Dort steht bei jedem SkyBlock-Item ein Feld "id" -
 * "ENCHANTED_DIAMOND", "SHARD_QUEEN_BEE", "DEEP_SEA_ORB". Ein Stein aus der Welt
 * hat kein solches Feld; daran erkennt man, was zu SkyBlock gehört und was nicht.
 *
 * Fünf Sorten tragen ihre eigentliche Kennung nicht im Feld "id", sondern
 * daneben - dort steht dann nur die Gattung:
 *
 * <ul>
 *   <li>ENCHANTED_BOOK: das Buch selbst ist wertlos, der Preis hängt an der
 *       Verzauberung. ENCHANTMENT_SHARPNESS_6 statt ENCHANTED_BOOK.</li>
 *   <li>PET: Art und Seltenheit stehen in einem JSON-Text daneben.</li>
 *   <li>RUNE, ATTRIBUTE_SHARD, POTION: Name und Stufe stehen in Unterlisten.</li>
 * </ul>
 *
 * Die Zerlegung entspricht Skysofts SkyBlockItemId (LGPL-3.0, Akinsoft); ohne sie
 * lagen alle Bücher, alle Pets und alle Tranke jeweils auf einem Haufen.
 */
public final class SkyBlockItems {

    /** Die Farb- und Formatcodes einer Beschreibungszeile; einmal übersetzt, denn {@link #loreOf} läuft für jede Zeile jedes Stapels, den ein Fenster liest */
    private static final java.util.regex.Pattern LORE_CODE = java.util.regex.Pattern.compile("§[0-9a-fk-or]");

    private SkyBlockItems() {
    }

    /**
     * Die Kennung eines Stapels, oder null wenn es kein SkyBlock-Item ist.
     *
     * Läuft einmal je Stapel und Tick - deshalb kein Zerlegen von Text, wo ein
     * Blick in die Daten genügt.
     */
    public static String idOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        return idOf(stack.get(DataComponents.CUSTOM_DATA));
    }

    /** Die Kennung aus den eigenen Daten eines Stapels, oder null wenn keine Daten da sind oder keine Kennung darin steht */
    static String idOf(CustomData data) {
        return data == null ? null : read(data).id;
    }

    /**
     * Die "uuid" aus den eigenen Daten eines Stapels ("" wenn keine da steht) - aus demselben Blick in die Daten wie die Kennung.
     * Wer beides braucht (der Paket-Anschluss je Platz eines Fensters), kopiert die Daten so einmal statt zweimal.
     */
    public static String uuidOf(CustomData data) {
        return data == null ? "" : read(data).uuid;
    }

    /**
     * Was aus den eigenen Daten eines Stapels gelesen wurde. Hält die Daten selbst nur schwach: Liegt der Stapel nirgends mehr,
     * gibt dieser Eintrag sie frei, und übrig bleiben zwei kurze Texte.
     */
    private static final class Read extends java.lang.ref.WeakReference<CustomData> {
        /** Die Kennung, oder null wenn es kein SkyBlock-Item ist */
        final String id;
        final String uuid;

        Read(CustomData data, String id, String uuid) {
            super(data);
            this.id = id;
            this.uuid = uuid;
        }
    }

    /** Eine Zweierpotenz, damit der Platz mit einer Maske gefunden wird. Inventar, offener Behälter und die Rüstung der Spieler ringsum passen bequem hinein */
    private static final int READ_SLOTS = 1024;
    /**
     * Das zuletzt Gelesene je Datenobjekt, wiedererkannt an der Identität.
     *
     * Minecraft 26.3 gibt die eigenen Daten nur als Kopie heraus ({@code copyTag()}, eine Tiefkopie; einen lesenden Zugriff ohne
     * Kopie hat CustomData dort nicht). Die Kennung wird aber für denselben Stapel immer wieder gefragt - je Tick für das Inventar,
     * je Partikel-Paket für die Rüstung -, und CustomData ist unveränderlich: dasselbe Objekt hat immer denselben Inhalt. Also wird
     * je Objekt einmal kopiert und gelesen. Kein WeakHashMap: der fragte equals() und hashCode(), und die gehen bei CustomData
     * durch die ganzen Daten.
     *
     * Feste Größe, ein Eintrag je Platz; stoßen zwei Objekte auf denselben Platz, verdrängt das neue das alte und es wird eben
     * neu gelesen. Gefragt wird von mehreren Fäden (Spiel, Netz): Ein Eintrag ändert sich nach dem Anlegen nicht mehr, im
     * schlimmsten Fall liest also ein Faden doppelt - nie falsch.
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

    /** Die Kennung aus den eigenen Daten, oder null wenn dort keine steht. Rein: gleiche Daten, gleiche Kennung */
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
     * Die Farbe, in der das Spiel den Namen dieses Gegenstands schreibt - oder 0.
     *
     * SkyBlock färbt jeden Item-Namen nach seiner Seltenheit; ein blauer Name ist
     * RARE, ein lila EPIC. Das ist die genaueste Quelle, die es gibt: sie kommt vom
     * Server selbst und gilt auch für Shards, Pets und Farben, die in keiner Liste
     * stehen.
     */
    public static int nameColour(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        return colourOf(stack.getHoverName());
    }

    /** Die erste Farbe, die in einem Text vorkommt - der Name selbst oder eines seiner Stücke */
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
     * Die Farbe einer Seltenheit, wie sie im Spiel aussieht.
     *
     * Die Zuordnung ist Hypixels eigene und in jedem Menü zu sehen: gewöhnlich
     * weiß, ungewöhnlich grün, selten blau, episch lila, legendär gold.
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
     * Die Farbe, in der ein Name in einer Chatzeile steht.
     *
     * Hypixel schreibt die Farbcodes mit in die Zeile. Gesucht wird der letzte Code
     * vor dem Namen - der gilt für ihn. Für Shards ist das die einzige Gelegenheit,
     * ihre Seltenheit zu erfahren: sie wandern in die Hunting Box und tauchen als
     * Gegenstand nie auf.
     *
     * Gesucht wird die letzte Erwähnung des Namens, nicht die erste. In der
     * CHARM-Zeile steht er zweimal - "You charmed the Wiki Tiki and received 3 Wiki
     * Tiki Shards!" -, und die erste ist das Tier, nicht der Shard. Dessen Farbe ist
     * die des Mobs, und die stand dann rot im Kasten.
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

    /** Die sechzehn Farbcodes des Spiels */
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
     * Womit man den Preis sucht: die Kennung selbst und, wo es sie gibt, die
     * Schreibweise der anderen Liste.
     *
     * Der Basar führt Attributsplitter ohne Stufe, das Auktionshaus mit. Wer nur
     * eine Schreibweise kennt, findet die Hälfte nicht.
     */
    public static List<String> priceCandidates(String itemId) {
        if (itemId == null || itemId.isEmpty()) return List.of();
        List<String> out = new ArrayList<>(3);
        // Ein Buch, das im Spiel anders heißt als im Basar: erst die Kennung des Basars (ENCHANTMENT_PYROCLASM_6 liegt dort als ENCHANTMENT_MAGMARIZER_6)
        String renamed = bazaarBookId(itemId);
        if (renamed != null) out.add(renamed);
        // Pets stehen in der Auktionsliste als LVL_100_MYTHIC_ENDERMITE, nicht als ENDERMITE;5+100
        String pet = petAuctionKey(itemId);
        if (pet != null) out.add(pet);
        // Ein Shard aus dem Inventar heißt nach seinem Attribut, der Basar nach dem Namen
        String shard = ShardIcons.bazaarIdOf(itemId);
        if (shard != null) out.add(shard);
        // Ein Trank steht in der Auktionsliste als HARVEST_HARBINGER_POTION_5, nicht als POTION_HARVEST_HARBINGER;5
        String potion = potionAuctionKey(itemId);
        if (potion != null) out.add(potion);
        out.add(itemId);
        int semicolon = itemId.indexOf(';');
        if (semicolon > 0) out.add(itemId.substring(0, semicolon));
        return out;
    }

    private static final java.util.regex.Pattern BOOK_ID =
            java.util.regex.Pattern.compile("^ENCHANTMENT_(ULTIMATE_)?([A-Z0-9_]+?)_(\\d+)$");

    /** "ENCHANTMENT_PYROCLASM_6" wird zu "ENCHANTMENT_MAGMARIZER_6"; ein Buch, das im Basar nicht anders heißt, und alles andere: null */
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
     * "POTION_HARVEST_HARBINGER;5" wird zu "HARVEST_HARBINGER_POTION_5", mit Zusätzen "POTION_SPEED;7_ENHANCED_SPLASH" zu "SPEED_POTION_7_ENHANCED_SPLASH": so führt die Auktionsliste
     * (lowest BIN) die Tränke. Ohne Stufe (";0") und bei jeder anderen Kennung: null.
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

    /** "ENDERMITE;5+100" wird zu "LVL_100_MYTHIC_ENDERMITE"; ohne Stufe zählt Stufe 1. Sonst null */
    static String petAuctionKey(String itemId) {
        java.util.regex.Matcher m = PET_ID.matcher(itemId);
        if (!m.matches()) return null;
        // "POTION_HARVEST_HARBINGER;5" sieht aus wie ein Pet mit Stufe 5, ist aber ein Trank
        if (m.group(1).startsWith("POTION_")) return null;
        String level = m.group(3) == null ? "1" : m.group(3);
        return "LVL_" + level + "_" + PET_TIERS[Integer.parseInt(m.group(2))] + "_" + m.group(1);
    }

    private static final java.util.regex.Pattern PET_AUCTION_KEY =
            java.util.regex.Pattern.compile("^LVL_\\d+_(COMMON|UNCOMMON|RARE|EPIC|LEGENDARY|MYTHIC)_([A-Z0-9_]+)$");

    /**
     * Der Rückweg von {@link #petAuctionKey}: "LVL_1_COMMON_BABY_YETI" wird zu "BABY_YETI;0". Sonst null.
     *
     * Der Preis eines Pets wird unter seiner Auktionskennung gefunden, und die gibt der Rare-Loot-Alarm als Kennung des Fundes weiter -
     * das Bild gehört aber zur Kennung im Inventar. Ohne diesen Rückweg war "LVL_1_COMMON_BABY_YETI" für das Bild kein Pet.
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
     * ENCHANTED_DIAMOND wird zu "Enchanted Diamond".
     *
     * Für alles, was Hypixels eigene Item-Liste nicht kennt - und das sind gerade
     * die Sorten, die im Kasten am häufigsten stehen: Shards, Bücher, Pets und
     * Farben fehlen dort samt und sonders. Sie werden deshalb so geschrieben, wie
     * sie im Spiel heißen: "Queen Bee Shard", nicht "Shard Queen Bee".
     */
    /**
     * Die Beschreibung eines Gegenstands, Zeile für Zeile und ohne Farbcodes.
     *
     * Manche Auskunft steht nur dort: Welche Farbe gerade begünstigt ist, sagt ein
     * Schild im /dyes-Fenster und sonst niemand.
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

        // Ein Buch trägt Verzauberung und Stufe in der Kennung
        // Ein Buch trägt Verzauberung und Stufe - mehr braucht es nicht. "Sunset 1"
        // sagt dasselbe wie "Ultimate Sunset 1 Book" und passt in eine Zeile: Das
        // "Ultimate" steht schon in der Stufe, und ein Buch ist es sowieso
        if (rest.startsWith("ENCHANTMENT_")) {
            String body = rest.substring("ENCHANTMENT_".length());
            if (body.startsWith("ULTIMATE_")) body = body.substring("ULTIMATE_".length());

            int underscore = body.lastIndexOf('_');
            if (underscore > 0) {
                String level = body.substring(underscore + 1);
                if (level.chars().allMatch(Character::isDigit)) {
                    // So schreibt das Spiel das Buch: ENCHANTMENT_MAGMARIZER_6 heißt dort "Pyroclasm"
                    return words(BazaarIds.gameKeyOfBook(body.substring(0, underscore))) + " " + level;
                }
            }
            return words(body);
        }
        if (rest.startsWith("ATTRIBUTE_SHARD_")) {
            // Der Name im Spiel ist der des Shards, nicht der seines Attributs
            String bazaar = ShardIcons.bazaarIdOf(rest);
            if (bazaar != null) return words(bazaar.substring("SHARD_".length())) + " Shard";
            return words(rest.substring("ATTRIBUTE_SHARD_".length())) + " Shard";
        }
        if (rest.startsWith("SHARD_")) {
            return words(rest.substring("SHARD_".length())) + " Shard";
        }
        // Die Liste der Items kennt keine Essence - Hypixel führt sie als Währung.
        // Der Basar handelt sie trotzdem, also braucht sie hier ihren Namen: "Fossil
        // Essence", wie es auch im Spiel steht, nicht "Essence Fossil"
        if (rest.startsWith("ESSENCE_")) {
            return words(rest.substring("ESSENCE_".length())) + " Essence";
        }
        if (rest.startsWith("POTION_")) {
            String name = words(rest.substring("POTION_".length())) + " Potion";
            // Hinter dem Semikolon steht die Stufe, bei einem Trank mit Zusätzen dazu "_ENHANCED_SPLASH"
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
        // Was hinter dem Semikolon steht, ist bei einem Pet die Seltenheit
        String rarity = rarityName(tier);
        return rarity.isEmpty() ? name : name + " (" + rarity + ")";
    }

    /** GOLDEN_DRAGON wird zu "Golden Dragon" */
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

    /** Ein Buch mit genau einer Verzauberung trägt deren Kennung; Mehrfachbücher bleiben Bücher */
    private static String enchantmentId(CompoundTag tag) {
        CompoundTag enchantments = tag.getCompoundOrEmpty("enchantments");
        if (enchantments.size() != 1) return null;
        String name = enchantments.keySet().iterator().next();
        int level = enchantments.getInt(name).orElse(0);
        if (level <= 0) return null;
        return "ENCHANTMENT_" + name.toUpperCase(Locale.ROOT) + "_" + level;
    }

    /** {"type":"GOLDEN_DRAGON","tier":"LEGENDARY", ...} wird zu GOLDEN_DRAGON;4 */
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

    /** Dieselbe Reihenfolge, die auch die Preislisten benutzen */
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

    /** Die Zusätze eines Tranks, in der Reihenfolge, in der die Auktionsliste sie hinter die Stufe schreibt */
    private static final String[] POTION_FLAGS = {"enhanced", "extended", "splash"};

    /**
     * Die Zusätze, die ein Trank trägt, als Endung der Kennung ("_ENHANCED_SPLASH"), sonst leer. Ein verstärkter, verlängerter oder geworfener Trank kostet etwas anderes als der
     * einfache; ohne die Endung hätte er dieselbe Kennung und bekäme dessen Preis. Gilt, wenn das Feld da ist und nicht null (Hypixel schreibt es als 1b).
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
