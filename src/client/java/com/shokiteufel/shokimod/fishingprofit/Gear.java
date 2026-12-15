package com.shokiteufel.shokimod.fishingprofit;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One piece of worn gear as the game's "Stats & Equipment" menu describes it */
public final class Gear {

    /** The places of the menu, as Hypixel lays them out: equipment on the left, armor beside it */
    public static final Map<Integer, String> SLOTS = Map.of(2, "rod", 10, "necklace", 19, "cloak", 28, "belt", 37, "gloves",
            11, "helmet", 20, "chestplate", 29, "leggings", 38, "boots", 47, "pet");
    /** The order in which a list shows them */
    public static final List<String> KINDS = List.of("rod", "pet", "helmet", "chestplate", "leggings", "boots", "necklace", "cloak", "belt", "gloves");

    private static final Pattern RARITY = Pattern.compile("^(?:a )?(?:SHINY )?(COMMON|UNCOMMON|RARE|EPIC|LEGENDARY|MYTHIC|DIVINE|VERY SPECIAL|SPECIAL|SUPREME|ULTIMATE)\\b[A-Z ]*(?: a)?$");
    private static final Pattern ENCHANTS = Pattern.compile("^[A-Z][A-Za-z'\\- ]* [IVXL]+(?:, [A-Z][A-Za-z'\\- ]* [IVXL]+)*,?$");
    private static final Pattern PART = Pattern.compile("^[^A-Za-z0-9\\s]+\\s+([A-Z][A-Za-z' ]* (Hook|Line|Sinker))$");
    private static final String HELD = "Held Item: ";

    public final String kind;
    public final String name;
    /** "MYTHIC", "LEGENDARY", ...; empty if the item names none */
    public final String rarity;
    public final List<String> lore;
    public final List<String> enchants = new ArrayList<>();
    /** Rod parts with what they do */
    public String hook = "", line = "", sinker = "";
    public String hookText = "", lineText = "", sinkerText = "";
    /** What a pet holds */
    public String held = "";

    public Gear(String kind, String name, List<String> lore) {
        this.kind = kind;
        this.name = name;
        this.lore = List.copyOf(lore);
        this.rarity = rarityOf(lore);
        for (int i = 0; i < lore.size(); i++) {
            String text = lore.get(i).trim();
            if (!kind.equals("pet") && ENCHANTS.matcher(text).matches()) {
                for (String enchant : text.split(",")) {
                    if (!enchant.isBlank()) enchants.add(enchant.trim());
                }
            }
            if (text.startsWith(HELD)) held = text.substring(HELD.length());
            if (!kind.equals("rod")) continue;
            Matcher part = PART.matcher(text);
            if (!part.matches()) continue;
            StringBuilder does = new StringBuilder();
            for (int j = i + 1; j < lore.size() && !lore.get(j).isBlank(); j++) does.append(does.isEmpty() ? "" : " ").append(lore.get(j).trim());
            switch (part.group(2)) {
                case "Hook" -> {
                    hook = part.group(1);
                    hookText = does.toString();
                }
                case "Line" -> {
                    line = part.group(1);
                    lineText = does.toString();
                }
                default -> {
                    sinker = part.group(1);
                    sinkerText = does.toString();
                }
            }
        }
    }

    /** The rarity at the end of a description, or an empty text: then the slot holds no item of the player */
    public static String rarityOf(List<String> lore) {
        for (int i = lore.size() - 1; i >= 0; i--) {
            Matcher m = RARITY.matcher(lore.get(i).trim());
            if (m.matches()) return m.group(1);
        }
        return "";
    }

    /** The level of an enchant ("Caster" -> 6), 0 without it */
    public int enchant(String wanted) {
        for (String enchant : enchants) {
            int space = enchant.lastIndexOf(' ');
            if (space > 0 && enchant.substring(0, space).equals(wanted)) return Profile.roman(enchant.substring(space + 1));
        }
        return 0;
    }
}
