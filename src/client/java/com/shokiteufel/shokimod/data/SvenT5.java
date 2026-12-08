package com.shokiteufel.shokimod.data;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Der Boss von Sven Stufe V: was Umriss und Linie zeigen.
 *
 * <p>Er kämpft mit vier Wölfen und fährt in einen davon; seine eigene Hitbox ist dann unsichtbar. Über zwei Dritteln Leben sieht man ihn hineingehen, darunter wird er vorher
 * unsichtbar, und welcher Wolf es ist, soll man am Verhalten erkennen. Aufträge (08.12.): In der ersten Phase wird nur der Wolf markiert, in dem er steckt, nicht seine echte
 * Hitbox; in der zweiten stehen Umriss und Linie erst wieder, wenn man ihn richtig sieht. Die frühere Fassung - beides immer auf der echten Hitbox - steht als "Sven T5 Helper"
 * unter ikohS.
 *
 * <p>Gemerkt wird, ob er in diesem Kampf schon sichtbar war: Wäre er von Haus aus als unsichtbar gekennzeichnet (ein eigenes Modell über einem versteckten Körper), bliebe sonst
 * den ganzen Kampf nichts stehen.
 */
public final class SvenT5 {

    /** Was die normale Fassung zeigt: ihn selbst, den Wolf, in dem er steckt, oder nichts */
    public enum View { BOSS, HOST, NOTHING }

    /** So heißt der Boss der Stufe V auf seinem Schild */
    private static final String NAME = "Packmaster Soul";
    /** Der Name der Stufen darunter; mit ihm gilt Stufe V nur, wenn die Seitenleiste sie nennt */
    private static final String FAMILY = "Sven Packmaster";
    private static final String QUEST = FAMILY + " V";

    /** "13.1M/40M❤" oder "45.2M❤" */
    private static final Pattern HEALTH = Pattern.compile("([0-9]+(?:\\.[0-9]+)?)([kKmM]?)(?:/([0-9]+(?:\\.[0-9]+)?)([kKmM]?))?❤");
    /** Sein volles Leben, falls das Schild es nicht nennt */
    private static final double FULL = 60_000_000d;

    /** Bis zu diesem waagerechten Abstand steckt seine Hitbox in einem Wolf */
    private static final double HOST_REACH = 1.0;
    /** So viel näher muss der eine Wolf sein als der nächste, damit es eindeutig ist */
    private static final double HOST_MARGIN = 0.25;

    private static boolean seenVisible = false;

    private SvenT5() {
    }

    /**
     * Rein: Gehört dieses Schild zum Boss der Stufe V?
     *
     * @param tagText der Text auf dem Schild
     * @param quest   die Zeile über "Slay the boss!" in der Seitenleiste ("Sven Packmaster V"), oder null
     */
    public static boolean isBoss(String tagText, String quest) {
        if (tagText == null) return false;
        if (tagText.contains(NAME)) return true;
        return tagText.contains(FAMILY) && quest != null && quest.trim().equals(QUEST);
    }

    /** Rein: Hat er laut Schild noch mehr als zwei Drittel Leben? Ohne lesbare Zahl nein - dann wird kein Wolf verraten */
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
     * Rein: In welchem Wolf steckt er? Gegeben sind die waagerechten Abstände der Wölfe zu seiner Hitbox.
     *
     * @return der Platz des Wolfs, oder -1, wenn keiner nah genug ist oder zwei fast gleich nah sind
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

    /** Was jetzt zu zeigen ist. Bei jedem Blick auf den Boss fragen: Gemerkt wird, dass er sichtbar war */
    public static View view(boolean invisible, boolean firstPhase, boolean hostFound) {
        if (!invisible) {
            seenVisible = true;
            return View.BOSS;
        }
        if (!seenVisible) return View.BOSS;
        return firstPhase && hostFound ? View.HOST : View.NOTHING;
    }

    /** Der Kampf ist vorbei (oder noch nicht da) */
    public static void reset() {
        seenVisible = false;
    }

    /** ikohS "Sven T5 Helper": Umriss und Linie stehen immer auf seiner echten Hitbox */
    public static boolean helper() {
        ModConfig config = ModConfig.INSTANCE;
        return config != null && config.ikohS != null && config.ikohS.svenT5Helper;
    }
}
