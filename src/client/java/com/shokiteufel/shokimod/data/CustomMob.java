package com.shokiteufel.shokimod.data;

import com.google.gson.annotations.Expose;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.fish.TropicalFish;
import net.minecraft.world.item.DyeColor;

import java.util.List;
import java.util.Locale;

/**
 * A mob the user added themselves.
 *
 * It implements MobVisual, so it flows into Highlight / Tracer / Nameplate
 * through the same path as the per-area enums.
 *
 * There are two ways of matching.
 *   NAME … word-level match on the name tag (since 2.0.12). Not an exact match, as the health display keeps changing.
 *          "Rat" does not match "Lift Operator"
 *   TYPE … entity type. For mobs without a name, like those in Critter Safari
 */
public class CustomMob implements MobVisual {

    /**
     * Die Muster für das Aufräumen von Namen, einmal gebaut.
     *
     * String.replaceAll kompiliert sein Muster bei jedem Aufruf neu. Das fällt hier
     * je Mob, je Regel und je Tick an - gemessen dreimal so teuer wie nötig.
     */
    private static final java.util.regex.Pattern COLOUR_CODE = java.util.regex.Pattern.compile("§.");
    private static final java.util.regex.Pattern INVISIBLE_CHARS = java.util.regex.Pattern.compile("[\\p{Cf}\\p{Co}]");
    private static final java.util.regex.Pattern WHITESPACE = java.util.regex.Pattern.compile("\\s+");
    private static final java.util.regex.Pattern LEADING_BRACKET = java.util.regex.Pattern.compile("^\\s*\\[[^\\]]*\\]\\s*");
    private static final java.util.regex.Pattern HEALTH_FRACTION = java.util.regex.Pattern.compile("\\s*[\\d.,]+\\s*/\\s*[\\d.,]+.*$");
    private static final java.util.regex.Pattern HEALTH_VALUE = java.util.regex.Pattern.compile("\\s*[\\d.,]+[kKmM]?\\s*[❤♥].*$");
    private static final java.util.regex.Pattern HEART = java.util.regex.Pattern.compile("[❤♥]");

    /** Das aufbereitete eigene Muster und der Rohtext, aus dem es stammt */
    private transient String needleSource = null;
    private transient String needleCache = "";

    public static final int DEFAULT_COLOR = 0xFF5555;

    public enum Mode {
        NAME,
        TYPE
    }

    @Expose
    public Mode mode = Mode.NAME;

    /** Search term for NAME mode */
    @Expose
    public String pattern = "";

    /** Target of TYPE mode. Holds EntityType.getDescriptionId() as is */
    @Expose
    public String typeId = "";

    /** Whether TYPE mode targets only invisible individuals. Hypixel's hitbox mobs are such a case */
    @Expose
    public boolean invisibleOnly = false;

    /**
     * Extra condition for TYPE mode. Used when mobs of the same type still need to be told apart.
     * Currently the TropicalFish color (DyeColor name). If empty, only the type is checked.
     * Hypixel builds Timil / Ember / Solar as differently colored variants of the same tropical fish,
     * so without this all three would be picked up together.
     */
    @Expose
    public String variant = "";

    /** Heading shown in the list. The user can change it freely */
    @Expose
    public String label = "";

    /**
     * The default name at the time of import. If ShokiMod could identify the mob, that name goes here.
     * Kept so that the "Default" button can reset label to it.
     */
    @Expose
    public String defaultLabel = "";

    @Expose
    public int color = DEFAULT_COLOR;

    @Expose
    public boolean enabled = true;

    /**
     * Die drei Anzeigen je Mob: Namensschild, Umriss, Linie.
     *
     * Die Gesamtschalter im Reiter gelten weiter; hier nimmt man einem einzelnen Mob
     * eine Anzeige weg, ohne ihn aus der Liste zu werfen.
     */
    @Expose
    public boolean showName = true;
    @Expose
    public boolean showHighlight = true;
    @Expose
    public boolean showLine = true;
    @Expose
    public boolean showBox = false;

    public CustomMob() {
    }

    public static CustomMob byName(String pattern, int color) {
        CustomMob m = new CustomMob();
        m.mode = Mode.NAME;
        m.pattern = pattern;
        m.label = pattern;
        m.defaultLabel = pattern;
        m.color = color;
        return m;
    }

    public static CustomMob byType(String typeId, String label, boolean invisibleOnly,
                                   String variant, int color) {
        CustomMob m = new CustomMob();
        m.mode = Mode.TYPE;
        m.typeId = typeId;
        m.label = label;
        m.invisibleOnly = invisibleOnly;
        m.variant = variant == null ? "" : variant;
        m.defaultLabel = label == null ? "" : label;
        m.color = color;
        return m;
    }

    /**
     * Extracts the extra condition. As in ShokiMod itself, tropical fish are told apart by color.
     * For other types it returns an empty value, so only the type is checked.
     */
    public static String variantOf(Entity entity) {
        if (entity instanceof TropicalFish fish) {
            DyeColor base = fish.getBaseColor();
            if (base != null) return base.name();
        }
        return "";
    }

    @Override
    public String label() {
        if (label != null && !label.isEmpty()) return label;
        return fallbackLabel();
    }

    /** What the "Default" button resets to. The name at import time, or else the search condition itself */
    public String fallbackLabel() {
        if (defaultLabel != null && !defaultLabel.isEmpty()) return defaultLabel;
        return mode == Mode.TYPE ? typeId : pattern;
    }

    @Override
    public int glowColorRGB() {
        return color;
    }

    // Entries should be toggled individually without removing them from the list, so add a condition to the feature's check
    @Override
    public boolean highlight() {
        return enabled && showHighlight && MobVisual.super.highlight();
    }

    @Override
    public boolean tracer() {
        return enabled && showLine && MobVisual.super.tracer();
    }

    @Override
    public boolean nameplate() {
        return enabled && showName && MobVisual.super.nameplate();
    }

    @Override
    public boolean box() {
        return enabled && showBox && MobVisual.master();
    }

    public boolean isUsable() {
        if (!enabled) return false;
        return mode == Mode.TYPE
                ? typeId != null && !typeId.isEmpty()
                // Das aufbereitete Muster ist gemerkt: gefragt wird hier je Regel, je Namensschild und je Tick, und
                // normalize(pattern) lief dabei jedes Mal neu. Leer ist das eine genau dann, wenn es das andere ist
                : pattern != null && !preparedNeedle().isEmpty();
    }

    public boolean isNameMode() {
        return mode != Mode.TYPE;
    }

    /**
     * Normalization for comparison.
     *
     * Hypixel mixes resource pack icons into names as Private Use Area characters.
     * They are not whitespace, so trim() does not remove them, and saved as is they would never match.
     *
     * Writing the range by hand would only catch U+E000-U+F8FF in the BMP, so Unicode categories are used.
     * Co = private use (including supplementary planes), Cf = invisible formatting characters.
     * This notation is borrowed from SafariLocation.strip() in crittermod.
     */
    public static String normalize(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        // Dieselben Schritte wie zuvor, nur mit vorbereiteten Mustern: String.replaceAll
        // baut sein Muster bei jedem Aufruf neu, und das fällt je Mob und Tick an
        String out = raw;
        if (out.indexOf('§') >= 0) out = COLOUR_CODE.matcher(out).replaceAll("");
        out = INVISIBLE_CHARS.matcher(out).replaceAll("");
        if (out.indexOf(' ') >= 0) out = out.replace(' ', ' ');
        out = WHITESPACE.matcher(out).replaceAll(" ");
        return out.trim();
    }

    /**
     * Extracts only the stable part of a name tag.
     * Example: "[Lv1] Graveyard Zombie 100/100❤" -> "Graveyard Zombie"
     */
    public static String cleanPattern(String rawName) {
        String s = normalize(rawName);
        s = LEADING_BRACKET.matcher(s).replaceAll("");
        s = HEALTH_FRACTION.matcher(s).replaceAll("");
        s = HEALTH_VALUE.matcher(s).replaceAll("");
        s = HEART.matcher(s).replaceAll("");
        return s.trim();
    }

    /**
     * Matching for NAME mode. Both sides are brought to the same form before comparing
     *
     * Das eigene Muster ändert sich nur, wenn man es in den Einstellungen anfasst -
     * aufbereitet wird es deshalb einmal und nicht bei jedem Mob in jedem Tick.
     */
    public boolean matches(String rawName) {
        if (preparedNeedle().isEmpty()) {
            return false;
        }
        return matchesNormalized(haystack(rawName));
    }

    /**
     * Ein Name, aufbereitet für {@link #matchesNormalized}: ohne Farbcodes und unsichtbare Zeichen, kleingeschrieben.
     *
     * Der Name eines Namensschilds ist für jede Regel derselbe. Wer viele Regeln gegen einen Namen prüft, bereitet ihn
     * deshalb einmal auf - vorher tat das jede Regel für sich, je Namensschild und Tick.
     */
    public static String haystack(String rawName) {
        return normalize(rawName).toLowerCase(Locale.ROOT);
    }

    /** Wie {@link #matches}, nur dass der Name schon aufbereitet ist ({@link #haystack}) */
    public boolean matchesNormalized(String hay) {
        String needle = preparedNeedle();
        if (needle.isEmpty()) {
            return false;
        }

        // Ganze Wörter, nicht Teile davon: "Rat" ist die Ratte, nicht der "Lift Operator" (ope-rat-or). Die Regel "Rat" hatte im Garden
        // einen Besucher mit Namensschild und Kasten versehen. Zählt nur an den Rändern des Musters, die selbst Buchstabe oder Ziffer sind:
        // ein Muster, das mit einer Klammer oder einem Satzzeichen anfängt oder aufhört, bleibt, wie es war
        char first = needle.charAt(0);
        char last = needle.charAt(needle.length() - 1);
        int from = 0;
        while (true) {
            int at = hay.indexOf(needle, from);
            if (at < 0) return false;
            int end = at + needle.length();
            boolean startOk = at == 0 || !Character.isLetterOrDigit(first) || !Character.isLetterOrDigit(hay.charAt(at - 1));
            boolean endOk = end >= hay.length() || !Character.isLetterOrDigit(last) || !Character.isLetterOrDigit(hay.charAt(end));
            if (startOk && endOk) return true;
            from = at + 1;
        }
    }

    /** Das eigene Muster, normalisiert und kleingeschrieben - gemerkt, bis es sich ändert */
    private String preparedNeedle() {
        String raw = pattern == null ? "" : pattern;
        // Referenzvergleich reicht nicht: Gson legt beim Laden einen neuen String an
        if (!raw.equals(needleSource)) {
            needleSource = raw;
            needleCache = normalize(raw).toLowerCase(Locale.ROOT);
        }
        return needleCache;
    }

    /** Matching for TYPE mode. Whether type, invisibility condition and extra condition are all met */
    public boolean matchesType(Entity entity) {
        if (typeId == null || typeId.isEmpty()) return false;
        if (!typeId.equals(entity.getType().getDescriptionId())) return false;
        if (invisibleOnly && !entity.isInvisible()) return false;
        if (variant == null || variant.isEmpty()) return true;

        // For tropical fish, a match on either body color or pattern color counts as the same species (same as ShokiMod itself)
        if (entity instanceof TropicalFish fish) {
            return matchesColor(fish.getBaseColor()) || matchesColor(fish.getPatternColor());
        }
        return variant.equals(variantOf(entity));
    }

    private boolean matchesColor(DyeColor color) {
        return color != null && variant.equalsIgnoreCase(color.name());
    }
}
