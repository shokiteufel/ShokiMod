package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.gui.ResetConfirm;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Alle Tracker auf einmal zuruecksetzen - {@code /shoki resettrackers}.
 *
 * <p>Wunsch des Users (29.11.): "gibt es einen Reset-Button, um alle Tracker zu resetten? Nur ueber einen Befehl und mit doppelter Bestaetigung, also auch Total usw.". Bis dahin hatte
 * jeder Tracker seinen eigenen Reset ({@code askReset}, mit einer Frage), und der traf nur die Ansicht, die gerade offen war: Beim Profit Tracker die Sitzung ODER den Tag ODER das Total.
 * Hier werden dagegen alle Ansichten aller Tracker auf einmal geleert.
 *
 * <p><b>Zwei Fragen hintereinander</b> ({@link ResetConfirm#confirm}, dasselbe Fenster wie beim einzelnen Reset, aber ohne den Schalter "Ask before reset": Wer alles auf einmal loescht, wird
 * immer zweimal gefragt). Die erste nennt, was verschwindet; die zweite ist die letzte Gelegenheit. Es gibt bewusst keinen Knopf in den Einstellungen, nur den Befehl.
 *
 * <p><b>Was geleert wird:</b> der Profit Tracker (Sitzung, Tag und Total; die Auswahl der Waren bleibt), der Sea-Creature-Tracker (Sitzung, Total und jedes Gebiet), der Skill-XP-Tracker, der
 * Corpse Tracker und die Kill-Zeiten der Slayer (alle persoenlichen Bestzeiten) - das sind die Tracker, die auch einzeln einen Reset-Knopf in den Einstellungen haben. <b>Was bleibt:</b> das
 * Tagebuch der Tage des Profit Trackers ({@code config/shokimod/profit-days.log}, eine Datei mit abgelaufenen Tagen - der Reset loescht keine Dateien), der NPC Daily Limit Tracker (er spiegelt,
 * was Hypixel am Tag erlaubt, kein eigener Zaehler), die Forge, die Effekte und alles, was die Mod nur aus dem Spiel liest.
 */
public final class TrackerResetAll {

    /** Was verschwindet, eine Zeile je Tracker - so steht es in der ersten Frage und im Chat danach */
    static final List<String> WHAT = List.of(
            "Profit tracker: session, day and total",
            "Sea creature tracker: session, total and every area",
            "Skill XP tracker: this session",
            "Corpse tracker: corpses, keys and loot",
            "Slayer kill times: every personal best");

    private TrackerResetAll() {
    }

    /** Die Fragen: erst, was verschwindet, dann die letzte Gelegenheit; erst nach dem zweiten "Yes" wird geleert */
    public static void ask() {
        ResetConfirm.confirm("Reset ALL trackers?",
                "This sets back " + String.join("; ", WHAT) + ".",
                () -> ResetConfirm.confirm("Are you REALLY sure?",
                        "Last chance: all of this is gone for good, the totals too.",
                        TrackerResetAll::resetAll));
    }

    /**
     * Rein: Jeden Schritt einzeln ausfuehren; scheitert einer, laufen die anderen trotzdem - ein halber Reset, der nach dem ersten Fehler stehenbleibt, waere schlimmer als einer mit einem
     * gemeldeten Fehler.
     *
     * @return die Namen der Schritte, die gescheitert sind (leer: alles gelungen)
     */
    static List<String> runAll(Map<String, Runnable> steps) {
        List<String> failed = new ArrayList<>();
        for (Map.Entry<String, Runnable> step : steps.entrySet()) {
            try {
                step.getValue().run();
            } catch (RuntimeException e) {
                failed.add(step.getKey());
                ShokiMod.LOGGER.warn("[Trackers] reset of {} failed: {}", step.getKey(), e.toString());
            }
        }
        return failed;
    }

    /** Die Schritte in der Reihenfolge von {@link #WHAT} */
    private static Map<String, Runnable> steps() {
        Map<String, Runnable> steps = new LinkedHashMap<>();
        steps.put("Profit tracker", ProfitTracker::resetEverything);
        steps.put("Sea creature tracker", SeaCreatureTracker::resetEverything);
        steps.put("Skill XP tracker", SkillXpTracker::reset);
        steps.put("Corpse tracker", CorpseTracker::reset);
        steps.put("Slayer kill times", SlayerKillTime::resetRecords);
        return steps;
    }

    /** Nach dem zweiten "Yes": alles leeren und es im Chat sagen */
    static void resetAll() {
        List<String> failed = runAll(steps());
        ShokiMod.LOGGER.info("[Trackers] all trackers reset{}", failed.isEmpty() ? "" : ", failed: " + failed);
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        client.player.sendSystemMessage(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal(failed.isEmpty() ? "All trackers are back to zero." : "Trackers reset, but these failed: " + String.join(", ", failed) + " - see logs/latest.log.")
                        .withStyle(failed.isEmpty() ? ChatFormatting.YELLOW : ChatFormatting.RED)));
    }
}
