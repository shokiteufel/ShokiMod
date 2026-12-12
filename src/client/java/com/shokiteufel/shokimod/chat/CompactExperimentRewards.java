package com.shokiteufel.shokimod.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chat > Compact Enchanting Rewards: After the Experimentation Table ("You claimed the Ultrasequencer rewards!" and below it one line per reward such as
 * "+600k Enchanting Exp") one line remains, the rewards are shown on hovering.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code CompactExperimentRewards}). The rule comes from there: It applies only as long as the Experimentation Table (or one
 * of its games: Superpairs, Chronomatron, Ultrasequencer) was open within the last three seconds; the line "You claimed the X rewards!" and every line "+..." after it
 * are hidden and remembered, and 100 milliseconds after the last reward the line with the claim appears, with the rewards on hovering. The
 * implementation is our own work: Java, the clock is the tick of the chat ({@code poll}) instead of a delayed task, and two deviations: A reward only
 * counts if the line with the claim came before (otherwise all lines "+..." of the three seconds would disappear), and if no reward comes for one second
 * after the claim, the line with the claim is written afterwards unchanged so that nothing is lost.
 */
final class CompactExperimentRewards {

    private static final Pattern CLAIM = Pattern.compile("You claimed the \\S+ rewards!");
    private static final Pattern DROP = Pattern.compile(" \\+(?<reward>.*)");

    /** This long after the last reward we wait before the line appears */
    static final long QUIET_MS = 100L;
    /** If no reward comes after the claim, it is held this long */
    static final long NO_REWARD_MS = 1000L;

    private StyledText claim = null;
    private long claimAt = 0L;
    private long lastRewardAt = 0L;
    private final List<String> rewards = new ArrayList<>();

    void reset() {
        claim = null;
        rewards.clear();
    }

    boolean pending() {
        return claim != null;
    }

    /** One line; null means it is none of the filter's business. {@code windowOpen}: was the Experimentation Table just open? */
    ChatVerdict line(Incoming in, boolean windowOpen, long now) {
        if (!windowOpen) return null;
        String plain = in.plain;
        if (plain.indexOf("You claimed the ") == 0) {
            if (!CLAIM.matcher(plain).matches()) return null;
            // A new claim before the old one has ended: write the old one first so that it is not lost
            List<ChatVerdict.Line> before = claim == null ? List.of() : flushLines();
            claim = in.styled();
            claimAt = now;
            lastRewardAt = 0L;
            rewards.clear();
            return before.isEmpty() ? ChatVerdict.HIDE : new ChatVerdict(ChatVerdict.Kind.REPLACE, before);
        }
        if (claim == null || plain.length() < 3 || plain.charAt(0) != ' ' || plain.charAt(1) != '+') return null;
        Matcher m = DROP.matcher(plain);
        if (!m.matches()) return null;
        rewards.add(in.styled().legacy(m.start("reward"), m.end("reward")));
        lastRewardAt = now;
        return ChatVerdict.HIDE;
    }

    /** Is something ready to be written? Called by the tick */
    ChatVerdict poll(long now) {
        if (claim == null) return ChatVerdict.SHOW;
        boolean due = rewards.isEmpty() ? now - claimAt >= NO_REWARD_MS : now - lastRewardAt >= QUIET_MS;
        if (!due) return ChatVerdict.SHOW;
        return new ChatVerdict(ChatVerdict.Kind.REPLACE, flushLines());
    }

    /** The line with the claim (with the rewards on hovering), and the state is empty */
    private List<ChatVerdict.Line> flushLines() {
        StyledText line = claim;
        List<String> hover = new ArrayList<>(rewards.size());
        for (String r : rewards) hover.add("§8+" + r);
        claim = null;
        rewards.clear();
        if (hover.isEmpty()) return List.of(ChatVerdict.Line.ofComponent(line.toComponent()));
        StyledText shown = line.withEvents(null, StyledText.hoverOf(String.join("\n", hover)));
        return List.of(ChatVerdict.Line.ofComponent(shown.toComponent()));
    }
}
