package com.shokiteufel.shokimod.chat;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Who is in the guild, read from the output of {@code /guild list}. Pure: no Minecraft types.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code GuildApi}). From there comes the rule: Hypixel sends every line individually; "Guild Name: ..." opens the
 * list, every line with "●" names members (each name stands before a "●"), and the long separator line after it closes it - only then does the new list apply.
 * If instead of the line the line "Offline Members: ..." arrives (this is how the output of {@code /guild online} ends), the list is incomplete and is discarded. The
 * implementation is our own work: Java, in plain text.
 */
public final class GuildRoster {

    private static final Pattern SEPARATOR = Pattern.compile("^-{20,}$");

    /** The mod's running list */
    public static final GuildRoster INSTANCE = new GuildRoster();

    private boolean inList = false;
    private final List<String> pending = new ArrayList<>();
    private List<String> members = List.of();

    /** The members of the last completely read list (including yourself, if Hypixel names you) */
    public List<String> members() {
        return members;
    }

    /** Set a list from outside, such as the one saved in the settings file */
    public void load(List<String> names) {
        members = names == null ? List.of() : List.copyOf(names);
    }

    /** Is the line possibly part of the output? A cheap look before the actual reading */
    public boolean mightConcern(String plain) {
        return plain != null && (inList || plain.startsWith("Guild Name: "));
    }

    /**
     * Read a chat line (plain text). If the text contains several lines, each is read individually.
     *
     * @return whether a new complete list applies as a result (then it has to be saved)
     */
    public boolean onLine(String plain) {
        if (plain == null) return false;
        boolean changed = false;
        for (String raw : plain.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("Guild Name: ")) {
                inList = true;
                pending.clear();
                continue;
            }
            if (line.startsWith("Offline Members: ")) {
                inList = false;
                pending.clear();
                continue;
            }
            if (!inList) continue;
            if (SEPARATOR.matcher(line).matches()) {
                inList = false;
                members = List.copyOf(new LinkedHashSet<>(pending));
                pending.clear();
                changed = true;
                continue;
            }
            if (line.contains("●")) {
                for (String word : line.split("●")) {
                    String name = PlayerNames.clean(word);
                    if (PlayerNames.isName(name)) pending.add(name);
                }
            }
        }
        return changed;
    }
}
