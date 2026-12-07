package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.chat.PartyRoster;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConstants;
import com.shokiteufel.shokimod.scanner.TabListScanner;
import com.shokiteufel.shokimod.util.ScoreboardUtils;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.List;

/**
 * Blendet andere Spieler in der Naehe aus - nach Odins "Hide Players".
 *
 * Herkunft: Odin (BSD-3-Clause, Odtheking), {@code features/impl/render/HidePlayers.kt} und {@code EntityRendererMixin}.
 * Uebernommen ist die Regel: Ein Spieler wird nicht gezeichnet, wenn er ein echter Spieler ist (Version-4-Kennung - NPCs
 * haben eine andere), nicht man selbst, und entweder alle ausgeblendet werden oder er naeher als die Entfernung steht;
 * auf Wunsch nur im Dungeon. Nachgebaut in Java; anders ist das Erkennen des Dungeons (siehe {@link #detectDungeon}), die
 * Einstellung (eine Klappe im Reiter Odin) und der Einsprung ({@code HidePlayersMixin}, der beide bekannten Formen von
 * {@code shouldRender} versucht, weil sich die Parameter zwischen den Versionen aendern).
 *
 * {@link #shouldRender} laeuft fuer jede Figur in jedem Bild - es rechnet nichts aus, was sich nicht schnell lesen laesst; den
 * Dungeon prueft der Tick zweimal je Sekunde und merkt sich das Ergebnis.
 */
public final class HidePlayers {

    private static final int CHECK_TICKS = 10;
    private static final String CATACOMBS = "Catacombs";

    private static boolean inDungeons = false;
    private static int ticks = 0;

    private HidePlayers() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(HidePlayers::tick);
    }

    private static void tick(Minecraft client) {
        ModConfig.OdinCategory cfg = ModConfig.INSTANCE.odin;
        if (!cfg.hidePlayers || !cfg.hidePlayersOnlyInDungeons) {
            inDungeons = false;
            return;
        }
        if (++ticks < CHECK_TICKS) return;
        ticks = 0;
        if (client.level == null || client.player == null) {
            inDungeons = false;
            return;
        }
        inDungeons = detectDungeon(TabListScanner.lastLines(), ScoreboardUtils.getSidebarLines(client));
    }

    /**
     * Steht man im Dungeon? Odin liest die Zeile der Tab-Liste, die mit "Area: " oder "Dungeon: " anfaengt und
     * "Catacombs" enthaelt. Hier zusaetzlich der Kasten der Seitenleiste ("The Catacombs (F7)") - er steht dort, solange man
     * im Dungeon ist, auch wenn die Tab-Liste gerade nicht gelesen wurde.
     */
    public static boolean detectDungeon(List<String> tabLines, List<String> sidebarLines) {
        if (tabLines != null) {
            for (String line : tabLines) {
                String text = line == null ? "" : line.trim();
                boolean areaLine = ModConstants.startsWithIgnoreCase(text, "Area:") || ModConstants.startsWithIgnoreCase(text, "Dungeon:");
                if (areaLine && ModConstants.containsIgnoreCase(text, CATACOMBS)) return true;
            }
        }
        if (sidebarLines != null) {
            for (String line : sidebarLines) {
                if (line != null && ModConstants.containsIgnoreCase(ScoreboardUtils.stripColor(line), "The " + CATACOMBS)) return true;
            }
        }
        return false;
    }

    /**
     * Rein: Darf dieser Spieler ausgeblendet werden? Ohne "Only party members" jeder; mit nur einer, der in der eigenen Party ist. Entfernung, "Hide all" und "Only in Dungeons" entscheiden danach,
     * wann und wie weit - die Auswahl der Spieler und das Wann/Wie weit sind zwei getrennte Fragen.
     */
    static boolean inScope(boolean onlyParty, boolean partyMember) {
        return !onlyParty || partyMember;
    }

    /**
     * Rein: Was sagt Fishing > Frozen Blaze > Hide players zu einer Spielerfigur, solange das Set getragen wird? FALSE = nicht zeichnen; TRUE = zeichnen (Only party members, die Figur ist nicht in
     * der Party, und Odins Hide Players ist aus); null = Odins Hide Players entscheidet (Entfernung, Only in Dungeons, Hide all). Ohne Only party members ist es immer FALSE - wie bisher.
     */
    static Boolean frozenBlazeVerdict(boolean onlyParty, boolean partyMember, boolean odinHidePlayers) {
        if (inScope(onlyParty, partyMember)) return Boolean.FALSE;
        return odinHidePlayers ? null : Boolean.TRUE;
    }

    /** Soll diese Figur gezeichnet werden? Vom Einsprung in {@code EntityRenderer.shouldRender} gerufen */
    public static boolean shouldRender(Entity entity) {
        // Fishing > Hooks > Hide other players' fishing hooks: Ein fremder Haken wird nicht gezeichnet (nach Feesh)
        if (entity instanceof net.minecraft.world.entity.projectile.FishingHook hook) return !HideOtherHooks.hides(hook);
        // Fishing > Frozen Blaze > Hide damage numbers: Ein Ruestungsstaender mit einer Schadenszahl als Namen wird nicht gezeichnet
        // Fishing > Hook display: Der Text ueber dem eigenen Haken steht schon gross auf dem Bildschirm
        if (entity instanceof net.minecraft.world.entity.decoration.ArmorStand stand) {
            return !FrozenBlaze.hidesDamage(stand) && !FishingHookDisplay.hides(stand);
        }
        // Leap Menu > Hide Players: nach einem Sprung sind die Mitspieler nebenan ein paar Sekunden weg (ein Vergleich, solange es nicht laeuft)
        if (com.shokiteufel.shokimod.sprung.SprungMenue.versteckenAktiv() && entity instanceof Player figur
                && com.shokiteufel.shokimod.sprung.SprungMenue.versteckt(figur)) {
            return false;
        }
        ModConfig.OdinCategory cfg = ModConfig.INSTANCE.odin;
        boolean frozenBlaze = FrozenBlaze.hidesPlayers();
        if (!cfg.hidePlayers && !frozenBlaze) return true;
        if (!(entity instanceof Player)) return true;
        // NPCs tragen keine Version-4-Kennung: Nur echte Spieler werden ausgeblendet
        if (entity.getUUID().version() != 4) return true;
        Minecraft client = Minecraft.getInstance();
        if (entity == client.player) return true;
        // Fishing > Frozen Blaze: Im ganzen Set werden alle echten Spieler ausgeblendet, ganz gleich wie weit und ob im Dungeon - mit Only party members nur die der eigenen Party
        if (frozenBlaze) {
            boolean onlyParty = ModConfig.INSTANCE.fishing.frozenBlaze.hidePlayersOnlyParty;
            Boolean verdict = frozenBlazeVerdict(onlyParty, onlyParty && PartyRoster.INSTANCE.contains(entity.getName().getString()), cfg.hidePlayers);
            if (verdict != null) return verdict;
        }
        if (cfg.hidePlayersOnlyInDungeons && !inDungeons) return true;
        // Only party members: wer nicht in der eigenen Party ist, bleibt sichtbar (die Frage nach dem Namen erst hier, nach allem Billigen)
        if (!inScope(cfg.hidePlayersOnlyParty, cfg.hidePlayersOnlyParty && PartyRoster.INSTANCE.contains(entity.getName().getString()))) return true;
        if (cfg.hidePlayersAll) return false;
        if (client.player == null) return true;
        double reach = cfg.hidePlayersDistance;
        return entity.distanceToSqr(client.player) > reach * reach;
    }
}
