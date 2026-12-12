package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.ForgeTracker.Row;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Schiggy's real history of the Forge widget (recording 09.11.2026, 13:16 to 13:34, seven slots Glacite Amalgamation, first while
 * ghost farming with the Gauntlet, then idle) is played to the box the way the tab delivered it - and the box is queried
 * four times per second, as the screen does. Schiggy had reported: "the seconds should run down smoothly again,
 * not every 3 seconds".
 */
class ForgeReplayTest {

    private static final String DATEI = "/forge/schiggy-20261109-forge-tab.tsv";
    private static final long SCHRITT = 250L;
    /** 13:19:00 and 13:21:15 on the recording's clock */
    private static final long UM_1319 = 1_794_226_740_000L;
    private static final long UM_1321 = 1_794_226_875_000L;
    /** The farming: from the first measurement until shortly before the idle phase around 13:20 */
    private static final long FARMEN_VON = 1_794_226_680_000L; // 13:18:00
    private static final long FARMEN_BIS = 1_794_226_790_000L; // 13:19:50

    private record Ereignis(long t, List<String> zeilen) {
    }

    @BeforeEach
    void frischeConfig() {
        ModConfig.INSTANCE = new ModConfig();
        ForgeTracker.speichern = () -> {
        };
        ForgeTracker.forget();
    }

    private static List<Ereignis> laden() throws Exception {
        List<Ereignis> out = new ArrayList<>();
        try (InputStream in = ForgeReplayTest.class.getResourceAsStream(DATEI)) {
            assertNotNull(in, DATEI);
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = r.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] teile = line.split("\t", 3);
                long t = Long.parseLong(teile[1]);
                // The tab delivers the slots of one round within a few milliseconds: that is one event
                if (out.isEmpty() || t - out.get(out.size() - 1).t() > 10L) out.add(new Ereignis(t, new ArrayList<>()));
                out.get(out.size() - 1).zeilen().add(teile[2]);
            }
        }
        return out;
    }

    /** What stands out when querying */
    private static final class Messung {
        final long[] letzte = new long[ForgeTab.MAX_SLOTS + 1];
        final long[] angezeigt = new long[ForgeTab.MAX_SLOTS + 1];
        final long[] letzteAenderung = new long[ForgeTab.MAX_SLOTS + 1];
        long letztesEreignis;
        long maxHoch;
        String hochWo = "";
        long maxRunter;
        String runterWo = "";
        long laengsterStillstand;
        String stillWo = "";
        int ausserhalb;
        String ausserhalbWo = "";
        final List<long[]> tempi = new ArrayList<>();

        Messung() {
            Arrays.fill(letzte, -1L);
        }

        void abfragen(long t) {
            for (Row row : ForgeTracker.rows(t)) {
                if (row.empty() || row.ready()) continue;
                int s = row.slot();
                long rest = row.remainingMs();
                if (letzte[s] >= 0L) {
                    long diff = rest - letzte[s];
                    if (diff > maxHoch) {
                        maxHoch = diff;
                        hochWo = "Platz " + s + " at +" + (t - 1_794_226_612_615L) + " ms";
                    }
                    if (-diff > maxRunter) {
                        maxRunter = -diff;
                        runterWo = "Platz " + s + " at +" + (t - 1_794_226_612_615L) + " ms";
                    }
                    if (rest != letzte[s]) letzteAenderung[s] = t;
                }
                if (letzteAenderung[s] == 0L) letzteAenderung[s] = t;
                // Standstill of the display during farming (the time is running there, after all)
                if (t >= FARMEN_VON && t <= FARMEN_BIS && t - letzteAenderung[s] > laengsterStillstand) {
                    laengsterStillstand = t - letzteAenderung[s];
                    stillWo = "Platz " + s + " at +" + (t - 1_794_226_612_615L) + " ms";
                }
                letzte[s] = rest;
                // As long as the tab is fresh, the remaining time lies within the range its display allows - at the top it may, after a
                // change of pace, stay over for one more change (the display then glides downwards instead of jumping)
                if (t - letztesEreignis <= 5_000L && angezeigt[s] > 0L) {
                    long[] g = ForgeTab.spanne(angezeigt[s]);
                    if (rest < g[0] || rest > g[1] + (g[1] - g[0])) {
                        if (ausserhalb++ == 0) {
                            ausserhalbWo = "Platz " + s + " at +" + (t - 1_794_226_612_615L) + " ms: " + rest + " ausserhalb "
                                    + g[0] + ".." + g[1];
                        }
                    }
                }
            }
            tempi.add(new long[] {t, Math.round(ForgeTracker.tempo() * 1000.0)});
        }

        double tempoBei(long t) {
            double out = 1.0;
            for (long[] e : tempi) {
                if (e[0] > t) break;
                out = e[1] / 1000.0;
            }
            return out;
        }

        @Override
        public String toString() {
            return "up " + maxHoch + " ms (" + hochWo + "), down " + maxRunter + " ms (" + runterWo + "), longest standstill "
                    + laengsterStillstand + " ms (" + stillWo + "), outside the range " + ausserhalb + " (" + ausserhalbWo + ")";
        }
    }

    private static Messung abspielen() throws Exception {
        List<Ereignis> events = laden();
        Messung m = new Messung();
        String[] aktuell = new String[ForgeTab.MAX_SLOTS + 1];
        long now = events.get(0).t();
        for (Ereignis e : events) {
            // Between events the scanner reads the unchanged list every tick (sign of life). A gap of more than one and a half
            // minutes is not a standstill of the display - when idle it changes every minute - but the widget was gone (here: Schiggy was not
            // in the mines, 13:26 to 13:34): three seconds after the last event the list changes without the widget.
            boolean weg = m.letztesEreignis > 0L && e.t() - m.letztesEreignis > 90_000L;
            boolean wegGemeldet = false;
            for (long t = now; t < e.t(); t += SCHRITT) {
                if (weg && t >= m.letztesEreignis + 3_000L) {
                    if (!wegGemeldet) {
                        ForgeTracker.widgetWeg();
                        wegGemeldet = true;
                    }
                } else {
                    ForgeTracker.lebenszeichen(t);
                }
                m.abfragen(t);
            }
            for (String zeile : e.zeilen()) {
                if (zeile.startsWith("Forges:")) continue;
                aktuell[Character.digit(zeile.charAt(0), 10)] = zeile;
            }
            List<String> widget = new ArrayList<>();
            widget.add("Forges:");
            for (String z : aktuell) if (z != null) widget.add(z);
            List<ForgeTab.Slot> slots = ForgeTab.parse(widget);
            for (ForgeTab.Slot s : slots) m.angezeigt[s.number()] = s.shownMs();
            ForgeTracker.processSlots(slots, e.t());
            m.letztesEreignis = e.t();
            m.abfragen(e.t());
            now = e.t() + SCHRITT;
        }
        return m;
    }

    @Test
    void theRealSeriesCountsDownWithoutJumps() throws Exception {
        Messung m = abspielen();
        // Never upwards, and a single step (a quarter second) never more than two seconds downwards
        assertTrue(m.maxHoch <= 1000L, m.toString());
        assertTrue(m.maxRunter <= 2500L, m.toString());
        assertEquals(0, m.ausserhalb, m.toString());
    }

    @Test
    void theDisplayKeepsMovingWhileFarming() throws Exception {
        Messung m = abspielen();
        // During farming the display of a slot never stands still longer than the tab delays its lines: a change arrives up to three seconds
        // later than it happened - until then the display waits at the lower limit instead of running ahead
        assertTrue(m.laengsterStillstand <= 4000L, m.toString());
    }

    @Test
    void theTempoIsMeasuredFromTheFlips() throws Exception {
        Messung m = abspielen();
        // While farming the display jumps by one minute every 21 to 27 seconds (about 2.5x), when idle every 60 (single)
        double farmen = m.tempoBei(UM_1319);
        double ruhe = m.tempoBei(UM_1321);
        assertTrue(farmen > 1.8 && farmen < 3.2, "pace while farming: " + farmen);
        assertTrue(ruhe > 0.8 && ruhe < 1.5, "pace when idle: " + ruhe);
    }
}
