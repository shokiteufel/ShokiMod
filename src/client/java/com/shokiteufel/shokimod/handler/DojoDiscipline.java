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
 * Dojo > Discipline helper (idea and rules from Skyblocker, DisciplineTestHelper): In Master Tao's Test of Discipline the zombies carry the name of a sword
 * (Wood, Iron, Gold, Diamond). Each may only be hit with the matching sword; a wrong hit costs points. The helper outlines the zombies that match
 * the sword in hand, in the color of that sword - if you switch swords, the outline switches.
 *
 * The name is not on the zombie itself but on an armor stand above it (DojoNames). The assignment and the sword are pure and testable without the game;
 * {@link #mark} runs in the tick of the mob highlighting (EntityHighlightManager) and only writes into its outline sets.
 */
public final class DojoDiscipline {

    /** The four swords: SkyBlock ID, name of the in-game item (in case the ID is missing) and the color of the outline (Skyblocker: brown, silver, gold, cyan) */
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

    /** How many lines the log writes at most: it is meant to show whether the names are found, not fill up every tick */
    private static final int LOG_MAX = 12;
    private static int logged = 0;
    private static String lastLog = "";

    private DojoDiscipline() {
    }

    // ------------------------------------------------------------------ pure

    /** Which sword does a zombie with this name ("<symbol> Wood" etc.) require? null if the name mentions none */
    static Sword needed(String zombieName) {
        if (zombieName == null) return null;
        String text = DojoNames.plain(zombieName);
        // Only the letters count: the symbol before the name (undead icon) and the spacing are trimmings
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

    /** The sword in hand: by the SkyBlock ID, otherwise by the in-game item; null if it is none of the four */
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

    /** Should this zombie be outlined? Only if it requires a sword and exactly that one is in hand */
    static boolean shouldGlow(Sword needed, Sword held) {
        return needed != null && needed == held;
    }

    // ------------------------------------------------------------------ Game

    /** Is the helper currently running: switched on, in the arena and in the Test of Discipline? */
    public static boolean active() {
        return FeatureGate.dojoDiscipline() && DojoState.inArena() && DojoState.challenge() == DojoState.Challenge.DISCIPLINE;
    }

    /** Outline the zombies matching the sword in hand. Called from the tick of the mob highlighting, once per tick */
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

    /** The log: when the state changes, at most twelve times; without a line on "zombies, but no names" a wrong name format would stay invisible */
    private static void log(int zombies, int named, int marked, Sword held, DojoNames.Scene scene) {
        if (logged >= LOG_MAX) return;
        String key = zombies + "/" + named + "/" + marked + "/" + held;
        if (key.equals(lastLog)) return;
        lastLog = key;
        logged++;
        // No name recognized: show a few names from nearby so that the format becomes visible
        String sample = named == 0 ? DojoNames.sample(scene.stands()) : "";
        ShokiMod.LOGGER.info("[Dojo] Discipline: {} zombies, {} with a sword name, {} outlined, sword in hand {}{}",
                zombies, named, marked, held == null ? "none of the four" : held, sample);
    }
}
