package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.data.ModConfig.EivPriceSource;
import com.shokiteufel.shokimod.util.EivData.Reforge;
import com.shokiteufel.shokimod.util.EivData.Upgrade;
import com.shokiteufel.shokimod.util.EivData.ValueData;
import com.shokiteufel.shokimod.util.ItemValue.BazaarPrice;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Estimated Item Value in the game: the prices, names and tables that the calculator ({@link EivCalculator}) asks for, from what the mod already has -
 * Bazaar prices and lowest BIN of the Profit Tracker ({@link ItemValue}), the item list ({@link ItemNames}) and the tables from {@link EivData}.
 *
 * The price follows SkyHanni's rule: currency first, a few fixed prices, then the Bazaar according to the chosen source (instant buy, instant sell), then
 * the lowest BIN, then the NPC price.
 */
public final class EivLive implements EivCalculator.Env {

    public static final EivLive INSTANCE = new EivLive();

    private static final Pattern PET_LEVEL = Pattern.compile("\\[Lvl (\\d+)]");

    private EivLive() {
    }

    // ------------------------------------------------------------------ Item

    /** The item for the calculator, or null if it is not a SkyBlock item */
    public static EivCalculator.Subject subjectOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;
        CompoundTag tag = data.copyTag();
        String raw = tag.getStringOr("id", "");
        if (raw.isEmpty()) return null;
        String id = SkyBlockItems.idOf(stack);
        if (id == null) return null;
        String name = stack.getHoverName().getString();
        String priceId = id;
        if (raw.equals("PET")) {
            Matcher m = PET_LEVEL.matcher(name);
            if (m.find()) priceId = id + "+" + m.group(1);
        }
        return new EivCalculator.Subject(id, raw, priceId, tag, SkyBlockItems.loreOf(stack), name);
    }

    // ------------------------------------------------------------------ Prices

    @Override
    public Double price(String id, EivPriceSource source) {
        if (id == null || id.isEmpty()) return null;
        if (id.equals("SKYBLOCK_COIN")) return 1.0;
        switch (id) {
            case "GEMSTONE_COLLECTION", "JASPER_CRYSTAL", "RUBY_CRYSTAL" -> {
                return 0.0;
            }
            case "WISP_POTION" -> {
                return 20_000.0;
            }
            case "ENCHANTED_HAY_BLOCK" -> {
                return 7_776.0;
            }
            case "TIGHTLY_TIED_HAY_BALE" -> {
                return 1_119_744.0;
            }
            default -> {
                // further down
            }
        }
        if (source != EivPriceSource.NPC_SELL) {
            for (String candidate : SkyBlockItems.priceCandidates(id)) {
                BazaarPrice bazaar = ItemValue.bazaarPrice(candidate);
                if (bazaar != null) {
                    double value = source == EivPriceSource.INSTANT_BUY ? bazaar.sellOrder() : bazaar.instantSell();
                    if (value > 0) return value;
                }
            }
            for (String candidate : SkyBlockItems.priceCandidates(id)) {
                Double bin = ItemValue.LOWEST_BIN.get(candidate);
                if (bin != null && bin > 0) return bin;
            }
            if (id.equals("JACK_O_LANTERN")) {
                Double pumpkin = price("PUMPKIN", source);
                return (pumpkin == null ? 0.0 : pumpkin) + 1;
            }
        }
        // 6.8 for some players; the NPC pays 7
        if (id.equals("GOLDEN_CARROT")) return 7.0;
        double npc = ItemNames.npcSellPrice(id);
        return npc > 0 ? npc : null;
    }

    // ------------------------------------------------------------------ Names

    private static String words(String raw) {
        StringBuilder out = new StringBuilder();
        for (String part : raw.toLowerCase(Locale.ROOT).split("_")) {
            if (part.isEmpty()) continue;
            if (!out.isEmpty()) out.append(' ');
            out.append(Character.toUpperCase(part.charAt(0))).append(part, 1, part.length());
        }
        return out.toString();
    }

    private static String rarityColour(String tier) {
        if (tier == null) return "§f";
        return switch (tier.toUpperCase(Locale.ROOT)) {
            case "UNCOMMON" -> "§a";
            case "RARE" -> "§9";
            case "EPIC" -> "§5";
            case "LEGENDARY" -> "§6";
            case "MYTHIC" -> "§d";
            case "DIVINE" -> "§b";
            case "SPECIAL", "VERY_SPECIAL" -> "§c";
            case "SUPREME" -> "§4";
            default -> "§f";
        };
    }

    /** The name for an ID, in the color of the rarity; books as "Sharpness VI" in blue, ultimates in pink, essences in pink */
    static String coloured(String id) {
        if (id.equals("SKYBLOCK_COIN")) return "§6Coins";
        if (id.startsWith("ENCHANTMENT_")) {
            String body = id.substring("ENCHANTMENT_".length());
            boolean ultimate = body.startsWith("ULTIMATE_");
            if (ultimate) body = body.substring("ULTIMATE_".length());
            int underscore = body.lastIndexOf('_');
            String level = "";
            if (underscore > 0 && body.substring(underscore + 1).chars().allMatch(Character::isDigit)) {
                level = " " + EivFormat.roman(Integer.parseInt(body.substring(underscore + 1)));
                body = body.substring(0, underscore);
            }
            return (ultimate ? "§d§l" : "§9") + words(body) + level;
        }
        if (id.startsWith("ESSENCE_")) return "§d" + words(id.substring("ESSENCE_".length())) + " Essence";
        String name = ItemNames.displayName(id);
        if (name == null || name.isBlank()) name = SkyBlockItems.readableName(id);
        return rarityColour(ItemNames.tier(id)) + name;
    }

    @Override
    public String name(String id) {
        return coloured(id);
    }

    // ------------------------------------------------------------------ Tables

    @Override
    public Reforge reforge(String modifier) {
        return EivData.REFORGES.get(modifier);
    }

    @Override
    public Map<Integer, Upgrade> essence(String id) {
        return EivData.ESSENCE.get(id);
    }

    @Override
    public Set<String> essenceIds() {
        EivData.ESSENCE.prefetch();
        return EivData.ESSENCE.keys();
    }

    @Override
    public boolean hasGemSlotData() {
        EivData.GEM_SLOTS.prefetch();
        return EivData.GEM_SLOTS.ready();
    }

    @Override
    public Map<String, List<String>> gemSlots(String id) {
        return EivData.GEM_SLOTS.get(id);
    }

    @Override
    public ValueData values() {
        return EivData.VALUES.get("data");
    }

    @Override
    public boolean stacking(String enchant) {
        return EivData.STACKING.get(enchant) != null;
    }

    @Override
    public boolean bazaar(String id) {
        if (ItemValue.bazaarPrice(id) != null) return true;
        // A book that is named differently in the Bazaar than in the game (Looting VII is there as ENCHANTMENT_LOOTING_NEW_7): otherwise it would be missing from the calculation
        String renamed = SkyBlockItems.bazaarBookId(id);
        return renamed != null && ItemValue.bazaarPrice(renamed) != null;
    }
}
