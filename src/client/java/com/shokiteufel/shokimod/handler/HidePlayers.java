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
 * Hides other players nearby - after Odin's "Hide Players".
 *
 * Origin: Odin (BSD-3-Clause, Odtheking), {@code features/impl/render/HidePlayers.kt} and {@code EntityRendererMixin}.
 * Adopted is the rule: a player is not drawn if they are a real player (version 4 UUID - NPCs
 * have a different one), not yourself, and either all are hidden or they are closer than the distance;
 * optionally only in the dungeon. Rebuilt in Java; what differs is how the dungeon is detected (see {@link #detectDungeon}), the
 * setting (a fold-out in the Odin tab) and the injection ({@code HidePlayersMixin}, which tries both known forms of
 * {@code shouldRender} because the parameters change between versions).
 *
 * {@link #shouldRender} runs for every entity in every frame - it computes nothing that cannot be read quickly; the
 * tick checks the dungeon twice per second and remembers the result.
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
     * Are you in the dungeon? Odin reads the line of the tab list that starts with "Area: " or "Dungeon: " and
     * contains "Catacombs". Here additionally the sidebar box ("The Catacombs (F7)") - it is there as long as you are
     * in the dungeon, even if the tab list has not just been read.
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
     * Pure: may this player be hidden? Without "Only party members" anyone; with it only one who is in your own party. Distance, "Hide all" and "Only in Dungeons" then decide
     * when and how far - the selection of players and the when/how far are two separate questions.
     */
    static boolean inScope(boolean onlyParty, boolean partyMember) {
        return !onlyParty || partyMember;
    }

    /**
     * Pure: what does Fishing > Frozen Blaze > Hide players say about a player entity while the set is worn? FALSE = do not draw; TRUE = draw (Only party members, the entity is not in
     * the party, and Odin's Hide Players is off); null = Odin's Hide Players decides (distance, Only in Dungeons, Hide all). Without Only party members it is always FALSE - as before.
     */
    static Boolean frozenBlazeVerdict(boolean onlyParty, boolean partyMember, boolean odinHidePlayers) {
        if (inScope(onlyParty, partyMember)) return Boolean.FALSE;
        return odinHidePlayers ? null : Boolean.TRUE;
    }

    /** Should this entity be drawn? Called from the injection in {@code EntityRenderer.shouldRender} */
    public static boolean shouldRender(Entity entity) {
        // Fishing > Frozen Blaze > Hide fishing mobs: a picked sea creature and its name tag are not drawn (one comparison while nothing is hidden)
        if (HideFishingMobs.any() && HideFishingMobs.hides(entity)) return false;
        // Particles > Hide cosmetic pumpkins (one comparison while it is off)
        if (HidePumpkins.hides(entity)) return false;
        // Fishing > Hooks > Hide other players' fishing hooks: another player's hook is not drawn (after Feesh)
        if (entity instanceof net.minecraft.world.entity.projectile.FishingHook hook) return !HideOtherHooks.hides(hook);
        // Fishing > Frozen Blaze > Hide damage numbers: an armor stand with a damage number as its name is not drawn
        // Fishing > Hook display: the text above your own hook is already shown large on the screen
        if (entity instanceof net.minecraft.world.entity.decoration.ArmorStand stand) {
            return !FrozenBlaze.hidesDamage(stand) && !FishingHookDisplay.hides(stand);
        }
        // Leap Menu > Hide Players: after a leap the teammates next to you are gone for a few seconds (one comparison while it is not running)
        if (com.shokiteufel.shokimod.sprung.SprungMenue.versteckenAktiv() && entity instanceof Player figur
                && com.shokiteufel.shokimod.sprung.SprungMenue.versteckt(figur)) {
            return false;
        }
        ModConfig.OdinCategory cfg = ModConfig.INSTANCE.odin;
        boolean frozenBlaze = FrozenBlaze.hidesPlayers();
        if (!cfg.hidePlayers && !frozenBlaze) return true;
        if (!(entity instanceof Player)) return true;
        // NPCs do not have a version 4 UUID: only real players are hidden
        if (entity.getUUID().version() != 4) return true;
        Minecraft client = Minecraft.getInstance();
        if (entity == client.player) return true;
        // Fishing > Frozen Blaze: in the full set all real players are hidden, no matter how far away and whether in the dungeon - with Only party members only those of your own party
        if (frozenBlaze) {
            boolean onlyParty = ModConfig.INSTANCE.fishing.frozenBlaze.hidePlayersOnlyParty;
            Boolean verdict = frozenBlazeVerdict(onlyParty, onlyParty && PartyRoster.INSTANCE.contains(entity.getName().getString()), cfg.hidePlayers);
            if (verdict != null) return verdict;
        }
        if (cfg.hidePlayersOnlyInDungeons && !inDungeons) return true;
        // Only party members: whoever is not in your own party stays visible (the question about the name only here, after all the cheap checks)
        if (!inScope(cfg.hidePlayersOnlyParty, cfg.hidePlayersOnlyParty && PartyRoster.INSTANCE.contains(entity.getName().getString()))) return true;
        if (cfg.hidePlayersAll) return false;
        if (client.player == null) return true;
        double reach = cfg.hidePlayersDistance;
        return entity.distanceToSqr(client.player) > reach * reach;
    }
}
