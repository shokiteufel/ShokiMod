package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;

import java.util.ArrayList;
import java.util.List;

/**
 * Mining > Nucleus runs > Jungle Skip: at the gate of the Jungle Temple (Crystal Hollows) a chat line "[Calculate Jungle Skip]" comes once per lobby; the click writes the
 * three points of the skip into the chat and marks them in the world as waypoints. They belong to this lobby: on leaving it they are gone (user, the same day: "only for
 * the lobby, and gone again as soon as you leave it").
 *
 * The user's request (18 December, with a picture "coords from right guardian"): two "Kalhuiki Door Guardian" NPCs stand at the gate, and the points are the coordinates of the
 * right one plus {@code +4 +10 +65}, {@code +29 -32 +65} and {@code +29 -32 +48}. The temple lies somewhere else in every lobby, which is why they have to be calculated.
 *
 * "Right" as seen standing in front of the gate: the guardian with the larger x. Checked in game by the user (18 December): the guardians stood at x 373 and 379 (same y and z), and
 * the right points were those counted from 379; 2.16.17 took the smaller x and was six blocks off on every point. Should the two ever stand in a line along z instead, the side is
 * taken from where the player stands.
 */
public final class JungleSkip {

    public static final String CLICK_COMMAND = "/shoki jungleskip";
    private static final String GUARDIAN = "Kalhuiki Door Guardian";
    private static final String AREA = "Crystal Hollows";
    /** The three points from the user's picture, as offsets from the right guardian */
    static final int[][] OFFSETS = {{4, 10, 65}, {29, -32, 65}, {29, -32, 48}};
    private static final int LOOK_EVERY_TICKS = 10;

    /** A block position */
    public record Pos(int x, int y, int z) {
    }

    private static int ticks = 0;
    private static boolean offered = false;
    private static Pos base = null;
    /** The points marked in the world; empty until the click and after leaving the lobby */
    private static volatile List<Pos> waypoints = List.of();

    private JungleSkip() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(JungleSkip::tick);
    }

    /** A new lobby: the temple lies somewhere else, and the line may come again */
    public static void reset() {
        offered = false;
        base = null;
        waypoints = List.of();
    }

    // ------------------------------------------------------------------ pure

    /**
     * The right one of the two guardians for someone standing in front of the gate.
     *
     * @param playerX where the player stands; only asked if the guardians stand in a line along z
     */
    static Pos right(Pos a, Pos b, double playerX, double playerZ) {
        if (Math.abs(a.x() - b.x()) >= Math.abs(a.z() - b.z())) return a.x() >= b.x() ? a : b;
        // Looking from the player to the middle between the two: the right one is on the positive side (facing -z, right is +x)
        double midX = (a.x() + b.x()) / 2.0, midZ = (a.z() + b.z()) / 2.0;
        double side = (midX - playerX) * (a.z() - midZ) - (midZ - playerZ) * (a.x() - midX);
        return side >= 0 ? a : b;
    }

    /** The three points of the skip for this guardian */
    static List<Pos> points(Pos guardian) {
        List<Pos> out = new ArrayList<>(OFFSETS.length);
        for (int[] o : OFFSETS) out.add(new Pos(guardian.x() + o[0], guardian.y() + o[1], guardian.z() + o[2]));
        return out;
    }

    static String line(int number, Pos p) {
        return number + ": " + p.x() + " " + p.y() + " " + p.z();
    }

    /** The text above a waypoint: its number and how far away it is */
    public static String label(int number, double distance) {
        return "Jungle Skip " + number + " (" + Math.round(distance) + "m)";
    }

    // ------------------------------------------------------------------ now

    /** The points to mark in the world, in the order of the chat lines; empty outside the Crystal Hollows */
    public static List<Pos> waypoints() {
        return AREA.equals(GameState.Server.map) ? waypoints : List.of();
    }

    private static void tick(Minecraft client) {
        if (++ticks < LOOK_EVERY_TICKS) return;
        ticks = 0;
        if (offered || !ModConfig.INSTANCE.mining.nucleus.jungleSkip) return;
        if (client == null || client.level == null || client.player == null) return;
        if (!GameState.Server.isSkyblock() || !AREA.equals(GameState.Server.map)) return;
        Pos found = find(client);
        if (found == null) return;
        base = found;
        offered = true;
        ShokiMod.LOGGER.info("[Mining] Jungle Temple gate found, right guardian at {} - offering the skip", found);
        client.player.sendSystemMessage(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal("Jungle Temple gate found. ").withStyle(ChatFormatting.GOLD))
                .append(Component.literal("[Calculate Jungle Skip]").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)
                        .withStyle(style -> style.withClickEvent(new ClickEvent.RunCommand(CLICK_COMMAND))
                                .withHoverEvent(new HoverEvent.ShowText(Component.literal("Writes the three points of the skip into your chat and marks them in the world until you leave this lobby"))))));
    }

    /** The right guardian, if both are in sight; otherwise null */
    private static Pos find(Minecraft client) {
        List<Pos> guardians = new ArrayList<>();
        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand stand) || stand.getCustomName() == null) continue;
            if (!stand.getCustomName().getString().replaceAll("§.", "").contains(GUARDIAN)) continue;
            Pos pos = bodyOf(client, stand);
            boolean known = false;
            for (Pos other : guardians) {
                if (Math.abs(other.x() - pos.x()) <= 1 && Math.abs(other.z() - pos.z()) <= 1) known = true;
            }
            if (!known) guardians.add(pos);
        }
        if (guardians.size() != 2) return null;
        return right(guardians.get(0), guardians.get(1), client.player.getX(), client.player.getZ());
    }

    /** Where the guardian stands: the NPC under its name tag; the tag itself if the NPC is not loaded */
    private static Pos bodyOf(Minecraft client, ArmorStand stand) {
        Entity body = null;
        for (Entity e : client.level.entitiesForRendering()) {
            if (e == stand || e instanceof ArmorStand || e == client.player || e.isRemoved()) continue;
            double dx = e.getX() - stand.getX(), dz = e.getZ() - stand.getZ(), dy = stand.getY() - e.getY();
            if (dx * dx + dz * dz > 0.5 * 0.5 || dy < -1 || dy > 4) continue;
            if (body == null || Math.abs(dy) < Math.abs(stand.getY() - body.getY())) body = e;
        }
        Entity at = body != null ? body : stand;
        return new Pos((int) Math.floor(at.getX()), (int) Math.floor(at.getY()), (int) Math.floor(at.getZ()));
    }

    /** The click, or {@code /shoki jungleskip} typed: the three points into the chat */
    public static void run() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null || client.level == null) return;
        if (base == null) base = find(client);
        if (base == null) {
            client.player.sendSystemMessage(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                    .append(Component.literal("Stand in front of the Jungle Temple gate first, with both guardians in sight.").withStyle(ChatFormatting.GRAY)));
            return;
        }
        client.player.sendSystemMessage(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal("Jungle Skip, from the right guardian at " + base.x() + " " + base.y() + " " + base.z() + ":").withStyle(ChatFormatting.GOLD)));
        List<Pos> points = points(base);
        waypoints = List.copyOf(points);
        for (int i = 0; i < points.size(); i++) {
            client.player.sendSystemMessage(Component.literal(line(i + 1, points.get(i))).withStyle(ChatFormatting.GREEN));
        }
    }
}
