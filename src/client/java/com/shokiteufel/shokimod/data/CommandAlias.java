package com.shokiteufel.shokimod.data;

import com.google.gson.annotations.Expose;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * An alias: a short command that is replaced by a longer one when sent - {@code /g} sends {@code /warp garden}.
 *
 * Origin of the idea: Skyblocker (LGPL-3.0, "Shortcuts" > "Command Shortcuts", {@code Shortcuts.modifyCommand}); there, in the window next to the keys, is a list in which
 * you redirect one command to another ("/ga" -> "/warp garden"). Here it is the second tab of the window {@code /shoki shortcut}. The implementation is our own work:
 * Java, the rule is pure in {@link #rewrite}.
 *
 * <p>The rule: an alias applies to the first word of the command (or the first words, if it consists of several, like {@code p a}); upper and lower case do not matter,
 * a leading slash does not matter. <b>Whatever follows the alias is appended to the command:</b> with {@code /pa} for {@code /p accept}, {@code /pa Foo}
 * becomes the command {@code /p accept Foo}. If more than one alias applies, the longest wins. The replacement happens only once - an alias whose target is again an alias does not
 * cause a loop, but stops at the first step.
 *
 * <p>More than one entry can sit on one alias, but only one is on (as with the keys): anyone who ticks one unticks the others with
 * the same alias along with it.
 */
public class CommandAlias {

    /** Whitespace of any kind, including the non-breaking space */
    private static final Pattern WHITESPACE = Pattern.compile("[\\s\\u00a0\\u202f]+");

    /** The short command as you type it ({@code /g} or {@code g}) */
    @Expose
    public String alias = "";

    /** The command that is sent instead ({@code /warp garden}) */
    @Expose
    public String command = "";

    @Expose
    public boolean enabled = true;

    /** Nothing entered yet: such an entry is discarded when the window is closed */
    public boolean isUntouched() {
        return key(alias).isEmpty() && target(command).isEmpty();
    }

    /** Does this entry currently apply? Without an alias and without a target there is nothing to replace */
    public boolean isActive() {
        return enabled && !key(alias).isEmpty() && !target(command).isEmpty();
    }

    /** The alias as it is compared: lowercase, without a leading slash, one space between the words; empty if there is nothing */
    public static String key(String alias) {
        if (alias == null) return "";
        String text = WHITESPACE.matcher(alias).replaceAll(" ").trim();
        while (text.startsWith("/")) text = text.substring(1).trim();
        return text.toLowerCase(Locale.ROOT);
    }

    /** The target as it is sent: without a leading slash (the mod sends commands without one), one space between the words, the spelling is kept */
    public static String target(String command) {
        if (command == null) return "";
        String text = WHITESPACE.matcher(command).replaceAll(" ").trim();
        while (text.startsWith("/")) text = text.substring(1).trim();
        return text;
    }

    /**
     * Makes this entry the only one switched on with its alias.
     *
     * Applies to every touch that wants to leave or switch the entry on: the one touched last wins.
     */
    public void takeOver(List<CommandAlias> all) {
        String mine = key(alias);
        if (mine.isEmpty()) return;
        for (CommandAlias other : all) {
            if (other != this && other != null && mine.equals(key(other.alias))) other.enabled = false;
        }
    }

    /**
     * After loading and when closing the window: empty spots become text, and for the same alias at most the first switched-on entry stays on.
     * A hand-edited file should not put two commands on one alias.
     */
    public static void normalize(List<CommandAlias> all) {
        all.removeIf(java.util.Objects::isNull);
        Set<String> taken = new HashSet<>();
        for (CommandAlias alias : all) {
            if (alias.alias == null) alias.alias = "";
            if (alias.command == null) alias.command = "";
            String key = key(alias.alias);
            if (!alias.enabled || key.isEmpty()) continue;
            if (!taken.add(key)) alias.enabled = false;
        }
    }

    /**
     * The command that is really sent.
     *
     * @param aliases the entries; null or empty means: replace nothing
     * @param command the command as the player sends it, without slash ({@code "g"}, {@code "pa Foo"})
     * @return the replaced command (without slash), or {@code command} itself if no alias matches
     */
    public static String rewrite(List<CommandAlias> aliases, String command) {
        if (aliases == null || aliases.isEmpty() || command == null) return command;
        String typed = WHITESPACE.matcher(command).replaceAll(" ").trim();
        while (typed.startsWith("/")) typed = typed.substring(1).trim();
        if (typed.isEmpty()) return command;
        String lower = typed.toLowerCase(Locale.ROOT);

        CommandAlias best = null;
        String bestKey = "";
        for (CommandAlias alias : aliases) {
            if (alias == null || !alias.isActive()) continue;
            String key = key(alias.alias);
            // Whole words: "g" applies to "g" and "g hallo", not to "gc" or "guild"
            boolean matches = lower.equals(key) || lower.startsWith(key + " ");
            if (matches && key.length() > bestKey.length()) {
                best = alias;
                bestKey = key;
            }
        }
        if (best == null) return command;
        return target(best.command) + typed.substring(bestKey.length());
    }
}
