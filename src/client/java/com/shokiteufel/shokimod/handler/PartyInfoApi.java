package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.util.Map;
import java.util.UUID;

/**
 * Hypixels Mod API als Quelle fuer die Party (optional): Ist die Fabric-Mod "Hypixel Mod API" installiert, fragt die Mod Hypixel selbst, ob man in einer Party ist und welche Rolle jedes Mitglied
 * hat (Leiter, Moderator, Mitglied). Ohne sie aendert sich nichts: alles laeuft wie bisher ueber den Chat.
 *
 * <p>Wunsch des Users (7.12., nach meiner Liste, was die Mod API verbessern koennte): "ja bau das bei 0" (die Mod API als optionale Abhaengigkeit), dazu "ok, auch als Nicht-Lead steht Player Kick".
 * Gelesen bei Skysoft ({@code HypixelPartyApi}): Paket {@code ServerboundPartyInfoPacket}, Antwort {@code ClientboundPartyInfoPacket} mit UUID und Rolle je Mitglied; gefragt wird beim Hello-Paket,
 * alle 30 Sekunden und nach jeder Party-Meldung, nie oefter als alle 5 Sekunden. Eigene Arbeit: keine Klassen der Mod API in dieser Klasse (die stehen nur in {@link PartyInfoBridge}, die erst
 * geladen wird, wenn die Fabric-Mod da ist), ein Fehler beim Anmelden schaltet die Quelle ab statt die Mod zu stoeren, der Zustand ist ein unveraenderlicher Wert.
 *
 * <p>Nur mit einer Funktion, die die Auskunft braucht ({@link FeatureGate#partyInfoApi()}) und nur in SkyBlock; sonst fragt die Mod nie.
 */
public final class PartyInfoApi {

    /** Die Rollen in einer Party, wie Hypixel sie nennt */
    public enum Role { LEADER, MOD, MEMBER }

    /**
     * Was Hypixel zuletzt gesagt hat.
     *
     * @param loaded  ob schon eine Antwort da war (sonst ist nichts bekannt)
     * @param inParty ob man in einer Party ist
     * @param members die Rolle je UUID (leer ohne Party)
     */
    public record State(boolean loaded, boolean inParty, Map<UUID, Role> members) {
        static final State EMPTY = new State(false, false, Map.of());

        /** Die Rolle dieser UUID oder null, wenn sie nicht in der Party steht (oder die Rolle unbekannt ist) */
        public Role roleOf(UUID id) {
            return id == null ? null : members.get(id);
        }
    }

    /** Die Kennung der Fabric-Mod "Hypixel Mod API" */
    public static final String MOD_ID = "hypixel-mod-api";
    /** Nie oefter fragen als alle fuenf Sekunden (der Wert von Skysoft) */
    static final long COOLDOWN_MILLIS = 5_000L;
    /** Auch ohne Meldung alle dreissig Sekunden fragen (der Wert von Skysoft) */
    static final long REFRESH_MILLIS = 30_000L;
    /** Nach einer Party-Meldung kurz warten, bis Hypixel die Party selbst geaendert hat */
    static final long AFTER_LINE_MILLIS = 500L;

    /** Wie eine Frage ausging */
    enum Result { SENT, COOLDOWN, FAILED }

    private static volatile State state = State.EMPTY;
    private static boolean bridgeReady = false;
    private static boolean bridgeFailed = false;
    private static long lastRequestAt = 0L;
    private static long nextRefreshAt = 0L;
    private static String lastLog = "";

    private PartyInfoApi() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(PartyInfoApi::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
    }

    /** Die letzte Auskunft von Hypixel (leer, solange keine da ist) */
    public static State state() {
        return state;
    }

    // ------------------------------------------------------------------ rein (fuer Pruefungen)

    /**
     * Rein: Darf "Player Kick" im Menue stehen? Nur dann nicht, wenn Hypixel gesagt hat, dass man in einer Party ist und selbst nur Mitglied (weder Leiter noch Moderator). Ist nichts bekannt
     * (keine Antwort, keine Party, die eigene UUID oder Rolle fehlt), steht es wie bisher: Hypixel sagt dann selbst, wenn es nicht geht.
     */
    static boolean kickAllowed(State s, UUID self) {
        if (s == null || !s.loaded() || !s.inParty() || self == null) return true;
        return s.roleOf(self) != Role.MEMBER;
    }

    /** Rein: Die Rolle zum Namen im Paket ("LEADER", "MOD", "MEMBER"); null, wenn der Name unbekannt ist (eine neue Rolle bei Hypixel darf nichts verstecken) */
    static Role roleNamed(String name) {
        if (name == null) return null;
        return switch (name) {
            case "LEADER" -> Role.LEADER;
            case "MOD" -> Role.MOD;
            case "MEMBER" -> Role.MEMBER;
            default -> null;
        };
    }

    /** Rein: Wann wird wieder gefragt? Nach einer Frage in dreissig Sekunden, nach einer abgelehnten (zu frueh) sobald es wieder geht, nach einem Fehler in fuenf Sekunden */
    static long nextAfter(Result result, long now, long lastRequest) {
        return switch (result) {
            case SENT -> now + REFRESH_MILLIS;
            case COOLDOWN -> lastRequest + COOLDOWN_MILLIS;
            case FAILED -> now + COOLDOWN_MILLIS;
        };
    }

    // ------------------------------------------------------------------ fuer die Funktionen

    /** Darf "Player Kick" jetzt im Menue des Party-Kastens stehen? Ohne den Schalter "Kick by role" immer */
    public static boolean kickAllowed() {
        return !FeatureGate.partyKickByRole() || kickAllowed(state, selfUuid());
    }

    /** Die Mod hat eine Party-Meldung gelesen (Beitritt, Austritt, Rolle ...): bald neu fragen */
    public static void partyLineSeen() {
        long soon = System.currentTimeMillis() + AFTER_LINE_MILLIS;
        if (nextRefreshAt > soon) nextRefreshAt = soon;
    }

    // ------------------------------------------------------------------ Takt und Pakete

    private static void tick(Minecraft client) {
        if (client.player == null) return;
        if (!FeatureGate.partyInfoApi() || !modLoaded() || bridgeFailed) {
            if (state != State.EMPTY) reset();
            return;
        }
        if (!ensureBridge() || !GameState.Server.isSkyblock()) return;
        // Party from Hypixel: die Auskunft in die Liste der Party uebernehmen (jeden Tick nachsehen, bis alle Namen da sind)
        if (FeatureGate.partyFromHypixel()) PartyApiRoster.sync(client);
        long now = System.currentTimeMillis();
        if (now < nextRefreshAt) return;
        Result result = request(now);
        nextRefreshAt = nextAfter(result, now, lastRequestAt);
    }

    private static boolean modLoaded() {
        try {
            return FabricLoader.getInstance().isModLoaded(MOD_ID);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** Meldet die Handler bei der Mod API an, einmal - erst hier wird {@link PartyInfoBridge} geladen. Ein Fehler (andere Fassung der Mod API) schaltet die Quelle fuer diese Sitzung ab */
    private static boolean ensureBridge() {
        if (bridgeReady) return true;
        try {
            PartyInfoBridge.register();
            bridgeReady = true;
            ShokiMod.LOGGER.info("[PartyInfoApi] Hypixel Mod API found: the party comes from Hypixel");
            return true;
        } catch (RuntimeException | LinkageError e) {
            bridgeFailed = true;
            ShokiMod.LOGGER.warn("[PartyInfoApi] could not use the Hypixel Mod API, the party stays with the chat: {}", e.toString());
            return false;
        }
    }

    private static Result request(long now) {
        if (now - lastRequestAt < COOLDOWN_MILLIS) return Result.COOLDOWN;
        try {
            PartyInfoBridge.request();
            lastRequestAt = now;
            return Result.SENT;
        } catch (RuntimeException | LinkageError e) {
            ShokiMod.LOGGER.warn("[PartyInfoApi] asking for the party failed: {}", e.toString());
            return Result.FAILED;
        }
    }

    /** Von {@link PartyInfoBridge} gerufen, wenn Hypixel sich meldet (Hello-Paket): gleich fragen, wenn die Mod es braucht */
    static void onHello() {
        nextRefreshAt = 0L;
    }

    /** Von {@link PartyInfoBridge} gerufen: Hypixels Antwort auf die Frage nach der Party */
    static void update(boolean inParty, Map<UUID, Role> members) {
        State next = new State(true, inParty, inParty ? Map.copyOf(members) : Map.of());
        state = next;
        UUID self = selfUuid();
        String summary = inParty ? "in a party, " + next.members().size() + " members, own role " + next.roleOf(self) : "not in a party";
        if (!summary.equals(lastLog)) {
            lastLog = summary;
            ShokiMod.LOGGER.info("[PartyInfoApi] Hypixel says: {}", summary);
        }
    }

    /** Alles vergessen: Verbindung zu Ende, Schalter aus, Mod nicht mehr da */
    static void reset() {
        state = State.EMPTY;
        PartyApiRoster.reset();
        lastRequestAt = 0L;
        nextRefreshAt = 0L;
        lastLog = "";
    }

    private static UUID selfUuid() {
        Minecraft client = Minecraft.getInstance();
        return client == null || client.getUser() == null ? null : client.getUser().getProfileId();
    }
}
