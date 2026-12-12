package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.MineshaftRule;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.MineshaftCorpses;
import com.shokiteufel.shokimod.util.ScoreboardUtils;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Which Glacite Mineshaft you are standing in right now.
 *
 * Hypixel writes it in the bottom line of the sidebar, after date and
 * server: "12/07/25 mini123 TUNG_1". The four letters are the layout
 * (Tungsten, Peridot, Ruby ...), the character after it the variant. Both
 * together say which shaft it is - and thus where the corpses can be.
 *
 * Where the pattern comes from: SkyBlock API by thatgravyboat (MIT), which reads it for
 * the same thing. It is a fact about Hypixel's sidebar, not someone
 * else's code.
 */
public final class MineshaftState {

    /** "12/07/25 mini123AB TUNG_1" - date, server, layout and variant */
    private static final Pattern SHAFT = Pattern.compile(
            "^\\d+/\\d+/\\d+\\s+\\S+\\s+([A-Za-z]{4})_([A-Za-z0-9])$");
    /** Only every few ticks: turning the sidebar into text is not free */
    private static final int SCAN_INTERVAL_TICKS = 20;

    private static String type = null;
    private static String variant = null;
    private static int ticks = 0;
    /** At most one explanation per shaft - it is meant to help, not to flood with text */
    private static boolean explained = false;
    /** Whether it has already been said in this world which shaft you are in */
    private static boolean announced = false;
    /** How many passes in a row (about one second each) the shaft's line was missing */
    private static int missingScans = 0;
    private static final int MISSING_SCANS_BEFORE_LEFT = 5;
    /** How often in this shaft there have already been no corpse lines in the tab list */
    private static int blindScans = 0;
    /** This many passes (about one second each) without lines before it counts as missing */
    private static final int BLIND_SCANS_BEFORE_NOTE = 6;

    private MineshaftState() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(MineshaftState::tick);
    }

    /** The layout of the shaft, four characters - or null if you are not in one */
    public static String type() {
        return type;
    }

    /** The variant: 1, 2 or C */
    public static String variant() {
        return variant;
    }

    public static boolean inMineshaft() {
        return type != null && variant != null;
    }

    /** The known spots for the shaft you are standing in */
    public static List<net.minecraft.core.BlockPos> corpses() {
        return inMineshaft() ? CorpseFinder.spots() : List.of();
    }

    /** "TUNG" becomes "Tungsten" - the sidebar abbreviates, menu and chat do not */
    public static String readable(String shaft) {
        if (shaft == null) return "";
        return switch (shaft.toUpperCase(java.util.Locale.ROOT)) {
            case "FAIR" -> "Fairy";
            case "LITT" -> "Little";
            case "TITA" -> "Titanium";
            case "TUNG" -> "Tungsten";
            case "UMBE" -> "Umber";
            case "RUBY" -> "Ruby";
            case "JADE" -> "Jade";
            case "SAPP" -> "Sapphire";
            case "AMBE" -> "Amber";
            case "AMET" -> "Amethyst";
            case "TOPA" -> "Topaz";
            case "JASP" -> "Jasper";
            case "OPAL" -> "Opal";
            case "ONYX" -> "Onyx";
            case "CITR" -> "Citrine";
            case "PERI" -> "Peridot";
            case "AQUA" -> "Aquamarine";
            default -> shaft.charAt(0) + shaft.substring(1).toLowerCase(java.util.Locale.ROOT);
        };
    }

    /**
     * Why there are no markers here.
     *
     * An empty shaft looks like a broken mod, and that is exactly how it was
     * reported: "no waypoints for Amethyst with 2 Lapis, although set to from 1".
     * The cause was the shared list, which knows Amethyst only in the first variant -
     * that should have been stated instead of leaving people to guess. So now it is stated,
     * at most one line per shaft.
     */
    private static void explain(Minecraft client) {
        ModConfig.MineshaftCategory cfg = ModConfig.INSTANCE.mining.mineshaft;
        if (explained || client.player == null) return;
        if (!cfg.corpseWaypoints && cfg.veins == ModConfig.VeinFilter.OFF) return;

        String where = readable(type) + " " + variant;
        // The rule holds back the ore markers, not the corpse spots
        if (cfg.veins != ModConfig.VeinFilter.OFF && !cfg.shaftAllowed(type)) {
            MineshaftRule rule = cfg.shaftRules.get(type);
            say(client, where + ": your rule wants " + (rule == null ? "more corpses" : rule.describe())
                    + " - no gemstone markers here.");
            explained = true;
            return;
        }
        // A rule that could not be checked: without corpse lines in the tab list
        // the shaft counts as fulfilled - and that is exactly how "3 set, 2 Lapis, markers
        // anyway" came about. That has to be stated instead of looking like a bug in the rule. The cause is
        // usually another mod or setting that rebuilds or hides the tab list
        MineshaftRule gestellt = cfg.shaftRules.get(type);
        if (cfg.veins != ModConfig.VeinFilter.OFF && gestellt != null && !gestellt.empty() && !gestellt.never()
                && MiningState.allCorpses().isEmpty()) {
            if (++blindScans >= BLIND_SCANS_BEFORE_NOTE) {
                say(client, where + ": your rule (" + gestellt.describe() + ") could not be checked - the "
                        + "\"Frozen Corpses\" lines are missing from the tab list, so the gemstone markers "
                        + "show anyway.");
                com.shokiteufel.shokimod.ShokiMod.LOGGER.info(
                        "[Mineshaft] rule {} cannot be checked: no corpse lines in the tab list", gestellt.describe());
                explained = true;
                return;
            }
        }
        if (cfg.corpseWaypoints && corpses().isEmpty()) {
            // The list comes from the network; before it is there, empty says nothing
            if (!MineshaftCorpses.ready()) return;
            say(client, where + ": no corpse spots known for this layout yet"
                    + " - the ones you find get remembered.");
            explained = true;
            return;
        }
    }

    private static void say(Minecraft client, String text) {
        client.player.sendSystemMessage(net.minecraft.network.chat.Component.literal("[ShokiMod] ")
                .withStyle(net.minecraft.ChatFormatting.DARK_AQUA)
                .append(net.minecraft.network.chat.Component.literal(text)
                        .withStyle(net.minecraft.ChatFormatting.GRAY)));
    }

    /** A server change: every shaft is its own world, and in each one the message comes once */
    public static void worldJoined() {
        announced = false;
    }

    /**
     * "Tungsten", "Vanguard", "Topaz 2", "Ruby Crystal" - the way SkyHanni names it too. The sidebar abbreviates to four
     * letters and a variant; here this is turned into the name. The Fairy shaft is called Vanguard in the game.
     */
    public static String displayName(String shaft, String variant) {
        if (shaft == null) return "";
        String code = shaft.toUpperCase(java.util.Locale.ROOT);
        if (code.equals("LITT")) return "Littlefoot's Den";
        String name = code.equals("FAIR") ? "Vanguard" : readable(code);
        if ("C".equalsIgnoreCase(variant)) return name + " Crystal";
        // These layouts exist in only one variant, there is no number there
        boolean single = switch (code) {
            case "TITA", "UMBE", "TUNG", "FAIR", "JASP", "OPAL" -> true;
            default -> false;
        };
        return single || variant == null || variant.isEmpty() ? name : name + " " + variant;
    }

    /** The colour of the shaft in the message - the same one SkyHanni uses (Onyx not in black: that cannot be read in chat) */
    private static net.minecraft.ChatFormatting colour(String shaft) {
        return switch (shaft == null ? "" : shaft.toUpperCase(java.util.Locale.ROOT)) {
            case "TOPA", "CITR" -> net.minecraft.ChatFormatting.YELLOW;
            case "SAPP" -> net.minecraft.ChatFormatting.BLUE;
            case "AMET" -> net.minecraft.ChatFormatting.DARK_PURPLE;
            case "AMBE", "UMBE" -> net.minecraft.ChatFormatting.GOLD;
            case "JADE" -> net.minecraft.ChatFormatting.GREEN;
            case "TITA" -> net.minecraft.ChatFormatting.GRAY;
            case "TUNG", "ONYX" -> net.minecraft.ChatFormatting.DARK_GRAY;
            case "RUBY" -> net.minecraft.ChatFormatting.RED;
            case "AQUA" -> net.minecraft.ChatFormatting.DARK_AQUA;
            case "PERI" -> net.minecraft.ChatFormatting.DARK_GREEN;
            case "JASP" -> net.minecraft.ChatFormatting.LIGHT_PURPLE;
            case "LITT" -> net.minecraft.ChatFormatting.AQUA;
            default -> net.minecraft.ChatFormatting.WHITE;
        };
    }

    /** The same colours as numbers, for the banner. ChatFormatting.getColor() does not exist in every version */
    private static int rgb(net.minecraft.ChatFormatting colour) {
        return switch (colour) {
            case YELLOW -> 0xFFFF55;
            case BLUE -> 0x5555FF;
            case DARK_PURPLE -> 0xAA00AA;
            case GOLD -> 0xFFAA00;
            case GREEN -> 0x55FF55;
            case GRAY -> 0xAAAAAA;
            case DARK_GRAY -> 0x555555;
            case RED -> 0xFF5555;
            case DARK_AQUA -> 0x00AAAA;
            case DARK_GREEN -> 0x00AA00;
            case LIGHT_PURPLE -> 0xFF55FF;
            case AQUA -> 0x55FFFF;
            default -> 0xFFFFFF;
        };
    }

    /**
     * Says which shaft you are in - once per world, in chat, as a banner or both (setting "Announce the shaft").
     *
     * Is called on every reading of the sidebar while you are standing in the shaft; the flag {@link #announced} limits it to
     * once. It is only reset on a server change, not when the line in the sidebar is missing for a moment.
     */
    private static void announce(Minecraft client, String shaft, String shaftVariant) {
        ModConfig.MineshaftCategory cfg = ModConfig.INSTANCE.mining.mineshaft;
        if (announced || cfg.announce == ModConfig.ShaftAnnounce.OFF || client.player == null) return;
        announced = true;

        String name = displayName(shaft, shaftVariant);
        net.minecraft.ChatFormatting colour = colour(shaft);
        ShokiMod.LOGGER.info("[Mineshaft] entered {} ({}_{}), announced as {}", name, shaft, shaftVariant, cfg.announce);
        if (cfg.announce.chat()) {
            net.minecraft.network.chat.MutableComponent line = net.minecraft.network.chat.Component.literal("[ShokiMod] ")
                    .withStyle(net.minecraft.ChatFormatting.DARK_AQUA);
            if (shaft.equalsIgnoreCase("LITT")) {
                line.append(net.minecraft.network.chat.Component.literal("You entered ").withStyle(net.minecraft.ChatFormatting.GRAY))
                        .append(net.minecraft.network.chat.Component.literal(name).withStyle(colour))
                        .append(net.minecraft.network.chat.Component.literal("!").withStyle(net.minecraft.ChatFormatting.GRAY));
            } else {
                line.append(net.minecraft.network.chat.Component.literal("You entered a ").withStyle(net.minecraft.ChatFormatting.GRAY))
                        .append(net.minecraft.network.chat.Component.literal(name).withStyle(colour))
                        .append(net.minecraft.network.chat.Component.literal(" mineshaft!").withStyle(net.minecraft.ChatFormatting.GRAY));
            }
            client.player.sendSystemMessage(line);
        }
        if (cfg.announce.banner()) {
            com.shokiteufel.shokimod.render.DropBanner.show(
                    ModConfig.INSTANCE.chat.banner.designOrDefault(cfg.announceBannerDesign),
                    "Mineshaft", name, "", "", rgb(colour), net.minecraft.world.item.ItemStack.EMPTY, 0d);
        }
    }

    private static void tick(Minecraft client) {
        boolean known = FeatureGate.mineshaftKnown();
        if (!known && !FeatureGate.mineshaftAnnounce()) {
            forget();
            return;
        }
        if (client.player == null || client.level == null || !GameState.Server.isSkyblock()) {
            forget();
            return;
        }
        if (++ticks < SCAN_INTERVAL_TICKS) return;
        ticks = 0;

        String foundType = null;
        String foundVariant = null;
        List<String> lines = ScoreboardUtils.getSidebarLines(client);
        for (int i = 0; i < lines.size(); i++) {
            String clean = ScoreboardUtils.stripColor(lines.get(i)).trim();
            Matcher matcher = SHAFT.matcher(clean);
            if (matcher.matches()) {
                foundType = matcher.group(1).toUpperCase(java.util.Locale.ROOT);
                foundVariant = matcher.group(2).toUpperCase(java.util.Locale.ROOT);
                break;
            }
        }

        if (foundType == null) {
            // If the line is missing for a while, you are outside: the next shaft gets its message, even if no server change
            // was noticed. A single pass without the line does not yet mean leaving
            if (++missingScans >= MISSING_SCANS_BEFORE_LEFT) announced = false;
            forget();
            return;
        }
        missingScans = 0;
        // The message has its own switch: whoever has only that on gets none of what else hangs on the shaft
        announce(client, foundType, foundVariant);
        if (!known) {
            forget();
            return;
        }
        if (!foundType.equals(type) || !foundVariant.equals(variant)) {
            type = foundType;
            variant = foundVariant;
            explained = false;
            blindScans = 0;
            CorpseFinder.forgetVisited();
            OreVeins.forgetReached();
            com.shokiteufel.shokimod.handler.MineshaftProfit.enter(type, variant);
            // The list is stored on disk; the fetch only runs when it is old
            MineshaftCorpses.prefetch();
            ShokiMod.LOGGER.info("[Mineshaft] {}_{} - {} known corpse spots ({} of them your own finds)",
                    type, variant, corpses().size(), CorpseFinder.learnedCount(type, variant));
        }
        explain(client);
    }

    private static void forget() {
        type = null;
        variant = null;
        explained = false;
        blindScans = 0;
        CorpseFinder.forgetVisited();
        OreVeins.forgetReached();
        // The one line on the way out - the call does nothing if nothing was running
        com.shokiteufel.shokimod.handler.MineshaftProfit.leave();
    }
}
