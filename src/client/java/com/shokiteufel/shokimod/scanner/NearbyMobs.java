package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.data.CustomMob;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.render.EntityHighlightManager;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The mobs nearby, summarised for the display.
 *
 * The same grouping as in the selection window: named mobs by their cleaned
 * name, unnamed ones by type, variant and visibility. Identical ones come as one
 * entry with a count - otherwise there would be twenty "Zombie" lines below each other.
 */
public final class NearbyMobs {

    /** A new search happens at most twice a second; every frame would be a waste */
    private static final long SCAN_INTERVAL_MILLIS = 500L;

    /**
     * A found mob together with everything needed to add it to your own list.
     *
     * @param pattern    search name for named mobs, otherwise empty
     * @param typeId     entity type for unnamed ones, otherwise empty
     * @param count      how many of them are in range
     * @param distance   distance to the nearest one
     */
    public record Entry(String label, String pattern, String typeId, String variant,
                        boolean invisible, int count, double distance) {

        public boolean isNamed() {
            return !pattern.isEmpty();
        }

        /** Builds the entry for your own list from it */
        public CustomMob toCustomMob() {
            return isNamed()
                    ? CustomMob.byName(pattern, CustomMob.DEFAULT_COLOR)
                    : CustomMob.byType(typeId, label, invisible, variant, CustomMob.DEFAULT_COLOR);
        }

        /** Is this entry of your own list the same mob? */
        public boolean matches(CustomMob mob) {
            return isNamed()
                    ? mob.isNameMode() && mob.pattern.equalsIgnoreCase(pattern)
                    : !mob.isNameMode() && typeId.equals(mob.typeId)
                            && variant.equalsIgnoreCase(mob.variant);
        }

        /** Is it already in your own list? */
        public boolean alreadyAdded() {
            for (CustomMob mob : ModConfig.INSTANCE.mobVisuals.customTargets) {
                if (matches(mob)) return true;
            }
            return false;
        }
    }

    private static List<Entry> cached = List.of();
    private static long cachedAt = 0L;

    private NearbyMobs() {
    }

    public static List<Entry> entries() {
        long now = System.currentTimeMillis();
        if (now - cachedAt < SCAN_INTERVAL_MILLIS) return cached;
        cachedAt = now;
        cached = scan();
        return cached;
    }

    /** Only the named ones or only the unnamed ones */
    public static List<Entry> entries(boolean named) {
        return entries().stream().filter(e -> e.isNamed() == named).toList();
    }

    private static List<Entry> scan() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) return List.of();

        // The radius set under /shoki, uncut. This is affordable because the
        // box is buffered - the search runs twice a second, not in every frame
        double reach = ModConfig.INSTANCE.mobVisuals.pickRadiusBlocks();
        double reachSqr = reach * reach;
        Map<String, Entry> merged = new LinkedHashMap<>();

        for (Entity entity : client.level.entitiesForRendering()) {
            if (entity == client.player) continue;

            double distanceSqr = entity.distanceToSqr(client.player);
            if (distanceSqr > reachSqr) continue;
            double distance = Math.sqrt(distanceSqr);

            String key;
            Entry fresh;
            if (entity.getCustomName() != null) {
                String pattern = CustomMob.cleanPattern(entity.getCustomName().getString());
                if (pattern.isEmpty()) continue;
                key = "name|" + pattern;
                fresh = new Entry(pattern, pattern, "", "", false, 1, distance);
            } else {
                // Unnamed ones by type. Players and empty name tag armour stands are not mobs
                if (entity instanceof Player) continue;
                if (entity instanceof ArmorStand stand && stand.isMarker()) continue;

                String variant = CustomMob.variantOf(entity);
                boolean invisible = entity.isInvisible();
                String typeId = entity.getType().getDescriptionId();

                // ShokiMod knows some of these mobs by name - then use it,
                // instead of showing "Tropical Fish" three times
                String known = EntityHighlightManager.describe(entity);
                String label = known != null
                        ? known
                        : entity.getType().getDescription().getString()
                                + (variant.isEmpty() ? "" : " §7(" + variant.toLowerCase() + ")")
                                + (invisible ? " §8[invisible]" : "");

                key = "type|" + typeId + "|" + invisible + "|" + variant;
                fresh = new Entry(label, "", typeId, variant, invisible, 1, distance);
            }

            Entry previous = merged.get(key);
            merged.put(key, previous == null ? fresh
                    : new Entry(previous.label(), previous.pattern(), previous.typeId(),
                            previous.variant(), previous.invisible(), previous.count() + 1,
                            Math.min(previous.distance(), distance)));
        }

        List<Entry> out = new ArrayList<>(merged.values());
        out.sort(Comparator.comparingDouble(Entry::distance));
        return out;
    }
}
