package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.chat.PartyListCapture;
import com.shokiteufel.shokimod.chat.PartyRoster;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;

/**
 * Queries the party once on its own if the mod does not know it (Guild / Party > Party > Read party on join) - for the party box and Odin > Hide Players > Only party members.
 *
 * <p>Origin of the idea: Skysoft ({@code PartyDisplay}, {@code HypixelPartyApi}). Skysoft asks Hypixel's Mod API for the UUIDs of the party (every 30 seconds and after every party message),
 * but only gets the names for people who are on the tab list in the same lobby; for the others it sends {@code /party list} itself and hides the answer. The Mod API
 * needs an additional mod and a new dependency - here only the second part is adopted at first (the first follows since 2.13.13 as "Party from Hypixel" - then the party is usually already known before it is asked here): If {@link PartyRoster} still knows nothing after entering SkyBlock (nothing
 * seen, no join, no list), a {@code /party list} is sent once; the mod reads its answer like any other party line and then hides it ({@link PartyListCapture}).
 * After that the chat lines (join, leave, kick, transfer, disconnect) keep the list up to date.
 *
 * <p>Only if the box or "Only party members" is on and "Read party on join" too; only in SkyBlock, five seconds after entering (the sidebar needs time), once per
 * connection. If no answer comes, the list stays unknown - there is no second attempt.
 */
public final class PartySync {

    /** How long SkyBlock must have been up before asking (ticks): five seconds */
    static final int SETTLE_TICKS = 100;
    /** This long the window waits for the answer */
    static final long WINDOW_MILLIS = 3_000L;

    private static final PartyListCapture CAPTURE = new PartyListCapture();
    private static boolean asked = false;
    private static int settled = 0;

    private PartySync() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(PartySync::tick);
        // A new connection: the party may have changed while you were away
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
    }

    /** Everything back to "knew nothing, not asked yet" */
    static void reset() {
        asked = false;
        settled = 0;
        CAPTURE.stop();
        PartyRoster.INSTANCE.clear();
    }

    /** Pure: Does it have to be asked now? Only if the party is unknown, has not been asked yet and SkyBlock has been up long enough */
    static boolean shouldAsk(boolean known, boolean alreadyAsked, boolean inSkyblock, int settledTicks) {
        return !known && !alreadyAsked && inSkyblock && settledTicks >= SETTLE_TICKS;
    }

    private static void tick(Minecraft client) {
        // The cheapest question first: if the feature is off, the tick costs one check
        if (!FeatureGate.partyAutoList()) return;
        if (asked || PartyRoster.INSTANCE.isKnown()) return;
        if (client.level == null || client.player == null || client.getConnection() == null || !GameState.Server.isSkyblock()) {
            settled = 0;
            return;
        }
        settled++;
        if (!shouldAsk(false, false, true, settled)) return;
        asked = true;
        CAPTURE.start(System.currentTimeMillis(), WINDOW_MILLIS);
        ShokiMod.LOGGER.info("[Party] the party is not known yet: asking once with /party list (the answer is hidden)");
        client.getConnection().sendCommand("party list");
    }

    /** Called from the chat path after the line has been read: is it the answer to our own query? Then away with it */
    public static boolean hides(String plain) {
        return CAPTURE.isActive() && CAPTURE.hides(plain, System.currentTimeMillis());
    }
}
