package com.shokiteufel.shokimod.paket.zustand;

import com.shokiteufel.shokimod.paket.PaketBus;
import com.shokiteufel.shokimod.paket.PaketKopf;
import com.shokiteufel.shokimod.paket.PaketPhase;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundResetScorePacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ClientboundSetDisplayObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ClientboundTabListPacket;

/**
 * The foundation for features based on packets: reconstructs from the stream of the {@link PaketBus} the state that ShokiMod today
 * obtains by polling (sidebar, tab list, teams), and delivers chat, action bar and world changes as events.
 *
 * <p>All mirrors hang on the {@code VOR} phase: they represent the state <i>including</i> the packet that is just
 * arriving, independent of the game state. The state is reset where vanilla also creates its world anew
 * (login, respawn into another dimension, disconnect).
 *
 * <p>Use only on the main thread. Errors of a listener are caught by the bus or by the calls here, they
 * disturb neither the game nor other listeners.
 */
public final class PaketZustaende {

    @FunctionalInterface
    public interface ChatHoerer {
        /** A chat line ({@code klartext} without color codes, {@code inhalt} with style). */
        void bei(String klartext, Component inhalt, PaketKopf kopf);
    }

    @FunctionalInterface
    public interface WeltHoerer {
        /**
         * The server has put the player into a world.
         *
         * @param weltart     for example {@code hypixel:dimension_switch} or {@code minecraft:overworld}
         * @param zwischenwelt whether it is Hypixel's intermediate world during a server switch
         * @param neueWelt    whether the game creates a new world in the process (all mirrors are then cleared)
         */
        void bei(String weltart, boolean zwischenwelt, boolean neueWelt, PaketKopf kopf);
    }

    public static final String ZWISCHENWELT = "hypixel:dimension_switch";

    private static final TeamZustand TEAMS = new TeamZustand();
    private static final SeitenleisteZustand SEITENLEISTE = new SeitenleisteZustand(TEAMS);
    private static final TabListeZustand TAB_LISTE = new TabListeZustand(TEAMS);
    private static final List<ChatHoerer> CHAT = new ArrayList<>();
    private static final List<ChatHoerer> AKTIONSLEISTE = new ArrayList<>();
    private static final List<WeltHoerer> WELT = new ArrayList<>();
    private static String letzteWelt;
    private static boolean initialisiert;

    private PaketZustaende() {
    }

    public static TeamZustand teams() {
        return TEAMS;
    }

    public static SeitenleisteZustand seitenleiste() {
        return SEITENLEISTE;
    }

    public static TabListeZustand tabListe() {
        return TAB_LISTE;
    }

    public static void chatHoeren(ChatHoerer h) {
        CHAT.add(h);
    }

    /** The action bar (system message with overlay flag), on Hypixel SkyBlock about every 500 ms. */
    public static void aktionsleisteHoeren(ChatHoerer h) {
        AKTIONSLEISTE.add(h);
    }

    public static void weltHoeren(WeltHoerer h) {
        WELT.add(h);
    }

    /**
     * Are the mirrors running (init has run, not switched off with {@code -Dshokimod.pakete.zustand=aus})? Whoever relies on them
     * otherwise has to poll on their own.
     */
    public static boolean laeuft() {
        return initialisiert;
    }

    /**
     * Once at startup. The mirrors have to run along from the beginning of the connection, otherwise they miss the start; they cost
     * only a few table accesses per packet. With {@code -Dshokimod.pakete.zustand=aus} they stay completely off.
     */
    public static void init() {
        if (initialisiert || "aus".equalsIgnoreCase(System.getProperty("shokimod.pakete.zustand"))) {
            return;
        }
        initialisiert = true;
        PaketBus.init();
        anmelden();
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            alleLeeren();
            letzteWelt = null;
        });
    }

    /** Registers the mirrors on the bus (without Fabric events; also for tests). */
    static void anmelden() {
        PaketBus.abonnieren(ClientboundSystemChatPacket.class, PaketPhase.VOR, "Zustand Chat", PaketZustaende::chat);
        PaketBus.abonnieren(ClientboundSetDisplayObjectivePacket.class, PaketPhase.VOR, "Zustand Seitenleiste", (p, k) -> {
            if (PaketAnsicht.istSeitenleiste(p)) {
                SEITENLEISTE.anzeigeZiel(PaketAnsicht.anzeigeZielName(p));
            }
        });
        PaketBus.abonnieren(ClientboundSetObjectivePacket.class, PaketPhase.VOR, "Zustand Seitenleiste",
                (p, k) -> SEITENLEISTE.ziel(PaketAnsicht.zielName(p), Klartext.von(PaketAnsicht.zielTitel(p)), PaketAnsicht.zielMethode(p)));
        PaketBus.abonnieren(ClientboundSetScorePacket.class, PaketPhase.VOR, "Zustand Seitenleiste",
                (p, k) -> SEITENLEISTE.punkte(PaketAnsicht.punkteZiel(p), PaketAnsicht.punkteEintrag(p), PaketAnsicht.punkteWert(p),
                        PaketAnsicht.punkteText(p).map(Klartext::von).orElse(null)));
        PaketBus.abonnieren(ClientboundResetScorePacket.class, PaketPhase.VOR, "Zustand Seitenleiste",
                (p, k) -> SEITENLEISTE.punkteLoeschen(PaketAnsicht.loeschenEintrag(p), PaketAnsicht.loeschenZiel(p)));
        PaketBus.abonnieren(ClientboundSetPlayerTeamPacket.class, PaketPhase.VOR, "Zustand Teams", PaketZustaende::team);
        PaketBus.abonnieren(ClientboundPlayerInfoUpdatePacket.class, PaketPhase.VOR, "Zustand Tab-Liste", PaketZustaende::spielerInfo);
        PaketBus.abonnieren(ClientboundPlayerInfoRemovePacket.class, PaketPhase.VOR, "Zustand Tab-Liste", (p, k) -> {
            for (java.util.UUID id : PaketAnsicht.infoEntfernt(p)) {
                TAB_LISTE.entfernen(id);
            }
        });
        PaketBus.abonnieren(ClientboundTabListPacket.class, PaketPhase.VOR, "Zustand Tab-Liste",
                (p, k) -> TAB_LISTE.kopfUndFuss(PaketAnsicht.tabKopf(p), PaketAnsicht.tabFuss(p)));
        PaketBus.abonnieren(ClientboundLoginPacket.class, PaketPhase.VOR, "Zustand Welt", PaketZustaende::login);
        PaketBus.abonnieren(ClientboundRespawnPacket.class, PaketPhase.VOR, "Zustand Welt", PaketZustaende::respawn);
    }

    // ------------------------------------------------------------------ Processing

    private static void chat(ClientboundSystemChatPacket p, PaketKopf kopf) {
        List<ChatHoerer> hoerer = PaketAnsicht.aktionsleiste(p) ? AKTIONSLEISTE : CHAT;
        if (hoerer.isEmpty()) {
            return;
        }
        Component inhalt = PaketAnsicht.chatInhalt(p);
        String klartext = Klartext.von(inhalt);
        for (ChatHoerer h : hoerer) {
            try {
                h.bei(klartext, inhalt, kopf);
            } catch (Throwable t) {
                HoererFehler.melden("Chat", t);
            }
        }
    }

    private static void team(ClientboundSetPlayerTeamPacket p, PaketKopf kopf) {
        String name = PaketAnsicht.teamName(p);
        java.util.Set<String> betroffen = switch (PaketAnsicht.teamAktion(p)) {
            case ANLEGEN -> TEAMS.anlegen(name, PaketAnsicht.teamPraefix(p), PaketAnsicht.teamSuffix(p), PaketAnsicht.teamMitglieder(p));
            case ENTFERNEN -> TEAMS.entfernen(name);
            case AENDERN -> PaketAnsicht.teamHatParameter(p)
                    ? TEAMS.aendern(name, PaketAnsicht.teamPraefix(p), PaketAnsicht.teamSuffix(p)) : java.util.Set.of();
            case HINZU -> TEAMS.hinzu(name, PaketAnsicht.teamMitglieder(p));
            case WEG -> TEAMS.weg(name, PaketAnsicht.teamMitglieder(p));
        };
        if (!betroffen.isEmpty()) {
            SEITENLEISTE.teamGeaendert(betroffen);
            TAB_LISTE.teamsGeaendert();
        }
    }

    private static void spielerInfo(ClientboundPlayerInfoUpdatePacket p, PaketKopf kopf) {
        boolean neu = PaketAnsicht.hatAktion(p, ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER);
        boolean gelistet = PaketAnsicht.hatAktion(p, ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED);
        boolean modus = PaketAnsicht.hatAktion(p, ClientboundPlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE);
        boolean ordnung = PaketAnsicht.hatAktion(p, ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LIST_ORDER);
        boolean anzeige = PaketAnsicht.hatAktion(p, ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME);
        for (ClientboundPlayerInfoUpdatePacket.Entry e : PaketAnsicht.infoEintraege(p)) {
            java.util.UUID id = PaketAnsicht.infoId(e);
            if (neu) {
                TAB_LISTE.hinzufuegen(id, PaketAnsicht.infoName(e));
            }
            if (gelistet) {
                TAB_LISTE.gelistet(id, PaketAnsicht.infoGelistet(e));
            }
            if (modus) {
                TAB_LISTE.spielmodus(id, PaketAnsicht.infoZuschauer(e));
            }
            if (ordnung) {
                TAB_LISTE.ordnung(id, PaketAnsicht.infoOrdnung(e));
            }
            if (anzeige) {
                TAB_LISTE.anzeigename(id, PaketAnsicht.infoAnzeigename(e));
            }
        }
    }

    private static void login(ClientboundLoginPacket p, PaketKopf kopf) {
        alleLeeren();
        letzteWelt = PaketAnsicht.welt(p);
    }

    private static void respawn(ClientboundRespawnPacket p, PaketKopf kopf) {
        String welt = PaketAnsicht.welt(p);
        boolean neueWelt = !welt.equals(letzteWelt);
        if (neueWelt) {
            alleLeeren();
            letzteWelt = welt;
        }
        String art = PaketAnsicht.weltart(p);
        boolean zwischen = ZWISCHENWELT.equals(art);
        for (WeltHoerer h : WELT) {
            try {
                h.bei(art, zwischen, neueWelt, kopf);
            } catch (Throwable t) {
                HoererFehler.melden("Weltwechsel", t);
            }
        }
    }

    private static void alleLeeren() {
        SEITENLEISTE.leeren();
        TAB_LISTE.leeren();
        TEAMS.leeren();
    }

    /** For tests only. */
    static void zuruecksetzenFuerTests() {
        alleLeeren();
        SEITENLEISTE.hoererLeeren();
        TAB_LISTE.hoererLeeren();
        CHAT.clear();
        AKTIONSLEISTE.clear();
        WELT.clear();
        letzteWelt = null;
    }
}
