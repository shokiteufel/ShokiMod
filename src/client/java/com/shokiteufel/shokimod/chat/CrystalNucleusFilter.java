package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.data.ModConfig.ChatFilterTypesCategory;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chat Filter Types > Crystal Nucleus: the messages of the runs in the Crystal Hollows, hidden or turned into a short line. The blocks with the
 * long lines ({@link WrapperBlocks}) call {@link #crystalCollectedLine} and {@link #runCompletedLine}; everything else is single lines
 * ({@link #single}), some of which remember something (the crystal, the keeper, the list of components).
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code CrystalNucleusChatFilter}). The rules come from there: a found crystal becomes
 * "Kristall found! (n/5)", a placed one "Kristall placed!", the summary of a run "Crystal Nucleus Run complete!"; the keepers, Professor
 * Robot, King Yolkar and the goblin guards stay silent except for one line ("All tools submitted.", "X submitted. N components left."); the finds of the
 * metal detector that are not a tool are dropped. The implementation is our own work: Java, patterns for the line without colour codes, timing via
 * a clock that is passed in (so the filter can be tested without the game). Two deviations: The list of components after "That's not one of the
 * components I need!" is actually dropped here (in SkyHanni it is never reached because the lines do not start with "[NPC]"), and "one more
 * component" is in the singular.
 */
final class CrystalNucleusFilter {

    /** How long after "That's not one of the components I need!" the lines with the components are removed (two seconds in SkyHanni) */
    static final long COMPONENT_LIST_MS = 2000L;

    private static final Pattern CRYSTAL_COUNT = Pattern.compile(" *✦ CRYSTAL FOUND \\((\\d)/5\\)");
    private static final Pattern CRYSTAL_NAME = Pattern.compile("\\s*(\\S.* Crystal)\\s*");
    private static final Pattern CRYSTAL_PLACED = Pattern.compile("✦ You placed the (.* Crystal)!");
    private static final Pattern SCAVENGE = Pattern.compile("You found (.*) with your Metal Detector!");
    private static final Pattern KEEPER = Pattern.compile("\\[NPC] Keeper of (.*): (.*)");
    private static final Pattern COMPONENT = Pattern.compile("me the (.*)! Bring me (\\d|one) more");

    private static final String RUN_END = "Pick it up near the Nucleus Vault!";
    private static final String KEEP_EXPLORING = "  Keep exploring the Crystal Hollows to find the rest!";
    private static final String COMPONENT_PREAMBLE_END = "Bring me one of the missing components:";

    private static final ChatRule[] GUARD_EXIT = {
            ChatRule.exact("Whew! That was a close one, better get out of here..."),
            ChatRule.exact("The Goblin King's foul stench has dissipated!"),
    };

    private int crystalCount = 0;
    private String lastKeeper = "";
    private long componentListUntil = 0L;

    /** Forget everything (world change) */
    void reset() {
        crystalCount = 0;
        lastKeeper = "";
        componentListUntil = 0L;
    }

    /** Is the line the number of found crystals ("CRYSTAL FOUND (1/5)")? It shows that the block reports a crystal */
    static boolean isCrystalCount(String line) {
        return line.contains("CRYSTAL FOUND") && CRYSTAL_COUNT.matcher(line).matches();
    }

    /** One line in the "CRYSTAL FOUND" block: the number is remembered, the name becomes the short line, everything else is dropped */
    ChatVerdict crystalCollectedLine(String line) {
        Matcher count = CRYSTAL_COUNT.matcher(line);
        if (line.contains("CRYSTAL FOUND") && count.matches()) {
            crystalCount = Integer.parseInt(count.group(1));
            return ChatVerdict.HIDE;
        }
        Matcher name = CRYSTAL_NAME.matcher(line);
        if (name.matches()) {
            return ChatVerdict.replace("§5§l✦ " + name.group(1) + " §5found§d! §7(§a" + crystalCount + "§7/§a5§7)");
        }
        return ChatVerdict.HIDE;
    }

    /** One line in the block of a run's summary: "Pick it up near the Nucleus Vault!" becomes the short line, everything else is dropped */
    ChatVerdict runCompletedLine(String line) {
        if (line.equals(RUN_END)) return runComplete();
        return ChatVerdict.HIDE;
    }

    private static ChatVerdict runComplete() {
        return ChatVerdict.replace("§5Crystal Nucleus Run complete§d!");
    }

    /**
     * A single line, outside the blocks. Only in the Crystal Hollows (the caller checks that); null means the filter has nothing to say about it.
     *
     * @param now the clock in milliseconds (for the list of components)
     */
    ChatVerdict single(String line, ChatFilterTypesCategory c, long now) {
        // The summary of a run ends with this line - outside a block it also becomes the short one
        if (c.nucleusRunCompleted && line.equals(RUN_END)) return runComplete();

        if (c.nucleusCrystalPlaced) {
            if (line.equals(KEEP_EXPLORING)) return ChatVerdict.HIDE;
            if (line.contains("You placed the ")) {
                Matcher m = CRYSTAL_PLACED.matcher(line);
                if (m.matches()) return ChatVerdict.replace("§5§l✦ " + m.group(1) + " §5placed§d!");
            }
        }

        if (c.nucleusNonToolScavenge) {
            if (line.equals("PICK IT UP!")) return ChatVerdict.HIDE;
            if (line.contains(" with your Metal Detector!")) {
                Matcher m = SCAVENGE.matcher(line);
                if (m.matches() && !m.group(1).startsWith("Scavenged")) return ChatVerdict.HIDE;
            }
        }

        if (c.nucleusGoblinGuards) {
            if (line.startsWith("[GUARD]") || ChatRule.any(GUARD_EXIT, line)) return ChatVerdict.HIDE;
        }

        if (c.nucleusProfRobot && now < componentListUntil && line.startsWith("  ")) return ChatVerdict.HIDE;

        if (line.startsWith("[NPC]")) {
            ChatVerdict v = professorRobot(line, c, now);
            if (v != null) return v;
            v = kingYolkar(line, c);
            if (v != null) return v;
            return keepers(line, c);
        }
        return null;
    }

    private ChatVerdict professorRobot(String line, ChatFilterTypesCategory c, long now) {
        if (!c.nucleusProfRobot || !line.startsWith("[NPC] Professor Robot")) return null;
        if (line.endsWith(COMPONENT_PREAMBLE_END)) {
            componentListUntil = now + COMPONENT_LIST_MS;
            return ChatVerdict.HIDE;
        }
        if (line.contains("Wait a minute. This will work just fine.") || line.contains("You've brought me all")) {
            return ChatVerdict.replace("§e[NPC] Professor Robot§f: §rAll components submitted.");
        }
        Matcher m = COMPONENT.matcher(line);
        if (m.find()) {
            String left = m.group(2);
            String count = left.equals("one") ? "1 component" : left + " components";
            return ChatVerdict.replace("§e[NPC] Professor Robot§f: §9" + m.group(1) + "§f submitted. " + count + " left.");
        }
        return ChatVerdict.HIDE;
    }

    private static ChatVerdict kingYolkar(String line, ChatFilterTypesCategory c) {
        if (!c.nucleusKingYolkar || !line.startsWith("[NPC] King Yolkar")) return null;
        if (line.contains("*rumble* *rumble*")) return ChatVerdict.replace("§e[NPC] §6King Yolkar§f: ...");
        if (line.contains("Bring me back a Goblin Egg")) {
            return ChatVerdict.replace("§e[NPC] §6King Yolkar§f: §rBring me a §9Goblin Egg §rof any type.");
        }
        if (line.contains("This egg will help me stomach my pain.")) {
            return ChatVerdict.replace("§e[NPC] §6King Yolkar§f: §2King's Scent§r applied.");
        }
        return ChatVerdict.HIDE;
    }

    private ChatVerdict keepers(String line, ChatFilterTypesCategory c) {
        if (!c.nucleusKeepers || !line.startsWith("[NPC] Keeper of ")) return null;
        Matcher m = KEEPER.matcher(line);
        if (m.matches()) lastKeeper = m.group(1);
        if (line.contains("You found all of the items!")) {
            return ChatVerdict.replace("§e[NPC] §6Keeper of §6" + lastKeeper + "§f: §rAll tools submitted.");
        }
        return ChatVerdict.HIDE;
    }
}
