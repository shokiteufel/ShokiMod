package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.TextCache;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * A panel with lines, as crittermod uses it for its two displays.
 *
 * Four kinds of line are enough: heading, free text, label with value
 * right-aligned, and a progress bar. The panel measures its width itself
 * by the longest content, so that nothing is cut off and nothing flickers.
 *
 * <p>Bold print (HUD > Bold numbers): a caller marks a line with {@link #boldValue()} (or a piece of a segment line with
 * {@link Segment#withNumber}), then the panel draws and MEASURES the value in bold. The stored text of the line stays unchanged;
 * the bold text is created once per panel while measuring ({@link #measure}) and is only drawn after that. Because measuring and drawing
 * use the same bold text (a bold character is one point wider), the panel width and the right-aligned columns are correct.
 */
public class HudPanel {

    private static final int PADDING = 4;

    /** The distance from the edge of the panel to the text - whoever assigns clicks needs it */
    public static int padding() {
        return PADDING;
    }
    /** Distance between label and value in a pair line */
    private static final int GUTTER = 8;
    /** Edge length of the head in front of a name and its distance to the name (as with Skysoft: 8 and 2) */
    private static final int HEAD_SIZE = 8;
    private static final int HEAD_GAP = 2;
    private static final int LINE_HEIGHT = 10;

    /** The height of a panel with a single plain line (without scaling): line and margin at top and bottom */
    public static int singleLineHeight() {
        return LINE_HEIGHT + PADDING * 2;
    }
    private static final int BAR_WIDTH = 60;
    /**
     * Strongly opaque, not just hinted at.
     *
     * With a semi-transparent background the world shines through and eats the contrast -
     * over bright terrain the same panel then looks dull.
     *
     * Fully opaque, so that the text looks the same everywhere: if some transparency
     * remains, a bright background tints the text dull, and the same panel
     * looks different over foliage than in a cave.
     */
    private static final int BACKGROUND = 0xFF101010;
    /** Fine bright edge at the top, so that the panel has a shape instead of fading out */
    private static final int TOP_EDGE = 0x50FFFFFF;

    private enum Kind { TITLE, TEXT, PAIR, BAR, BLANK, ICON, TABLE, SEGMENTS, ALIGNED, SUBICON, HEAD }

    /**
     * A head that draws itself: the panel knows neither players nor skin, it only keeps the space in front of the name free ({@link #head}) and calls this.
     * Whoever builds the head knows where the image comes from (see PartyHeads).
     */
    @FunctionalInterface
    public interface Head {
        void draw(GuiGraphicsExtractor graphics, int x, int y, int size);
    }

    /**
     * A piece of a segment line: a text in its own colour.
     *
     * @param boldFrom start of the number in the text that becomes bold with "Bold numbers" (inclusive)
     * @param boldTo   end of the number (exclusive); equal to or less than boldFrom: nothing becomes bold
     */
    public record Segment(String text, int colour, int boldFrom, int boldTo) {

        /** Without a bold number */
        public Segment(String text, int colour) {
            this(text, colour, 0, 0);
        }

        /** "Total: " + "123" + " 4%": the text is all of it together, only the number in the middle becomes bold */
        public static Segment withNumber(String before, String number, String after, int colour) {
            return new Segment(before + number + after, colour, before.length(), before.length() + number.length());
        }

        /**
         * The text as it is drawn and measured. Without bold print exactly {@link #text}; with bold print there is "§l" before the number and "§r"
         * after it (the reset restores the colour of the piece, because that comes from drawing, not from the text).
         */
        String shown(boolean bold) {
            if (!bold || boldFrom < 0 || boldTo <= boldFrom || boldTo > text.length()) return text;
            String head = text.substring(0, boldFrom) + "§l" + text.substring(boldFrom, boldTo);
            return boldTo == text.length() ? head : head + "§r" + text.substring(boldTo);
        }
    }

    /** Between two segments of a line */
    private static final String SEGMENT_SEPARATOR = " | ";
    private static final int SEPARATOR_COLOUR = 0xFFAAAAAA;

    private record Row(Kind kind, String label, String value,
                       int labelColour, int valueColour, int current, int max,
                       net.minecraft.world.item.ItemStack icon, String extra,
                       List<Segment> parts, float scale, boolean bold, Head head) {

        /** Without bold print */
        Row(Kind kind, String label, String value, int labelColour, int valueColour, int current, int max,
            net.minecraft.world.item.ItemStack icon, String extra, List<Segment> parts, float scale) {
            this(kind, label, value, labelColour, valueColour, current, max, icon, extra, parts, scale, false, null);
        }

        /** The same line with a bold value */
        Row withBold() {
            return new Row(kind, label, value, labelColour, valueColour, current, max, icon, extra, parts, scale, true, head);
        }

        /** Without segments */
        Row(Kind kind, String label, String value, int labelColour, int valueColour, int current, int max,
            net.minecraft.world.item.ItemStack icon, String extra) {
            this(kind, label, value, labelColour, valueColour, current, max, icon, extra, List.of(), 1.0f);
        }

        /** Without a second column */
        Row(Kind kind, String label, String value, int labelColour, int valueColour, int current, int max,
            net.minecraft.world.item.ItemStack icon) {
            this(kind, label, value, labelColour, valueColour, current, max, icon, "");
        }

        /** All lines except the image line do without an item */
        Row(Kind kind, String label, String value, int labelColour, int valueColour, int current, int max) {
            this(kind, label, value, labelColour, valueColour, current, max,
                 net.minecraft.world.item.ItemStack.EMPTY);
        }
    }

    /** Edge length of the item image; it is taller than an ordinary line */
    private static final int ICON_SIZE = 16;

    /**
     * How large the image is drawn, relative to the sixteen pixels.
     *
     * It is here because the height and width of the panel depend on it - whoever just makes
     * the image larger should not get a cut-off panel.
     */
    private float iconScale = 1.0f;

    public HudPanel iconScale(float scale) {
        this.iconScale = Math.max(0.25f, Math.min(4.0f, scale));
        measuredWidth = -1;   // the width has to be measured again
        return this;
    }

    private int iconSize() {
        return Math.max(4, Math.round(ICON_SIZE * iconScale));
    }

    private final List<Row> rows = new ArrayList<>();

    /**
     * Whether the marked values are bold ("Bold numbers"): read once at construction, not in every frame. A panel is rebuilt often (at most
     * a quarter of a second old, see SafariHud), so a change of the switch applies immediately afterwards - and a single panel is consistent
     * in itself: it measures and draws with the same state.
     */
    private final boolean boldNumbers;

    public HudPanel() {
        this(HudNumbers.bold());
    }

    /** With a fixed state of the switch - for the test, which is not supposed to touch any configuration */
    HudPanel(boolean boldNumbers) {
        this.boldNumbers = boldNumbers;
    }

    /**
     * The texts of the values as they are measured and drawn: the stored values, for marked lines with bold print switched on with
     * "§l" (see {@link #measure}). Filled while measuring, only read after that - no new text is created while drawing.
     */
    private String[] shownValue = null;
    /** The second cell of the table lines, as it is drawn */
    private String[] shownExtra = null;
    /** The pieces of the segment lines, as they are drawn (one array per line, null for other lines) */
    private String[][] shownParts = null;
    /** The same pieces without colour codes for the outline ("Glowing text") */
    private String[][] shownPartsPlain = null;

    /**
     * Is there a line that starts flush under the text of an image line? Then the value of the image line also stands
     * on the left at this position instead of at the right edge - otherwise it would move to the right with a long line below it,
     * and the two would no longer be flush.
     */
    private boolean hasAligned = false;
    /** Is there an image line with text that flush lines can align to? */
    private boolean anchored = false;
    /** Where the text of the image line starts (the label), counted from the left edge of the content */
    private int labelX = 0;
    /**
     * Where the values start when the image line has a label AND a value ("Pet:" and the name): after the widest label. This way
     * "Pet:" and "Held Item:" stand one below the other, and the name of the pet and that of the item start in one column.
     */
    private int valueX = 0;
    /** Two columns (label, value) or one (text only, as with "image on the right")? */
    private boolean twoColumns = false;

    /**
     * Measured once, then kept.
     *
     * Font widths are expensive - Minecraft splits the string for that and looks up
     * every glyph. Drawing happens in every frame, but the lines do not change
     * in the process: a panel is built and after that only displayed.
     */
    private int measuredWidth = -1;
    private int[] valueWidths = null;
    /** Width of the two columns of the table lines */
    private int firstColumn = 0;
    private int secondColumn = 0;
    /**
     * A cell can consist of number and share, separated by this character: then
     * the numbers stand right-aligned below each other in all lines and so do the shares, instead of
     * every cell sticking to the right edge as a whole.
     */
    public static final char CELL_SPLIT = '\u0001';
    private static final int CELL_GAP = 4;
    private int firstNumber = 0;
    private int firstShare = 0;
    private int secondNumber = 0;
    private int secondShare = 0;

    private static String numberOf(String cell) {
        int i = cell.indexOf(CELL_SPLIT);
        return i < 0 ? cell : cell.substring(0, i);
    }

    private static String shareOf(String cell) {
        int i = cell.indexOf(CELL_SPLIT);
        return i < 0 ? "" : cell.substring(i + 1);
    }

    private static String joined(String cell) {
        return numberOf(cell) + (shareOf(cell).isEmpty() ? "" : " " + shareOf(cell));
    }

    /** Where a cell draws its number and its share - right-aligned in the number and share columns */
    private void drawCell(GuiGraphicsExtractor graphics, Font font, String cell, int right,
                          int numberWidth, int shareWidth, int y, int colour) {
        if (cell.isEmpty()) return;
        // Splitting, width and colour codes only once per cell (TextCache): drawing runs in every frame
        String[] teile = TextCache.zelle(cell, CELL_SPLIT);
        if (teile == null) {
            text(graphics, font, cell, TextCache.ohneFarben(cell), right - TextCache.breite(font, cell), y, colour);
            return;
        }
        String number = teile[0];
        String share = teile[1];
        text(graphics, font, share, TextCache.ohneFarben(share), right - TextCache.breite(font, share), y, colour);
        int numberRight = right - (shareWidth > 0 ? shareWidth + CELL_GAP : 0);
        text(graphics, font, number, TextCache.ohneFarben(number), numberRight - TextCache.breite(font, number), y, colour);
    }
    /** The same lines without colour codes - the outline should be a single dark colour */
    private String[] labelOutline = null;
    private String[] valueOutline = null;

    public HudPanel title(String text, int colour) {
        rows.add(new Row(Kind.TITLE, text, "", colour, colour, 0, 0));
        return this;
    }

    public HudPanel line(String text, int colour) {
        rows.add(new Row(Kind.TEXT, text, "", colour, colour, 0, 0));
        return this;
    }

    /**
     * A text line with a head in front of it (eight points, then two of spacing). The space stays free even without a head ({@code head} is null), so that the names
     * stand below each other. The line stays as tall as a text line.
     */
    public HudPanel head(Head head, String text, int colour) {
        rows.add(new Row(Kind.HEAD, text, "", colour, colour, 0, 0, net.minecraft.world.item.ItemStack.EMPTY, "", List.of(), 1.0f, false, head));
        return this;
    }

    /** The head of this line - null for a line without a head and outside the lines (for the test) */
    Head headAt(int row) {
        return row < 0 || row >= rows.size() ? null : rows.get(row).head();
    }

    public HudPanel pair(String label, String value, int labelColour, int valueColour) {
        rows.add(new Row(Kind.PAIR, label, value, labelColour, valueColour, 0, 0));
        return this;
    }

    /**
     * A line with two columns on the right: name, then two number columns that stand flush
     * below each other in all table lines. For counters like "6  0,23%   2  50%".
     */
    public HudPanel table(String label, String first, String second, int labelColour, int valueColour) {
        rows.add(new Row(Kind.TABLE, label, first, labelColour, valueColour, 0, 0,
                net.minecraft.world.item.ItemStack.EMPTY, second));
        return this;
    }

    /**
     * A line made of several pieces side by side, each in its colour, with " | " in between -
     * like the total line of other trackers. `scale` makes it smaller (or larger) than the rest;
     * the line keeps the height of an ordinary one in the process, so that clicks on the heading
     * still hit the right line.
     */
    public HudPanel segments(float scale, List<Segment> parts) {
        rows.add(new Row(Kind.SEGMENTS, "", "", 0, 0, 0, 0,
                net.minecraft.world.item.ItemStack.EMPTY, "", List.copyOf(parts),
                Math.max(0.4f, Math.min(2.0f, scale))));
        return this;
    }

    public HudPanel bar(String label, int current, int max, int labelColour, int barColour) {
        rows.add(new Row(Kind.BAR, label, current + "/" + max, labelColour, barColour, current, max));
        return this;
    }

    /**
     * A line with the image of the item on the left and text next to it.
     *
     * The image is sixteen pixels high and therefore taller than an ordinary line -
     * {@link #height()} takes that into account, otherwise the panel would cut it off at the bottom.
     */
    public HudPanel icon(net.minecraft.world.item.ItemStack stack, String label, String value,
                         int labelColour, int valueColour) {
        rows.add(new Row(Kind.ICON, label, value, labelColour, valueColour, 0, 0,
                 stack == null ? net.minecraft.world.item.ItemStack.EMPTY : stack));
        return this;
    }

    /**
     * A line that starts flush with the text of the image line - this way the pet item stands exactly under the name of the
     * pet, not at the right edge (where a pair line puts its value) and not under the image. Label and
     * value stand one after the other, left-aligned. If there is no image line with text, it is an ordinary pair line.
     */
    public HudPanel aligned(String label, String value, int labelColour, int valueColour) {
        rows.add(new Row(Kind.ALIGNED, label, value, labelColour, valueColour, 0, 0));
        hasAligned = true;
        measuredWidth = -1;
        return this;
    }

    /**
     * A line with a smaller image, like the pet item under the pet: the image stands centred under the large image of the image line
     * above it, the text - if there is one - starts flush with the text of the image line (see {@link #aligned}).
     *
     * @param scale how large, relative to the image of the image line: 1.0 the same size, 0.75 a quarter smaller
     */
    public HudPanel subIcon(net.minecraft.world.item.ItemStack stack, float scale, String label, String value,
                            int labelColour, int valueColour) {
        rows.add(new Row(Kind.SUBICON, label, value, labelColour, valueColour, 0, 0,
                stack == null ? net.minecraft.world.item.ItemStack.EMPTY : stack, "", List.of(),
                Math.max(0.25f, Math.min(1.0f, scale))));
        hasAligned = true;
        measuredWidth = -1;
        return this;
    }

    public HudPanel blank() {
        rows.add(new Row(Kind.BLANK, "", "", 0, 0, 0, 0));
        return this;
    }

    /**
     * Which kinds of line know a bold value: those with a value column (pair, flush line, image line, table). Heading and text have
     * none; the value of a bar is "x/y", not an amount; a segment line carries its bold numbers in the pieces ({@link Segment#withNumber}).
     */
    private static boolean boldable(Kind kind) {
        return switch (kind) {
            case PAIR, ALIGNED, ICON, SUBICON, TABLE -> true;
            case TITLE, TEXT, HEAD, BAR, BLANK, SEGMENTS -> false;
        };
    }

    /**
     * Makes the value of the most recently added line bold, provided "Bold numbers" is on. With this the caller says that there is an amount or a
     * quantity there (coins, item count) - times, names and shares stay plain. For a table line the numbers of both cells become bold,
     * not their share (after {@link #CELL_SPLIT}). For kinds of line without a value column nothing happens.
     */
    public HudPanel boldValue() {
        if (rows.isEmpty()) return this;
        int last = rows.size() - 1;
        Row row = rows.get(last);
        if (!boldable(row.kind())) return this;
        rows.set(last, row.withBold());
        measuredWidth = -1;   // the width has to be measured again
        return this;
    }

    /** How many lines the panel has - for clicks on a particular one */
    public int rowCount() {
        return rows.size();
    }

    public boolean isEmpty() {
        return rows.isEmpty();
    }

    public int width(Font font) {
        return contentWidth(font) + PADDING * 2;
    }

    public int height() {
        int sum = 0;
        for (Row row : rows) sum += rowHeight(row);
        return sum + PADDING * 2;
    }

    private int rowHeight(Row row) {
        if (row.kind() == Kind.SUBICON) return Math.max(subSize(row), LINE_HEIGHT);
        return row.kind() == Kind.ICON ? Math.max(iconSize(), LINE_HEIGHT) : LINE_HEIGHT;
    }

    /** Edge length of the smaller image: relative to the image of the image line */
    private int subSize(Row row) {
        return Math.max(4, Math.round(iconSize() * row.scale()));
    }

    private int contentWidth(Font font) {
        // The method reference is only created when there really is measuring - not in every frame
        if (measuredWidth < 0) measure(font::width);
        return measuredWidth;
    }

    /** Like {@link #width(Font)} (without the margin), but with an arbitrary width function - for the test, which has no font */
    int contentWidth(ToIntFunction<String> width) {
        measure(width);
        return measuredWidth;
    }

    /** The text of the value of a line, as it is measured and drawn; only after measuring */
    String shownValue(int row) {
        return shownValue[row];
    }

    /** The second cell of a table line, as it is drawn; only after measuring */
    String shownExtra(int row) {
        return shownExtra[row];
    }

    /** A piece of a segment line, as it is drawn; only after measuring */
    String shownPart(int row, int part) {
        return shownParts[row][part];
    }

    /**
     * A cell "number|share" with a bold number: only the part before {@link #CELL_SPLIT} becomes bold, the share stays. Without a separator the whole
     * cell is the number.
     */
    private static String boldCell(String cell) {
        int i = cell.indexOf(CELL_SPLIT);
        if (i < 0) return HudNumbers.bolden(cell);
        return HudNumbers.bolden(cell.substring(0, i)) + cell.substring(i);
    }

    /**
     * Measuring: fix the texts of the values (bold or not) and calculate all widths with them. Once per panel; after that there is only drawing.
     *
     * @param w the width of a text in points - in the game the font, in the test a function of its own
     */
    private void measure(ToIntFunction<String> w) {
        if (measuredWidth >= 0) return;

        valueWidths = new int[rows.size()];
        // First the texts as they are drawn: all widths below calculate with them, not with the stored value
        shownValue = new String[rows.size()];
        shownExtra = new String[rows.size()];
        shownParts = new String[rows.size()][];
        shownPartsPlain = new String[rows.size()][];
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            boolean bold = boldNumbers && row.bold();
            boolean table = row.kind() == Kind.TABLE;
            shownValue[i] = !bold ? row.value() : table ? boldCell(row.value()) : HudNumbers.bolden(row.value());
            shownExtra[i] = bold && table ? boldCell(row.extra()) : row.extra();
            if (row.kind() == Kind.SEGMENTS) {
                shownParts[i] = new String[row.parts().size()];
                shownPartsPlain[i] = new String[row.parts().size()];
                for (int p = 0; p < shownParts[i].length; p++) {
                    Segment part = row.parts().get(p);
                    String shown = part.shown(boldNumbers);
                    shownParts[i][p] = shown;
                    shownPartsPlain[i][p] = shown.equals(part.text()) ? TextCache.ohneFarben(shown) : outlineOfBold(shown);
                }
            }
        }
        anchored = false;
        twoColumns = false;
        labelX = 0;
        valueX = 0;
        if (hasAligned) {
            for (Row row : rows) {
                if (row.kind() != Kind.ICON || (row.label().isEmpty() && row.value().isEmpty())) continue;
                anchored = true;
                labelX = iconSize() + GUTTER;
                // If there is a value in the image line, it is the name - the label in front of it ("Pet:") precedes it. The
                // labels of the flush lines stand below it in the same column ("Held Item:" under "Pet:"), the values
                // start after the widest of them
                twoColumns = !row.value().isEmpty();
                int labelWidth = w.applyAsInt(row.label());
                for (Row other : rows) {
                    if (other.kind() == Kind.ALIGNED || other.kind() == Kind.SUBICON) {
                        labelWidth = Math.max(labelWidth, w.applyAsInt(other.label()));
                    }
                }
                valueX = labelX + (labelWidth > 0 ? labelWidth + GUTTER : GUTTER);
                break;
            }
        }
        labelOutline = new String[rows.size()];
        valueOutline = new String[rows.size()];
        int widest = 0;
        firstColumn = 0;
        secondColumn = 0;
        firstNumber = 0;
        firstShare = 0;
        secondNumber = 0;
        secondShare = 0;
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).kind() != Kind.TABLE) continue;
            // The cells as they are drawn: with a bold value the number is wider, and the columns follow that
            String first = shownValue[i];
            String second = shownExtra[i];
            firstNumber = Math.max(firstNumber, w.applyAsInt(numberOf(first)));
            firstShare = Math.max(firstShare, w.applyAsInt(shareOf(first)));
            secondNumber = Math.max(secondNumber, w.applyAsInt(numberOf(second)));
            secondShare = Math.max(secondShare, w.applyAsInt(shareOf(second)));
            // A cell without a share (a header line) may also be wider than both columns
            firstColumn = Math.max(firstColumn, w.applyAsInt(joined(first)));
            secondColumn = Math.max(secondColumn, w.applyAsInt(joined(second)));
        }
        firstColumn = Math.max(firstColumn, firstNumber + (firstShare > 0 ? CELL_GAP + firstShare : 0));
        secondColumn = Math.max(secondColumn, secondNumber + (secondShare > 0 ? CELL_GAP + secondShare : 0));
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            valueWidths[i] = row.value().isEmpty() ? 0 : w.applyAsInt(shownValue[i]);
            labelOutline[i] = stripColours(row.label());
            valueOutline[i] = stripColours(shownValue[i]);

            int width = switch (row.kind()) {
                case HEAD -> HEAD_SIZE + HEAD_GAP + w.applyAsInt(row.label());
                case TITLE, TEXT -> w.applyAsInt(row.label());
                case PAIR -> w.applyAsInt(row.label()) + GUTTER + valueWidths[i];
                case BAR -> w.applyAsInt(row.label()) + GUTTER + BAR_WIDTH + GUTTER + valueWidths[i];
                case BLANK -> 0;
                case TABLE -> w.applyAsInt(row.label()) + GUTTER + firstColumn
                              + (secondColumn == 0 ? 0 : GUTTER + secondColumn);
                case ICON -> anchored && twoColumns && valueWidths[i] > 0
                        ? valueX + valueWidths[i]
                        : iconSize() + GUTTER + w.applyAsInt(row.label())
                          + (valueWidths[i] == 0 ? 0 : GUTTER + valueWidths[i]);
                case SUBICON -> {
                    int text = alignedTextWidth(w, row, valueWidths[i]);
                    yield anchored ? text : subSize(row) + (text == 0 ? 0 : GUTTER + text);
                }
                case ALIGNED -> anchored ? alignedTextWidth(w, row, valueWidths[i])
                        : w.applyAsInt(row.label()) + GUTTER + valueWidths[i];
                case SEGMENTS -> (int) Math.ceil(segmentsWidth(w, shownParts[i]) * row.scale());
            };
            widest = Math.max(widest, width);
        }
        measuredWidth = widest;
    }

    /**
     * How far the text of a flush line reaches from the left edge of the content. Two columns: the label starts in the column of the
     * labels, the value in the column of the values; one column: both one after the other from the text of the image line.
     */
    private int alignedTextWidth(ToIntFunction<String> w, Row row, int valueWidth) {
        int labelWidth = w.applyAsInt(row.label());
        if (twoColumns) return valueWidth > 0 ? valueX + valueWidth : labelX + labelWidth;
        return labelX + labelWidth + (row.label().isEmpty() || valueWidth == 0 ? 0 : w.applyAsInt(" ")) + valueWidth;
    }

    /** The width of a segment line in its own dimensions, before shrinking: the pieces as they are drawn */
    private static int segmentsWidth(ToIntFunction<String> w, String[] parts) {
        int width = 0;
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) width += w.applyAsInt(SEGMENT_SEPARATOR);
            width += w.applyAsInt(parts[i]);
        }
        return width;
    }

    /**
     * Make opaque if the alpha byte is missing.
     *
     * 26.1 discards text with alpha 0 without replacement - 0xBBBBBB does not turn into grey
     * text, for instance, but into none at all. So that this does not happen again with every new
     * caller, it is caught here once, centrally.
     */
    private static int opaque(int colour) {
        return (colour >>> 24) == 0 ? 0xFF000000 | colour : colour;
    }

    /**
     * Apply opacity to a colour.
     *
     * Only meant for the background. The text stays fully opaque - made
     * transparent it could no longer be read over bright terrain, and reading it is
     * exactly what one wants.
     */
    private static int withAlpha(int colour, float alpha) {
        int base = opaque(colour);
        int a = Math.round(((base >>> 24) & 0xFF) * Math.clamp(alpha, 0f, 1f));
        return (a << 24) | (base & 0xFFFFFF);
    }

    /**
     * Take out colour codes.
     *
     * The outline is drawn with the same string as the text. If a colour code
     * stayed in it, the outline would be bright there instead of dark - the glow would turn into
     * fat lettering. Formatting codes (bold, italic) stay, because they change the
     * width and the outline would otherwise be shifted.
     */
    private static String stripColours(String text) {
        return TextCache.stripColours(text);
    }

    /**
     * Take out the colour codes (0-9, a-f), "§l" and "§r" stay. For the piece of a segment line with a bold number: there the "§r" ends the
     * bold print after the number; if it is dropped (as with {@link #stripColours}), the outline continues bold after the number and no longer
     * matches the text.
     */
    static String outlineOfBold(String text) {
        if (text == null || text.indexOf('§') < 0) return text == null ? "" : text;
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '§' && i + 1 < text.length()) {
                char code = Character.toLowerCase(text.charAt(i + 1));
                if ((code >= '0' && code <= '9') || (code >= 'a' && code <= 'f')) {
                    i++;
                    continue;
                }
            }
            out.append(c);
        }
        return out.toString();
    }

    /**
     * The dark outline for a text colour.
     *
     * The same colour strongly darkened, as Minecraft does it for glowing signs:
     * inside the bright core, around it its own dark shade. A black outline
     * for all would be flatter - this way every line keeps its colour.
     */
    private static int outlineOf(int colour) {
        int base = opaque(colour);
        int r = (int) (((base >> 16) & 0xFF) * 0.22f);
        int g = (int) (((base >> 8) & 0xFF) * 0.22f);
        int b = (int) ((base & 0xFF) * 0.22f);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /**
     * Draw a line - with glow or without.
     *
     * With glow the text stands four times offset (see {@link GlowOffsets}) in the dark shade
     * underneath and once brightly on top. Minecraft uses the same trick for signs with
     * glow ink (eight times there). The usual drop shadow is dropped in the process, because the
     * outline replaces it.
     */
    private static void text(GuiGraphicsExtractor graphics, Font font, String text, String plain,
                             int x, int y, int colour) {
        int fill = opaque(colour);
        if (text == null) return;
        // The drawing order of a line is built once per text (TextCache), not in every frame as the String overload does
        if (!ModConfig.INSTANCE.hud.glowingHudText) {
            graphics.text(font, TextCache.visualOrder(text), x, y, fill, true);
            return;
        }

        int outline = outlineOf(colour);
        if (plain != null) {
            net.minecraft.util.FormattedCharSequence dark = TextCache.visualOrder(plain);
            for (int[] offset : GlowOffsets.OFFSETS) {
                graphics.text(font, dark, x + offset[0], y + offset[1], outline, false);
            }
        }
        graphics.text(font, TextCache.visualOrder(text), x, y, fill, false);
    }

    /**
     * Which line is under the pointer? -1 if none.
     *
     * The calculation is done in the dimensions of the panel, which is why the scaling is
     * factored out - after all, the panel is drawn enlarged.
     */
    public int rowAt(Font font, int left, int top, float scale, double mouseX, double mouseY) {
        if (rows.isEmpty() || scale <= 0) return -1;

        double localX = (mouseX - left) / scale;
        double localY = (mouseY - top) / scale;
        if (localX < 0 || localX > width(font)) return -1;

        int index = (int) Math.floor((localY - PADDING) / LINE_HEIGHT);
        return index >= 0 && index < rows.size() ? index : -1;
    }

    public void render(GuiGraphicsExtractor graphics, Font font, int left, int top) {
        render(graphics, font, left, top, 1.0f);
    }

    public void render(GuiGraphicsExtractor graphics, Font font, int left, int top, float alpha) {
        if (rows.isEmpty()) return;

        int content = contentWidth(font);
        int right = left + content + PADDING * 2;
        graphics.fill(left, top, right, top + height(), withAlpha(BACKGROUND, alpha));
        graphics.fill(left, top, right, top + 1, withAlpha(TOP_EDGE, alpha));

        int x = left + PADDING;
        int y = top + PADDING;
        for (int i = 0; i < rows.size(); i++) {
            draw(graphics, font, rows.get(i), x, y, content, i, alpha);
            y += rowHeight(rows.get(i));
        }
    }

    private void draw(GuiGraphicsExtractor graphics, Font font, Row row, int x, int y,
                      int content, int index, float alpha) {
        int valueWidth = valueWidths[index];
        switch (row.kind()) {
            case BLANK -> {
            }
            case ICON -> {
                int size = iconSize();
                if (!row.icon().isEmpty()) {
                    if (iconScale == 1.0f) {
                        graphics.fakeItem(row.icon(), x, y);
                    } else {
                        // Item images only exist in one size - enlarging
                        // is done via the drawing surface, otherwise it would stay at sixteen
                        graphics.pose().pushMatrix();
                        graphics.pose().translate(x, y);
                        graphics.pose().scale(iconScale, iconScale);
                        graphics.fakeItem(row.icon(), 0, 0);
                        graphics.pose().popMatrix();
                    }
                }
                // The text sits centred relative to the image height, otherwise it would stick to the top edge
                int textY = y + (size - LINE_HEIGHT) / 2 + 1;
                int textX = x + size + GUTTER;
                text(graphics, font, row.label(), labelOutline[index], textX, textY, row.labelColour());
                if (!row.value().isEmpty()) {
                    // With a flush line below it the value starts on the left, in the column of the values
                    int wertX = anchored && twoColumns ? x + valueX : x + content - valueWidth;
                    text(graphics, font, shownValue[index], valueOutline[index], wertX, textY, row.valueColour());
                }
            }
            case SUBICON -> {
                int sub = subSize(row);
                int rowH = rowHeight(row);
                // Centred under the large image; on the left without an image line above
                int ix = x + (anchored ? Math.max(0, (iconSize() - sub) / 2) : 0);
                if (!row.icon().isEmpty()) {
                    graphics.pose().pushMatrix();
                    graphics.pose().translate(ix, y + (rowH - sub) / 2f);
                    graphics.pose().scale(sub / (float) ICON_SIZE, sub / (float) ICON_SIZE);
                    graphics.fakeItem(row.icon(), 0, 0);
                    graphics.pose().popMatrix();
                }
                int textY = y + (rowH - LINE_HEIGHT) / 2 + 1;
                int tx = anchored ? x + labelX : x + sub + GUTTER;
                if (!row.label().isEmpty()) {
                    text(graphics, font, row.label(), labelOutline[index], tx, textY, row.labelColour());
                }
                if (!row.value().isEmpty()) {
                    int vx = anchored && twoColumns ? x + valueX
                            : tx + (row.label().isEmpty() ? 0 : TextCache.breite(font, row.label()) + TextCache.breite(font, " "));
                    text(graphics, font, shownValue[index], valueOutline[index], vx, textY, row.valueColour());
                }
            }
            case ALIGNED -> {
                if (anchored) {
                    int ax = x + labelX;
                    text(graphics, font, row.label(), labelOutline[index], ax, y, row.labelColour());
                    if (!row.value().isEmpty()) {
                        int vx = twoColumns ? x + valueX
                                : ax + (row.label().isEmpty() ? 0 : TextCache.breite(font, row.label()) + TextCache.breite(font, " "));
                        text(graphics, font, shownValue[index], valueOutline[index], vx, y, row.valueColour());
                    }
                } else {
                    // No image to align to: like a pair line
                    text(graphics, font, row.label(), labelOutline[index], x, y, row.labelColour());
                    text(graphics, font, shownValue[index], valueOutline[index], x + content - valueWidth, y, row.valueColour());
                }
            }
            case HEAD -> {
                // The head stands in front of the name, without an image the space stays empty
                if (row.head() != null) row.head().draw(graphics, x, y, HEAD_SIZE);
                text(graphics, font, row.label(), labelOutline[index], x + HEAD_SIZE + HEAD_GAP, y, row.labelColour());
            }
            case TITLE, TEXT -> text(graphics, font, row.label(), labelOutline[index],
                    x, y, row.labelColour());
            case SEGMENTS -> {
                // Shrinking is done via the drawing surface, and the text then sits centred in the
                // line height - otherwise a smaller line would stick to the top edge
                float shift = (LINE_HEIGHT - font.lineHeight * row.scale()) / 2f;
                graphics.pose().pushMatrix();
                graphics.pose().translate(x, y + shift);
                graphics.pose().scale(row.scale(), row.scale());
                int cursor = 0;
                for (int i = 0; i < row.parts().size(); i++) {
                    if (i > 0) {
                        text(graphics, font, SEGMENT_SEPARATOR, SEGMENT_SEPARATOR, cursor, 0, SEPARATOR_COLOUR);
                        cursor += TextCache.breite(font, SEGMENT_SEPARATOR);
                    }
                    // The text as it was measured (with "§l" around the number if it is bold)
                    String shown = shownParts[index][i];
                    text(graphics, font, shown, shownPartsPlain[index][i], cursor, 0, row.parts().get(i).colour());
                    cursor += TextCache.breite(font, shown);
                }
                graphics.pose().popMatrix();
            }
            case TABLE -> {
                text(graphics, font, row.label(), labelOutline[index], x, y, row.labelColour());
                int secondRight = x + content;
                int firstRight = secondRight - (secondColumn == 0 ? 0 : secondColumn + GUTTER);
                drawCell(graphics, font, shownValue[index], firstRight, firstNumber, firstShare, y, row.valueColour());
                drawCell(graphics, font, shownExtra[index], secondRight, secondNumber, secondShare, y, row.valueColour());
            }
            case PAIR -> {
                text(graphics, font, row.label(), labelOutline[index], x, y, row.labelColour());
                int valueX = x + content - valueWidth;
                text(graphics, font, shownValue[index], valueOutline[index], valueX, y, row.valueColour());
            }
            case BAR -> {
                text(graphics, font, row.label(), labelOutline[index], x, y, row.labelColour());

                // The bar sits on the right, directly before the number - this way all bars stand
                // below each other at the same position, however long the label is
                int barLeft = x + content - valueWidth - GUTTER - BAR_WIDTH;
                int barY = y + 2;
                // The empty groove belongs to the background and becomes transparent with it,
                // the filled part is content and stays
                graphics.fill(barLeft, barY, barLeft + BAR_WIDTH, barY + 5, withAlpha(0xFF303030, alpha));
                if (row.max() > 0 && row.current() > 0) {
                    int filled = Math.max(1, BAR_WIDTH * Math.min(row.current(), row.max()) / row.max());
                    graphics.fill(barLeft, barY, barLeft + filled, barY + 5, opaque(row.valueColour()));
                }

                text(graphics, font, row.value(), valueOutline[index],
                        x + content - valueWidth, y, HudColours.WHITE);
            }
        }
    }
}
