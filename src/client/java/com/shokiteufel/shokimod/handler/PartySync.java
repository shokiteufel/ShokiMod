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
 * Fragt die Party einmal selbst ab, wenn die Mod sie nicht kennt (Guild / Party > Party > Read party on join) - fuer den Party-Kasten und Odin > Hide Players > Only party members.
 *
 * <p>Herkunft der Idee: Skysoft ({@code PartyDisplay}, {@code HypixelPartyApi}). Skysoft fragt Hypixels Mod-API nach den UUIDs der Party (alle 30 Sekunden und nach jeder Party-Meldung),
 * bekommt die Namen aber nur fuer Leute, die in derselben Lobby auf der Tab-Liste stehen; fuer die anderen schickt es selbst {@code /party list} und blendet die Antwort aus. Die Mod-API
 * braucht eine zusaetzliche Mod und eine neue Abhaengigkeit - hier wird zuerst nur der zweite Teil uebernommen (der erste folgt seit 2.13.13 als "Party from Hypixel" - dann ist die Party meist schon bekannt, ehe hier gefragt wird): Weiss {@link PartyRoster} nach dem Betreten von SkyBlock noch nichts (nichts
 * gesehen, kein Beitritt, keine Liste), kommt einmal {@code /party list}; seine Antwort liest die Mod wie jede andere Party-Zeile und blendet sie dann aus ({@link PartyListCapture}).
 * Danach halten die Chatzeilen (Beitritt, Austritt, Rauswurf, Uebergabe, Verbindung weg) die Liste auf dem Laufenden.
 *
 * <p>Nur wenn der Kasten oder "Only party members" an ist und "Read party on join" auch; nur in SkyBlock, fuenf Sekunden nach dem Betreten (die Seitenleiste braucht Zeit), einmal je
 * Verbindung. Kommt keine Antwort, bleibt die Liste unbekannt - es gibt keinen zweiten Versuch.
 */
public final class PartySync {

    /** Wie lange SkyBlock stehen muss, ehe gefragt wird (Ticks): fuenf Sekunden */
    static final int SETTLE_TICKS = 100;
    /** So lange wartet das Fenster auf die Antwort */
    static final long WINDOW_MILLIS = 3_000L;

    private static final PartyListCapture CAPTURE = new PartyListCapture();
    private static boolean asked = false;
    private static int settled = 0;

    private PartySync() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(PartySync::tick);
        // Eine neue Verbindung: die Party kann sich geaendert haben, solange man weg war
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
    }

    /** Alles zurueck auf "nichts gewusst, noch nicht gefragt" */
    static void reset() {
        asked = false;
        settled = 0;
        CAPTURE.stop();
        PartyRoster.INSTANCE.clear();
    }

    /** Rein: Muss jetzt gefragt werden? Nur wenn die Party unbekannt ist, noch nicht gefragt wurde und SkyBlock lange genug steht */
    static boolean shouldAsk(boolean known, boolean alreadyAsked, boolean inSkyblock, int settledTicks) {
        return !known && !alreadyAsked && inSkyblock && settledTicks >= SETTLE_TICKS;
    }

    private static void tick(Minecraft client) {
        // Die billigste Frage zuerst: ist die Funktion aus, kostet der Tick eine Abfrage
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

    /** Vom Chat-Weg gerufen, nachdem die Zeile gelesen ist: ist sie die Antwort auf die eigene Abfrage? Dann weg damit */
    public static boolean hides(String plain) {
        return CAPTURE.isActive() && CAPTURE.hides(plain, System.currentTimeMillis());
    }
}
