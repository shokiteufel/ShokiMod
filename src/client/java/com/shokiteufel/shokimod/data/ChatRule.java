package com.shokiteufel.shokimod.data;

import com.google.gson.annotations.Expose;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Rule that reacts to a chat line.
 *
 * Range of features modelled on Skyblocker's Chat Rules (LGPL-3.0), but implemented with
 * ShokiMod's own infrastructure: Gson instead of DFU codecs, vanilla APIs instead of
 * Skyblocker's title and item classes. In addition, a custom audio file can be
 * played, which Skyblocker cannot do.
 */
public class ChatRule {

    /** Replaces {@code &a} with real formatting characters */
    /**
     * True if the rule still looks exactly as when freshly created.
     *
     * Only such rules may be silently thrown away by the list. A rule that already contains
     * something is kept - even without a filter, otherwise the work would be gone on closing.
     */
    public boolean isUntouched() {
        return (filter == null || filter.isBlank())
                && (except == null || except.isBlank())
                && (replacement == null || replacement.isBlank())
                && (actionBar == null || actionBar.isBlank())
                && (announcement == null || announcement.isBlank())
                && (toast == null || toast.isBlank())
                && (soundId == null || soundId.isBlank())
                && (soundFile == null || soundFile.isBlank())
                && (areas == null || areas.isEmpty())
                && !hideMessage;
    }

    public static String colorize(String text) {
        return text == null ? "" : text.replace('&', '§');
    }

    /**
     * Immutable identifier.
     *
     * Rules can be renamed and reordered, so their name is no good for
     * referencing. The exception list therefore points to this identifier.
     */
    @Expose
    public String id = java.util.UUID.randomUUID().toString();

    @Expose
    public String label = "New rule";

    @Expose
    public boolean enabled = true;

    // ---------- Condition ----------

    /** Search text or regular expression */
    @Expose
    public String filter = "";

    /**
     * Exception: if this is in the line, the rule stays silent.
     *
     * Meant for filters that are deliberately broad and therefore now and then
     * match a line that was not intended. The field is read by the same
     * rules as the filter - with regex as a pattern, otherwise as a simple search text.
     */
    @Expose
    public String except = "";

    @Expose
    public boolean regex = false;

    /** Off: the line must match the filter completely */
    @Expose
    public boolean partialMatch = true;

    @Expose
    public boolean ignoreCase = true;

    /** On: formatting characters are kept in the comparison */
    @Expose
    public boolean includeFormatting = false;

    /** Empty list = everywhere. Otherwise area names from the tab list */
    @Expose
    public List<String> areas = new ArrayList<>();

    // ---------- Reactions ----------

    @Expose
    public boolean hideMessage = false;

    /** Replacement text for the chat. Empty = original message */
    @Expose
    public String replacement = "";

    @Expose
    public String actionBar = "";

    @Expose
    public String announcement = "";

    @Expose
    public int announcementMillis = 3000;

    @Expose
    public String toast = "";

    /** Item identifier as with /give, for instance minecraft:diamond */
    @Expose
    public String toastIcon = "minecraft:paper";

    @Expose
    public int toastMillis = 5000;

    /** Minecraft sound identifier, for instance block.note_block.pling */
    @Expose
    public String soundId = "";

    /** File from config/shokimod/sounds */
    @Expose
    public String soundFile = "";

    @Expose
    public float volume = 1.0f;

    /**
     * Rules that may no longer fire once this one has struck.
     *
     * For the case that a line matches several rules and you only want the one
     * reaction. Which one gets its turn first is determined by the order of the list.
     */
    @Expose
    public List<String> blocks = new ArrayList<>();

    /**
     * The old minimum value. It is no longer checked, only migrated once more.
     *
     * It read the largest number from the chat line - an estimate that is off
     * as soon as there is another number in the line. The value of a find is now
     * determined by the value alert on the item itself. On the first start after the change the
     * highest threshold set here moves there, after which the field is null and
     * disappears from the file on the next save.
     */
    @Expose
    public Double minValue = null;

    private transient Pattern compiled;
    private transient String compiledFor;
    private transient boolean compiledIgnoreCase;

    private transient Pattern compiledExcept;
    private transient String compiledExceptFor;
    private transient boolean compiledExceptIgnoreCase;

    public String label() {
        return label == null || label.isBlank() ? filter : label;
    }

    public boolean isUsable() {
        return enabled && filter != null && !filter.isBlank();
    }

    /**
     * Checks the line and returns the matcher on a hit, so that capture groups
     * can later be inserted into the outputs. No hit: null.
     */
    public Matcher match(String formatted, String plain, String currentArea) {
        if (!isUsable()) return null;
        if (!areaMatches(currentArea)) return null;

        String subject = includeFormatting ? formatted : plain;
        // The exception first: what is excluded does not even need to be checked
        if (isExcluded(subject)) return null;

        if (regex) {
            Pattern pattern = compiled();
            if (pattern == null) return null;
            Matcher matcher = pattern.matcher(subject);
            boolean hit = partialMatch ? matcher.find() : matcher.matches();
            return hit ? matcher : null;
        }

        // Without regex there are no groups; a matcher is needed anyway,
        // so that the output side only knows one way
        boolean hit = partialMatch
                ? containsWith(subject, filter)
                : (ignoreCase ? subject.equalsIgnoreCase(filter) : subject.equals(filter));
        if (!hit) return null;

        Pattern literal = Pattern.compile(Pattern.quote(filter),
                ignoreCase ? Pattern.CASE_INSENSITIVE : 0);
        Matcher matcher = literal.matcher(subject);
        matcher.find();
        return matcher;
    }

    private boolean containsWith(String subject, String needle) {
        return ignoreCase
                ? subject.toLowerCase(java.util.Locale.ROOT).contains(needle.toLowerCase(java.util.Locale.ROOT))
                : subject.contains(needle);
    }

    /**
     * Does the line carry the exception?
     *
     * With regex every find in the text counts, even with "Partial match" switched off:
     * the exception describes a part of the line, not the whole line.
     */
    private boolean isExcluded(String subject) {
        if (except == null || except.isBlank()) return false;

        if (regex) {
            Pattern pattern = compiledExcept();
            return pattern != null && pattern.matcher(subject).find();
        }
        return containsWith(subject, except);
    }

    private boolean areaMatches(String currentArea) {
        if (areas == null || areas.isEmpty()) return true;
        if (currentArea == null || currentArea.isBlank()) return false;
        for (String area : areas) {
            if (area.equalsIgnoreCase(currentArea)) return true;
        }
        return false;
    }

    /** An invalid regex must not blow up the chat - then the rule does not fire */
    private Pattern compiled() {
        // A failure is remembered too (compiledFor is set, compiled stays null): otherwise every call - that is, every chat line -
        // would compile an invalid pattern anew and throw an exception every time
        if (compiledFor == null || !filter.equals(compiledFor) || compiledIgnoreCase != ignoreCase) {
            compiledFor = filter;
            compiledIgnoreCase = ignoreCase;
            try {
                compiled = Pattern.compile(filter, ignoreCase ? Pattern.CASE_INSENSITIVE : 0);
            } catch (PatternSyntaxException e) {
                compiled = null;
            }
        }
        return compiled;
    }

    /** Like compiled(), only for the exception. Invalid pattern means: no exception */
    private Pattern compiledExcept() {
        if (compiledExceptFor == null || !except.equals(compiledExceptFor)
                || compiledExceptIgnoreCase != ignoreCase) {
            compiledExceptFor = except;
            compiledExceptIgnoreCase = ignoreCase;
            try {
                compiledExcept = Pattern.compile(except, ignoreCase ? Pattern.CASE_INSENSITIVE : 0);
            } catch (PatternSyntaxException e) {
                compiledExcept = null;
            }
        }
        return compiledExcept;
    }

    public boolean filterIsValid() {
        return !regex || filter == null || filter.isEmpty() || compiled() != null;
    }

    public boolean exceptIsValid() {
        return !regex || except == null || except.isEmpty() || compiledExcept() != null;
    }

    /**
     * Inserts $1, $2 ... from the hit into an output text and converts
     * & codes. This way a rule can take over parts of the original message.
     */
    public static String applyGroups(String template, Matcher matcher) {
        if (template == null || template.isEmpty()) return "";
        String result = template;
        try {
            for (int group = matcher.groupCount(); group >= 1; group--) {
                String value = matcher.group(group);
                result = result.replace("$" + group, value == null ? "" : value);
            }
        } catch (RuntimeException ignored) {
            // Groups are optional; without them the text stays as it is
        }
        return colorize(result);
    }
}
