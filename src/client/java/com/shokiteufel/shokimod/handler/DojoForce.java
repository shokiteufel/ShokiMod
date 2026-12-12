package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.render.EntityHighlightManager;
import com.shokiteufel.shokimod.render.WorldTextRenderer;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Dojo > Force helper (idea and rules from Skyblocker, ForceTestHelper): In the Test of Force every zombie disappears after a good ten seconds, a hit resets
 * the time, and zombies with a minus in their name cost points. The helper writes the remaining time in seconds above each zombie (green, from one second
 * down yellow, at zero red) and outlines the minus zombies in red.
 *
 * The time per zombie is started on first sight and renewed on a hit by the player (Fabric: AttackEntityCallback). Only the numbers
 * of the zombies are remembered, not the zombies themselves - otherwise the list would hold on to the whole world after the test.
 */
public final class DojoForce {

    /** How long a zombie lives before it disappears, and how long again after a hit (Skyblocker: 10100 ms) */
    static final long LIFETIME_MS = 10_100L;
    /** The outline of the minus zombies (red) */
    private static final int NEGATIVE_RGB = 0xFF0000;
    /** The colors of the time (ARGB): green, yellow, red like the chat colors */
    private static final int GREEN = 0xFF55FF55;
    private static final int YELLOW = 0xFFFFFF55;
    private static final int RED = 0xFFFF5555;
    /** The time only starts for a zombie that is this close when first seen (blocks horizontally, vertically) - as in Skyblocker */
    private static final double SPAWN_NEAR_SQR = 50.0 * 50.0;
    private static final double SPAWN_NEAR_Y = 5.0;

    /** The end of the time (clock milliseconds) per zombie number */
    private static final Map<Integer, Long> expiresAt = new HashMap<>();
    private static int generation = -1;

    private static final int LOG_MAX = 12;
    private static int logged = 0;
    private static String lastLog = "";

    private DojoForce() {
    }

    // ------------------------------------------------------------------ pure

    /** Does this zombie cost points? Its name has a minus (Skyblocker); color codes do not count */
    static boolean isNegative(String name) {
        return DojoNames.plain(name).indexOf('-') >= 0;
    }

    /** How many seconds left until the end; never below zero */
    static float secondsLeft(long expires, long now) {
        return Math.max((expires - now) / 1000f, 0f);
    }

    /** The text for the time: one decimal place, always with a dot */
    static String text(float seconds) {
        return String.format(Locale.ROOT, "%.1f", seconds);
    }

    /** The color for the time: green above one second, yellow below that down to zero, red at zero */
    static int colour(float seconds) {
        if (seconds > 1f) return GREEN;
        if (seconds > 0f) return YELLOW;
        return RED;
    }

    /** Starts a zombie's time: only if it does not have one yet. Returns whether it was newly started */
    static boolean track(int id, long now) {
        return expiresAt.putIfAbsent(id, now + LIFETIME_MS) == null;
    }

    /** A hit resets the time - only for a zombie whose time is already running. Returns whether it was reset */
    static boolean hit(int id, long now) {
        if (!expiresAt.containsKey(id)) return false;
        expiresAt.put(id, now + LIFETIME_MS);
        return true;
    }

    /** The end of a zombie's time, or null if it has none (for the test) */
    static Long expiresAtOf(int id) {
        return expiresAt.get(id);
    }

    static void clear() {
        expiresAt.clear();
    }

    /** A new test (or an end) invalidates all numbers: the game's numbers are reused. Returns whether it was cleared */
    static boolean syncGeneration(int current) {
        if (current == generation) return false;
        generation = current;
        expiresAt.clear();
        return true;
    }

    // ------------------------------------------------------------------ Game

    /** Is the helper currently running: switched on, in the arena and in the Test of Force? */
    public static boolean active() {
        return FeatureGate.dojoForce() && DojoState.inArena() && DojoState.challenge() == DojoState.Challenge.FORCE;
    }

    /** A hit by the player on an entity: for a zombie of the test its time starts over. Registered once at mod startup */
    public static void register() {
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (entity instanceof Zombie && active()) hit(entity.getId(), System.currentTimeMillis());
            return InteractionResult.PASS;
        });
    }

    /** Keep the times and outline the minus zombies. Called from the tick of the mob highlighting, once per tick */
    public static void mark(Minecraft client) {
        if (client == null || client.level == null || client.player == null || !active()) return;
        syncGeneration(DojoState.generation());

        long now = System.currentTimeMillis();
        DojoNames.Scene scene = DojoNames.scan(client);
        Set<Integer> present = new HashSet<>();
        int negative = 0;
        int named = 0;
        for (Zombie zombie : scene.zombies()) {
            int id = zombie.getId();
            present.add(id);
            if (!expiresAt.containsKey(id) && nearEnough(client, zombie)) track(id, now);
            String name = DojoNames.nameAbove(zombie, scene.stands());
            if (!name.isEmpty()) named++;
            if (isNegative(name)) {
                EntityHighlightManager.markGlow(zombie, NEGATIVE_RGB);
                negative++;
            }
        }
        // Whatever is no longer there has no time either
        expiresAt.keySet().retainAll(present);
        log(scene.zombies().size(), named, negative, scene);
    }

    private static boolean nearEnough(Minecraft client, Entity zombie) {
        double dx = zombie.getX() - client.player.getX();
        double dz = zombie.getZ() - client.player.getZ();
        return dx * dx + dz * dz < SPAWN_NEAR_SQR && Math.abs(zombie.getY() - client.player.getY()) < SPAWN_NEAR_Y;
    }

    /** Write the time above each zombie. Called from the frame (WorldTextRenderMixin) so that it does not stutter */
    public static void emitLabels(Minecraft client, float partialTicks) {
        if (client == null || client.level == null || expiresAt.isEmpty() || !active()) return;
        long now = System.currentTimeMillis();
        for (Map.Entry<Integer, Long> entry : expiresAt.entrySet()) {
            Entity zombie = client.level.getEntity(entry.getKey());
            if (zombie == null || zombie.isRemoved()) continue;
            float seconds = secondsLeft(entry.getValue(), now);
            Vec3 pos = zombie.getEyePosition(partialTicks);
            WorldTextRenderer.renderGizmoLabelAt(text(seconds), pos, colour(seconds));
        }
    }

    /** The log: when the state changes, at most twelve times; without names a few from nearby are included so that a different format becomes visible */
    private static void log(int zombies, int named, int negative, DojoNames.Scene scene) {
        if (logged >= LOG_MAX) return;
        String key = zombies + "/" + named + "/" + negative + "/" + expiresAt.size();
        if (key.equals(lastLog)) return;
        lastLog = key;
        logged++;
        String sample = named == 0 ? DojoNames.sample(scene.stands()) : "";
        ShokiMod.LOGGER.info("[Dojo] Force: {} zombies, {} timers, {} with a name, {} negative (outlined){}", zombies, expiresAt.size(), named, negative, sample);
    }
}
