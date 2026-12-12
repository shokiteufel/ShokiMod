package com.shokiteufel.shokimod.chat;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Chat Tabs: what a <b>rewritten</b> line is.
 *
 * <p>The chat rewrites some lines before they are in the history - above all Player Messages: the parts before the colon come in the configured order, plus Ironman
 * ({@code ♲}), faction and emblem from the tab list ("[326] [VIP] fr1to ♲: ..."). The tabs only see this new line, and it can no longer be read from it whether a player wrote it: the
 * order of the parts is free, a pattern for it would be guesswork. The one who knows for sure is the parser at the moment when it still has the server's line in front of it. There the
 * kind of the line ({@link ChatLineKind}) is entered here together with the text of the new line, and {@link ChatTabs} asks here first before it reads the line itself.
 *
 * <p>The key is the plain text of the finished line (without whitespace at the ends). Two lines with the same text are also to be treated the same. At most
 * {@link #CAPACITY} lines are remembered, the oldest drop out - that is more than the history holds (at most 1000, {@code Chat Tabs > History lines}); a line that has dropped out of memory
 * is read like an unchanged one again. When the connection ends everything is forgotten ({@link ChatTabs#reset()}), because then the history is empty too.
 */
final class ChatLineMemory {

    /** This many rewritten lines are remembered (the history holds at most 1000 lines) */
    static final int CAPACITY = 2000;

    private static final Map<String, ChatLineKind> KINDS = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, ChatLineKind> eldest) {
            return size() > CAPACITY;
        }
    };

    private ChatLineMemory() {
    }

    /**
     * Remembers the kind of a line that has just been rewritten.
     *
     * @param plain the plain text of the <b>new</b> line
     * @param kind  what the server's line was; {@code OTHER} and null are not remembered ({@link ChatLineClassifier} reads it that way anyway)
     */
    static synchronized void remember(String plain, ChatLineKind kind) {
        if (plain == null || kind == null || kind == ChatLineKind.OTHER) return;
        String key = plain.trim();
        if (key.isEmpty()) return;
        KINDS.put(key, kind);
    }

    /** The remembered kind of a line, or null if the line was not rewritten (or has already been forgotten) */
    static synchronized ChatLineKind recall(String plain) {
        if (plain == null) return null;
        return KINDS.get(plain.trim());
    }

    static synchronized int size() {
        return KINDS.size();
    }

    /** Forget everything: the connection ends */
    static synchronized void clear() {
        KINDS.clear();
    }
}
