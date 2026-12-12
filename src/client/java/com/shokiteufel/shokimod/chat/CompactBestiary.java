package com.shokiteufel.shokimod.chat;

import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chat > Compact Bestiary Messages: The block Hypixel writes for a new tier in the Bestiary (long line, "BESTIARY", the tier with rewards, long
 * line) becomes one line "BESTIARY <line with the tier>"; the whole description is shown on hovering, the server's click stays.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code CompactBestiaryChatMessage}). The rule comes from there: The line "BESTIARY" (34 spaces before it) starts
 * the block, everything up to the closing long line is read and hidden (at most 15 lines), the first line after it is the tier, the
 * lines before it except the last one are the hover text; a line that ends in "<old>➡<new>" in grey and yellow is a milestone (it and what
 * comes after no longer count towards the description) and is written as its own line "BESTIARY MILESTONE <old>➡<new>". The implementation is our own work: Java,
 * the state resets after ten seconds and on world change, and one deviation: The OPENING long line comes BEFORE the line "BESTIARY" and has
 * already been shown by then - there is no deleting afterwards here. It therefore stays, and the closing line is written once
 * more after the short line: The line stands between two lines like the block before.
 */
final class CompactBestiary {

    /** How long a block lasts at most; it arrives within milliseconds */
    static final long MAX_MS = 10_000L;
    /** How many lines a block has at most */
    static final int MAX_LINES = 15;

    /** "§f" + 34 spaces + "BESTIARY" - in plain text 34 spaces and the word */
    static final String TITLE = " ".repeat(34) + "BESTIARY";

    /** A line with the tier for the milestone: something, then grey "old", arrow, yellow "new" (this is how it appears in the text with colour codes) */
    private static final Pattern MILESTONE = Pattern.compile("^.+(§8\\d{1,3}➡§e\\d{1,3})$");

    private boolean inside = false;
    private long openedAt = 0L;
    private int blocked = 0;
    private boolean acceptMore = true;
    private ClickEvent click = null;
    private String milestone = null;
    private final List<String> lines = new ArrayList<>();

    void reset() {
        inside = false;
        blocked = 0;
        acceptMore = true;
        click = null;
        milestone = null;
        lines.clear();
    }

    /** One line; null means the block has nothing to say about it */
    ChatVerdict line(Incoming in, long now) {
        if (inside && now - openedAt > MAX_MS) reset();
        String plain = in.plain;
        // Cheap first: outside the block only the line with the title is of interest
        if (!inside && plain.length() != TITLE.length()) return null;
        if (plain.equals(TITLE)) {
            reset();
            inside = true;
            openedAt = now;
            click = in.styled().firstClick();
            lines.add(in.styled().legacy());
            return ChatVerdict.HIDE;
        }
        if (!inside) return null;

        blocked++;
        if (blocked > MAX_LINES) {
            // No end in sight: give up so that the whole chat does not disappear
            reset();
            return ChatVerdict.HIDE;
        }
        StyledText styled = in.styled();
        if (WrapperBlocks.isWrapper(plain)) return finish(styled);

        List<ChatVerdict.Line> out = new ArrayList<>();
        if (milestone != null) {
            out.add(ChatVerdict.Line.of("§6§lBESTIARY MILESTONE " + milestone));
            milestone = null;
        }
        String legacy = styled.legacy();
        Matcher m = MILESTONE.matcher(legacy);
        if (m.matches()) {
            acceptMore = false;
            milestone = m.group(1);
        }
        if (acceptMore) lines.add(legacy);
        return out.isEmpty() ? ChatVerdict.HIDE : new ChatVerdict(ChatVerdict.Kind.REPLACE, out);
    }

    /** The closing line: the short line, then the line once more */
    private ChatVerdict finish(StyledText border) {
        List<String> list = new ArrayList<>(lines.size());
        for (String l : lines) list.add(l.replace("§f", "").strip());
        ClickEvent clickEvent = click;
        String pendingMilestone = milestone;
        reset();

        List<ChatVerdict.Line> out = new ArrayList<>();
        if (pendingMilestone != null) out.add(ChatVerdict.Line.of("§6§lBESTIARY MILESTONE " + pendingMilestone));
        if (list.size() >= 2) {
            String title = list.get(1);
            String hover = String.join("\n", list.subList(0, list.size() - 1));
            MutableComponent compact = StyledText.ofLegacy("§6§lBESTIARY §r" + title).toComponent();
            out.add(ChatVerdict.Line.ofComponent(StyledText.withEvents(compact, clickEvent, StyledText.hoverOf(hover))));
        } else {
            // The line with the tier is missing: nothing to shorten, the line stays as it is
            if (out.isEmpty()) return null;
        }
        out.add(ChatVerdict.Line.ofComponent(border.toComponent()));
        return new ChatVerdict(ChatVerdict.Kind.REPLACE, out);
    }
}
