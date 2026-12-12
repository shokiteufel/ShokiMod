package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.scanner.MiningState;

import java.util.List;

/**
 * The mining panel: running commissions, the pickaxe ability with its cooldown
 * and the Sky Mall buff of the day.
 *
 * Every line can be switched off individually. If nothing is pending, the panel stays empty -
 * {@link com.shokiteufel.shokimod.render.hud.SafariHud} catches that and then does not
 * draw it at all, so that no empty frame stands around.
 */
public final class MiningHud {

    private static final int TITLE_COLOUR = HudColours.GOLD;
    private static final int LABEL_COLOUR = HudColours.WHITE;
    private static final int VALUE_COLOUR = HudColours.GREEN;
    private static final int READY_COLOUR = HudColours.AQUA;

    /** From this progress on the number becomes orange instead of red */
    private static final double ORANGE_FROM = 30.0;

    private MiningHud() {
    }

    /**
     * The number from "56.9%", or -1 if there is none.
     *
     * Depending on the language Hypixel writes a point or a comma - both are read.
     */
    private static double percent(String progress) {
        String clean = progress.replace("%", "").replace(',', '.').trim();
        try {
            return Double.parseDouble(clean);
        } catch (NumberFormatException e) {
            return -1.0;
        }
    }

    /** The colour of the corpse type as it appears in the game: Lapis blue, Tungsten grey, Umber gold */
    private static int corpseColour(String type) {
        return switch (type == null ? "" : type.toLowerCase(java.util.Locale.ROOT)) {
            case "lapis" -> 0xFF5555FF;
            case "tungsten" -> HudColours.GRAY;
            case "umber" -> HudColours.GOLD;
            case "vanguard" -> HudColours.WHITE;
            default -> LABEL_COLOUR;
        };
    }

    public static HudPanel build() {
        HudPanel panel = new HudPanel();
        ModConfig.MiningHudCategory cfg = ModConfig.INSTANCE.mining.hud;
        panel.title("Mining", TITLE_COLOUR);

        if (cfg.showCommissions) {
            List<String> commissions = MiningState.commissions();
            if (commissions.isEmpty()) {
                panel.pair("Commissions:", "-", LABEL_COLOUR, LABEL_COLOUR);
            } else {
                for (String entry : commissions) {
                    int split = entry.lastIndexOf(':');
                    if (split <= 0) {
                        panel.pair(entry, "", LABEL_COLOUR, VALUE_COLOUR);
                        continue;
                    }
                    String name = entry.substring(0, split).trim();
                    String progress = entry.substring(split + 1).trim();
                    // Done is green, everything else red - this way you see in passing
                    // what is still open, without reading the numbers
                    boolean done = "DONE".equalsIgnoreCase(progress) || "100%".equals(progress);
                    // Three stages: red up to 30 percent, then orange, done green. The name
                    // stays white so that it remains readable - only when the commission is done
                    // does it change colour too, because then the whole line is finished
                    panel.pair(name, progress,
                            done ? HudColours.GREEN : LABEL_COLOUR,
                            done ? HudColours.GREEN
                                 : percent(progress) >= ORANGE_FROM ? HudColours.GOLD
                                 : HudColours.RED);
                }
            }
        }

        boolean ability = cfg.showAbility && !MiningState.ability().isBlank();
        boolean cooldown = cfg.showCooldown && !MiningState.cooldown().isBlank();
        if (ability || cooldown) {
            if (cfg.showCommissions) panel.blank();
            if (ability) panel.pair("Ability:", MiningState.ability(), LABEL_COLOUR, VALUE_COLOUR);
            if (cooldown) {
                String value = MiningState.cooldown();
                boolean ready = value.toLowerCase(java.util.Locale.ROOT).contains("ready");
                panel.pair("Cooldown:", value, LABEL_COLOUR,
                        ready ? HudColours.GREEN : HudColours.RED);
            }
        }

        List<MiningState.Corpse> corpses = MiningState.corpses();
        if (!corpses.isEmpty()) {
            if (cfg.showCommissions || ability || cooldown) panel.blank();
            for (MiningState.Corpse corpse : corpses) {
                // Open is red, looted green - the same reading as with the commissions
                boolean done = corpse.open() == 0;
                int looted = corpse.total() - corpse.open();
                // Without a key the corpse stands there like a wall: that belongs in the line
                boolean noKey = !done && com.shokiteufel.shokimod.scanner.CorpseKeys.missing(corpse.type());
                panel.pair(corpse.type() + (noKey ? " (no key)" : ""), looted + "/" + corpse.total(),
                        corpseColour(corpse.type()), done ? HudColours.GREEN : HudColours.RED);
            }

            String keys = com.shokiteufel.shokimod.scanner.CorpseKeys.summary();
            if (!keys.isEmpty()) {
                panel.pair("Keys:", keys, LABEL_COLOUR, VALUE_COLOUR);
            }
        }

        // The veins of the shaft, added up per type. The question while mining out is
        // how much is in there - not what a single block yields
        java.util.List<com.shokiteufel.shokimod.scanner.OreVeins.Vein> veins =
                com.shokiteufel.shokimod.scanner.OreVeins.veins();
        if (!veins.isEmpty()) {
            java.util.Map<String, int[]> perKind = new java.util.LinkedHashMap<>();
            for (var vein : veins) {
                int[] sum = perKind.computeIfAbsent(vein.kind().label(), k -> new int[2]);
                sum[0] += vein.size();
                sum[1]++;
            }
            panel.blank();
            for (var entry : perKind.entrySet()) {
                int[] sum = entry.getValue();
                panel.pair(entry.getKey(), sum[0] + " blocks in " + sum[1]
                        + (sum[1] == 1 ? " vein" : " veins"), LABEL_COLOUR, VALUE_COLOUR);
            }
        }

        if (cfg.showSkyMall && !MiningState.skyMall().isBlank()) {
            if (cfg.showCommissions || ability || cooldown || !corpses.isEmpty()) panel.blank();
            panel.pair("Sky Mall:", MiningState.skyMall(), LABEL_COLOUR, READY_COLOUR);
        }

        return panel;
    }
}
