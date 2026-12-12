package com.shokiteufel.shokimod.session;

import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

/**
 * Start and end of a Safari run, and the forwarding of chat lines.
 *
 * A run starts when you enter the Safari after having been away for a while - so
 * a short trip to the merchant does not count as a new run. It ends when you are away
 * and nothing has happened for a longer time; otherwise a break at the edge of the
 * area would cut the run off.
 */
public final class SessionManager {

    /** How long you must have been away for the return to start a new run */
    private static final int AWAY_TICKS_FOR_NEW_RUN = 100;
    /** How long you must be away before a run may end at all */
    private static final int AWAY_TICKS_BEFORE_END = 40;
    /** And how long it must have been quiet during that time */
    private static final long QUIET_MILLIS_BEFORE_END = 60_000L;

    private static SafariSession current = null;
    private static SafariSession last = null;
    private static int ticksAway = AWAY_TICKS_FOR_NEW_RUN;
    private static boolean arrivalStartsRun = true;
    private static long lastEventMillis = 0L;

    private SessionManager() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> tick());
    }

    public static SafariSession current() {
        return current;
    }

    /** The current run, otherwise the last one - for the display after leaving */
    public static SafariSession currentOrLast() {
        return current != null ? current : last;
    }

    public static void reset() {
        current = null;
        last = null;
        ticksAway = AWAY_TICKS_FOR_NEW_RUN;
        arrivalStartsRun = true;
    }

    private static String selfName() {
        Minecraft client = Minecraft.getInstance();
        return client.getUser() == null ? null : client.getUser().getName();
    }

    private static void tick() {
        if (!ModConfig.INSTANCE.safari.trackRuns) return;

        if (GameState.Server.isSafari()) {
            if (ticksAway >= AWAY_TICKS_FOR_NEW_RUN) arrivalStartsRun = true;
            ticksAway = 0;
            if (arrivalStartsRun) {
                arrivalStartsRun = false;
                startSession();
            }
            return;
        }

        ticksAway++;
        if (current == null) return;
        if (System.currentTimeMillis() - lastEventMillis < QUIET_MILLIS_BEFORE_END) return;
        if (ticksAway < AWAY_TICKS_BEFORE_END) return;
        endSession();
    }

    private static void startSession() {
        if (current != null) endSession();
        current = new SafariSession(selfName(), System.currentTimeMillis());
        lastEventMillis = System.currentTimeMillis();
    }

    private static void endSession() {
        if (current == null) return;
        current.end(System.currentTimeMillis());
        last = current;
        current = null;
    }

    /** Called on a world change: the run belongs to the world being left */
    public static void onWorldChange() {
        endSession();
        ticksAway = AWAY_TICKS_FOR_NEW_RUN;
        arrivalStartsRun = true;
    }

    /**
     * @param formatted the line with colour codes, as it appears in chat
     */
    public static void onChatMessage(String formatted) {
        if (!ModConfig.INSTANCE.safari.trackRuns) return;

        String text = ChatParser.clean(formatted);
        // Lines typed by players must not trigger anything
        if (ChatParser.playerSaid(text)) return;

        ChatParser.Event event = ChatParser.parse(text, selfName());
        if (event == null) return;

        lastEventMillis = System.currentTimeMillis();

        if (event.type() == ChatParser.Type.ENTERED_SAFARI) {
            startSession();
            return;
        }

        if (current == null) startSession();

        switch (event.type()) {
            case OWN_CATCH -> current.record(null, event.critter(), event.shards());
            case SHARED_CATCH -> current.record(event.catcher(), event.critter(), event.shards());
            case ATTEMPT -> current.countAttempt();
            default -> {
            }
        }
    }
}
