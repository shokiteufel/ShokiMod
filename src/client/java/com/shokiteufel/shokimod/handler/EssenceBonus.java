package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.fishingprofit.Profile;
import com.shokiteufel.shokimod.scanner.PetState;
import com.shokiteufel.shokimod.util.PetBook;
import com.shokiteufel.shokimod.util.PetLevels;
import com.shokiteufel.shokimod.util.TextCodes;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The extra Essence a player gets on top of what a reward chest shows.
 *
 * Two things add to it. The attribute of the Essence's own shard ("Essence of Crimson", Lava Leech) gives 1% per level, made stronger by "Echo of Essence"
 * (Komodo Dragon, 2% per level), which in turn is made stronger by "Echo of Echoes" (Tiamat, 5% per level): at most 10% x 1.3 = 13%. And the Kuudra pet
 * gives Crimson Essence 0.2% per level (0.15% as RARE, nothing below). Pet and shards multiply, as the IQ mod reckons it; the wiki names the ranges but
 * not how they combine.
 *
 * The shards are known once a profile viewer has shown the own profile ({@link PvProfile}). The pet's bonus is passive - owning it is enough -, so the best
 * Kuudra pet ever seen counts: from the Pets menu ({@link PetBook}), from a profile viewer, or as the active pet. Both are kept and only rise.
 */
public final class EssenceBonus {

    /** Essence ID to the attribute of its shard, as Hypixel's profile names it; all of these shards are RARE */
    private static final Map<String, String> ATTRIBUTE = Map.of(
            "ESSENCE_CRIMSON", "crimson_essence", "ESSENCE_UNDEAD", "undead_essence", "ESSENCE_WITHER", "wither_essence",
            "ESSENCE_DRAGON", "dragon_essence", "ESSENCE_ICE", "ice_essence", "ESSENCE_SPIDER", "spider_essence");
    private static final String ECHO = "echo_of_essence";
    private static final String ECHO_OF_ECHOES = "echo_of_echoes";

    private static int ticks;

    private EssenceBonus() {
    }

    /** A profile viewer showed the own profile: attribute (lower case) to the shards syphoned into it, or null */
    public static void shardsSeen(Map<String, Integer> attributes) {
        if (attributes == null) return;
        Map<String, Integer> kept = ProfitTracker.cfg().essenceShards;
        boolean changed = false;
        for (String key : attributes.keySet()) {
            if (!key.equals(ECHO) && !key.equals(ECHO_OF_ECHOES) && !ATTRIBUTE.containsValue(key)) continue;
            int shards = attributes.get(key);
            if (shards > kept.getOrDefault(key, 0)) {
                kept.put(key, shards);
                changed = true;
            }
        }
        if (changed) ShokiMod.LOGGER.info("[Essence] shards from /pv: {}", kept);
    }

    /** When a salvage window was last open */
    private static long salvageSeenAt;
    /** Essence from salvaging can show up this long after the window */
    private static final long SALVAGE_MILLIS = 15_000L;

    /** Every tick: is a salvage window open? Once a second: which Kuudra pets are known? */
    public static void tick() {
        Screen screen = Minecraft.getInstance().gui.screen();
        if (screen != null && TextCodes.strip(screen.getTitle().getString()).contains("Salvage")) salvageSeenAt = System.currentTimeMillis();
        if (ticks++ % 20 != 0) return;
        if (PetState.known() && "Kuudra".equalsIgnoreCase(PetState.name())) petSeen(petPercent(PetState.rarity(), PetState.level()));
        for (PetBook.Entry pet : PetBook.entries()) {
            if (pet.key().toUpperCase(Locale.ROOT).startsWith("KUUDRA")) petOwned(pet.tier(), pet.exp());
        }
    }

    /** An owned Kuudra pet with its experience; nothing happens while the level table is not there yet */
    static void petOwned(String tier, double exp) {
        if (tier == null || tier.isBlank()) return;
        PetLevels.Table table = PetLevels.tableFor("KUUDRA", tier.toUpperCase(Locale.ROOT));
        if (table != null) petSeen(petPercent(tier, levelOf(table, exp)));
    }

    /** Pure: the level this total experience has reached */
    static int levelOf(PetLevels.Table table, double exp) {
        int level = 1;
        while (level < table.maxLevel() && table.totalTo(level + 1) <= exp) level++;
        return level;
    }

    private static void petSeen(double percent) {
        if (percent > ProfitTracker.cfg().kuudraPetEssencePercent) {
            ProfitTracker.cfg().kuudraPetEssencePercent = percent;
            ShokiMod.LOGGER.info("[Essence] Kuudra pet known: +{}% Crimson Essence", percent);
        }
    }

    /** Takes out of a gain what was booked for salvaged armor already, if it comes from salvaging */
    public static Map<String, Integer> withoutSalvaged(Map<String, Integer> gains) {
        if (System.currentTimeMillis() - salvageSeenAt > SALVAGE_MILLIS) return gains;
        Integer crimson = gains.get("ESSENCE_CRIMSON");
        long pending = ProfitTracker.cfg().kuudraSalvagePending;
        if (crimson == null || pending <= 0) return gains;
        int taken = (int) Math.min(pending, crimson);
        ProfitTracker.cfg().kuudraSalvagePending = pending - taken;
        ShokiMod.LOGGER.info("[Essence] salvage: {} of {} Crimson Essence was booked with the chest already", taken, crimson);
        Map<String, Integer> out = new LinkedHashMap<>(gains);
        if (crimson > taken) out.put("ESSENCE_CRIMSON", crimson - taken);
        else out.remove("ESSENCE_CRIMSON");
        return out;
    }

    /** What the reward chest's amount grows by for this player; 0 if nothing is known or the option is off */
    public static int extra(String essenceId, int amount) {
        if (!ProfitTracker.cfg().chestEssenceBonus || amount <= 0) return 0;
        Map<String, Integer> shards = ProfitTracker.cfg().essenceShards;
        String attribute = ATTRIBUTE.get(essenceId);
        double shard = attribute == null ? 0 : shardPercent(
                Profile.syphoned("R", shards.getOrDefault(attribute, 0)),
                Profile.syphoned("E", shards.getOrDefault(ECHO, 0)),
                Profile.syphoned("L", shards.getOrDefault(ECHO_OF_ECHOES, 0)));
        double pet = "ESSENCE_CRIMSON".equals(essenceId) ? ProfitTracker.cfg().kuudraPetEssencePercent : 0;
        int extra = extra(amount, shard, pet);
        if (extra > 0) {
            ShokiMod.LOGGER.info("[Essence] {} x{} from a chest: +{} on top (shards {}%, pet {}%)", essenceId, amount, extra,
                    String.format(Locale.ROOT, "%.2f", shard), String.format(Locale.ROOT, "%.2f", pet));
        }
        return extra;
    }

    /** Pure: the percent the shards add, from the three levels (0 to 10 each) */
    static double shardPercent(int essenceLevel, int echoLevel, int echoOfEchoesLevel) {
        return essenceLevel * (1 + echoLevel * 0.02 * (1 + echoOfEchoesLevel * 0.05));
    }

    /** Pure: the percent a Kuudra pet adds to Crimson Essence */
    static double petPercent(String rarity, int level) {
        if (rarity == null || level <= 0) return 0;
        return switch (rarity.toUpperCase(Locale.ROOT)) {
            case "RARE" -> level * 0.15;
            case "EPIC", "LEGENDARY", "MYTHIC" -> level * 0.2;
            default -> 0;
        };
    }

    /** Pure: what comes on top of {@code amount} with these two bonuses, which multiply */
    static int extra(int amount, double shardPercent, double petPercent) {
        double factor = (1 + shardPercent / 100.0) * (1 + petPercent / 100.0);
        return (int) Math.max(0, Math.round(amount * factor) - amount);
    }
}
