package com.shokiteufel.shokimod.chat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * A small tree that says what is suggested after the typed command: subcommands ("kick", "invite") and, after them, names. Pure: no
 * Minecraft types.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code SuggestionProvider} and {@code SuggestionEntry}). The structure comes from there: an entry is a word, a word with
 * following entries ("kick" and after it the members), a list that is only created when asked, or a group that applies only as long as a condition holds;
 * the query is made with the typed command, the words before lead through the tree, the last one filters. The implementation is our own work: Java. Unlike in
 * SkyHanni, groups with a condition are transparent on the way through the tree - in SkyHanni {@code /p kick Na} therefore never finds the members, because the group
 * "only in a party" blocks the way to the word "kick".
 */
final class CommandSuggestionTree {

    private CommandSuggestionTree() {
    }

    /** An entry of the tree */
    interface Entry {
        /** What is suggested at this position (unfiltered) */
        List<String> suggestions();
    }

    /** One or more fixed words */
    record Literal(List<String> words) implements Entry {
        @Override
        public List<String> suggestions() {
            return words;
        }
    }

    /** A list that is only created when asked (names from the game) */
    record Lazy(Supplier<List<String>> supplier) implements Entry {
        @Override
        public List<String> suggestions() {
            return supplier.get();
        }
    }

    /** A word (or several spellings) followed by further entries */
    record Parent(List<String> words, List<Entry> children) implements Entry {
        @Override
        public List<String> suggestions() {
            return words;
        }
    }

    /** Entries that apply only as long as the condition holds */
    record Conditional(BooleanSupplier condition, List<Entry> entries) implements Entry {
        @Override
        public List<String> suggestions() {
            if (!condition.getAsBoolean()) return List.of();
            List<String> out = new ArrayList<>();
            for (Entry entry : entries) out.addAll(entry.suggestions());
            return out;
        }
    }

    static Entry literal(String... words) {
        return new Literal(List.of(words));
    }

    static Entry lazy(Supplier<List<String>> supplier) {
        return new Lazy(supplier);
    }

    static Entry parent(List<String> words, Entry... children) {
        return new Parent(words, List.of(children));
    }

    static Entry conditional(BooleanSupplier condition, Entry... entries) {
        return new Conditional(condition, List.of(entries));
    }

    /**
     * What is suggested after the typed command.
     *
     * @param roots       the commands ("p" and "party" as parents with their subcommands)
     * @param commandLine the command without slash, up to the cursor ("p kick Pl"; a space at the end means: the next word is still empty)
     * @return the suggestions for the last word, filtered by its beginning (case does not matter), without duplicates
     */
    static List<String> suggest(List<Entry> roots, String commandLine) {
        String[] words = commandLine.toLowerCase(Locale.ROOT).split(" ", -1);
        String last = words[words.length - 1];
        List<String> path = Arrays.asList(words).subList(0, words.length - 1);
        List<String> out = new ArrayList<>();
        for (String candidate : suggestionsAt(roots, path)) {
            if (candidate != null && candidate.toLowerCase(Locale.ROOT).startsWith(last) && !out.contains(candidate)) out.add(candidate);
        }
        return out;
    }

    /** What is at the position the words of the path lead to */
    private static List<String> suggestionsAt(List<Entry> level, List<String> path) {
        List<Entry> flat = new ArrayList<>();
        flatten(level, flat);
        if (path.isEmpty()) {
            List<String> out = new ArrayList<>();
            for (Entry entry : flat) out.addAll(entry.suggestions());
            return out;
        }
        String word = path.get(0);
        for (Entry entry : flat) {
            if (entry instanceof Parent parent && matches(parent.words(), word)) {
                return suggestionsAt(parent.children(), path.subList(1, path.size()));
            }
        }
        return List.of();
    }

    /** Resolve groups with a condition: if the condition holds, their entries are on this level, otherwise none */
    private static void flatten(List<Entry> entries, List<Entry> into) {
        for (Entry entry : entries) {
            if (entry instanceof Conditional conditional) {
                if (conditional.condition().getAsBoolean()) flatten(conditional.entries(), into);
            } else {
                into.add(entry);
            }
        }
    }

    private static boolean matches(List<String> words, String word) {
        for (String candidate : words) {
            if (candidate.equalsIgnoreCase(word)) return true;
        }
        return false;
    }
}
