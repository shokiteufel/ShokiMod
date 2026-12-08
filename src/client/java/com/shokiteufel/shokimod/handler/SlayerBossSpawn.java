package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.render.DropBanner;
import com.shokiteufel.shokimod.util.ScoreboardUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Meldet, dass der eigene Slayer-Boss erschienen ist.
 *
 * Hypixel schreibt es in die Seitenleiste: Im Kasten "Slayer Quest" steht erst der Fortschritt
 * ("(2/12) Kills"), und sobald der Boss da ist, an derselben Stelle "Slay the boss!". Der Kasten
 * ist der einzige Hinweis, den der Client bekommt - die Partikel des Spawns taugen nicht dazu: SkyHanni
 * nutzt sie nur, um sie auszublenden. Dieselbe Zeile lesen SkyHanni und Skyblocker, um den Boss-Kampf
 * zu erkennen.
 *
 * Gemeldet wird einmal, wenn die Zeile erscheint - nur dass der Boss da ist, nicht welcher: Man weiß,
 * welchen Slayer man gerufen hat. Damit nichts doppelt kommt:
 * - Was beim ersten Lesen schon da ist (Welt betreten, Schalter eingeschaltet), ist nur die Ausgangslage.
 * - Eine kurze Lücke in der Seitenleiste (sie wird Zeile für Zeile neu gebaut) zählt nicht als Ende;
 *   erst wenn die Zeile eine Sekunde fehlt, gilt der nächste Boss wieder als neu.
 * - Fehlt die Seitenleiste ganz, wird nichts geschlossen.
 */
public final class SlayerBossSpawn {

    private static final String BOSS_LINE = "Slay the boss!";
    /** Alle fünf Ticks lesen reicht: Das Banner kommt höchstens eine Viertelsekunde nach der Zeile */
    private static final int READ_EVERY_TICKS = 5;
    /** So viele Lesungen ohne die Zeile, bis der nächste Boss wieder neu ist: eine Sekunde */
    private static final int ABSENT_READS = 4;
    private static final int COLOUR = 0xFF5555;

    private static int ticks = 0;
    /** Ist die Ausgangslage gelesen? */
    private static boolean known = false;
    /** Darf der nächste Spawn gemeldet werden? */
    private static boolean armed = false;
    private static int absentReads = 0;
    private static Object lastLevel = null;
    /** Für bossPhase: wann zuletzt gelesen und was dabei herauskam */
    private static long phaseReadAt = 0L;
    private static boolean phase = false;
    private static String quest = null;
    private static boolean killsOpen = false;
    private static final Set<String> unreadQuests = new HashSet<>();

    private static final String QUEST_HEADER = "Slayer Quest";
    /** So viele Zeilen unter der Überschrift gehören zum Kasten: Boss mit Stufe, Stand, eine Reserve */
    private static final int QUEST_BOX_LINES = 3;
    private static final Pattern KILL_COUNT = Pattern.compile("\\d[\\d.,]*[kKmM]?\\s*/\\s*\\d[\\d.,]*[kKmM]?\\)?\\s*(?:Kills|Combat XP)");

    private SlayerBossSpawn() {
    }

    public static void tick(Minecraft client) {
        // Abgeschaltet oder nicht in SkyBlock: nichts lesen, und beim nächsten Mal neu anfangen
        if (client == null || client.level == null || !FeatureGate.slayerSpawn() || !GameState.Server.isSkyblock()) {
            known = false;
            return;
        }
        // Eine neue Welt (Insel gewechselt) ist eine neue Ausgangslage
        if (client.level != lastLevel) {
            lastLevel = client.level;
            known = false;
        }
        if (++ticks % READ_EVERY_TICKS != 0) return;

        List<String> lines = ScoreboardUtils.getSidebarLines(client);
        // Ist die Seitenleiste gerade nicht da, ist das keine Antwort
        if (lines.isEmpty()) return;

        int at = bossLine(lines);
        boolean present = at >= 0;
        if (!known) {
            known = true;
            armed = !present;
            absentReads = 0;
            return;
        }
        if (present) {
            if (armed) {
                armed = false;
                announce();
            }
            absentReads = 0;
        } else if (++absentReads >= ABSENT_READS) {
            armed = true;
        }
    }

    /**
     * Zeigt die Seitenleiste gerade "Slay the boss!" - ist der eigene Boss da?
     *
     * Für die Markierung des Bosses (EntityHighlightManager): Hypixel schreibt dem eigenen Boss keine Zeile "Spawned by" mehr
     * unter das Schild - nur "SLAYER BOSS" und die Restzeit (so auf Bildern gesehen); die Seitenleiste sagt es dann. Höchstens
     * viermal je Sekunde gelesen; ist die Seitenleiste gerade nicht da, gilt der letzte Stand.
     */
    public static boolean bossPhase(Minecraft client) {
        long now = System.currentTimeMillis();
        if (now - phaseReadAt < 250L) return phase;
        phaseReadAt = now;
        List<String> lines = ScoreboardUtils.getSidebarLines(client);
        if (!lines.isEmpty()) {
            int at = bossLine(lines);
            phase = at >= 0;
            quest = at < 0 ? null : SlayerKillClock.keyAbove(lines.stream().map(ScoreboardUtils::stripColor).toList(), at);
            killsOpen = killsOpen(lines);
            if (!phase && !killsOpen) noteUnreadQuest(lines);
        }
        return phase;
    }

    /** Müssen gerade Mobs für die eigene Slayer-Quest erlegt werden? So wie {@link #bossPhase} die Seitenleiste zuletzt gelesen hat */
    public static boolean killsOpen(Minecraft client) {
        bossPhase(client);
        return killsOpen;
    }

    /** Rein: Steht im Kasten "Slayer Quest" ein Zählstand ("38/40 Kills", "(0/4.8k) Combat XP")? Ohne Quest, mit Boss oder nach dem Boss steht dort keiner */
    static boolean killsOpen(List<String> lines) {
        for (int i = 0; i < lines.size(); i++) {
            if (!QUEST_HEADER.equals(ScoreboardUtils.stripColor(lines.get(i)).trim())) continue;
            for (int j = i + 1; j <= i + QUEST_BOX_LINES && j < lines.size(); j++) {
                if (KILL_COUNT.matcher(ScoreboardUtils.stripColor(lines.get(j))).find()) return true;
            }
        }
        return false;
    }

    /** Fürs Log: ein Kasten "Slayer Quest" ohne Boss und ohne verstandenen Zählstand, jeder Wortlaut einmal - so fällt eine neue Schreibweise auf */
    private static void noteUnreadQuest(List<String> lines) {
        for (int i = 0; i + 2 < lines.size(); i++) {
            if (!QUEST_HEADER.equals(ScoreboardUtils.stripColor(lines.get(i)).trim())) continue;
            String state = ScoreboardUtils.stripColor(lines.get(i + 2)).trim();
            if (unreadQuests.size() < 8 && unreadQuests.add(state)) {
                ShokiMod.LOGGER.info("[Slayer] quest box without a kill count: '{}' (no miniboss line)", state);
            }
        }
    }

    /** Boss und Stufe aus der Seitenleiste ("Sven Packmaster V"), so wie {@link #bossPhase} sie zuletzt gelesen hat; null ohne Boss */
    public static String bossQuest(Minecraft client) {
        bossPhase(client);
        return phase ? quest : null;
    }

    /** Die Stelle der Zeile "Slay the boss!" in der Seitenleiste, oder -1 */
    static int bossLine(List<String> lines) {
        for (int i = 0; i < lines.size(); i++) {
            if (BOSS_LINE.equals(ScoreboardUtils.stripColor(lines.get(i)).trim())) return i;
        }
        return -1;
    }

    private static void announce() {
        DropBanner.show(ModConfig.INSTANCE.chat.banner.designOrDefault(ModConfig.INSTANCE.slayer.spawnBannerDesign),
                "Slayer boss spawned!", "", "", COLOUR, ItemStack.EMPTY);
        ShokiMod.LOGGER.info("[Slayer] boss spawned - banner shown");
    }

    /** Der Testknopf: einmal, im eingestellten Design */
    public static void test() {
        announce();
    }
}
