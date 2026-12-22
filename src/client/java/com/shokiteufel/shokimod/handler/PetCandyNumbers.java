package com.shokiteufel.shokimod.handler;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.SkyBlockItems;
import com.shokiteufel.shokimod.util.TextCache;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pet candy: the Pet Candy used on a pet, as a small number in its icon.
 *
 * <p>Request from the user (22.12.): a candy display "als kleine Zahl beim Pet Icon", switchable, in the auction house, the pet menu and the trade window. A pet with
 * candy is worth less, and the game only says so far down in the description. The number is in every window with slots, like the pet level number
 * ({@link PetLevelNumbers}) - that one is at the bottom right, this one at the top left, so both fit.
 *
 * <p>The amount is in the pet's own data ({@code petInfo}, field {@code candyUsed}); where a head carries none, the line of the description counts
 * ("(5/10) Pet Candy Used"). A pet without candy gets no number.
 *
 * <p>Off by default. It is drawn in every frame per slot, read only when a different item is there than last time.
 */
public final class PetCandyNumbers {

    private static final int MAX_SLOTS = 256;
    /** No pet takes more than ten; the texts are ready-made a little beyond that */
    static final int MAX_TEXT = 99;
    private static final float SCALE = 0.75f;
    /** The left and top edge of the number in the field */
    private static final float LEFT = 0.0f;
    private static final float TOP = 0.0f;
    /** The red of the Pet Candy line in the description */
    private static final int COLOUR = 0xFFFF6B6B;

    private static final Pattern LORE_LINE = Pattern.compile("^\\((?<used>\\d{1,2})/\\d{1,2}\\) Pet Candy Used$");

    private static final String[] TEXT = buildText();
    private static final ItemStack[] stackAt = new ItemStack[MAX_SLOTS];
    private static final int[] candyAt = new int[MAX_SLOTS];
    /** The setting "Only tooltip candy" the remembered amounts were read with */
    private static boolean readOnlyTooltip;

    private PetCandyNumbers() {
    }

    private static String[] buildText() {
        String[] out = new String[MAX_TEXT + 1];
        for (int i = 0; i <= MAX_TEXT; i++) out[i] = Integer.toString(i);
        return out;
    }

    /** Pure: the candy from the text of {@code petInfo}, or -1 if the text is not that of a pet or names none */
    static int candyOfInfo(String petInfo) {
        if (petInfo == null || petInfo.isBlank()) return -1;
        try {
            JsonElement root = JsonParser.parseString(petInfo);
            if (!root.isJsonObject()) return -1;
            JsonObject o = root.getAsJsonObject();
            if (!o.has("candyUsed")) return -1;
            int used = o.get("candyUsed").getAsInt();
            return used < 0 ? -1 : used;
        } catch (JsonSyntaxException | UnsupportedOperationException | IllegalStateException | NumberFormatException e) {
            return -1;
        }
    }

    /** Pure: the candy from the description ("(5/10) Pet Candy Used"), or -1 if no line says it */
    static int candyOfLore(List<String> lore) {
        if (lore == null) return -1;
        for (String line : lore) {
            Matcher m = LORE_LINE.matcher(line.trim());
            if (m.matches()) return Integer.parseInt(m.group("used"));
        }
        return -1;
    }

    /** The text for an amount ("5"), or null for none and beyond {@link #MAX_TEXT} */
    static String textOf(int candy) {
        return candy >= 1 && candy <= MAX_TEXT ? TEXT[candy] : null;
    }

    /** Pure: the number for a pet from its data and its description; with {@code onlyTooltip} the description alone decides */
    static int candyOf(String petInfo, List<String> lore, boolean onlyTooltip) {
        int used = onlyTooltip ? -1 : candyOfInfo(petInfo);
        return used >= 0 ? used : Math.max(0, candyOfLore(lore));
    }

    private static int read(ItemStack stack, boolean onlyTooltip) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        String info = data == null ? "" : data.copyTag().getStringOr("petInfo", "");
        return candyOf(info, SkyBlockItems.loreOf(stack), onlyTooltip);
    }

    /** Called after the item in the slot has been drawn ({@code SlotBackgroundMixin}) */
    public static void onSlotDrawn(GuiGraphicsExtractor graphics, Slot slot) {
        if (!FeatureGate.petCandy()) return;
        ItemStack stack = slot.getItem();
        // Pets are heads; everything else costs only this one query
        if (stack.isEmpty() || !stack.is(Items.PLAYER_HEAD)) return;
        int index = slot.index;
        if (index < 0 || index >= MAX_SLOTS || !GameState.Server.isSkyblock()) return;

        boolean onlyTooltip = ModConfig.INSTANCE.inventory.pets.petCandy.onlyTooltip;
        if (onlyTooltip != readOnlyTooltip) {
            readOnlyTooltip = onlyTooltip;
            java.util.Arrays.fill(stackAt, null);
        }
        if (stackAt[index] != stack) {
            stackAt[index] = stack;
            candyAt[index] = read(stack, onlyTooltip);
        }
        String text = textOf(candyAt[index]);
        if (text == null) return;

        Font font = Minecraft.getInstance().font;
        graphics.pose().pushMatrix();
        graphics.pose().translate(slot.x + LEFT, slot.y + TOP);
        graphics.pose().scale(SCALE, SCALE);
        graphics.text(font, text, 0, 0, COLOUR, true);
        graphics.pose().popMatrix();
    }
}
