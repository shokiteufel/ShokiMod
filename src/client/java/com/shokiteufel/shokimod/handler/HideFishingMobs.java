package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.SeaCreatures;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Fishing > Frozen Blaze > Hide fishing mobs: the sea creatures picked in the list are not drawn while the whole set is worn.
 *
 * The user's request (14.12.): "a function at Frozen Blaze with Hide fishing mobs where you can pick mobs in a list, so that you no longer see an Ent, for example". With the aura the
 * common creatures die by themselves, and they only stand in the view.
 *
 * A creature is recognized by its name tag ("[Lv15] Ent 20k/20k❤", read as in the HP list). Hidden are the tag, the mob below it (found as for the box of "Nearby rare") and whatever
 * rides on it or carries it. Only drawing is left out: the mob stays in the world, can be hit, and its name tag is still read by the HP list and the counters.
 *
 * The tick runs every tick while the feature is on and the set is worn, so that a fresh catch is gone within a twentieth of a second; which name a tag carries is remembered per tag,
 * so only a new tag is parsed.
 */
public final class HideFishingMobs {

    /** The remembered verdicts are thrown away this often - an entity ID can be given to another entity later */
    private static final int FORGET_TICKS = 30 * 20;
    /** This far (seen from above) the mob may stand from its tag to count as its mob */
    private static final double MOB_REACH = 4.0;

    /** The pieces of a creature whose tag carries another name than the catch: "A gang of Liltads!" - the name on the tags is assumed, not read off */
    private static final Map<String, String> PART_OF = Map.of("liltad", "tadgang");

    /** The entity IDs that are not drawn right now. Only touched on the client thread (tick and drawing) */
    private static final IntOpenHashSet hidden = new IntOpenHashSet();
    /** ID of a name tag -> is it one of the picked creatures? */
    private static final Map<Integer, Boolean> verdicts = new HashMap<>();
    /** The picked names in lowercase, and the list they were built from */
    private static Set<String> picks = Set.of();
    private static List<String> picksFrom = null;
    private static boolean picksChanged = false;
    private static int forgetTicks = 0;

    private HideFishingMobs() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(HideFishingMobs::tick);
    }

    private static ModConfig.FrozenBlazeCategory cfg() {
        return ModConfig.INSTANCE.fishing.frozenBlaze;
    }

    // ---- The selection ----

    public static boolean wants(SeaCreatures.Creature creature) {
        return creature != null && cfg().hiddenMobs.contains(creature.name());
    }

    public static void toggle(SeaCreatures.Creature creature) {
        if (creature == null) return;
        List<String> list = cfg().hiddenMobs;
        if (!list.remove(creature.name())) list.add(creature.name());
        picksChanged = true;
        ModConfig.INSTANCE.saveNow();
    }

    public static void clearPicks() {
        cfg().hiddenMobs.clear();
        picksChanged = true;
        ModConfig.INSTANCE.saveNow();
    }

    public static int pickedCount() {
        return cfg().hiddenMobs.size();
    }

    /** Pure: the picked names as the comparison needs them (lowercase, without blanks around) */
    static Set<String> normalized(Collection<String> names) {
        Set<String> out = new HashSet<>();
        if (names == null) return out;
        for (String name : names) {
            if (name != null && !name.isBlank()) out.add(name.trim().toLowerCase(Locale.ROOT));
        }
        return out;
    }

    /** Pure: is the creature with this name (as the name tag gives it) one of the picked ones? {@code picks} as from {@link #normalized} */
    static boolean picked(String tagName, Set<String> picks) {
        if (tagName == null || picks == null || picks.isEmpty()) return false;
        String name = tagName.trim().toLowerCase(Locale.ROOT);
        if (picks.contains(name)) return true;
        String whole = PART_OF.get(name);
        return whole != null && picks.contains(whole);
    }

    // ---- For the renderer ----

    /** Is anything hidden right now? Asked for every entity in every frame, before anything else */
    public static boolean any() {
        return !hidden.isEmpty();
    }

    public static boolean hides(Entity entity) {
        return hidden.contains(entity.getId());
    }

    // ---- Tick ----

    private static void tick(Minecraft client) {
        ModConfig.FrozenBlazeCategory c = cfg();
        if (!c.hideMobs || !FrozenBlaze.isWearing() || client.level == null || client.player == null) {
            forget();
            return;
        }
        if (picksFrom != c.hiddenMobs || picksChanged) {
            picksFrom = c.hiddenMobs;
            picksChanged = false;
            picks = normalized(c.hiddenMobs);
            verdicts.clear();
        }
        if (picks.isEmpty()) {
            forget();
            return;
        }
        if (++forgetTicks >= FORGET_TICKS) {
            forgetTicks = 0;
            verdicts.clear();
        }
        try {
            scan(client);
        } catch (RuntimeException e) {
            // A name tag we do not know should not leave anything hidden for good
            hidden.clear();
            ShokiMod.LOGGER.warn("[HideFishingMobs] scan failed: {}", e.toString());
        }
    }

    private static void forget() {
        if (!hidden.isEmpty()) hidden.clear();
        if (!verdicts.isEmpty()) verdicts.clear();
    }

    private static void scan(Minecraft client) {
        hidden.clear();
        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand stand)) continue;
            Component tag = stand.getCustomName();
            if (tag == null) continue;
            int id = stand.getId();
            Boolean verdict = verdicts.get(id);
            if (verdict == null) {
                // Cheap first: a creature's name tag contains "[Lv". Whatever is not readable yet is asked again in the next tick
                String plain = tag.getString();
                if (!plain.contains("[Lv")) continue;
                SeaCreatureHp.Parsed parsed = SeaCreatureHp.parse(id, SeaCreatureHp.legacy(tag), plain);
                if (parsed == null) continue;
                verdict = picked(parsed.name(), picks);
                verdicts.put(id, verdict);
            }
            if (!verdict) continue;
            hidden.add(id);
            hideMob(client, stand);
        }
    }

    /** The mob below the tag, with whatever it rides on and whatever rides on it */
    private static void hideMob(Minecraft client, ArmorStand stand) {
        Entity mob = client.level.getEntity(SeaCreatureNear.mobUnder(client, stand));
        if (mob == null || mob == client.player || mob.isRemoved()) return;
        // mobUnder falls back to the preceding ID when nothing stands below the tag: that one only counts if it is really there
        double dx = mob.getX() - stand.getX();
        double dz = mob.getZ() - stand.getZ();
        if (dx * dx + dz * dz > MOB_REACH * MOB_REACH || Math.abs(mob.getY() - stand.getY()) > 10.0) return;
        Entity root = mob.getRootVehicle();
        if (root == client.player) return;
        hidden.add(root.getId());
        for (Entity rider : root.getIndirectPassengers()) {
            if (rider != client.player) hidden.add(rider.getId());
        }
    }
}
