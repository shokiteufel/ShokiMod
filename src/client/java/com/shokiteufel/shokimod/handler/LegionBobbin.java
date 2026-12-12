package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.UUID;

/**
 * Legion and Bobbin' Time: how many players and how many fishing hooks are nearby, and what the two ultimate enchantments of the
 * armor make of them.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, "Legion/Bobbin Overlay"). The rules come from there: Legion counts real players (UUID version 4,
 * so no NPCs) within a radius of 30 blocks, without oneself, at most 20, and gives 0.07 percent per player per level; Bobbin' Time
 * counts fishing hooks within a radius of 30 blocks, at most 5, and gives 0.2 percent per hook per level. The levels are in the data of the
 * four armor pieces ({@code enchantments}: {@code ultimate_legion}, {@code ultimate_bobbin_time}) and are added up. The implementation is
 * our own work: Java, counting every five ticks and reading the armor once per second instead of per tick, the numbers fixed in the code (SkyHanni fetches
 * them from its database; they are the same there).
 */
public final class LegionBobbin {

    /** Radius in blocks within which players and hooks count */
    static final double DISTANCE = 30.0;
    static final int LEGION_LIMIT = 20;
    static final double LEGION_PER_LEVEL = 0.07;
    static final int BOBBIN_LIMIT = 5;
    static final double BOBBIN_PER_LEVEL = 0.2;
    private static final int COUNT_EVERY_TICKS = 5;
    private static final int ARMOR_EVERY_TICKS = 20;
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    /** The levels of both enchantments, added up over the armor (or one piece) */
    public record Levels(int legion, int bobbin) {
        Levels plus(Levels other) {
            return new Levels(legion + other.legion, bobbin + other.bobbin);
        }
    }

    private static int countTicks = COUNT_EVERY_TICKS;
    private static int armorTicks = ARMOR_EVERY_TICKS;
    private static int players = 0;
    private static int bobbers = 0;
    private static int legionLevels = 0;
    private static int bobbinLevels = 0;

    private LegionBobbin() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(LegionBobbin::tick);
    }

    /** The levels from the item's own data ({@code custom_data}); if an enchantment is missing, its level is 0 */
    static Levels levelsOf(CompoundTag customData) {
        if (customData == null) return new Levels(0, 0);
        CompoundTag enchantments = customData.getCompoundOrEmpty("enchantments");
        int legion = Math.max(0, enchantments.getInt("ultimate_legion").orElse(0));
        int bobbin = Math.max(0, enchantments.getInt("ultimate_bobbin_time").orElse(0));
        return new Levels(legion, bobbin);
    }

    /** How many percent: levels times value per level times count */
    static double percent(int levels, double perLevel, int count) {
        return levels * perLevel * count;
    }

    /** A real player has a UUID of version 4; NPCs carry version 2 */
    static boolean realPlayer(UUID id) {
        return id != null && id.version() == 4;
    }

    /** Is something within the radius? Asked with the square of the distance (without square root) */
    static boolean inRange(double distanceSquared) {
        return distanceSquared <= DISTANCE * DISTANCE;
    }

    private static void reset() {
        countTicks = COUNT_EVERY_TICKS;
        armorTicks = ARMOR_EVERY_TICKS;
        players = 0;
        bobbers = 0;
        legionLevels = 0;
        bobbinLevels = 0;
    }

    private static void tick(Minecraft client) {
        if (!FeatureGate.legionBobbin()) {
            reset();
            return;
        }
        LocalPlayer player = client.player;
        if (player == null || client.level == null || !GameState.Server.isSkyblock()) {
            reset();
            return;
        }
        // Read right away on switching on (after reset() the counters are already at the target), then on the cycle
        if (++armorTicks >= ARMOR_EVERY_TICKS) {
            armorTicks = 0;
            Levels sum = new Levels(0, 0);
            for (EquipmentSlot slot : ARMOR) {
                sum = sum.plus(levelsOf(player.getItemBySlot(slot)));
            }
            legionLevels = sum.legion();
            bobbinLevels = sum.bobbin();
        }
        if (++countTicks >= COUNT_EVERY_TICKS) {
            countTicks = 0;
            int nearPlayers = 0;
            int nearHooks = 0;
            for (Entity entity : client.level.entitiesForRendering()) {
                if (entity == player) continue;
                if (entity instanceof FishingHook) {
                    if (inRange(player.distanceToSqr(entity))) nearHooks++;
                } else if (entity instanceof Player other && realPlayer(other.getUUID()) && inRange(player.distanceToSqr(other))) {
                    nearPlayers++;
                }
            }
            players = Math.min(nearPlayers, LEGION_LIMIT);
            bobbers = Math.min(nearHooks, BOBBIN_LIMIT);
        }
    }

    private static Levels levelsOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return new Levels(0, 0);
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? new Levels(0, 0) : levelsOf(data.copyTag());
    }

    /** Does the armor carry Legion? */
    public static boolean wearingLegion() {
        return legionLevels > 0;
    }

    /** Does the armor carry Bobbin' Time? */
    public static boolean wearingBobbin() {
        return bobbinLevels > 0;
    }

    /** Players nearby, at most 20 (more do not count) */
    public static int players() {
        return players;
    }

    /** Fishing hooks nearby, at most 5 (more do not count) */
    public static int bobbers() {
        return bobbers;
    }

    /** What Legion currently gives, in percent */
    public static double legionPercent() {
        return percent(legionLevels, LEGION_PER_LEVEL, players);
    }

    /** What Bobbin' Time currently gives, in percent */
    public static double bobbinPercent() {
        return percent(bobbinLevels, BOBBIN_PER_LEVEL, bobbers);
    }
}
