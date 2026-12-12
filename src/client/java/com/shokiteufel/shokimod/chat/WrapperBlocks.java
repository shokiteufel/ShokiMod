package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.data.ModConfig.ChatFilterTypesCategory;
import com.shokiteufel.shokimod.data.ModConfig.ChatTabCategory;

/**
 * The blocks between two long lines ({@code ▬} 64 times): the chests of the mining islands, the crystals and runs of the Crystal Nucleus, the death of
 * Arachne and the level-up of the events. In SkyHanni the color of the line distinguishes which block it belongs to (yellow/pink, turquoise, purple, green,
 * white); in plain text they all look the same. Therefore the first line inside the block decides here what it is:
 *
 * <ul>
 * <li>"CRYSTAL FOUND (n/5)": a found crystal,</li>
 * <li>"CHEST LOCKPICKED", "LOOT CHEST COLLECTED" or "REWARDS": a chest,</li>
 * <li>"ARACHNE DOWN!": the death of Arachne,</li>
 * <li>a line of an event's level-up,</li>
 * <li>otherwise, in the Crystal Hollows with the summary of a run on: the summary.</li>
 * </ul>
 *
 * Empty lines at the beginning decide nothing. The opening line is there before you know what follows: it is removed if any block at that point
 * is possible - if it then turns out to be a foreign block, it is missing its upper line (the lower one stays, because it has been recognized as foreign). For the events
 * only the lower line is removed, because otherwise every foreign block in SkyBlock would lose its upper one.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code PowderMiningChatFilter}, {@code CrystalNucleusChatFilter}, {@code ArachneChatMessageHider}): there
 * every line toggles a state ("unclosedRewards", "unclosedCrystalCollected", "unclosedRunCompleted", "hideArachneDeadMessage"). The implementation is
 * our own work: one shared state instead of four, the decision based on the first line, and an emergency brake - a block that does not end (the
 * closing line is missing) counts as ended after ten seconds or 60 lines, so that the whole chat never disappears.
 */
final class WrapperBlocks {

    enum Type {
        NONE, PENDING, POWDER, CRYSTAL, RUN, ARACHNE, EVENT, FOREIGN
    }

    /** How long a block lasts at most; a chest arrives within milliseconds */
    static final long MAX_BLOCK_MS = 10_000L;
    /** How many lines a block has at most */
    static final int MAX_LINES = 60;
    /** The line has 64 characters */
    static final int WRAPPER_LENGTH = 64;

    private final CrystalNucleusFilter nucleus;

    private Type type = Type.NONE;
    private long openedAt = 0L;
    private int lines = 0;

    WrapperBlocks(CrystalNucleusFilter nucleus) {
        this.nucleus = nucleus;
    }

    Type type() {
        return type;
    }

    void reset() {
        type = Type.NONE;
        lines = 0;
    }

    /** Is the line a long line? */
    static boolean isWrapper(String line) {
        if (line.length() != WRAPPER_LENGTH || line.charAt(0) != '▬') return false;
        for (int i = 1; i < WRAPPER_LENGTH; i++) {
            if (line.charAt(i) != '▬') return false;
        }
        return true;
    }

    /** Which blocks are possible at this point with the enabled switches? */
    private static final class Candidates {
        boolean powder;
        boolean crystal;
        boolean run;
        boolean arachne;
        boolean event;

        /** Is the opening line removed? (Not for the events, see above) */
        boolean hidesOpening() {
            return powder || crystal || run || arachne;
        }

        boolean any() {
            return hidesOpening() || event;
        }
    }

    private static Candidates candidates(ChatTabCategory t, ChatPlace p) {
        ChatFilterTypesCategory c = t.filterTypes;
        Candidates k = new Candidates();
        k.event = c.eventLevelUp;
        if (c.powderEnabled && p.skyblock() && ChatPlace.isMining(p.area())) k.powder = true;
        if (c.nucleusEnabled && p.skyblock() && ChatPlace.isCrystalHollows(p.area())) {
            k.crystal = c.nucleusCrystalCollected;
            k.run = c.nucleusRunCompleted;
        }
        if (t.hideArachne && p.skyblock() && ChatPlace.isSpiderDen(p.area()) && !p.sanctuary()) k.arachne = true;
        return k;
    }

    /**
     * A line. null means: the block state has nothing to say about it, it is the other filters' turn.
     *
     * @param now the clock in milliseconds
     */
    ChatVerdict handle(String line, ChatTabCategory t, ChatPlace p, long now) {
        if (type != Type.NONE && (now - openedAt > MAX_BLOCK_MS || lines > MAX_LINES)) reset();
        boolean wrapper = isWrapper(line);

        if (type == Type.NONE) {
            if (!wrapper) return null;
            Candidates k = candidates(t, p);
            if (!k.any()) return null;
            type = Type.PENDING;
            openedAt = now;
            lines = 0;
            return k.hidesOpening() ? ChatVerdict.HIDE : null;
        }

        lines++;
        if (wrapper) return closing(t, p);
        if (type == Type.PENDING) {
            Candidates k = candidates(t, p);
            if (line.isBlank()) return k.hidesOpening() ? ChatVerdict.HIDE : null;
            type = classify(line, k);
        }
        return inside(line, t);
    }

    /** What the block is, according to its first line with content */
    private Type classify(String line, Candidates k) {
        if (CrystalNucleusFilter.isCrystalCount(line)) return k.crystal ? Type.CRYSTAL : Type.FOREIGN;
        if (PowderMiningFilter.isBlockHeader(line)) return k.powder ? Type.POWDER : Type.FOREIGN;
        if (line.trim().equals("ARACHNE DOWN!")) return k.arachne ? Type.ARACHNE : Type.FOREIGN;
        if (ChatRule.any(GeneralChatRules.EVENT_LEVEL_UP, line)) return k.event ? Type.EVENT : Type.FOREIGN;
        return k.run ? Type.RUN : Type.FOREIGN;
    }

    /** The closing line */
    private ChatVerdict closing(ChatTabCategory t, ChatPlace p) {
        Type was = type;
        reset();
        ChatFilterTypesCategory c = t.filterTypes;
        switch (was) {
            case POWDER:
                return c.powderEnabled ? ChatVerdict.HIDE : null;
            case CRYSTAL:
                return c.nucleusEnabled && c.nucleusCrystalCollected ? ChatVerdict.HIDE : null;
            case RUN:
                return c.nucleusEnabled && c.nucleusRunCompleted ? ChatVerdict.HIDE : null;
            case ARACHNE:
                return t.hideArachne ? ChatVerdict.HIDE : null;
            case EVENT:
                return c.eventLevelUp ? ChatVerdict.HIDE : null;
            case PENDING:
                // Two lines in a row: like the opening one
                return candidates(t, p).hidesOpening() ? ChatVerdict.HIDE : null;
            default:
                return null;
        }
    }

    /** A line inside the block, depending on the kind */
    private ChatVerdict inside(String line, ChatTabCategory t) {
        ChatFilterTypesCategory c = t.filterTypes;
        switch (type) {
            case POWDER:
                return c.powderEnabled ? PowderMiningFilter.inside(line, c) : null;
            case CRYSTAL:
                return c.nucleusEnabled && c.nucleusCrystalCollected ? nucleus.crystalCollectedLine(line) : null;
            case RUN:
                return c.nucleusEnabled && c.nucleusRunCompleted ? nucleus.runCompletedLine(line) : null;
            case ARACHNE:
                return t.hideArachne ? ChatVerdict.HIDE : null;
            case EVENT:
                return c.eventLevelUp && ChatRule.any(GeneralChatRules.EVENT_LEVEL_UP, line) ? ChatVerdict.HIDE : null;
            default:
                return null;
        }
    }
}
