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
 * Pet level: for every pet that is not yet at its maximum level, a small number with the level in the icon.
 *
 * <p>Request from the user (1.12., picture of the pet menu "(4/5) Pets"): "bei den Pets, die noch nicht max lvl sind, soll die Level-Zahl klein im Icon mit bei stehen; war bei SH oder
 * Skyblocker mit drin". Both have it: with SkyHanni it is the "Item Number" "Pet level" (shows the level as long as it is not the maximum level), with Skyblocker it is the
 * {@code PetLevelAdder} (number in the colour CREAM, no number at 100 and 200). Adopted is the rule, not the code.
 *
 * <p>The level is in the pet's name, the way the game writes it: "[Lvl 87] Enderman", for a favourite with a star in front ("★ [Lvl 100] Ammonite ✦"), for a pet at
 * maximum level with a symbol after the number. The same name is read as in the mod's pet menu reader ({@code PetState}). The number is at the bottom right of the slot, smaller than
 * the count of a stack, and in every window with slots (pet menu, inventory, auction house ...), in the colour CREAM as with Skyblocker.
 *
 * <p><b>When does a pet count as finished?</b> Below one hundred none is finished: Every pet goes up to at least 100. From one hundred on, the pet's maximum level decides, and that is in
 * the mod's tables ({@link PetLevels}, from the NotEnoughUpdates repository): 100 for most, 200 for Golden, Jade and Rose Dragon. So a Golden Dragon at 100 is not
 * finished and gets its number; an Ender Dragon at 100 is. Skyblocker has a fixed rule in the code for this ("Dragon" in the name, but not "Ender Dragon"); here there is no
 * list of names in the code, so that a fourth pet with 200 is not wrong. If the tables are not loaded yet, a pet from 100 on gets no number for now - better none than a
 * wrong one - and it appears as soon as the tables are there.
 *
 * <p><b>"Choose Pet" (since 2.9.3):</b> In the window "(4/5) Choose Pet" - there you choose a pet, for example for EXP Share or an Autopet rule - the heads are not
 * real pets: They do not carry the ID "PET" with pet details, and the name alone does not always give the level. Skyblocker has its own reader for this
 * ({@code ChoosePetLevelAdder}): There the level is in the description ("Equip: [Lvl 87] Enderman"), otherwise in the name; for an exception rule ("Except if:") the line
 * "Equip:" stands for another pet, then there is no number. That is adopted too: Only there is the description read, only in slots 9 to 44, and no
 * SkyBlock ID has to be on the head. The number is in the same place as usual.
 *
 * <p>Own feature, not one of the 26.3 migration ({@link FeatureGate#petLevel()}), off by default. It is drawn in every frame per slot, calculated only when a different
 * item is there than last time: per slot the item (by identity) and its result are remembered. Without a head in the slot the call costs one query of the item.
 */
public final class PetLevelNumbers {

    /** No window including inventory has more slots; whatever lies beyond that gets no number */
    private static final int MAX_SLOTS = 256;
    /** The highest level that gets a number; the texts for it are ready-made (the highest level of a pet is 200) */
    static final int MAX_TEXT = 999;
    /** Below this level no pet is finished - each goes up to at least one hundred; the table does not have to be asked */
    static final int ALWAYS_BELOW = 100;
    /** "Cannot be said yet": the tables are not there, it is asked again in the next frame */
    static final int UNKNOWN = -1;
    /** Smaller than the count of a stack (font height 8), so that it covers hardly anything of the image - the same position and size as with Book level */
    private static final float SCALE = 0.75f;
    /** The right edge of the number: as with the count of a stack, one point beyond the 16 field */
    private static final float RIGHT_EDGE = 17.0f;
    /** The top edge of the number in the field; at the bottom it is flush with the field */
    private static final float TOP = 10.5f;
    /** The colour of the number: CREAM from Skyblocker's {@code SlotText} (with full opacity) */
    private static final int CREAM = 0xFFFFDDC1;

    /**
     * The name of a pet: "[Lvl 87] Enderman". In front of it there may be a symbol or two (the star of a favourite), after the number something more up to the bracket ("[Lvl 100✦]" for
     * a pet at maximum level) - the same tolerance as in the pet menu reader. After the bracket the pet's name must follow. The number has up to four digits and ends before a
     * further digit: "[Lvl 12345]" is not a level (without this it would mean 1234 with the "symbol" 5).
     */
    private static final Pattern NAME = Pattern.compile("^(?:\\W{1,3}\\s*)?\\[Lvl (?<lvl>\\d{1,4})(?!\\d)[^\\]]*\\]\\s*(?<pet>\\S.*)$");

    /** The window in which you choose a pet: "Choose Pet", or "(4/5) Choose Pet" with several pages */
    private static final Pattern CHOOSE_TITLE = Pattern.compile("^(?:\\(\\d+/\\d+\\) )?Choose Pet$");
    /** The line of the description that names the pet: "Equip: [Lvl 87] Enderman" (for a favourite with a star in front) */
    private static final Pattern EQUIP_LINE = Pattern.compile("^Equip:\\s*(?<pet>.+)$");
    /** The line that gives away an exception rule - the line "Equip:" then names another pet */
    private static final String EXCEPT_LINE = "Except if:";
    /** The slots of "Choose Pet" that hold pets (the rows between the border and the button bar) */
    private static final int CHOOSE_FIRST = 9;
    private static final int CHOOSE_LAST = 44;

    /** The ready-made texts "1" to "999", so that no text is created while drawing */
    private static final String[] TEXT = buildText();

    private static final ItemStack[] stackAt = new ItemStack[MAX_SLOTS];
    private static final int[] levelAt = new int[MAX_SLOTS];
    private static final String[] typeAt = new String[MAX_SLOTS];
    private static final String[] rarityAt = new String[MAX_SLOTS];
    /** What is drawn: the level, 0 (no number) or {@link #UNKNOWN} */
    private static final int[] shownAt = new int[MAX_SLOTS];

    /** The window for which {@link #choosePet} applies; on change everything remembered is discarded */
    private static Screen lastScreen;
    private static boolean choosePet;
    /** Whether a head without a level has already been written to the log for this window (one is enough) */
    private static boolean loggedUnread;

    private PetLevelNumbers() {
    }

    private static String[] buildText() {
        String[] out = new String[MAX_TEXT + 1];
        for (int i = 0; i <= MAX_TEXT; i++) out[i] = Integer.toString(i);
        return out;
    }

    // ------------------------------------------------------------------ pure

    /** The level from the name of a pet ("[Lvl 87] Enderman" -> 87), or 0 - for every name that is not a pet, and for level 0 */
    static int levelOfName(String name) {
        if (name == null) return 0;
        Matcher matcher = NAME.matcher(name.trim());
        if (!matcher.matches()) return 0;
        return Integer.parseInt(matcher.group("lvl"));
    }

    /** The pet's name without the level ("[Lvl 100✦] Golden Dragon ✦" -> "Golden Dragon ✦"), or "" */
    static String petNameOf(String name) {
        if (name == null) return "";
        Matcher matcher = NAME.matcher(name.trim());
        return matcher.matches() ? matcher.group("pet") : "";
    }

    /** The pet's kind from the ID ("GOLDEN_DRAGON;4" -> "GOLDEN_DRAGON"), or null if the ID names no kind (null, "PET") */
    static String typeOfId(String id) {
        if (id == null) return null;
        int semicolon = id.indexOf(';');
        return semicolon > 0 ? id.substring(0, semicolon) : null;
    }

    /** The rarity from the ID ("GOLDEN_DRAGON;4" -> "LEGENDARY"); without one in the ID "COMMON" - it is irrelevant for the maximum level */
    static String rarityOfId(String id) {
        if (id == null) return "COMMON";
        int semicolon = id.indexOf(';');
        if (semicolon < 0 || semicolon + 1 >= id.length()) return "COMMON";
        char tier = id.charAt(semicolon + 1);
        return tier >= '0' && tier <= '5' ? PetMaxAlert.rarityName(tier - '0') : "COMMON";
    }

    /**
     * Which number does a pet at this level get?
     *
     * @param level    the level from the name
     * @param maxLevel the pet's maximum level from the tables, or 0 as long as they are not there
     * @return the level, if it is shown as a number; 0 for no number (finished, or no level); {@link #UNKNOWN}, if only the table can say whether the pet is finished
     */
    static int shownLevel(int level, int maxLevel) {
        if (level < 1 || level > MAX_TEXT) return 0;
        if (level < ALWAYS_BELOW) return level;
        if (maxLevel <= 0) return UNKNOWN;
        return level < maxLevel ? level : 0;
    }

    /** Whether the title of a window is that of "Choose Pet" ("(4/5) Choose Pet"); colour codes are already removed */
    static boolean isChoosePetTitle(String title) {
        return title != null && CHOOSE_TITLE.matcher(title.trim()).matches();
    }

    /**
     * The text from which level and name of the pet are read in the "Choose Pet" window ("[Lvl 87] Enderman"), or null if there is no level there. As with Skyblocker: For an
     * exception rule ("Except if:" in the description) there is nothing, because the line "Equip:" names another pet there; otherwise the line "Equip:" applies, and if it is missing (or names
     * no level), the name of the head.
     *
     * @param name the name line of the head, without colour codes
     * @param lore the description, line by line and without colour codes (may be empty)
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

    /** The text for a level ("87"), or null outside of 1 to {@link #MAX_TEXT} */
    static String textOf(int level) {
        return level >= 1 && level <= MAX_TEXT ? TEXT[level] : null;
    }

    // ------------------------------------------------------------------ reading

    /** The maximum level from the tables, or 0 as long as they are not there (or the kind is missing, or the table cannot be read) */
    private static int maxLevelOf(String type, String rarity) {
        if (type == null || type.isEmpty()) return 0;
        try {
            PetLevels.Table table = PetLevels.tableFor(type, rarity);
            return table == null ? 0 : table.maxLevel();
        } catch (RuntimeException e) {
            // A broken table must not cost a frame: then there is simply no number
            return 0;
        }
    }

    /** Whether the open window is "Choose Pet"; read once per window. When the window changes, everything remembered is discarded. */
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
     * Reads a new item in the slot: level, kind, and - below one hundred right away - the result. In "Choose Pet" (there in slots 9 to 44) the level is in the description
     * or in the name, and the head does not have to carry a SkyBlock ID; otherwise it is in the name, and it must be a SkyBlock item ("[Lvl 5] ..." on a foreign head is not a pet).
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
     * A head in "Choose Pet" from which no level could be read: one per window goes to the log (name and description), so that next time it is visible how the game
     * writes it - instead of guessing. Exception rules and heads without a description (buttons) are not reported.
     */
    private static void noteUnread(int index, String name, List<String> lore) {
        if (loggedUnread || lore.isEmpty() || lore.contains(EXCEPT_LINE)) return;
        loggedUnread = true;
        ShokiMod.LOGGER.info("[PetLevel] Choose Pet: no level read from slot {} \"{}\", lore {}", index, name, lore);
    }

    // ------------------------------------------------------------------ drawing

    /**
     * Called by the injection point after the item in the slot has been drawn ({@code SlotBackgroundMixin}): If there is a pet that is not finished yet, the number is at the bottom right of the
     * slot, above the item. Per slot the result is remembered for the item; it is read anew when a different item is there - and, as long as the tables are missing, for a
     * pet from one hundred on it is asked anew in every frame (a look into a table).
     */
    public static void onSlotDrawn(GuiGraphicsExtractor graphics, Slot slot) {
        if (!FeatureGate.petLevel()) return;
        ItemStack stack = slot.getItem();
        // Pets are heads - as with Skyblocker; everything else costs only this one query
        if (stack.isEmpty() || !stack.is(Items.PLAYER_HEAD)) return;
        int index = slot.index;
        if (index < 0 || index >= MAX_SLOTS || !GameState.Server.isSkyblock()) return;

        // The window is checked for every head (one query), so that nothing old stays when it changes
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
