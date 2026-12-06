package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.render.EntityHighlightManager;
import com.shokiteufel.shokimod.util.SkyBlockItems;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;

/**
 * Dojo > Discipline helper (Idee und Regeln von Skyblocker, DisciplineTestHelper): In Master Taos Test of Discipline tragen die Zombies den Namen eines Schwerts
 * (Wood, Iron, Gold, Diamond). Treffen darf man jeden nur mit dem passenden Schwert; ein falscher Schlag kostet Punkte. Der Helfer umrandet die Zombies, die zu
 * dem Schwert in der Hand passen, in der Farbe dieses Schwerts - wechselt man das Schwert, wechselt der Umriss.
 *
 * Der Name steht nicht am Zombie selbst, sondern an einem Armor Stand darueber (DojoNames). Die Zuordnung und das Schwert sind rein und ohne Spiel pruefbar;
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
        String text = DojoNames.plain(zombieName);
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

        DojoNames.Scene scene = DojoNames.scan(client);
        if (scene.zombies().isEmpty()) return;

        int named = 0;
        int marked = 0;
        for (Zombie zombie : scene.zombies()) {
            Sword needed = needed(DojoNames.nameAbove(zombie, scene.stands()));
            if (needed == null) continue;
            named++;
            if (shouldGlow(needed, held)) {
                EntityHighlightManager.markGlow(zombie, needed.rgb);
                marked++;
            }
        }
        log(scene.zombies().size(), named, marked, held, scene);
    }

    /** Das Protokoll: wenn sich der Stand aendert, hoechstens zwolfmal; ohne Zeile zu "Zombies, aber keine Namen" bliebe ein falsches Namensformat unsichtbar */
    private static void log(int zombies, int named, int marked, Sword held, DojoNames.Scene scene) {
        if (logged >= LOG_MAX) return;
        String key = zombies + "/" + named + "/" + marked + "/" + held;
        if (key.equals(lastLog)) return;
        lastLog = key;
        logged++;
        // Kein Name erkannt: ein paar Namen aus der Naehe zeigen, damit das Format sichtbar wird
        String sample = named == 0 ? DojoNames.sample(scene.stands()) : "";
        ShokiMod.LOGGER.info("[Dojo] Discipline: {} zombies, {} with a sword name, {} outlined, sword in hand {}{}",
                zombies, named, marked, held == null ? "none of the four" : held, sample);
    }
}
