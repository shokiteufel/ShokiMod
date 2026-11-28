package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.util.SkyBlockItems;
import com.shokiteufel.shokimod.util.TextCache;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Book level: bei jedem verzauberten Buch eine kleine Zahl mit der Stufe, in der Farbe der Seltenheit des Buches.
 *
 * <p>Wunsch des Users (28.11.): "bei Buechern soll bei dem Icon eine kleine Zahl stehen von der Stufe, die sie haben, in der Farbe der Rarity vom Buch; war vorher, glaube ich,
 * auch bei SkyHanni mit drin" - dort heisst es "Item Number". Die Zahl steht in der rechten unteren Ecke des Platzes, kleiner als die Menge eines Stapels, und in jedem Fenster mit
 * Plaetzen: Inventar, Kisten, Basar (auch die Liste einer Suche, "Bazaar > sunset"), Auktionshaus, Sack ...
 *
 * <p>Woher die Stufe kommt, der Reihe nach: (1) die Kennung des Buches - ein Buch mit genau einer Verzauberung traegt sie ({@code ENCHANTMENT_SHARPNESS_5}, siehe {@link
 * SkyBlockItems#idOf}); (2) der Name des Stuecks, wenn er auf eine Stufe endet ("Sunset V" oder "Sunset 5"); (3) die erste Zeile der Beschreibung, wo bei einem Buch die
 * Verzauberung steht ("Sharpness VII"). Ein Buch mit mehreren Verzauberungen hat keine einzelne Stufe und bekommt keine Zahl. Die Farbe ist die des Namens, wie das Spiel sie
 * schreibt - die Seltenheit.
 *
 * <p>Eigene Funktion, keine der 26.3-Umstellung ({@link FeatureGate#bookLevel()}), von Haus aus aus. Gezeichnet wird in jedem Bild je Platz, gerechnet nur, wenn dort ein anderes
 * Stueck liegt als beim letzten Mal: je Platz wird das Stueck (nach Identitaet) und sein Ergebnis gemerkt. Ohne Buch im Platz kostet der Aufruf eine Abfrage des Gegenstands.
 */
public final class BookLevels {

    /** Mehr Plaetze hat kein Fenster samt Inventar; was darueber liegt, bekommt keine Zahl */
    private static final int MAX_SLOTS = 256;
    /** Die groesste Stufe, die eine Zahl bekommt; die Texte dazu stehen fertig da */
    static final int MAX_LEVEL = 99;
    /** Kleiner als die Menge eines Stapels (Schrifthoehe 8), damit sie kaum etwas vom Bild verdeckt */
    private static final float SCALE = 0.75f;
    /** Die rechte Kante der Zahl: wie bei der Menge eines Stapels einen Punkt ueber das 16er Feld hinaus */
    private static final float RIGHT_EDGE = 17.0f;
    /** Die obere Kante der Zahl im Feld; unten schliesst sie mit dem Feld ab */
    private static final float TOP = 10.5f;

    private static final Pattern ROMAN = Pattern.compile("^X{0,3}(IX|IV|V?I{0,3})$");
    private static final Pattern ARABIC = Pattern.compile("^\\d{1,2}$");

    /** Die fertigen Texte "1" bis "99", damit beim Zeichnen kein Text entsteht */
    private static final String[] TEXT = buildText();

    private static final ItemStack[] stackAt = new ItemStack[MAX_SLOTS];
    private static final int[] levelAt = new int[MAX_SLOTS];
    private static final int[] colourAt = new int[MAX_SLOTS];

    private BookLevels() {
    }

    private static String[] buildText() {
        String[] out = new String[MAX_LEVEL + 1];
        for (int i = 0; i <= MAX_LEVEL; i++) out[i] = Integer.toString(i);
        return out;
    }

    // ------------------------------------------------------------------ rein

    /**
     * Die Stufe aus der Kennung eines Buches ({@code ENCHANTMENT_SHARPNESS_5} -> 5, {@code ENCHANTMENT_ULTIMATE_WISE_5} -> 5), oder 0 - bei einer Kennung, die kein Buch ist,
     * ohne Zahl am Ende oder mit einer Stufe ueber {@link #MAX_LEVEL}.
     */
    static int levelOfId(String id) {
        if (id == null || !id.startsWith("ENCHANTMENT_")) return 0;
        int underscore = id.lastIndexOf('_');
        if (underscore < 0 || underscore + 1 >= id.length()) return 0;
        String tail = id.substring(underscore + 1);
        if (!ARABIC.matcher(tail).matches()) return 0;
        return Integer.parseInt(tail);
    }

    /** Die Stufe aus dem letzten Wort eines Namens: roemisch ("Sunset V" -> 5) oder arabisch ("Sunset 5" -> 5); sonst 0. Nur Grossbuchstaben zaehlen als roemisch */
    static int levelOfName(String name) {
        if (name == null) return 0;
        String trimmed = name.trim();
        int space = trimmed.lastIndexOf(' ');
        // Ein einziges Wort ist ein Name, keine Stufe ("V" allein sagt nichts)
        if (space < 0) return 0;
        String last = trimmed.substring(space + 1);
        if (ARABIC.matcher(last).matches()) {
            int value = Integer.parseInt(last);
            return value >= 1 ? value : 0;
        }
        return romanValue(last);
    }

    /** Der Wert einer roemischen Zahl bis 39 ("IV" -> 4, "XIX" -> 19), oder 0, wenn es keine ist (leer, Kleinbuchstaben, Unsinn wie "IIII") */
    static int romanValue(String token) {
        if (token == null || token.isEmpty() || !ROMAN.matcher(token).matches()) return 0;
        int total = 0;
        for (int i = 0; i < token.length(); i++) {
            int value = symbol(token.charAt(i));
            int next = i + 1 < token.length() ? symbol(token.charAt(i + 1)) : 0;
            total += value < next ? -value : value;
        }
        return total;
    }

    private static int symbol(char c) {
        return switch (c) {
            case 'I' -> 1;
            case 'V' -> 5;
            case 'X' -> 10;
            default -> 0;
        };
    }

    /**
     * Rein: Die Stufe eines Buches - erst aus der Kennung, dann aus dem Namen, dann aus der ersten Zeile der Beschreibung; 0, wenn keine etwas sagt.
     *
     * @param id        die SkyBlock-Kennung des Stuecks, oder null
     * @param hoverName der Name des Stuecks ohne Farbcodes ("Enchanted Book" sagt nichts, dann zaehlt die Beschreibung)
     * @param firstLine die erste Zeile der Beschreibung, die etwas sagt (ohne den Hinweis "Combinable in Anvil"), oder null; wird nur gefragt, wenn Kennung und Name nichts
     *                  gesagt haben - die Beschreibung zu lesen kostet mehr. Bei einem Buch mit mehreren Verzauberungen (Kennung {@code ENCHANTED_BOOK}) wird sie gar nicht
     *                  gefragt: Es hat keine einzelne Stufe, und die erste Zeile waere nur eine von mehreren.
     */
    static int levelOf(String id, String hoverName, Supplier<String> firstLine) {
        int level = levelOfId(id);
        if (level > 0) return level;
        level = levelOfName(hoverName);
        if (level > 0) return level;
        if ("ENCHANTED_BOOK".equals(id)) return 0;
        return levelOfName(firstLine.get());
    }

    /** Der Text zu einer Stufe ("5"), oder null ausserhalb von 1 bis {@link #MAX_LEVEL} */
    static String textOf(int level) {
        return level >= 1 && level <= MAX_LEVEL ? TEXT[level] : null;
    }

    // ------------------------------------------------------------------ Lesen

    /** Das Ergebnis fuer ein Stueck: Stufe (0: keine) und Farbe des Namens (ARGB, 0: keine) */
    private record Read(int level, int colour) {
    }

    private static Read read(ItemStack stack) {
        String id = SkyBlockItems.idOf(stack);
        String hover = BazaarHelpers.clean(stack.getHoverName().getString());
        int level = levelOf(id, hover, () -> TrashBooks.nameFromLore(SkyBlockItems.loreOf(stack)));
        return new Read(level, level > 0 ? SkyBlockItems.nameColour(stack) : 0);
    }

    // ------------------------------------------------------------------ Zeichnen

    /**
     * Vom Einsprung gerufen, nachdem das Stueck im Platz gezeichnet ist ({@code SlotBackgroundMixin}): Liegt dort ein verzaubertes Buch mit einer Stufe, steht die Zahl unten
     * rechts im Platz, ueber dem Stueck. Je Platz wird das Ergebnis zum Stueck gemerkt; es wird neu gelesen, wenn dort ein anderes Stueck liegt.
     */
    public static void onSlotDrawn(GuiGraphicsExtractor graphics, Slot slot) {
        if (!FeatureGate.bookLevel()) return;
        ItemStack stack = slot.getItem();
        if (stack.isEmpty() || !stack.is(Items.ENCHANTED_BOOK)) return;
        int index = slot.index;
        if (index < 0 || index >= MAX_SLOTS || !GameState.Server.isSkyblock()) return;

        if (stackAt[index] != stack) {
            Read read = read(stack);
            stackAt[index] = stack;
            levelAt[index] = read.level();
            colourAt[index] = read.colour();
        }
        String text = textOf(levelAt[index]);
        if (text == null) return;

        Font font = Minecraft.getInstance().font;
        int colour = colourAt[index] != 0 ? colourAt[index] : 0xFFFFFFFF;
        graphics.pose().pushMatrix();
        graphics.pose().translate(slot.x + RIGHT_EDGE - TextCache.breite(font, text) * SCALE, slot.y + TOP);
        graphics.pose().scale(SCALE, SCALE);
        graphics.text(font, text, 0, 0, colour, true);
        graphics.pose().popMatrix();
    }
}
