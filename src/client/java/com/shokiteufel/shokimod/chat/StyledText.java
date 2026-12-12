package com.shokiteufel.shokimod.chat;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A chat line as a sequence of pieces, each with one style (color, format, click, hover text) - the text without color codes is kept alongside ({@link #plain()}),
 * so that the patterns can run against the plain text and still tell which color was at a position.
 *
 * The parts are those of the component (every change of style starts a new piece, nothing is merged): That way a rule can ask whether
 * a number stands at the START of a gold part. What Hypixel writes into the text as the character {@code §} becomes a style when read in. When rewriting
 * (replacing, inserting, appending), every piece keeps its style including click and hover text; {@link #toComponent()} builds the new line from them.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code ChatManager}, {@code SkyHanniChatEvent.Modify}, {@code replaceComponent}): There a line is modified as a component
 * and replaced. The implementation is original work: Java, a pure value without game state (can be checked without a Minecraft world), and the text with
 * color codes is only created when a rule needs it - then with {@link #legacy(int, int)} for exactly the section its pattern matched.
 */
final class StyledText {

    /** A piece of text with its style */
    record Run(String text, Style style) {
    }

    /** The code (without the character before it) for every format: {@code 'c'} to RED, {@code 'l'} to BOLD ... */
    private static final Map<Character, ChatFormatting> BY_CODE = new HashMap<>();

    static {
        for (ChatFormatting f : ChatFormatting.values()) {
            String s = f.toString();
            if (s.length() == 2 && s.charAt(0) == '§') BY_CODE.put(s.charAt(1), f);
        }
    }

    private final List<Run> runs;
    private final String plain;

    private StyledText(List<Run> runs) {
        this.runs = runs;
        StringBuilder sb = new StringBuilder();
        for (Run r : runs) sb.append(r.text());
        this.plain = sb.toString();
    }

    // ---- Reading in ----

    /** From a component; a {@code §} code in the text of a part becomes a style */
    static StyledText of(Component component) {
        List<Run> out = new ArrayList<>();
        component.visit((Style style, String part) -> {
            if (!part.isEmpty()) parseInto(out, part, style);
            return Optional.empty();
        }, Style.EMPTY);
        return new StyledText(out);
    }

    /** From a text with color codes ({@code §a...}) */
    static StyledText ofLegacy(String legacy) {
        List<Run> out = new ArrayList<>();
        if (legacy != null && !legacy.isEmpty()) parseInto(out, legacy, Style.EMPTY);
        return new StyledText(out);
    }

    /** From plain text, without style */
    static StyledText ofPlain(String plain) {
        List<Run> out = new ArrayList<>();
        if (plain != null && !plain.isEmpty()) out.add(new Run(plain, Style.EMPTY));
        return new StyledText(out);
    }

    private static void parseInto(List<Run> out, String text, Style base) {
        if (text.indexOf('§') < 0) {
            out.add(new Run(text, base));
            return;
        }
        Style style = base;
        StringBuilder buf = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '§' && i + 1 < text.length()) {
                ChatFormatting f = BY_CODE.get(Character.toLowerCase(text.charAt(i + 1)));
                if (f != null) {
                    if (buf.length() > 0) {
                        out.add(new Run(buf.toString(), style));
                        buf.setLength(0);
                    }
                    style = apply(style, f, base);
                    i++;
                    continue;
                }
            }
            buf.append(c);
        }
        if (buf.length() > 0) out.add(new Run(buf.toString(), style));
    }

    /** The way the game reads a color code: a reset clears everything, a color clears the formats before it, a format is added */
    private static Style apply(Style style, ChatFormatting f, Style base) {
        if (f == ChatFormatting.RESET) return reset(base);
        TextColor color = TextColor.fromLegacyFormat(f);
        if (color != null) return clearFormats(style).withColor(color);
        switch (f) {
            case OBFUSCATED:
                return style.withObfuscated(true);
            case BOLD:
                return style.withBold(true);
            case STRIKETHROUGH:
                return style.withStrikethrough(true);
            case UNDERLINE:
                return style.withUnderlined(true);
            case ITALIC:
                return style.withItalic(true);
            default:
                return style;
        }
    }

    private static Style clearFormats(Style style) {
        return style.withBold((Boolean) null).withItalic((Boolean) null).withUnderlined((Boolean) null)
                .withStrikethrough((Boolean) null).withObfuscated((Boolean) null);
    }

    /** Reset: color and formats gone, click and hover text stay (they belong to the part, not to the code) */
    private static Style reset(Style base) {
        Style r = Style.EMPTY;
        if (base.getClickEvent() != null) r = r.withClickEvent(base.getClickEvent());
        if (base.getHoverEvent() != null) r = r.withHoverEvent(base.getHoverEvent());
        return r;
    }

    // ---- Reading ----

    String plain() {
        return plain;
    }

    List<Run> runs() {
        return runs;
    }

    boolean isEmpty() {
        return plain.isEmpty();
    }

    /** The style at this position of the plain text; past the end, that of the last piece */
    Style styleAt(int index) {
        int pos = 0;
        for (Run r : runs) {
            int end = pos + r.text().length();
            if (index < end) return r.style();
            pos = end;
        }
        return runs.isEmpty() ? Style.EMPTY : runs.get(runs.size() - 1).style();
    }

    /** Does a piece start at this position of the plain text? */
    boolean startsRun(int index) {
        int pos = 0;
        for (Run r : runs) {
            if (pos == index) return true;
            pos += r.text().length();
            if (pos > index) return false;
        }
        return false;
    }

    /** The text with color codes */
    String legacy() {
        return legacy(0, plain.length());
    }

    /**
     * The text with color codes for the section [from, to) of the plain text.
     *
     * A code only appears where the style changes: a color clears the formats before it by itself, without a color a reset comes first. That way
     * two lines with the same appearance are also the same in the text, whether Hypixel cut the parts one way or another.
     */
    String legacy(int from, int to) {
        StringBuilder sb = new StringBuilder();
        String prev = "";
        int pos = 0;
        for (Run r : runs) {
            int len = r.text().length();
            int a = Math.max(from, pos);
            int b = Math.min(to, pos + len);
            if (a < b) {
                String codes = codes(r.style());
                if (!codes.equals(prev)) {
                    boolean colour = codes.length() >= 2 && isColourCode(codes.charAt(1));
                    if (!colour && !prev.isEmpty()) sb.append("§r");
                    sb.append(codes);
                    prev = codes;
                }
                sb.append(r.text(), a - pos, b - pos);
            }
            pos += len;
        }
        return sb.toString();
    }

    private static boolean isColourCode(char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f');
    }

    /** The codes of a style: first the color, then the formats (bold, strikethrough ...) - without click and hover text */
    static String codes(Style s) {
        StringBuilder sb = new StringBuilder();
        TextColor color = s.getColor();
        if (color != null) {
            // 26.2: ChatFormatting.getColor()/getChar() are gone; the mapping color -> code comes from TextColor.fromLegacyFormat(),
            // and toString() of a ChatFormatting is "§c"
            for (ChatFormatting f : ChatFormatting.values()) {
                TextColor legacy = TextColor.fromLegacyFormat(f);
                if (legacy != null && legacy.getValue() == color.getValue()) {
                    sb.append(f);
                    break;
                }
            }
        }
        if (s.isObfuscated()) sb.append("§k");
        if (s.isBold()) sb.append("§l");
        if (s.isStrikethrough()) sb.append("§m");
        if (s.isUnderlined()) sb.append("§n");
        if (s.isItalic()) sb.append("§o");
        return sb.toString();
    }

    /** The letter of the color code of this color ({@code '6'} for gold), or 0 if it is none of the sixteen */
    static char colourCharOf(Style s) {
        TextColor color = s.getColor();
        if (color == null) return 0;
        for (ChatFormatting f : ChatFormatting.values()) {
            TextColor legacy = TextColor.fromLegacyFormat(f);
            if (legacy != null && legacy.getValue() == color.getValue()) return f.toString().charAt(1);
        }
        return 0;
    }

    /** The first click event of any piece, or null */
    ClickEvent firstClick() {
        for (Run r : runs) {
            if (r.style().getClickEvent() != null) return r.style().getClickEvent();
        }
        return null;
    }

    /** The first hover event of any piece, or null */
    HoverEvent firstHover() {
        for (Run r : runs) {
            if (r.style().getHoverEvent() != null) return r.style().getHoverEvent();
        }
        return null;
    }

    // ---- Rewriting (always returns a new line) ----

    /** The pieces of the section [from, to), trimmed at the edges */
    private List<Run> cut(int from, int to) {
        List<Run> out = new ArrayList<>();
        int pos = 0;
        for (Run r : runs) {
            int len = r.text().length();
            int a = Math.max(from, pos);
            int b = Math.min(to, pos + len);
            if (a < b) out.add(new Run(r.text().substring(a - pos, b - pos), r.style()));
            pos += len;
        }
        return out;
    }

    /** Replace the section [from, to) with these pieces */
    StyledText replace(int from, int to, List<Run> insert) {
        List<Run> out = cut(0, from);
        for (Run r : insert) {
            if (!r.text().isEmpty()) out.add(r);
        }
        out.addAll(cut(to, plain.length()));
        return new StyledText(out);
    }

    /** Replace the section [from, to) with text; it gets the style that applied at {@code from} */
    StyledText replace(int from, int to, String text) {
        return replace(from, to, List.of(new Run(text, styleAt(from))));
    }

    /** Replace the section [from, to) with another line (with its styles) */
    StyledText replace(int from, int to, StyledText with) {
        return replace(from, to, with.runs);
    }

    /** Insert text with its own style at this position */
    StyledText insert(int at, String text, Style style) {
        return replace(at, at, List.of(new Run(text, style)));
    }

    /** Append another line at the end */
    StyledText append(StyledText other) {
        return replace(plain.length(), plain.length(), other.runs);
    }

    /** The same text, but with this click and hover event on every piece (null leaves the existing one) */
    StyledText withEvents(ClickEvent click, HoverEvent hover) {
        List<Run> out = new ArrayList<>(runs.size());
        for (Run r : runs) {
            Style s = r.style();
            if (click != null) s = s.withClickEvent(click);
            if (hover != null) s = s.withHoverEvent(hover);
            out.add(new Run(r.text(), s));
        }
        return new StyledText(out);
    }

    /** The section [from, to) as its own line (styles, click and hover text stay as they were) */
    StyledText slice(int from, int to) {
        return new StyledText(cut(from, to));
    }

    /** From finished pieces (a piece without text is dropped) */
    static StyledText ofRuns(List<Run> runs) {
        List<Run> out = new ArrayList<>();
        for (Run r : runs) {
            if (!r.text().isEmpty()) out.add(r);
        }
        return new StyledText(out);
    }

    /** The same text, every piece with the style the function makes of it (for example a different color) */
    StyledText restyled(java.util.function.UnaryOperator<Style> change) {
        List<Run> out = new ArrayList<>(runs.size());
        for (Run r : runs) out.add(new Run(r.text(), change.apply(r.style())));
        return new StyledText(out);
    }

    // ---- Building ----

    /** The line as a component: an empty head, below it one part per piece with its whole style */
    MutableComponent toComponent() {
        MutableComponent root = Component.literal("");
        for (Run r : runs) {
            Style st = r.style();
            root.append(Component.literal(r.text()).withStyle(s -> st));
        }
        return root;
    }

    /** A component (text with color codes) with click and hover on the head: all parts inherit it */
    static MutableComponent withEvents(MutableComponent root, ClickEvent click, HoverEvent hover) {
        return root.withStyle(s -> {
            Style x = s;
            if (click != null) x = x.withClickEvent(click);
            if (hover != null) x = x.withHoverEvent(hover);
            return x;
        });
    }

    /** The hover text: lines with color codes, separated by {@code \n} */
    static HoverEvent hoverOf(String legacy) {
        return new HoverEvent.ShowText(ofLegacy(legacy).toComponent());
    }
}
