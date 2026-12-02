package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.util.PetLevels;
import com.shokiteufel.shokimod.util.SkyBlockItems;
import com.shokiteufel.shokimod.util.TextCache;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pet level: bei jedem Pet, das noch nicht auf seiner Hoechststufe ist, eine kleine Zahl mit der Stufe im Icon.
 *
 * <p>Wunsch des Users (1.12., Bild des Pet-Menues "(4/5) Pets"): "bei den Pets, die noch nicht max lvl sind, soll die Level-Zahl klein im Icon mit bei stehen; war bei SH oder
 * Skyblocker mit drin". Beide haben es: bei SkyHanni ist es der "Item Number" "Pet level" (zeigt die Stufe, solange sie nicht die Hoechststufe ist), bei Skyblocker der
 * {@code PetLevelAdder} (Zahl in der Farbe CREAM, keine Zahl bei 100 und 200). Uebernommen ist die Regel, nicht der Code.
 *
 * <p>Die Stufe steht im Namen des Pets, so wie das Spiel ihn schreibt: "[Lvl 87] Enderman", bei einem Favoriten mit Stern davor ("★ [Lvl 100] Ammonite ✦"), bei einem Pet auf
 * Hoechststufe mit einem Zeichen hinter der Zahl. Gelesen wird derselbe Name wie im Pet-Menue-Leser der Mod ({@code PetState}). Die Zahl steht unten rechts im Platz, kleiner als
 * die Menge eines Stapels, und in jedem Fenster mit Plaetzen (Pet-Menue, Inventar, Auktionshaus ...), in der Farbe CREAM wie bei Skyblocker.
 *
 * <p><b>Wann zaehlt ein Pet als fertig?</b> Unter hundert ist keines fertig: Jedes Pet geht mindestens bis 100. Ab hundert entscheidet die Hoechststufe des Pets, und die steht in
 * den Tabellen der Mod ({@link PetLevels}, aus dem NotEnoughUpdates-Verzeichnis): bei den meisten 100, bei Golden, Jade und Rose Dragon 200. Ein Golden Dragon auf 100 ist also nicht
 * fertig und bekommt seine Zahl; ein Ender Dragon auf 100 schon. Skyblocker hat dafuer eine feste Regel im Code ("Dragon" im Namen, aber nicht "Ender Dragon"); hier steht keine
 * Liste von Namen im Code, damit ein viertes Pet mit 200 nicht falsch ist. Sind die Tabellen noch nicht geladen, bekommt ein Pet ab 100 vorerst keine Zahl - lieber keine als eine
 * falsche - und sie erscheint, sobald die Tabellen da sind.
 *
 * <p><b>"Choose Pet" (seit 2.9.3):</b> Im Fenster "(4/5) Choose Pet" - dort waehlt man ein Pet zum Beispiel fuer EXP Share oder eine Autopet-Regel - sind die Koepfe keine
 * echten Pets: Sie tragen nicht die Kennung "PET" mit Pet-Angaben, und der Name allein nennt die Stufe nicht immer. Skyblocker hat dafuer einen eigenen Leser
 * ({@code ChoosePetLevelAdder}): Dort steht die Stufe in der Beschreibung ("Equip: [Lvl 87] Enderman"), sonst im Namen; bei einer Ausnahme-Regel ("Except if:") steht die Zeile
 * "Equip:" fuer ein anderes Pet, dann gibt es keine Zahl. Uebernommen ist auch das: Nur dort wird die Beschreibung gelesen, nur in den Plaetzen 9 bis 44, und es muss keine
 * SkyBlock-Kennung am Kopf sein. Die Zahl steht an derselben Stelle wie sonst.
 *
 * <p>Eigene Funktion, keine der 26.3-Umstellung ({@link FeatureGate#petLevel()}), von Haus aus aus. Gezeichnet wird in jedem Bild je Platz, gerechnet nur, wenn dort ein anderes
 * Stueck liegt als beim letzten Mal: je Platz wird das Stueck (nach Identitaet) und sein Ergebnis gemerkt. Ohne Kopf im Platz kostet der Aufruf eine Abfrage des Gegenstands.
 */
public final class PetLevelNumbers {

    /** Mehr Plaetze hat kein Fenster samt Inventar; was darueber liegt, bekommt keine Zahl */
    private static final int MAX_SLOTS = 256;
    /** Die groesste Stufe, die eine Zahl bekommt; die Texte dazu stehen fertig da (die hoechste Stufe eines Pets ist 200) */
    static final int MAX_TEXT = 999;
    /** Unter dieser Stufe ist kein Pet fertig - jedes geht mindestens bis hundert; die Tabelle muss nicht gefragt werden */
    static final int ALWAYS_BELOW = 100;
    /** "Noch nicht zu sagen": die Tabellen sind nicht da, es wird im naechsten Bild neu gefragt */
    static final int UNKNOWN = -1;
    /** Kleiner als die Menge eines Stapels (Schrifthoehe 8), damit sie kaum etwas vom Bild verdeckt - dieselbe Lage und Groesse wie bei Book level */
    private static final float SCALE = 0.75f;
    /** Die rechte Kante der Zahl: wie bei der Menge eines Stapels einen Punkt ueber das 16er Feld hinaus */
    private static final float RIGHT_EDGE = 17.0f;
    /** Die obere Kante der Zahl im Feld; unten schliesst sie mit dem Feld ab */
    private static final float TOP = 10.5f;
    /** Die Farbe der Zahl: CREAM aus Skyblockers {@code SlotText} (mit voller Deckkraft) */
    private static final int CREAM = 0xFFFFDDC1;

    /**
     * Der Name eines Pets: "[Lvl 87] Enderman". Davor darf ein Zeichen oder zwei stehen (der Stern eines Favoriten), hinter der Zahl noch etwas bis zur Klammer ("[Lvl 100✦]" bei
     * einem Pet auf Hoechststufe) - dieselbe Toleranz wie im Pet-Menue-Leser. Hinter der Klammer muss der Name des Pets folgen. Die Zahl hat bis zu vier Stellen und endet vor einer
     * weiteren Ziffer: "[Lvl 12345]" ist keine Stufe (ohne das hiesse es 1234 mit dem "Zeichen" 5).
     */
    private static final Pattern NAME = Pattern.compile("^(?:\\W{1,3}\\s*)?\\[Lvl (?<lvl>\\d{1,4})(?!\\d)[^\\]]*\\]\\s*(?<pet>\\S.*)$");

    /** Das Fenster, in dem man ein Pet waehlt: "Choose Pet", oder "(4/5) Choose Pet" bei mehreren Seiten */
    private static final Pattern CHOOSE_TITLE = Pattern.compile("^(?:\\(\\d+/\\d+\\) )?Choose Pet$");
    /** Die Zeile der Beschreibung, die das Pet nennt: "Equip: [Lvl 87] Enderman" (bei einem Favoriten mit Stern davor) */
    private static final Pattern EQUIP_LINE = Pattern.compile("^Equip:\\s*(?<pet>.+)$");
    /** Die Zeile, die eine Ausnahme-Regel verraet - die Zeile "Equip:" nennt dann ein anderes Pet */
    private static final String EXCEPT_LINE = "Except if:";
    /** Die Plaetze von "Choose Pet", in denen Pets liegen (die Reihen zwischen Rand und Knopfleiste) */
    private static final int CHOOSE_FIRST = 9;
    private static final int CHOOSE_LAST = 44;

    /** Die fertigen Texte "1" bis "999", damit beim Zeichnen kein Text entsteht */
    private static final String[] TEXT = buildText();

    private static final ItemStack[] stackAt = new ItemStack[MAX_SLOTS];
    private static final int[] levelAt = new int[MAX_SLOTS];
    private static final String[] typeAt = new String[MAX_SLOTS];
    private static final String[] rarityAt = new String[MAX_SLOTS];
    /** Was gezeichnet wird: die Stufe, 0 (keine Zahl) oder {@link #UNKNOWN} */
    private static final int[] shownAt = new int[MAX_SLOTS];

    /** Das Fenster, fuer das {@link #choosePet} gilt; beim Wechsel wird alles Gemerkte verworfen */
    private static Screen lastScreen;
    private static boolean choosePet;
    /** Ob fuer dieses Fenster schon ein Kopf ohne Stufe ins Log geschrieben wurde (einer genuegt) */
    private static boolean loggedUnread;

    private PetLevelNumbers() {
    }

    private static String[] buildText() {
        String[] out = new String[MAX_TEXT + 1];
        for (int i = 0; i <= MAX_TEXT; i++) out[i] = Integer.toString(i);
        return out;
    }

    // ------------------------------------------------------------------ rein

    /** Die Stufe aus dem Namen eines Pets ("[Lvl 87] Enderman" -> 87), oder 0 - bei jedem Namen, der kein Pet ist, und bei Stufe 0 */
    static int levelOfName(String name) {
        if (name == null) return 0;
        Matcher matcher = NAME.matcher(name.trim());
        if (!matcher.matches()) return 0;
        return Integer.parseInt(matcher.group("lvl"));
    }

    /** Der Name des Pets ohne die Stufe ("[Lvl 100✦] Golden Dragon ✦" -> "Golden Dragon ✦"), oder "" */
    static String petNameOf(String name) {
        if (name == null) return "";
        Matcher matcher = NAME.matcher(name.trim());
        return matcher.matches() ? matcher.group("pet") : "";
    }

    /** Die Art des Pets aus der Kennung ("GOLDEN_DRAGON;4" -> "GOLDEN_DRAGON"), oder null, wenn die Kennung keine Art nennt (null, "PET") */
    static String typeOfId(String id) {
        if (id == null) return null;
        int semicolon = id.indexOf(';');
        return semicolon > 0 ? id.substring(0, semicolon) : null;
    }

    /** Die Seltenheit aus der Kennung ("GOLDEN_DRAGON;4" -> "LEGENDARY"); ohne eine in der Kennung "COMMON" - fuer die Hoechststufe ist sie ohne Belang */
    static String rarityOfId(String id) {
        if (id == null) return "COMMON";
        int semicolon = id.indexOf(';');
        if (semicolon < 0 || semicolon + 1 >= id.length()) return "COMMON";
        char tier = id.charAt(semicolon + 1);
        return tier >= '0' && tier <= '5' ? PetMaxAlert.rarityName(tier - '0') : "COMMON";
    }

    /**
     * Welche Zahl bekommt ein Pet auf dieser Stufe?
     *
     * @param level    die Stufe aus dem Namen
     * @param maxLevel die Hoechststufe des Pets aus den Tabellen, oder 0, solange sie nicht da sind
     * @return die Stufe, wenn sie als Zahl dasteht; 0 bei keiner Zahl (fertig, oder keine Stufe); {@link #UNKNOWN}, wenn erst die Tabelle sagen kann, ob das Pet fertig ist
     */
    static int shownLevel(int level, int maxLevel) {
        if (level < 1 || level > MAX_TEXT) return 0;
        if (level < ALWAYS_BELOW) return level;
        if (maxLevel <= 0) return UNKNOWN;
        return level < maxLevel ? level : 0;
    }

    /** Ob der Titel eines Fensters der von "Choose Pet" ist ("(4/5) Choose Pet"); Farbcodes sind schon entfernt */
    static boolean isChoosePetTitle(String title) {
        return title != null && CHOOSE_TITLE.matcher(title.trim()).matches();
    }

    /**
     * Der Text, aus dem im Fenster "Choose Pet" Stufe und Name des Pets gelesen werden ("[Lvl 87] Enderman"), oder null, wenn dort keine Stufe steht. Wie bei Skyblocker: Bei einer
     * Ausnahme-Regel ("Except if:" in der Beschreibung) gibt es nichts, denn die Zeile "Equip:" nennt dort ein anderes Pet; sonst gilt die Zeile "Equip:", und fehlt sie (oder nennt sie
     * keine Stufe), der Name des Kopfes.
     *
     * @param name die Namenszeile des Kopfes, ohne Farbcodes
     * @param lore die Beschreibung, Zeile fuer Zeile und ohne Farbcodes (kann leer sein)
     */
    static String choosePetText(String name, List<String> lore) {
        if (lore != null) {
            for (String line : lore) {
                if (EXCEPT_LINE.equals(line.trim())) return null;
            }
            for (String line : lore) {
                Matcher matcher = EQUIP_LINE.matcher(line.trim());
                if (matcher.matches() && levelOfName(matcher.group("pet")) > 0) return matcher.group("pet").trim();
            }
        }
        return levelOfName(name) > 0 ? name : null;
    }

    /** Der Text zu einer Stufe ("87"), oder null ausserhalb von 1 bis {@link #MAX_TEXT} */
    static String textOf(int level) {
        return level >= 1 && level <= MAX_TEXT ? TEXT[level] : null;
    }

    // ------------------------------------------------------------------ Lesen

    /** Die Hoechststufe aus den Tabellen, oder 0, solange sie nicht da sind (oder die Art fehlt, oder die Tabelle nicht zu lesen ist) */
    private static int maxLevelOf(String type, String rarity) {
        if (type == null || type.isEmpty()) return 0;
        try {
            PetLevels.Table table = PetLevels.tableFor(type, rarity);
            return table == null ? 0 : table.maxLevel();
        } catch (RuntimeException e) {
            // Eine kaputte Tabelle darf kein Bild kosten: dann steht eben keine Zahl da
            return 0;
        }
    }

    /** Ob das offene Fenster "Choose Pet" ist; je Fenster einmal gelesen. Beim Wechsel des Fensters wird alles Gemerkte verworfen. */
    private static boolean inChoosePet() {
        Screen screen = Minecraft.getInstance().gui.screen();
        if (screen != lastScreen) {
            lastScreen = screen;
            choosePet = screen instanceof AbstractContainerScreen<?> container && isChoosePetTitle(BazaarHelpers.clean(container.getTitle().getString()));
            loggedUnread = false;
            Arrays.fill(stackAt, null);
        }
        return choosePet;
    }

    /**
     * Liest ein neues Stueck im Platz: Stufe, Art, und - unter hundert sofort - das Ergebnis. In "Choose Pet" (dort in den Plaetzen 9 bis 44) steht die Stufe in der Beschreibung
     * oder im Namen, und der Kopf muss keine SkyBlock-Kennung tragen; sonst steht sie im Namen, und ein SkyBlock-Item muss es sein ("[Lvl 5] ..." auf einem fremden Kopf ist kein Pet).
     */
    private static void parse(ItemStack stack, int index, boolean inChoosePet) {
        stackAt[index] = stack;
        levelAt[index] = 0;
        typeAt[index] = null;
        rarityAt[index] = "COMMON";
        shownAt[index] = 0;

        String name = BazaarHelpers.clean(stack.getHoverName().getString());
        String id = SkyBlockItems.idOf(stack);
        String text = name;
        if (inChoosePet && index >= CHOOSE_FIRST && index <= CHOOSE_LAST) {
            List<String> lore = SkyBlockItems.loreOf(stack);
            text = choosePetText(name, lore);
            if (text == null) {
                noteUnread(index, name, lore);
                return;
            }
        } else if (id == null) {
            return;
        }
        int level = levelOfName(text);
        if (level < 1) return;

        levelAt[index] = level;
        if (level < ALWAYS_BELOW) {
            shownAt[index] = level;
            return;
        }
        String type = typeOfId(id);
        typeAt[index] = type != null ? type : PetLevels.idFor(petNameOf(text));
        rarityAt[index] = rarityOfId(id);
        shownAt[index] = UNKNOWN;
    }

    /**
     * Ein Kopf in "Choose Pet", aus dem keine Stufe zu lesen war: einer je Fenster kommt ins Log (Name und Beschreibung), damit beim naechsten Mal sichtbar ist, wie das Spiel
     * ihn schreibt - statt es zu raten. Ausnahme-Regeln und Koepfe ohne Beschreibung (Knoepfe) werden nicht gemeldet.
     */
    private static void noteUnread(int index, String name, List<String> lore) {
        if (loggedUnread || lore.isEmpty() || lore.contains(EXCEPT_LINE)) return;
        loggedUnread = true;
        ShokiMod.LOGGER.info("[PetLevel] Choose Pet: no level read from slot {} \"{}\", lore {}", index, name, lore);
    }

    // ------------------------------------------------------------------ Zeichnen

    /**
     * Vom Einsprung gerufen, nachdem das Stueck im Platz gezeichnet ist ({@code SlotBackgroundMixin}): Liegt dort ein Pet, das noch nicht fertig ist, steht die Zahl unten rechts im
     * Platz, ueber dem Stueck. Je Platz wird das Ergebnis zum Stueck gemerkt; es wird neu gelesen, wenn dort ein anderes Stueck liegt - und, solange die Tabellen fehlen, bei einem
     * Pet ab hundert in jedem Bild neu gefragt (ein Blick in eine Tabelle).
     */
    public static void onSlotDrawn(GuiGraphicsExtractor graphics, Slot slot) {
        if (!FeatureGate.petLevel()) return;
        ItemStack stack = slot.getItem();
        // Pets sind Koepfe - wie bei Skyblocker; alles andere kostet nur diese eine Abfrage
        if (stack.isEmpty() || !stack.is(Items.PLAYER_HEAD)) return;
        int index = slot.index;
        if (index < 0 || index >= MAX_SLOTS || !GameState.Server.isSkyblock()) return;

        // Das Fenster wird bei jedem Kopf geprueft (eine Abfrage), damit beim Wechsel nichts Altes stehen bleibt
        boolean choose = inChoosePet();
        if (stackAt[index] != stack) parse(stack, index, choose);
        if (shownAt[index] == UNKNOWN) shownAt[index] = shownLevel(levelAt[index], maxLevelOf(typeAt[index], rarityAt[index]));
        String text = textOf(shownAt[index]);
        if (text == null) return;

        Font font = Minecraft.getInstance().font;
        graphics.pose().pushMatrix();
        graphics.pose().translate(slot.x + RIGHT_EDGE - TextCache.breite(font, text) * SCALE, slot.y + TOP);
        graphics.pose().scale(SCALE, SCALE);
        graphics.text(font, text, 0, 0, CREAM, true);
        graphics.pose().popMatrix();
    }
}
