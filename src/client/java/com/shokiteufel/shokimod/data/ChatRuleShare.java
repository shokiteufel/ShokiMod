package com.shokiteufel.shokimod.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Chat rules as a code: one or more rules to pass on, and the way back.
 *
 * Same design as for the banner design (compressed, rewritten into letters, with an
 * identifier in front), but its own identifier, so that the wrong code is recognised right away.
 *
 * The way back does not trust the code. It comes from a Discord channel or from a
 * friend, and a rule can swallow chat lines, replace them and play sounds.
 * That is why rules always arrive switched off, get new identifiers, and everything that
 * the editor would not allow is reset to its limits.
 */
public final class ChatRuleShare {

    /** The one is the version of the format - a later one can tell from the prefix what it is dealing with */
    public static final String PREFIX = "SHOKIRULES1:";

    /** Identifier of the banner codes, only to give a mixed-up code the right information */
    private static final String BANNER_PREFIX = "SHOKI1:";

    /** Upper limits against codes that are not a rule list at all - a clipboard can contain anything */
    private static final int MAX_CODE_CHARS = 400_000;
    private static final int MAX_JSON_BYTES = 1_000_000;
    private static final int MAX_RULES = 200;

    /** The same limits as the input fields in the editor (ChatRuleEditScreen) */
    private static final int LABEL_MAX = 48;
    private static final int TEXT_MAX = 256;
    private static final int ID_MAX = 128;
    private static final int AREA_MAX = 64;
    private static final int AREAS_MAX = 50;
    private static final int MILLIS_MIN = 200;
    private static final int MILLIS_MAX = 60_000;

    /**
     * Only the fields that are also saved - otherwise the transient fields that
     * MoulConfig needs for buttons would travel along
     */
    private static final Gson GSON = new GsonBuilder()
            .excludeFieldsWithoutExposeAnnotation()
            .create();

    /** An error whose text can be shown to the player as it is */
    public static final class ShareException extends Exception {
        public ShareException(String message) {
            super(message);
        }
    }

    private ChatRuleShare() {
    }

    /**
     * The rules as a code.
     *
     * Empty, untouched rules are dropped, they would be useless on import anyway. The
     * block list of a rule refers to other rules; whatever does not come along is struck
     * from it, so that the code carries no references into the void.
     */
    public static String encode(List<ChatRule> rules) throws ShareException {
        List<ChatRule> shared = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (ChatRule rule : rules) {
            if (rule == null || rule.isUntouched()) continue;
            shared.add(rule);
            if (rule.id != null) ids.add(rule.id);
        }
        if (shared.isEmpty()) throw new ShareException("There is nothing to share yet - the rule is empty");

        List<ChatRule> copies = new ArrayList<>();
        for (ChatRule rule : shared) {
            // A copy, so that the block list can be shortened without touching the real rule
            ChatRule copy = GSON.fromJson(GSON.toJson(rule), ChatRule.class);
            if (copy.blocks != null) copy.blocks.retainAll(ids);
            copies.add(copy);
        }

        try {
            ByteArrayOutputStream packed = new ByteArrayOutputStream();
            try (GZIPOutputStream zip = new GZIPOutputStream(packed)) {
                zip.write(GSON.toJson(copies).getBytes(StandardCharsets.UTF_8));
            }
            return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(packed.toByteArray());
        } catch (IOException | RuntimeException e) {
            throw new ShareException("Could not build the code: " + e);
        }
    }

    /**
     * Rules from a code. The list is checked and ready to be appended - switched off,
     * with new identifiers and with block lists that only point to rules from the same code.
     */
    public static List<ChatRule> decode(String clipboard) throws ShareException {
        if (clipboard == null || clipboard.isBlank()) throw new ShareException("Your clipboard is empty");

        String trimmed = clipboard.strip();
        if (trimmed.startsWith(BANNER_PREFIX)) {
            throw new ShareException("That is a banner design code - import it in the banner designer");
        }
        if (!trimmed.startsWith(PREFIX)) {
            throw new ShareException("That is not a chat rule code - it should start with " + PREFIX);
        }
        if (trimmed.length() > MAX_CODE_CHARS) {
            throw new ShareException("That code is far too long to be a list of rules");
        }
        // When copying from a message, line breaks tend to slip into the code
        String code = trimmed.replaceAll("\\s+", "");

        String json;
        try {
            byte[] packed = Base64.getUrlDecoder().decode(code.substring(PREFIX.length()));
            try (GZIPInputStream zip = new GZIPInputStream(new ByteArrayInputStream(packed))) {
                // Read one position more than allowed: that way you notice that it would not have stopped
                byte[] raw = zip.readNBytes(MAX_JSON_BYTES + 1);
                if (raw.length > MAX_JSON_BYTES) {
                    throw new ShareException("That code unpacks to far more than a list of rules");
                }
                json = new String(raw, StandardCharsets.UTF_8);
            }
        } catch (IOException | IllegalArgumentException e) {
            // A malformed Base64 text is an IllegalArgumentException, a truncated code an IOException
            throw new ShareException("Could not read that code - is it complete?");
        }

        ChatRule[] parsed;
        try {
            parsed = GSON.fromJson(json, ChatRule[].class);
        } catch (RuntimeException e) {
            throw new ShareException("The code did not contain chat rules");
        }
        if (parsed == null || parsed.length == 0) throw new ShareException("The code did not contain any rules");
        if (parsed.length > MAX_RULES) {
            throw new ShareException("Too many rules in one code (the limit is " + MAX_RULES + ")");
        }

        List<ChatRule> adopted = adopt(parsed);
        if (adopted.isEmpty()) throw new ShareException("The rules in that code are all empty");
        return adopted;
    }

    /** A rule together with the block list as it was in the code - the identifiers in it only apply there */
    private record Incoming(ChatRule rule, List<String> oldBlocks) {
    }

    private static List<ChatRule> adopt(ChatRule[] parsed) {
        List<Incoming> kept = new ArrayList<>();
        Map<String, String> newIds = new HashMap<>();

        for (ChatRule rule : parsed) {
            if (rule == null) continue;
            String oldId = rule.id;
            List<String> oldBlocks = rule.blocks == null ? List.of() : new ArrayList<>(rule.blocks);
            clean(rule);
            if (rule.isUntouched()) continue;

            // New identifier: importing the same rule twice should not result in two identical identifiers
            rule.id = UUID.randomUUID().toString();
            if (oldId != null && !oldId.isBlank()) newIds.putIfAbsent(oldId, rule.id);
            kept.add(new Incoming(rule, oldBlocks));
        }

        List<ChatRule> out = new ArrayList<>();
        for (Incoming in : kept) {
            ChatRule rule = in.rule();
            rule.blocks = new ArrayList<>();
            for (String old : in.oldBlocks()) {
                String mapped = old == null ? null : newIds.get(old);
                // What did not come along cannot block anything; blocking itself would be pointless
                if (mapped != null && !mapped.equals(rule.id) && !rule.blocks.contains(mapped)) {
                    rule.blocks.add(mapped);
                }
            }
            out.add(rule);
        }
        return out;
    }

    /** Bring everything that the editor would not allow within its limits */
    private static void clean(ChatRule rule) {
        // A foreign rule does not switch itself on
        rule.enabled = false;
        // The old minimum value is migrated into the value alert on loading - a code is not supposed to trigger that
        rule.minValue = null;

        rule.label = text(rule.label, "New rule", LABEL_MAX);
        rule.filter = text(rule.filter, "", TEXT_MAX);
        rule.except = text(rule.except, "", TEXT_MAX);
        rule.replacement = text(rule.replacement, "", TEXT_MAX);
        rule.actionBar = text(rule.actionBar, "", TEXT_MAX);
        rule.announcement = text(rule.announcement, "", TEXT_MAX);
        rule.toast = text(rule.toast, "", TEXT_MAX);
        rule.toastIcon = text(rule.toastIcon, "", ID_MAX);
        if (rule.toastIcon.isBlank()) rule.toastIcon = "minecraft:paper";
        rule.soundId = text(rule.soundId, "", ID_MAX);
        rule.soundFile = soundFileName(rule.soundFile);

        rule.announcementMillis = Math.clamp(rule.announcementMillis, MILLIS_MIN, MILLIS_MAX);
        rule.toastMillis = Math.clamp(rule.toastMillis, MILLIS_MIN, MILLIS_MAX);
        rule.volume = Float.isNaN(rule.volume) ? 1.0f : Math.clamp(rule.volume, 0.01f, 1.0f);

        List<String> areas = new ArrayList<>();
        if (rule.areas != null) {
            for (String area : rule.areas) {
                if (area == null || area.isBlank() || areas.size() >= AREAS_MAX) continue;
                areas.add(text(area, "", AREA_MAX));
            }
        }
        rule.areas = areas;
    }

    private static String text(String value, String fallback, int max) {
        if (value == null) return fallback;
        return value.length() > max ? value.substring(0, max) : value;
    }

    /**
     * The name of a file in config/shokimod/sounds - and only the name.
     *
     * The player appends it to the sound folder. A path with separators or ".." would let
     * a foreign code point to files outside of it, which is why such a thing is dropped.
     */
    static String soundFileName(String value) {
        if (value == null || value.isBlank()) return "";
        if (value.length() > ID_MAX) return "";
        if (value.indexOf('/') >= 0 || value.indexOf('\\') >= 0 || value.indexOf(':') >= 0
                || value.contains("..")) {
            return "";
        }
        return value;
    }
}
