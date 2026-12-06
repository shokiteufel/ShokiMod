package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.render.EntityHighlightManager;
import com.shokiteufel.shokimod.util.SkyBlockItems;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Dojo > Discipline helper (Idee und Regeln von Skyblocker, DisciplineTestHelper): In Master Taos Test of Discipline tragen die Zombies den Namen eines Schwerts
 * (Wood, Iron, Gold, Diamond). Treffen darf man jeden nur mit dem passenden Schwert; ein falscher Schlag kostet Punkte. Der Helfer umrandet die Zombies, die zu
 * dem Schwert in der Hand passen, in der Farbe dieses Schwerts - wechselt man das Schwert, wechselt der Umriss.
 *
 * Der Name steht nicht am Zombie selbst, sondern an einem Armor Stand darueber. Die Zuordnung und das Schwert sind rein und ohne Spiel pruefbar;
 * {@link #mark} laeuft im Tick der Mob-Markierung (EntityHighlightManager) und schreibt nur in dessen Umriss-Mengen.
 */
public final class DojoDiscipline {

    /** Die vier Schwerter: Kennung bei SkyBlock, Name des Gegenstands im Spiel (falls die Kennung fehlt) und die Farbe des Umrisses (Skyblocker: braun, silber, gold, cyan) */
    enum Sword {
        WOOD("WOOD_SWORD", "wooden_sword", 0xA52A2A),
        IRON("IRON_SWORD", "iron_sword", 0xC0C0C0),
        GOLD("GOLD_SWORD", "golden_sword", 0xFFD700),
        DIAMOND("DIAMOND_SWORD", "diamond_sword", 0x00FFFF);

        final String skyblockId;
        final String vanillaPath;
        final int rgb;

        Sword(String skyblockId, String vanillaPath, int rgb) {
            this.skyblockId = skyblockId;
            this.vanillaPath = vanillaPath;
            this.rgb = rgb;
        }
    }

    private static final Pattern COLOUR_CODE = Pattern.compile("§.");

    /** Der Armor Stand mit dem Namen steht ueber dem Zombie: so weit daneben (Bloecke, waagrecht) und so weit darueber/darunter (senkrecht) wird er ihm zugeordnet */
    private static final double NAME_NEAR_SQR = 1.5 * 1.5;
    private static final double NAME_BELOW = 1.0;
    private static final double NAME_ABOVE = 4.0;

    /** Wie viele Zeilen das Protokoll hoechstens schreibt: Es soll zeigen, ob die Namen gefunden werden, nicht jeden Tick fuellen */
    private static final int LOG_MAX = 12;
    private static int logged = 0;
    private static String lastLog = "";

    private DojoDiscipline() {
    }

    // ------------------------------------------------------------------ rein

    /** Welches Schwert verlangt ein Zombie mit diesem Namen ("<Zeichen> Wood" usw.)? null, wenn der Name keins nennt */
    static Sword needed(String zombieName) {
        if (zombieName == null) return null;
        String text = COLOUR_CODE.matcher(zombieName).replaceAll("");
        // Nur die Buchstaben zaehlen: Das Zeichen vor dem Namen (Untoten-Symbol) und die Abstaende sind Beiwerk
        StringBuilder letters = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isLetter(c)) letters.append(Character.toLowerCase(c));
        }
        String word = letters.toString();
        for (Sword s : Sword.values()) {
            if (s.name().toLowerCase(Locale.ROOT).equals(word)) return s;
        }
        return null;
    }

    /** Das Schwert in der Hand: nach der SkyBlock-Kennung, sonst nach dem Gegenstand im Spiel; null, wenn es keins der vier ist */
    static Sword held(String skyblockId, String vanillaPath) {
        if (skyblockId != null) {
            for (Sword s : Sword.values()) {
                if (s.skyblockId.equalsIgnoreCase(skyblockId)) return s;
            }
        }
        if (vanillaPath != null) {
            for (Sword s : Sword.values()) {
                if (s.vanillaPath.equals(vanillaPath)) return s;
            }
        }
        return null;
    }

    /** Soll dieser Zombie umrandet werden? Nur wenn er ein Schwert verlangt und genau das in der Hand liegt */
    static boolean shouldGlow(Sword needed, Sword held) {
        return needed != null && needed == held;
    }

    // ------------------------------------------------------------------ Spiel

    /** Laeuft der Helfer gerade: eingeschaltet, in der Arena und im Test of Discipline? */
    public static boolean active() {
        return FeatureGate.dojoDiscipline() && DojoState.inArena() && DojoState.challenge() == DojoState.Challenge.DISCIPLINE;
    }

    /** Die Zombies zu dem Schwert in der Hand umranden. Aus dem Tick der Mob-Markierung gerufen, einmal je Tick */
    public static void mark(Minecraft client) {
        if (client == null || client.level == null || client.player == null || !active()) return;

        ItemStack stack = client.player.getMainHandItem();
        Sword held = stack.isEmpty() ? null : held(SkyBlockItems.idOf(stack), BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath());

        List<Zombie> zombies = new ArrayList<>();
        List<ArmorStand> stands = new ArrayList<>();
        for (Entity e : client.level.entitiesForRendering()) {
            if (e instanceof Zombie z) {
                zombies.add(z);
            } else if (e instanceof ArmorStand s && s.getCustomName() != null) {
                stands.add(s);
            }
        }
        if (zombies.isEmpty()) return;

        int named = 0;
        int marked = 0;
        for (Zombie zombie : zombies) {
            Sword needed = needed(nameAbove(zombie, stands));
            if (needed == null) continue;
            named++;
            if (shouldGlow(needed, held)) {
                EntityHighlightManager.markGlow(zombie, needed.rgb);
                marked++;
            }
        }
        log(zombies.size(), named, marked, held, stands);
    }

    /** Der Name des Armor Stands, der zu diesem Zombie gehoert: der naechste ueber ihm; "" wenn keiner da ist */
    private static String nameAbove(Zombie zombie, List<ArmorStand> stands) {
        String best = "";
        double bestDist = Double.MAX_VALUE;
        for (ArmorStand stand : stands) {
            double dy = stand.getY() - zombie.getY();
            if (dy < -NAME_BELOW || dy > NAME_ABOVE) continue;
            double dx = stand.getX() - zombie.getX();
            double dz = stand.getZ() - zombie.getZ();
            double d = dx * dx + dz * dz;
            if (d > NAME_NEAR_SQR || d >= bestDist) continue;
            Component name = stand.getCustomName();
            if (name == null) continue;
            bestDist = d;
            best = name.getString();
        }
        return best;
    }

    /** Das Protokoll: wenn sich der Stand aendert, hoechstens zwolfmal; ohne Zeile zu "Zombies, aber keine Namen" bliebe ein falsches Namensformat unsichtbar */
    private static void log(int zombies, int named, int marked, Sword held, List<ArmorStand> stands) {
        if (logged >= LOG_MAX) return;
        String key = zombies + "/" + named + "/" + marked + "/" + held;
        if (key.equals(lastLog)) return;
        lastLog = key;
        logged++;
        StringBuilder sample = new StringBuilder();
        if (named == 0) {
            // Kein Name erkannt: ein paar Namen aus der Naehe zeigen, damit das Format sichtbar wird
            for (int i = 0; i < stands.size() && i < 4; i++) {
                Component n = stands.get(i).getCustomName();
                sample.append(" '").append(n == null ? "" : n.getString()).append('\'');
            }
        }
        ShokiMod.LOGGER.info("[Dojo] Discipline: {} zombies, {} with a sword name, {} outlined, sword in hand {}{}",
                zombies, named, marked, held == null ? "none of the four" : held, sample);
    }
}
