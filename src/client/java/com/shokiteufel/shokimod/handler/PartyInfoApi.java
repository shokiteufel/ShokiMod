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
 * Hypixel's Mod API as a source for the party (optional): If the Fabric mod "Hypixel Mod API" is installed, the mod asks Hypixel itself whether you are in a party and which role each member
 * has (leader, moderator, member). Without it nothing changes: everything runs via the chat as before.
 *
 * <p>Request from the user (7.12., after my list of what the Mod API could improve): "ja bau das bei 0" (the Mod API as an optional dependency), plus "ok, auch als Nicht-Lead steht Player Kick".
 * Read at Skysoft ({@code HypixelPartyApi}): packet {@code ServerboundPartyInfoPacket}, answer {@code ClientboundPartyInfoPacket} with UUID and role per member; it is asked on the Hello packet,
 * every 30 seconds and after every party message, never more often than every 5 seconds. Own work: no classes of the Mod API in this class (they are only in {@link PartyInfoBridge}, which is only
 * loaded when the Fabric mod is there), an error while registering turns the source off instead of disturbing the mod, the state is an immutable value.
 *
 * <p>Only with a feature that needs the information ({@link FeatureGate#partyInfoApi()}) and only in SkyBlock; otherwise the mod never asks.
 */
public final class PartyInfoApi {

    /** The roles in a party, as Hypixel names them */
    public enum Role { LEADER, MOD, MEMBER }

    /**
     * What Hypixel said last.
     *
     * @param loaded  whether an answer has already arrived (otherwise nothing is known)
     * @param inParty whether you are in a party
     * @param members the role per UUID (empty without a party)
     */
    public record State(boolean loaded, boolean inParty, Map<UUID, Role> members) {
        static final State EMPTY = new State(false, false, Map.of());

        /** The role of this UUID or null if it is not in the party (or the role is unknown) */
        public Role roleOf(UUID id) {
            return id == null ? null : members.get(id);
        }
    }

    /** The ID of the Fabric mod "Hypixel Mod API" */
    public static final String MOD_ID = "hypixel-mod-api";
    /** Never ask more often than every five seconds (the value from Skysoft) */
    static final long COOLDOWN_MILLIS = 5_000L;
    /** Ask every thirty seconds even without a message (the value from Skysoft) */
    static final long REFRESH_MILLIS = 30_000L;
    /** After a party message, wait briefly until Hypixel has changed the party itself */
    static final long AFTER_LINE_MILLIS = 500L;

    /** How a question turned out */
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

    /** The last information from Hypixel (empty as long as there is none) */
    public static State state() {
        return state;
    }

    // ------------------------------------------------------------------ pure (for tests)

    /**
     * Pure: May "Player Kick" be in the menu? Only not if Hypixel has said that you are in a party and only a member yourself (neither leader nor moderator). If nothing is known
     * (no answer, no party, your own UUID or role missing), it is there as before: Hypixel then says itself when it does not work.
     */
    static boolean kickAllowed(State s, UUID self) {
        if (s == null || !s.loaded() || !s.inParty() || self == null) return true;
        return s.roleOf(self) != Role.MEMBER;
    }

    /** Pure: The role for the name in the packet ("LEADER", "MOD", "MEMBER"); null if the name is unknown (a new role at Hypixel must not hide anything) */
    static Role roleNamed(String name) {
        if (name == null) return null;
        return switch (name) {
            case "LEADER" -> Role.LEADER;
            case "MOD" -> Role.MOD;
            case "MEMBER" -> Role.MEMBER;
            default -> null;
        };
    }

    /** Pure: When is it asked again? After a question in thirty seconds, after a rejected one (too early) as soon as it is possible again, after an error in five seconds */
    static long nextAfter(Result result, long now, long lastRequest) {
        return switch (result) {
            case SENT -> now + REFRESH_MILLIS;
            case COOLDOWN -> lastRequest + COOLDOWN_MILLIS;
            case FAILED -> now + COOLDOWN_MILLIS;
        };
    }

    // ------------------------------------------------------------------ for the features

    /** May "Player Kick" be in the party box menu now? Without the switch "Kick by role" always */
    public static boolean kickAllowed() {
        return !FeatureGate.partyKickByRole() || kickAllowed(state, selfUuid());
    }

    /** The mod has read a party message (join, leave, role ...): ask again soon */
    public static void partyLineSeen() {
        long soon = System.currentTimeMillis() + AFTER_LINE_MILLIS;
        if (nextRefreshAt > soon) nextRefreshAt = soon;
    }

    // ------------------------------------------------------------------ timing and packets

    private static void tick(Minecraft client) {
        if (client.player == null) return;
        if (!FeatureGate.partyInfoApi() || !modLoaded() || bridgeFailed) {
            if (state != State.EMPTY) reset();
            return;
        }
        if (!ensureBridge() || !GameState.Server.isSkyblock()) return;
        // Party from Hypixel: apply the information to the party list (check every tick until all names are there)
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

    /** Registers the handlers with the Mod API, once - only here is {@link PartyInfoBridge} loaded. An error (different version of the Mod API) turns the source off for this session */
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

    /** Called by {@link PartyInfoBridge} when Hypixel reports in (Hello packet): ask right away if the mod needs it */
    static void onHello() {
        nextRefreshAt = 0L;
    }

    /** Called by {@link PartyInfoBridge}: Hypixel's answer to the question about the party */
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

    /** Forget everything: connection ended, switch off, mod no longer there */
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
