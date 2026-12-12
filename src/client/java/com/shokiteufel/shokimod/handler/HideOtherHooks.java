package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.projectile.FishingHook;

import java.util.Locale;
import java.util.Set;

/**
 * Hides other players' fishing hooks - after Feesh's "Hide other players' fishing hooks".
 *
 * Origin: Feesh (Apache-2.0, Sleepy-Panda), {@code HideOtherPlayersHooks} and the injection in {@code EntityRenderer.shouldRender}.
 * Adopted is the rule: a hook whose owner is not your own player is not drawn (hook and line are
 * the same entity), and only in SkyBlock and not where nobody fishes. What differs is how the location is detected (the area line of the
 * tab list, as in the other features here) and the injection: it goes through the existing {@code HidePlayersMixin}, which tries both
 * known forms of {@code shouldRender}.
 *
 * {@link #hides} runs for every hook in every frame: first the setting, then the owner, the location last.
 */
public final class HideOtherHooks {

    /**
     * Where nobody fishes (Feesh's {@code NO_FISHING_WORLDS}). Both spellings are included, Feesh's and that of the area line
     * ("The Rift"/"Rift Dimension", "Dungeons"/"Catacombs", "Glacite Mineshaft(s)"), compared in lowercase.
     */
    private static final Set<String> NO_FISHING = Set.of(
            "the rift", "rift dimension", "garden", "kuudra's hollow", "kuudra", "dungeons", "dungeon", "catacombs", "dungeon hub",
            "the end", "glacite mineshafts", "glacite mineshaft", "safari");

    private HideOtherHooks() {
    }

    /** Should this hook not be drawn? Called from the injection in {@code EntityRenderer.shouldRender} */
    public static boolean hides(FishingHook hook) {
        if (!ModConfig.INSTANCE.fishing.hooks.hideOthers) return false;
        net.minecraft.client.player.LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || hook.getPlayerOwner() == player) return false;
        return fishingWorld(GameState.Server.isSkyblock(), GameState.Server.map);
    }

    /**
     * Does the location apply? In SkyBlock and not in an area without fishing. An area not read yet ("Unknown", empty) counts as a
     * fishing location: Feesh hides nothing then, this does - otherwise the setting looked broken as long as the area line is missing, and
     * another player's hook in an area without fishing does not occur.
     */
    public static boolean fishingWorld(boolean skyblock, String map) {
        if (!skyblock) return false;
        if (map == null || map.isBlank() || "Unknown".equals(map)) return true;
        return !NO_FISHING.contains(map.trim().toLowerCase(Locale.ROOT));
    }
}
