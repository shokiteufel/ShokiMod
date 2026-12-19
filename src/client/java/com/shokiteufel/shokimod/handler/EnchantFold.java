package com.shokiteufel.shokimod.handler;

import com.mojang.blaze3d.platform.InputConstants;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Inventory > Toggle Enchants: a tap on Left Shift while the pointer is over an item folds its enchantments into one line - the ultimate enchantment and behind it how many others
 * there are ("Flash 5 [+14]") - and the next tap unfolds them again. The state applies to every item and is kept.
 *
 * <p>The enchantments are found in the description as a paragraph: the first one whose first line consists only of "Name Level" pieces and in which at least one name belongs to an
 * enchantment the item's data lists. That covers both ways Hypixel writes them: several per line with commas, or one per line with its explanation below. How many there are
 * comes from the data, not from the text.
 *
 * <p>Shift is also the key for moving items with a click. So only a tap counts: Shift pressed and released without a mouse button in between.
 */
public final class EnchantFold {

    /** A piece of an enchantment line: a name and its level, as a number or in Roman numerals */
    private static final Pattern PIECE = Pattern.compile("^\\p{L}[\\p{L}'\u2019\u02BC` \\-]*? (?:\\d{1,3}|[IVXLCDM]+)$");
    private static final String ULTIMATE = "ultimate_";
    /** The pointer was not over an item for this long: a Shift that is held then is not a tap for this item */
    private static final long HOVER_GAP_MILLIS = 250L;

    private static final Tap TAP = new Tap();

    private EnchantFold() {
    }

    // ------------------------------------------------------------------ pure

    /** Where a piece stands in its line */
    record Piece(int line, int from, int to, String name) {
    }

    /** The paragraph of the enchantments ({@code from} inclusive, {@code to} exclusive) and where the ultimate one stands in it (null: none found) */
    record Found(int from, int to, Piece ultimate) {
    }

    /** Only the letters, in lower case: "Bobbin' Time" and "bobbin_time" are the same */
    static String normalize(String name) {
        StringBuilder out = new StringBuilder();
        for (char c : name.toLowerCase(Locale.ROOT).toCharArray()) if (Character.isLetter(c)) out.append(c);
        return out.toString();
    }

    /** The names an enchantment of the data may have in the description: "ultimate_wise" is written "Ultimate Wise", "ultimate_flash" only "Flash" */
    static Set<String> names(Iterable<String> ids, boolean ultimateOnly) {
        Set<String> out = new HashSet<>();
        for (String id : ids) {
            boolean ultimate = id.startsWith(ULTIMATE);
            if (ultimateOnly && !ultimate) continue;
            out.add(normalize(id));
            if (ultimate) out.add(normalize(id.substring(ULTIMATE.length())));
        }
        return out;
    }

    /** The pieces of a line, or an empty list if it is not made of "Name Level" pieces only */
    static List<Piece> pieces(String text, int line) {
        List<Piece> out = new ArrayList<>();
        if (text == null || text.isBlank() || text.indexOf(':') >= 0) return out;
        int at = 0;
        while (at < text.length()) {
            int comma = text.indexOf(',', at);
            int end = comma < 0 ? text.length() : comma;
            String raw = text.substring(at, end);
            String piece = raw.trim();
            if (!piece.isEmpty()) {
                if (!PIECE.matcher(piece).matches()) return List.of();
                int from = at + raw.indexOf(piece);
                out.add(new Piece(line, from, from + piece.length(), normalize(piece.substring(0, piece.lastIndexOf(' ')))));
            }
            at = end + 1;
        }
        return out;
    }

    /**
     * @param plain the lines of the description, without formatting (line 0 is the name)
     * @param ids   the enchantments of the item's data
     * @return the paragraph, or null if the description has none
     */
    static Found find(List<String> plain, Set<String> ids) {
        Set<String> known = names(ids, false);
        Set<String> ultimates = names(ids, true);
        int start = 1;
        while (start < plain.size()) {
            if (plain.get(start).isBlank()) {
                start++;
                continue;
            }
            int end = start;
            while (end < plain.size() && !plain.get(end).isBlank()) end++;
            List<Piece> all = new ArrayList<>();
            if (!pieces(plain.get(start), start).isEmpty()) {
                for (int i = start; i < end; i++) all.addAll(pieces(plain.get(i), i));
            }
            boolean ours = false;
            for (Piece piece : all) ours |= known.contains(piece.name());
            if (ours) {
                Piece ultimate = null;
                for (Piece piece : all) {
                    if (ultimate == null && ultimates.contains(piece.name())) ultimate = piece;
                }
                // The name in the description may differ from the one in the data; Hypixel writes the ultimate one first
                if (ultimate == null && !ultimates.isEmpty()) ultimate = all.get(0);
                return new Found(start, end, ultimate);
            }
            start = end;
        }
        return null;
    }

    /** A tap on a key: pressed and released without a mouse button in between, while the pointer stayed over items */
    static final class Tap {
        private boolean wasDown = false;
        private boolean armed = false;
        private long lastAt = 0L;

        /** @return whether the key has just been tapped */
        boolean update(boolean keyDown, boolean mouseDown, long now) {
            boolean fresh = now - lastAt > HOVER_GAP_MILLIS;
            lastAt = now;
            if (fresh) {
                // Just arrived over an item: a key that is already held is not a tap for it
                wasDown = keyDown;
                armed = false;
                return false;
            }
            boolean tapped = false;
            if (keyDown && !wasDown) armed = true;
            if (keyDown && mouseDown) armed = false;
            if (!keyDown && wasDown && armed) {
                tapped = true;
                armed = false;
            }
            wasDown = keyDown;
            return tapped;
        }
    }

    // ------------------------------------------------------------------ game

    /**
     * The finished lines of the item under the pointer in a window with slots (see EnchantFoldMixin).
     *
     * @return the lines with the enchantments folded, or null if they stay as they are
     */
    public static List<Component> fold(ItemStack stack, List<Component> shown) {
        ModConfig.EnchantFoldCategory cfg = ModConfig.INSTANCE.inventory.enchantFold;
        if (!cfg.enabled || stack == null || shown == null || shown.size() < 2 || !GameState.Server.isSkyblock()) return null;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;
        CompoundTag enchantments = data.copyTag().getCompoundOrEmpty("enchantments");
        Set<String> ids = enchantments.keySet();
        // One enchantment alone (a book) is nothing to fold
        if (ids.size() < 2) return null;

        // Called only with a window with slots open and the pointer on an item: nowhere else does Shift fold anything
        Minecraft client = Minecraft.getInstance();
        boolean mouse = client.mouseHandler.isLeftPressed() || client.mouseHandler.isRightPressed();
        if (TAP.update(ShortcutHandler.isDown(InputConstants.KEY_LSHIFT), mouse, System.currentTimeMillis())) {
            cfg.collapsed = !cfg.collapsed;
            ModConfig.INSTANCE.saveNow();
        }
        if (!cfg.collapsed) return null;

        List<Component> lines = new ArrayList<>(shown);
        List<String> plain = new ArrayList<>(lines.size());
        for (Component line : lines) plain.add(line.getString());
        Found found = find(plain, ids);
        if (found == null) return null;

        MutableComponent folded;
        if (found.ultimate() != null) {
            Piece u = found.ultimate();
            folded = slice(lines.get(u.line()), u.from(), u.to())
                    .append(Component.literal(" [+" + (ids.size() - 1) + "]").withStyle(Style.EMPTY.withColor(ChatFormatting.DARK_GRAY).withBold(false).withItalic(false)));
        } else {
            folded = Component.literal("Enchants ").withStyle(Style.EMPTY.withColor(ChatFormatting.BLUE).withItalic(false))
                    .append(Component.literal("[+" + ids.size() + "]").withStyle(ChatFormatting.DARK_GRAY));
        }
        lines.subList(found.from(), found.to()).clear();
        lines.add(found.from(), folded);
        return lines;
    }

    /** The part of a line between two positions of its text, with its formatting */
    private static MutableComponent slice(Component line, int from, int to) {
        MutableComponent out = Component.empty();
        int[] pos = {0};
        line.visit((style, text) -> {
            int start = Math.max(from - pos[0], 0);
            int end = Math.min(to - pos[0], text.length());
            if (start < end) out.append(Component.literal(text.substring(start, end)).withStyle(style));
            pos[0] += text.length();
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }
}
