package com.shokiteufel.shokimod.data;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The boss of Sven tier V: what outline and line show.
 *
 * <p>It fights with four wolves and goes into one of them; its own hitbox is then invisible. Above two thirds health you see it going in, below that it becomes invisible
 * beforehand, and which wolf it is should be recognized from the behavior. Requests (08.12.): In the first phase only the wolf it is in is marked, not its real
 * hitbox; in the second, outline and line only appear again once you see it properly. The earlier version - both always on the real hitbox - is listed as "Sven T5 Helper"
 * under ikohS.
 *
 * <p>It is remembered whether it has already been visible in this fight: if it were marked as invisible by default (its own model over a hidden body), otherwise nothing would be shown
 * during the whole fight.
 */
public final class SvenT5 {

    /** What the normal version shows: the boss itself, the wolf it is in, or nothing */
    public enum View { BOSS, HOST, NOTHING }

    /** That is what the tier V boss is called on its tag */
    private static final String NAME = "Packmaster Soul";
    /** The name of the tiers below; with it, tier V only applies if the sidebar names it */
    private static final String FAMILY = "Sven Packmaster";
    private static final String QUEST = FAMILY + " V";

    /** "13.1M/40M❤" or "45.2M❤" */
    private static final Pattern HEALTH = Pattern.compile("([0-9]+(?:\\.[0-9]+)?)([kKmM]?)(?:/([0-9]+(?:\\.[0-9]+)?)([kKmM]?))?❤");
    /** Its full health, in case the tag does not name it */
    private static final double FULL = 60_000_000d;

    /** Up to this horizontal distance its hitbox is inside a wolf */
    private static final double HOST_REACH = 1.0;
    /** The one wolf has to be this much closer than the next one for it to be unambiguous */
    private static final double HOST_MARGIN = 0.25;

    private static boolean seenVisible = false;

    private SvenT5() {
    }

    /**
     * Pure: Does this tag belong to the tier V boss?
     *
     * @param tagText the text on the tag
     * @param quest   the line above "Slay the boss!" in the sidebar ("Sven Packmaster V"), or null
     */
    public static boolean isBoss(String tagText, String quest) {
        if (tagText == null) return false;
        if (tagText.contains(NAME)) return true;
        return tagText.contains(FAMILY) && quest != null && quest.trim().equals(QUEST);
    }

    /** Pure: Does it still have more than two thirds health according to the tag? Without a readable number no - then no wolf is given away */
    public static boolean firstPhase(String tagText) {
        if (tagText == null) return false;
        Matcher m = HEALTH.matcher(MobVisual.COLOUR_CODE.matcher(tagText).replaceAll("").replace(",", ""));
        if (!m.find()) return false;
        double now = number(m.group(1), m.group(2));
        double full = m.group(3) == null ? FULL : number(m.group(3), m.group(4));
        return full > 0 && now * 3 > full * 2;
    }

    private static double number(String digits, String unit) {
        double value = Double.parseDouble(digits);
        if (unit.equalsIgnoreCase("k")) return value * 1_000d;
        if (unit.equalsIgnoreCase("m")) return value * 1_000_000d;
        return value;
    }

    /**
     * Pure: Which wolf is it in? Given are the horizontal distances of the wolves to its hitbox.
     *
     * @return the position of the wolf, or -1 if none is close enough or two are almost equally close
     */
    public static int hostOf(double[] distances) {
        int best = -1;
        for (int i = 0; i < distances.length; i++) {
            if (distances[i] <= HOST_REACH && (best < 0 || distances[i] < distances[best])) best = i;
        }
        if (best < 0) return -1;
        for (int i = 0; i < distances.length; i++) {
            if (i != best && distances[i] - distances[best] < HOST_MARGIN) return -1;
        }
        return best;
    }

    /** What is to be shown now. Ask on every look at the boss: it is remembered that it was visible */
    public static View view(boolean invisible, boolean firstPhase, boolean hostFound) {
        if (!invisible) {
            seenVisible = true;
            return View.BOSS;
        }
        if (!seenVisible) return View.BOSS;
        return firstPhase && hostFound ? View.HOST : View.NOTHING;
    }

    /** The fight is over (or not there yet) */
    public static void reset() {
        seenVisible = false;
    }

    /** ikohS "Sven T5 Helper": outline and line are always on its real hitbox */
    public static boolean helper() {
        ModConfig config = ModConfig.INSTANCE;
        return config != null && config.ikohS != null && config.ikohS.svenT5Helper;
    }
}
