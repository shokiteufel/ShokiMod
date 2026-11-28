package com.shokiteufel.shokimod.data;

import com.google.gson.annotations.Expose;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.fish.TropicalFish;
import net.minecraft.world.item.DyeColor;

import java.util.List;
import java.util.Locale;

/**
 * ユーザーが自分で追加したモブ。
 *
 * MobVisual を実装しているので、エリアごとの enum と同じ経路で
 * Highlight / Tracer / Nameplate に流れる。
 *
 * 判定は2通り。
 *   NAME … ネームタグの語単位の一致(2.0.12〜)。体力表示が変わり続けるので完全一致にはしない。
 *          "Rat" は "Lift Operator" には当たらない
 *   TYPE … エンティティ型。Critter Safari のように名前を持たないモブ用
 */
public class CustomMob implements MobVisual {

    /**
     * Die Muster fuer das Aufraeumen von Namen, einmal gebaut.
     *
     * String.replaceAll kompiliert sein Muster bei jedem Aufruf neu. Das faellt hier
     * je Mob, je Regel und je Tick an - gemessen dreimal so teuer wie noetig.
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

    /** NAME モードの検索語 */
    @Expose
    public String pattern = "";

    /** TYPE モードの対象。EntityType.getDescriptionId() をそのまま持つ */
    @Expose
    public String typeId = "";

    /** TYPE モードで、透明な個体だけを狙うか。Hypixel の当たり判定モブがこれにあたる */
    @Expose
    public boolean invisibleOnly = false;

    /**
     * TYPE モードの追加条件。同じ型でも見分けが要る場合に使う。
     * 現状は TropicalFish の色(DyeColor 名)。空なら型だけで判定する。
     * Hypixel は Timil / Ember / Solar を同じ熱帯魚の色違いで作っているため、
     * これが無いと3種をまとめて拾ってしまう。
     */
    @Expose
    public String variant = "";

    /** 一覧に出す見出し。ユーザーが自由に書き換えられる */
    @Expose
    public String label = "";

    /**
     * 取り込んだ時点での既定の呼び名。ShokiMod が判別できた場合はその呼び名が入る。
     * 「Default」ボタンで label をここへ戻すために保持する。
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
     * 追加条件の取り出し。ShokiMod 本体と同じく熱帯魚は色で見分ける。
     * 対象外の型では空を返し、型だけの判定になる。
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

    /** 「Default」ボタンで戻す先。取り込み時の呼び名、無ければ検索条件そのもの */
    public String fallbackLabel() {
        if (defaultLabel != null && !defaultLabel.isEmpty()) return defaultLabel;
        return mode == Mode.TYPE ? typeId : pattern;
    }

    @Override
    public int glowColorRGB() {
        return color;
    }

    // 個別のオン・オフはリストから外さずに切り替えたいので、機能側の判定に条件を足す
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
     * 比較用の正規化。
     *
     * Hypixel はリソースパックのアイコンを私用領域の文字として名前に混ぜてくる。
     * 空白ではないので trim() では落ちず、そのまま保存すると永久に一致しない。
     *
     * 範囲を手で書くと BMP の U+E000-U+F8FF しか拾えないため、Unicode カテゴリで指定する。
     * Co = 私用領域(補助面も含む)、Cf = 書式用の不可視文字。
     * この書き方は crittermod の SafariLocation.strip() から借りた。
     */
    public static String normalize(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        // Dieselben Schritte wie zuvor, nur mit vorbereiteten Mustern: String.replaceAll
        // baut sein Muster bei jedem Aufruf neu, und das faellt je Mob und Tick an
        String out = raw;
        if (out.indexOf('§') >= 0) out = COLOUR_CODE.matcher(out).replaceAll("");
        out = INVISIBLE_CHARS.matcher(out).replaceAll("");
        if (out.indexOf(' ') >= 0) out = out.replace(' ', ' ');
        out = WHITESPACE.matcher(out).replaceAll(" ");
        return out.trim();
    }

    /**
     * ネームタグから安定した部分だけを取り出す。
     * 例: "[Lv1] Graveyard Zombie 100/100❤" -> "Graveyard Zombie"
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
     * NAME モードの照合。両辺を同じ土俵に載せてから比べる
     *
     * Das eigene Muster aendert sich nur, wenn man es in den Einstellungen anfasst -
     * aufbereitet wird es deshalb einmal und nicht bei jedem Mob in jedem Tick.
     */
    public boolean matches(String rawName) {
        if (preparedNeedle().isEmpty()) {
            return false;
        }
        return matchesNormalized(haystack(rawName));
    }

    /**
     * Ein Name, aufbereitet fuer {@link #matchesNormalized}: ohne Farbcodes und unsichtbare Zeichen, kleingeschrieben.
     *
     * Der Name eines Namensschilds ist fuer jede Regel derselbe. Wer viele Regeln gegen einen Namen prueft, bereitet ihn
     * deshalb einmal auf - vorher tat das jede Regel fuer sich, je Namensschild und Tick.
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

        // Ganze Woerter, nicht Teile davon: "Rat" ist die Ratte, nicht der "Lift Operator" (ope-rat-or). Die Regel "Rat" hatte im Garden
        // einen Besucher mit Namensschild und Kasten versehen. Zaehlt nur an den Raendern des Musters, die selbst Buchstabe oder Ziffer sind:
        // ein Muster, das mit einer Klammer oder einem Satzzeichen anfaengt oder aufhoert, bleibt, wie es war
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

    /** Das eigene Muster, normalisiert und kleingeschrieben - gemerkt, bis es sich aendert */
    private String preparedNeedle() {
        String raw = pattern == null ? "" : pattern;
        // Referenzvergleich reicht nicht: Gson legt beim Laden einen neuen String an
        if (!raw.equals(needleSource)) {
            needleSource = raw;
            needleCache = normalize(raw).toLowerCase(Locale.ROOT);
        }
        return needleCache;
    }

    /** TYPE モードの照合。型・透明条件・追加条件をすべて満たすか */
    public boolean matchesType(Entity entity) {
        if (typeId == null || typeId.isEmpty()) return false;
        if (!typeId.equals(entity.getType().getDescriptionId())) return false;
        if (invisibleOnly && !entity.isInvisible()) return false;
        if (variant == null || variant.isEmpty()) return true;

        // 熱帯魚は本体色と模様色のどちらかが合えば同じ種とみなす(ShokiMod 本体と同じ扱い)
        if (entity instanceof TropicalFish fish) {
            return matchesColor(fish.getBaseColor()) || matchesColor(fish.getPatternColor());
        }
        return variant.equals(variantOf(entity));
    }

    private boolean matchesColor(DyeColor color) {
        return color != null && variant.equalsIgnoreCase(color.name());
    }
}
