package com.shokiteufel.shokimod.handler;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.zombie.Zombie;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * What the dojo helpers with zombies have in common: the zombies of the tests (Discipline, Force) do not carry their name themselves, it is on an armor stand above
 * them. Here, once per tick, what is on screen is collected and each zombie is assigned its name (idea from Skyblocker, MobGlow.getArmorStandName).
 */
final class DojoNames {

    /** What can be seen in this tick: the zombies and the armor stands with a name */
    record Scene(List<Zombie> zombies, List<ArmorStand> stands) {
    }

    private static final Pattern COLOUR_CODE = Pattern.compile("§.");

    /** The armor stand with the name stands above the zombie: this far beside it (blocks, horizontally) and this far above/below it (vertically) it is assigned to it */
    private static final double NAME_NEAR_SQR = 1.5 * 1.5;
    private static final double NAME_BELOW = 1.0;
    private static final double NAME_ABOVE = 4.0;

    private DojoNames() {
    }

    /** The zombies and the named armor stands the client currently knows; empty if there is no world */
    static Scene scan(Minecraft client) {
        List<Zombie> zombies = new ArrayList<>();
        List<ArmorStand> stands = new ArrayList<>();
        if (client == null || client.level == null) return new Scene(zombies, stands);
        for (Entity e : client.level.entitiesForRendering()) {
            if (e instanceof Zombie z) {
                zombies.add(z);
            } else if (e instanceof ArmorStand s && s.getCustomName() != null) {
                stands.add(s);
            }
        }
        return new Scene(zombies, stands);
    }

    /** The name of the armor stand that belongs to this body: the closest one above it; "" if none is there */
    static String nameAbove(Entity body, List<ArmorStand> stands) {
        String best = "";
        double bestDist = Double.MAX_VALUE;
        for (ArmorStand stand : stands) {
            double dy = stand.getY() - body.getY();
            if (dy < -NAME_BELOW || dy > NAME_ABOVE) continue;
            double dx = stand.getX() - body.getX();
            double dz = stand.getZ() - body.getZ();
            double d = dx * dx + dz * dz;
            if (d > NAME_NEAR_SQR || d >= bestDist) continue;
            Component name = stand.getCustomName();
            if (name == null) continue;
            bestDist = d;
            best = name.getString();
        }
        return best;
    }

    /** The text without color codes ("§c-30" becomes "-30"); null becomes "" */
    static String plain(String text) {
        return text == null ? "" : COLOUR_CODE.matcher(text).replaceAll("");
    }

    /** A few names from nearby for the log, so that an unexpected format becomes visible: " 'a' 'b'" (at most four) */
    static String sample(List<ArmorStand> stands) {
        StringBuilder sample = new StringBuilder();
        for (int i = 0; i < stands.size() && i < 4; i++) {
            Component n = stands.get(i).getCustomName();
            sample.append(" '").append(n == null ? "" : n.getString()).append('\'');
        }
        return sample.toString();
    }
}
