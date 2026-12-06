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
 * Was die Dojo-Helfer mit Zombies gemeinsam haben: Die Zombies der Tests (Discipline, Force) tragen ihren Namen nicht selbst, er steht an einem Armor Stand ueber
 * ihnen. Hier wird einmal je Tick eingesammelt, was im Bild ist, und jedem Zombie sein Name zugeordnet (Idee von Skyblocker, MobGlow.getArmorStandName).
 */
final class DojoNames {

    /** Was in diesem Tick zu sehen ist: die Zombies und die Armor Stands mit einem Namen */
    record Scene(List<Zombie> zombies, List<ArmorStand> stands) {
    }

    private static final Pattern COLOUR_CODE = Pattern.compile("§.");

    /** Der Armor Stand mit dem Namen steht ueber dem Zombie: so weit daneben (Bloecke, waagrecht) und so weit darueber/darunter (senkrecht) wird er ihm zugeordnet */
    private static final double NAME_NEAR_SQR = 1.5 * 1.5;
    private static final double NAME_BELOW = 1.0;
    private static final double NAME_ABOVE = 4.0;

    private DojoNames() {
    }

    /** Die Zombies und die benannten Armor Stands, die der Client gerade kennt; leer, wenn keine Welt da ist */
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

    /** Der Name des Armor Stands, der zu diesem Koerper gehoert: der naechste ueber ihm; "" wenn keiner da ist */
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

    /** Der Text ohne Farbcodes ("§c-30" wird "-30"); null wird zu "" */
    static String plain(String text) {
        return text == null ? "" : COLOUR_CODE.matcher(text).replaceAll("");
    }

    /** Ein paar Namen aus der Naehe fuer das Protokoll, damit ein unerwartetes Format sichtbar wird: " 'a' 'b'" (hoechstens vier) */
    static String sample(List<ArmorStand> stands) {
        StringBuilder sample = new StringBuilder();
        for (int i = 0; i < stands.size() && i < 4; i++) {
            Component n = stands.get(i).getCustomName();
            sample.append(" '").append(n == null ? "" : n.getString()).append('\'');
        }
        return sample.toString();
    }
}
