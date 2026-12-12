package com.shokiteufel.shokimod.chat;

import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * What happens to a chat line: keep it, hide it or replace it with one or more lines of our own.
 *
 * Pure data, without Minecraft: The filters deliver this, and only {@link ChatFilters} builds the lines for the chat from it. This way the
 * filters can be tested without the game.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code SkyHanniChatEvent}: {@code blockedReason} and {@code replaceComponent}). The rule that
 * a filter either hides a line or replaces it with another comes from there. The implementation is our own work: Java, a pure value instead of an
 * event that gets modified.
 */
public record ChatVerdict(Kind kind, List<Line> lines) {

    public enum Kind {
        /** The line stays */
        SHOW,
        /** The line is not shown */
        HIDE,
        /** The line is not shown, the lines of the verdict take its place */
        REPLACE
    }

    /**
     * A line of our own. {@code text} may contain colour codes ({@code §}); {@code command} is a command with slash that runs on click
     * (or null), {@code hover} the text on hovering (or null).
     *
     * Chat (part 2): A line can also arrive ready-made as a {@code component} (with all styles, click and hover text, for example the rewritten
     * line of the server); then {@code text}, {@code command} and {@code hover} are null and the component is written as it is.
     */
    public record Line(String text, String command, String hover, Component component) {

        public Line(String text, String command, String hover) {
            this(text, command, hover, null);
        }

        public static Line of(String text) {
            return new Line(text, null, null, null);
        }

        /** A ready-made component */
        public static Line ofComponent(Component component) {
            return new Line(null, null, null, component);
        }

        /** The text with colour codes - for a ready-made component too (for the tests and the log) */
        public String legacyText() {
            return component == null ? text : StyledText.of(component).legacy();
        }
    }

    public static final ChatVerdict SHOW = new ChatVerdict(Kind.SHOW, List.of());
    public static final ChatVerdict HIDE = new ChatVerdict(Kind.HIDE, List.of());

    public static ChatVerdict replace(Line... lines) {
        return new ChatVerdict(Kind.REPLACE, List.of(lines));
    }

    public static ChatVerdict replace(String text) {
        return replace(Line.of(text));
    }

    /** Is the original line not shown? */
    public boolean removesOriginal() {
        return kind != Kind.SHOW;
    }
}
