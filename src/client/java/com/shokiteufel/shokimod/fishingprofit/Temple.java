package com.shokiteufel.shokimod.fishingprofit;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The Benefactor Bonus of the Starborn Temple, as the tab list shows it:
 * <pre>
 * Starborn Temple:
 *  Benefactor Bonus: 66d 15h 10m 21s
 *  Hunting Fortune: 3.96
 * </pre>
 *
 * @param fortune the Hunting Fortune it gives
 * @param until   when it runs out, in milliseconds
 */
public record Temple(double fortune, long until) {

    private static final Pattern FORTUNE = Pattern.compile("^Hunting Fortune: \\+?([\\d,]+(?:\\.\\d+)?).*");
    private static final Pattern TIME = Pattern.compile("(\\d+)([dhms])");
    private static final String BONUS = "Benefactor Bonus:";

    /** Null if the list does not show the bonus. Other sections name Hunting Fortune too, so only the lines right below the heading count */
    public static Temple read(List<String> lines, long now) {
        int at = 0;
        while (at < lines.size() && !lines.get(at).trim().equals("Starborn Temple:")) at++;
        double fortune = -1;
        long left = 0;
        for (int i = at + 1; i < lines.size() && i <= at + 4; i++) {
            String line = lines.get(i).trim();
            // The next heading
            if (line.isEmpty() || line.endsWith(":")) break;
            Matcher value = FORTUNE.matcher(line);
            if (value.matches()) fortune = Double.parseDouble(value.group(1).replace(",", ""));
            if (line.startsWith(BONUS)) left = millis(line.substring(BONUS.length()));
        }
        return fortune < 0 || left <= 0 ? null : new Temple(fortune, now + left);
    }

    private static long millis(String text) {
        long sum = 0;
        Matcher m = TIME.matcher(text);
        while (m.find()) {
            sum += Long.parseLong(m.group(1)) * switch (m.group(2)) {
                case "d" -> 86_400_000L;
                case "h" -> 3_600_000L;
                case "m" -> 60_000L;
                default -> 1_000L;
            };
        }
        return sum;
    }
}
