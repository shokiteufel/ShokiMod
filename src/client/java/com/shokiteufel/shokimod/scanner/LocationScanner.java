package com.shokiteufel.shokimod.scanner;

import com.mojang.logging.LogUtils;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.paket.PaketBus;
import com.shokiteufel.shokimod.paket.zustand.PaketZustaende;
import com.shokiteufel.shokimod.util.ScoreboardUtils;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

import org.slf4j.Logger;

import java.util.List;

/**
 * Where we are right now: area (map), server ID and game mode, the source for {@code GameState.Server}, on which everything relies that depends
 * on the map (display and alert rules per area, tracker pauses, markers).
 *
 * <p>The source is the packets: Hypixel sets "Area: ..." and "Server: ..." as display names of invisible tab entries and sends the
 * title of the sidebar ("SKYBLOCK"); the packet state ({@link PaketZustaende}) reports every change, and the location is there in the same
 * tick in which the packet arrives. Previously the tab list was polled every tick (every line converted to text, sorted, compared).
 *
 * <p>Polling remains as a fallback: as long as no packet has delivered a location yet, it runs as before, and it kicks in
 * again if the packet layer is switched off or the bus was shut down because of errors. This way the location never stays empty
 * because one side fails.
 */
public class LocationScanner {
    private static final Logger LOG = LogUtils.getLogger();

    /** Has a location already come from the tab packets? Only then does polling of the tab list stop providing it. */
    private static volatile boolean tabAusPaketen;
    /** Has the game mode already come from the sidebar packets? Only then does polling of the sidebar stop providing it. */
    private static volatile boolean titelAusPaketen;

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(LocationScanner::scanSidebar);
        anmelden();
    }

    /** Attaches to the mirrors of the packet layer. If it is not running, no event ever comes and polling stays in operation. */
    public static void anmelden() {
        try {
            PaketZustaende.tabListe().hoeren((id, name, alt, neu) -> anzeigenameGeaendert(neu));
            PaketZustaende.seitenleiste().hoeren(aenderung -> titelGeaendert(aenderung.titelNeu()));
            PaketZustaende.weltHoeren((weltart, zwischenwelt, neueWelt, kopf) -> weltGewechselt(neueWelt));
        } catch (Throwable t) {
            LOG.warn("[Location] Registering with the packet layer failed, the location is being polled", t);
        }
    }

    /** Is the packet layer alive? Otherwise someone has to poll. */
    private static boolean paketeLaufen() {
        return PaketZustaende.laeuft() && !PaketBus.ausgeschaltet();
    }

    /** Are packets delivering the location from the tab list? Then polling no longer calls {@link #processTabList}. */
    public static boolean tabAusPaketen() {
        return tabAusPaketen && paketeLaufen();
    }

    /**
     * The server has put the player into a world. If the game creates a new world in the process, the old location can no longer be right:
     * until a packet delivers the new one, polling takes over again. This way the location does not get stuck even if Hypixel
     * delivers the lines differently than expected in some world.
     */
    static void weltGewechselt(boolean neueWelt) {
        if (neueWelt) {
            tabAusPaketen = false;
            titelAusPaketen = false;
        }
    }

    /** For tests only: has a tab packet already delivered the location (without checking whether the packet layer is running)? */
    static boolean tabPaketGesehen() {
        return tabAusPaketen;
    }

    /** For tests only: has a sidebar packet already delivered the game mode? */
    static boolean titelPaketGesehen() {
        return titelAusPaketen;
    }

    /** A display name of the tab list has changed (packet). Only "Area: ..." and "Server: ..." say anything. */
    static void anzeigenameGeaendert(String neu) {
        String gebiet = Standort.gebiet(neu);
        String server = Standort.serverId(neu);
        if (gebiet == null && server == null) {
            return;
        }
        tabAusPaketen = true;
        if (gebiet != null && !gebiet.equals(GameState.Server.map)) {
            LOG.info("[Location] Area '{}' (from packets)", gebiet);
        }
        if (server != null && !server.equals(GameState.Server.id)) {
            LOG.info("[Location] Server '{}' (from packets)", server);
        }
        uebernehmen(gebiet, server);
    }

    /** The title of the sidebar is there or has changed (packet). */
    static void titelGeaendert(String titel) {
        String art = Standort.spielart(titel);
        // Without a sidebar (shortly after a world change) the last value stays, otherwise the display would flicker
        if (art == null) {
            return;
        }
        titelAusPaketen = true;
        GameState.Server.gametype = art;
    }

    // Fallback: the title of the sidebar, read every tick - only as long as no packets deliver it
    private static void scanSidebar(Minecraft client) {
        if (client.level == null || client.player == null) return;
        // If everything is switched off, nobody needs to know where we are either
        if (!FeatureGate.location()) return;
        if (titelAusPaketen && paketeLaufen()) return;

        String title = ScoreboardUtils.stripColor(ScoreboardUtils.getSidebarTitle(client)).trim();
        // Right after the world change there is no sidebar yet. If this fell back to Unknown,
        // the HUD would disappear briefly; what could not be read leaves the last value in place
        String art = Standort.spielart(title);
        if (art != null) {
            GameState.Server.gametype = art;
        }
    }

    // Fallback: area and server ID from the lines of the tab list (TabListScanner only calls this when the list changes)
    public static void processTabList(List<String> unformattedLines) {
        Standort.Treffer treffer = Standort.ausZeilen(unformattedLines);
        // If one of the lines is missing (especially during a switch), nothing is overwritten: an empty value would make all features
        // "outside" for a few ticks and make the display flicker
        uebernehmen(treffer.gebiet(), treffer.serverId());
    }

    /** What a newly read area entails ({@code vorher} is the area before it). Replaceable so that tests run without configuration. */
    @FunctionalInterface
    interface Folgen {
        void gebiet(String vorher, String jetzt);
    }

    private static Folgen folgen = LocationScanner::standardFolgen;

    /** For tests only: replaces the consequences of an area change; null restores the real ones. */
    static void folgenFuerTests(Folgen f) {
        folgen = f != null ? f : LocationScanner::standardFolgen;
    }

    private static void standardFolgen(String before, String area) {
        // New area: all clocks stop until there is fishing again or something comes in
        if (before != null && !before.equals(area) && !"Unknown".equals(before)) {
            com.shokiteufel.shokimod.handler.ProfitTracker.pauseNow();
            com.shokiteufel.shokimod.handler.SeaCreatureTracker.pauseNow();
        }
        // Add unknown areas to the selection list of the chat rules
        com.shokiteufel.shokimod.data.KnownAreas.observe(area);
    }

    private static void uebernehmen(String area, String serverId) {
        if (area != null && !area.isEmpty()) {
            String before = GameState.Server.map;
            GameState.Server.map = area;
            folgen.gebiet(before, area);
        }
        if (serverId != null && !serverId.isEmpty()) applyServerId(serverId);
    }

    // If the server changes, what was gathered on the previous one is void
    private static void applyServerId(String newId) {
        if (newId.equals(GameState.Server.id)) return;

        String before = GameState.Server.id;
        GameState.Server.id = newId;
        // Different server, even in the same area (lobby switch): the fishing time stops until something is caught again
        if (before != null && !before.isEmpty()) com.shokiteufel.shokimod.handler.SeaCreatureTracker.pauseNow();
        // The session of the Slayer fight times starts anew with every lobby; only if the feature is on
        if (before != null && !before.isEmpty() && com.shokiteufel.shokimod.data.FeatureGate.slayerKillTime()) {
            com.shokiteufel.shokimod.handler.SlayerKillTime.newLobby();
        }
        // The catch progress of the critters also belongs to the Safari instance and is not carried over
    }
}
