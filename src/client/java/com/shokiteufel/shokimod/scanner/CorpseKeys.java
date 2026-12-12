package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Which corpse keys one is carrying - and for which corpse in the mineshaft none is there.
 *
 * A Lapis corpse needs no key, a Tungsten one a TUNGSTEN_KEY, an
 * Umber one an UMBER_KEY and a Vanguard one a SKELETON_KEY. That is a fact
 * about Hypixel, looked up in SkyHanni's CorpseType (AGPL, no code adopted) -
 * and one that is easy to guess wrong: the Skeleton Key does not belong to Lapis.
 *
 * The point: standing in front of an Umber corpse without having the key with you
 * is otherwise only noticed there. In the mineshaft the number is shown next to the corpse.
 */
public final class CorpseKeys {

    /** Which corpse type needs which key. Lapis is not listed - it needs none */
    private static final Map<String, String> KEYS = Map.of(
            "tungsten", "TUNGSTEN_KEY",
            "umber", "UMBER_KEY",
            "vanguard", "SKELETON_KEY");

    /** The name as it should appear in the box */
    private static final Map<String, String> LABELS = Map.of(
            "TUNGSTEN_KEY", "Tungsten",
            "UMBER_KEY", "Umber",
            "SKELETON_KEY", "Skeleton");

    /** Twice per second is enough: counting through the inventory is cheap, but not free */
    private static final long SCAN_INTERVAL_MILLIS = 500L;

    private static Map<String, Integer> counts = Map.of();
    private static long lastScanMillis = 0L;

    private CorpseKeys() {
    }

    /**
     * How many keys of this kind one is carrying.
     *
     * @param keyId TUNGSTEN_KEY, UMBER_KEY or SKELETON_KEY
     */
    public static int count(String keyId) {
        Integer found = counts().get(keyId);
        return found == null ? 0 : found;
    }

    /** Is this a corpse key? */
    public static boolean isKey(String itemId) {
        return itemId != null && LABELS.containsKey(itemId);
    }

    /** The key this corpse type needs - or null if none is required */
    public static String keyFor(String corpseType) {
        return corpseType == null ? null : KEYS.get(corpseType.toLowerCase(Locale.ROOT));
    }

    /** Is a key missing for this corpse type? */
    public static boolean missing(String corpseType) {
        String key = keyFor(corpseType);
        return key != null && count(key) <= 0;
    }

    /** What one is carrying, as a line: "1 Umber, 2 Skeleton" - or empty */
    public static String summary() {
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, String> entry : LABELS.entrySet()) {
            int amount = count(entry.getKey());
            if (amount <= 0) continue;
            if (!out.isEmpty()) out.append(", ");
            out.append(amount).append(' ').append(entry.getValue());
        }
        return out.toString();
    }

    /**
     * The keys in the inventory, recounted at most twice per second.
     *
     * Only the inventory is counted, not the Ender Chest: what lies there does not help
     * in front of a corpse.
     */
    private static Map<String, Integer> counts() {
        long now = System.currentTimeMillis();
        if (now - lastScanMillis < SCAN_INTERVAL_MILLIS) return counts;
        lastScanMillis = now;

        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) {
            counts = Map.of();
            return counts;
        }

        Map<String, Integer> found = new LinkedHashMap<>();
        Inventory inventory = client.player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            String id = SkyBlockItems.idOf(stack);
            if (id == null || !LABELS.containsKey(id)) continue;
            found.merge(id, stack.getCount(), Integer::sum);
        }
        counts = Map.copyOf(found);
        return counts;
    }

    /**
     * The corpses of the mineshaft for which a key is missing.
     *
     * Only the still open ones are considered: a looted corpse needs no
     * key anymore.
     */
    public static List<String> missingFor(List<MiningState.Corpse> corpses) {
        if (corpses == null || corpses.isEmpty()) return List.of();
        java.util.List<String> out = new java.util.ArrayList<>();
        for (int i = 0; i < corpses.size(); i++) {
            MiningState.Corpse corpse = corpses.get(i);
            if (corpse.open() <= 0) continue;
            if (missing(corpse.type()) && !out.contains(corpse.type())) out.add(corpse.type());
        }
        return out;
    }
}
