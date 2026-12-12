package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.Critters.Critter;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.SafariBiome;
import com.shokiteufel.shokimod.render.EntityHighlightManager;
import com.shokiteufel.shokimod.scanner.NestTracker;
import com.shokiteufel.shokimod.scanner.SafariExtras;
import com.shokiteufel.shokimod.session.SafariSession;
import com.shokiteufel.shokimod.session.SessionManager;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

import java.util.List;

/**
 * What is still missing in the biome you are currently standing in - and what there is still to do there.
 *
 * Replica of crittermod's MissingHud. The lines below the species list count exactly
 * what the markers in the world show: mounds, walls and beehives.
 */
public final class MissingHud {

    private static final int LABEL_COLOUR = HudColours.WHITE;
    private static final int DONE_COLOUR = HudColours.GREEN;

    private MissingHud() {
    }

    /** Which biome you are standing in, or null outside the safari */
    public static SafariBiome currentBiome() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return null;

        BlockPos pos = client.player.blockPosition();
        if (EntityHighlightManager.inSafariCavern(pos)) return SafariBiome.CAVERN;
        if (EntityHighlightManager.inSafariIcy(pos)) return SafariBiome.ICY;
        if (EntityHighlightManager.inSafariForest(pos)) return SafariBiome.FOREST;
        return SafariBiome.HAUNTED;
    }

    public static HudPanel build() {
        SafariBiome biome = currentBiome();
        if (biome == null) return new HudPanel();

        SafariSession session = SessionManager.currentOrLast();
        boolean firstCatchIsEnough = ModConfig.INSTANCE.safari.firstCatchIsEnough;
        HudPanel panel = new HudPanel();

        List<Critter> missing = session == null
                ? com.shokiteufel.shokimod.data.Critters.inBiome(biome)
                : session.missingIn(biome, firstCatchIsEnough);

        if (missing.isEmpty()) {
            panel.title(biome.displayName() + " Biome - all caught", DONE_COLOUR);
        } else {
            panel.title(biome.displayName() + " Biome - " + missing.size() + " left", biomeText(biome));
            for (Critter critter : missing) {
                // For species with a count, how many are still missing is shown after them
                int left = session == null
                        ? critter.required(firstCatchIsEnough)
                        : session.remaining(critter, firstCatchIsEnough);
                String suffix = left > 1 ? "  x" + left : "";
                panel.line(critter.rarity().colourCode() + critter.name() + suffix, HudColours.WHITE);
            }
        }

        appendMounds(panel, biome);
        appendWalls(panel, biome);
        appendNests(panel, biome);
        return panel;
    }

    private static void appendMounds(HudPanel panel, SafariBiome biome) {
        if (!ModConfig.INSTANCE.safari.showMoundCount) return;
        if (biome != SafariBiome.CAVERN) return;

        Minecraft client = Minecraft.getInstance();
        int standing = SafariExtras.mounds(client).size();
        // None in range does not mean "none left" - then rather say nothing at all
        if (standing == 0) return;

        panel.blank();
        panel.pair("Mounds nearby", String.valueOf(standing), LABEL_COLOUR, HudColours.WHITE).boldValue();
    }

    private static void appendWalls(HudPanel panel, SafariBiome biome) {
        if (!ModConfig.INSTANCE.safari.showWallCount) return;
        if (biome != SafariBiome.CAVERN && biome != SafariBiome.ICY) return;

        Minecraft client = Minecraft.getInstance();
        int standing = SafariExtras.intactWalls(client).size();

        panel.blank();
        if (standing == 0) {
            panel.line("Walls all broken", DONE_COLOUR);
        } else {
            panel.pair("Walls to break", String.valueOf(standing), LABEL_COLOUR, HudColours.WHITE).boldValue();
        }
    }

    private static void appendNests(HudPanel panel, SafariBiome biome) {
        if (!ModConfig.INSTANCE.safari.showNestCount) return;
        if (biome != SafariBiome.FOREST) return;

        List<NestTracker.Nest> nests = NestTracker.nests();
        if (nests.isEmpty()) return;

        long open = nests.stream().filter(NestTracker.Nest::unpunched).count();
        panel.blank();
        if (open == 0) {
            panel.line("All " + nests.size() + " nests punched", DONE_COLOUR);
        } else {
            panel.pair("Nests to punch", String.valueOf(open), LABEL_COLOUR, HudColours.WHITE).boldValue();
        }
    }

    /** The biome colours are stored as pure RGB; for text the alpha byte has to be added */
    private static int biomeText(SafariBiome biome) {
        return 0xFF000000 | biome.textColour();
    }
}
