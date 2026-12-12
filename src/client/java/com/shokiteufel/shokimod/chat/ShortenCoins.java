package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.util.EivFormat;

import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chat > Shorten Coin Amounts: A chat line says "5,100,000" instead of "5.1M" - here it says the short number ("5.1M Coins").
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code ShortenCoins}). The rule comes from there: the plain text is searched for a number of at least two characters made of
 * digits, commas and dots, followed by a space (not "10.5k", not "991.1M"); it is only replaced if it stands at the START of a gold part of the
 * line - that way it matches coins ("§6650,000 Coins") and nothing else. The implementation is original work: Java, the line is not rebuilt as a
 * string but piece by piece ({@link StyledText}): style, click and hover text stay as they were. The punctuation mark after a number ("5,000.
 * ") stays, and a number below 1000 that stays the same ("250") does not produce a new line.
 */
final class ShortenCoins {

    /** Gold: the color value of {@code §6} */
    private static final int GOLD = 0xFFAA00;

    private static final Pattern AMOUNT = Pattern.compile("(?<amount>\\d[\\d,.]+)(?![\\d.,kMB]) ");

    private ShortenCoins() {
    }

    /** Is there a digit anywhere? The cheap pre-check before the pattern runs */
    static boolean mayApply(String plain) {
        for (int i = 0; i < plain.length(); i++) {
            char c = plain.charAt(i);
            if (c >= '0' && c <= '9') return true;
        }
        return false;
    }

    /** The line with shortened numbers, or null if nothing changes */
    static StyledText rewrite(StyledText line) {
        String plain = line.plain();
        Matcher m = AMOUNT.matcher(plain);
        List<int[]> hits = new ArrayList<>();
        while (m.find()) hits.add(new int[] {m.start("amount"), m.end("amount")});
        if (hits.isEmpty()) return null;

        StyledText cur = line;
        boolean changed = false;
        // From back to front: whatever is further forward keeps its position
        for (int i = hits.size() - 1; i >= 0; i--) {
            int start = hits.get(i)[0];
            int end = hits.get(i)[1];
            // A punctuation mark after the number does not belong to it
            while (end > start + 1 && (plain.charAt(end - 1) == '.' || plain.charAt(end - 1) == ',')) end--;
            Double value = parse(plain.substring(start, end));
            if (value == null) continue;
            if (!cur.startsRun(start) || !isGold(cur.styleAt(start))) continue;
            String shortened = EivFormat.shortFormat(value);
            if (shortened.equals(plain.substring(start, end))) continue;
            cur = cur.replace(start, end, shortened);
            changed = true;
        }
        return changed ? cur : null;
    }

    private static boolean isGold(Style style) {
        TextColor color = style.getColor();
        return color != null && color.getValue() == GOLD;
    }

    private static Double parse(String amount) {
        try {
            return Double.parseDouble(amount.replace(",", ""));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
