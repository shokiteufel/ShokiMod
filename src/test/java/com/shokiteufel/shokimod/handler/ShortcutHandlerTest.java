package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.Shortcut;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.IntPredicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tasten, die einen Befehl abschicken: welcher Druck wann gesendet wird. Der Stand der Tasten liegt in Mengen, die zwischen den
 * Abfragen bleiben, statt in Tabellen, die je Abfrage neu entstehen - gesendet wird dasselbe wie zuvor.
 */
class ShortcutHandlerTest {

    @BeforeEach
    void vergessen() {
        ShortcutHandler.reset();
    }

    private static Shortcut taste(int key, String command) {
        Shortcut s = new Shortcut();
        s.key = key;
        s.command = command;
        return s;
    }

    private static IntPredicate unten(Integer... keys) {
        Set<Integer> down = Set.of(keys);
        return down::contains;
    }

    /**
     * Der Weg davor, Zeile fuer Zeile: je Abfrage eine Liste, eine Tabelle Taste -> unten und eine Menge der gesehenen Tasten;
     * dazu die Warteschlange mit der Pause. Gegen ihn wird der neue Weg gehalten.
     */
    private static final class Davor {
        Map<Integer, Boolean> wasDown = new HashMap<>();
        final ArrayDeque<Shortcut> queued = new ArrayDeque<>();
        long lastSent = Long.MIN_VALUE / 2;
        int lastSentKey = 0;

        List<Shortcut> step(List<Shortcut> list, IntPredicate isDown, boolean canFire, long now) {
            return schedule(due(list, isDown, canFire), canFire, now);
        }

        List<Shortcut> due(List<Shortcut> list, IntPredicate isDown, boolean canFire) {
            List<Shortcut> out = new ArrayList<>();
            Map<Integer, Boolean> now = new HashMap<>();
            Set<Integer> seen = new HashSet<>();
            for (Shortcut shortcut : list) {
                if (shortcut == null || !shortcut.isActive() || !seen.add(shortcut.key)) continue;
                boolean down = isDown.test(shortcut.key);
                now.put(shortcut.key, down);
                boolean before = wasDown.getOrDefault(shortcut.key, false);
                if (down && !before && canFire) out.add(shortcut);
            }
            wasDown = now;
            return out;
        }

        List<Shortcut> schedule(List<Shortcut> pressed, boolean canFire, long now) {
            if (!canFire) {
                queued.clear();
                return List.of();
            }
            for (Shortcut press : pressed) {
                if (press.key == lastSentKey && now - lastSent < ShortcutHandler.GAP_MILLIS) continue;
                boolean waiting = false;
                for (Shortcut other : queued) {
                    if (other.key == press.key) {
                        waiting = true;
                        break;
                    }
                }
                if (!waiting) queued.add(press);
            }
            if (queued.isEmpty() || now - lastSent < ShortcutHandler.GAP_MILLIS) return List.of();
            Shortcut next = queued.poll();
            lastSent = now;
            lastSentKey = next.key;
            return List.of(next);
        }
    }

    // ------------------------------------------------------------------ die Regeln, einzeln

    @Test
    void einDruckSendetEinmalUndGehaltenNichtNoch() {
        Shortcut warp = taste(71, "/warp hub");
        List<Shortcut> list = List.of(warp);
        assertEquals(List.of(), ShortcutHandler.step(list, unten(), true, 1000));
        assertEquals(List.of(warp), ShortcutHandler.step(list, unten(71), true, 1010));
        assertEquals(List.of(), ShortcutHandler.step(list, unten(71), true, 1020));
        assertEquals(List.of(), ShortcutHandler.step(list, unten(71), true, 5000), "gehalten wird nichts wiederholt");
        assertEquals(List.of(), ShortcutHandler.step(list, unten(), true, 5010));
        assertEquals(List.of(warp), ShortcutHandler.step(list, unten(71), true, 5020), "losgelassen und neu gedrueckt");
    }

    @Test
    void mitOffenemFensterWirdNichtGesendetUndDieGehalteneTasteZaehltDanachNicht() {
        Shortcut warp = taste(71, "/warp hub");
        List<Shortcut> list = List.of(warp);
        assertEquals(List.of(), ShortcutHandler.step(list, unten(71), false, 1000));
        assertEquals(List.of(), ShortcutHandler.step(list, unten(71), true, 1010), "noch gehalten beim Schliessen: kein neuer Druck");
        assertEquals(List.of(), ShortcutHandler.step(list, unten(), true, 1020));
        assertEquals(List.of(warp), ShortcutHandler.step(list, unten(71), true, 1030));
    }

    @Test
    void jeTasteZaehltNurDerErsteAngeschalteteEintrag() {
        Shortcut aus = taste(71, "/aus");
        aus.enabled = false;
        Shortcut erster = taste(71, "/erster");
        Shortcut zweiter = taste(71, "/zweiter");
        Shortcut ohneText = taste(72, " ");
        Shortcut ohneTaste = taste(0, "/nichts");
        List<Shortcut> list = new ArrayList<>(List.of(aus, erster, zweiter, ohneText, ohneTaste));
        list.add(null);
        assertEquals(List.of(erster), ShortcutHandler.due(list, k -> true, true));
        assertEquals(List.of(), ShortcutHandler.due(list, k -> true, true));
    }

    @Test
    void einDruckInDerPauseWartetUndDerselbeZaehltNichtDoppelt() {
        Shortcut a = taste(65, "/a");
        Shortcut b = taste(66, "/b");
        List<Shortcut> list = List.of(a, b);
        assertEquals(List.of(a), ShortcutHandler.step(list, unten(65), true, 1000));
        // b in der Pause: wartet
        assertEquals(List.of(), ShortcutHandler.step(list, unten(65, 66), true, 1050));
        // a losgelassen und in der Pause noch einmal: derselbe Druck wie der eben gesendete
        assertEquals(List.of(), ShortcutHandler.step(list, unten(66), true, 1060));
        assertEquals(List.of(), ShortcutHandler.step(list, unten(65, 66), true, 1070));
        assertEquals(List.of(b), ShortcutHandler.step(list, unten(65, 66), true, 1000 + ShortcutHandler.GAP_MILLIS));
        assertEquals(List.of(), ShortcutHandler.step(list, unten(65, 66), true, 1000 + 3 * ShortcutHandler.GAP_MILLIS));
    }

    @Test
    void wasWartetVerfaelltWennEinFensterAufgeht() {
        Shortcut a = taste(65, "/a");
        Shortcut b = taste(66, "/b");
        List<Shortcut> list = List.of(a, b);
        assertEquals(List.of(a), ShortcutHandler.step(list, unten(65), true, 1000));
        assertEquals(List.of(), ShortcutHandler.step(list, unten(65, 66), true, 1050));
        assertEquals(List.of(), ShortcutHandler.step(list, unten(65, 66), false, 1060));
        assertEquals(List.of(), ShortcutHandler.step(list, unten(65, 66), true, 2000));
    }

    @Test
    void eineTasteDieAusDerListeVerschwindetIstDanachWiederNeu() {
        Shortcut a = taste(65, "/a");
        assertEquals(List.of(a), ShortcutHandler.due(List.of(a), unten(65), true));
        // Der Eintrag ist einen Durchgang lang aus: der Stand seiner Taste wird nicht weitergefuehrt
        a.enabled = false;
        assertEquals(List.of(), ShortcutHandler.due(List.of(a), unten(65), true));
        a.enabled = true;
        assertEquals(List.of(a), ShortcutHandler.due(List.of(a), unten(65), true), "wie zuvor: ohne Stand gilt die gehaltene Taste als neuer Druck");
    }

    @Test
    void brichtDieAbfrageAbBleibtDerAlteStand() {
        Shortcut a = taste(65, "/a");
        Shortcut b = taste(66, "/b");
        List<Shortcut> list = List.of(a, b);
        assertEquals(List.of(a), ShortcutHandler.due(list, unten(65), true));
        assertThrows(IllegalStateException.class, () -> ShortcutHandler.due(list, k -> {
            if (k == 66) throw new IllegalStateException("Tastatur");
            return false;
        }, true));
        // a galt vor dem Abbruch als unten und gilt weiter so: kein neuer Druck
        assertEquals(List.of(b), ShortcutHandler.due(list, unten(65, 66), true));
    }

    @Test
    void ohneDruckEntstehtKeineListe() {
        Shortcut a = taste(65, "/a");
        List<Shortcut> list = List.of(a);
        assertSame(List.of(), ShortcutHandler.due(list, unten(), true));
        assertSame(List.of(), ShortcutHandler.step(list, unten(), true, 1000));
        assertTrue(ShortcutHandler.step(list, unten(65), false, 1010).isEmpty());
    }

    // ------------------------------------------------------------------ gegen den Weg davor

    @Test
    void zufaelligeFolgenSendenDasselbeWieDerWegDavor() {
        Random zufall = new Random(2740);
        int[] tasten = {65, 66, 67, 71, 290, 341, -5, 1, 3};
        for (int lauf = 0; lauf < 200; lauf++) {
            ShortcutHandler.reset();
            Davor davor = new Davor();
            List<Shortcut> alle = new ArrayList<>();
            int anzahl = zufall.nextInt(7);
            for (int i = 0; i < anzahl; i++) {
                if (zufall.nextInt(12) == 0) {
                    alle.add(null);
                    continue;
                }
                Shortcut s = taste(zufall.nextInt(9) == 0 ? 0 : tasten[zufall.nextInt(tasten.length)], zufall.nextInt(9) == 0 ? "" : "/befehl " + i);
                s.enabled = zufall.nextInt(6) != 0;
                alle.add(s);
            }
            long jetzt = 10_000;
            Set<Integer> down = new HashSet<>();
            for (int schritt = 0; schritt < 120; schritt++) {
                jetzt += zufall.nextInt(4) == 0 ? 50 + zufall.nextInt(300) : zufall.nextInt(20);
                // Ein paar Tasten wechseln ihren Stand
                for (int k = zufall.nextInt(3); k > 0; k--) {
                    int key = tasten[zufall.nextInt(tasten.length)];
                    if (!down.remove(key)) down.add(key);
                }
                // Selten aendert sich die Liste selbst: ein Eintrag geht an oder aus, wechselt die Taste, oder die Liste ist leer
                List<Shortcut> liste = alle;
                int wurf = zufall.nextInt(30);
                if (wurf == 0 && !alle.isEmpty()) {
                    Shortcut s = alle.get(zufall.nextInt(alle.size()));
                    if (s != null) s.enabled = !s.enabled;
                } else if (wurf == 1 && !alle.isEmpty()) {
                    Shortcut s = alle.get(zufall.nextInt(alle.size()));
                    if (s != null) s.key = tasten[zufall.nextInt(tasten.length)];
                } else if (wurf == 2) {
                    liste = List.of();
                }
                boolean canFire = zufall.nextInt(8) != 0;
                Set<Integer> stand = new HashSet<>(down);
                List<Shortcut> erwartet = davor.step(liste, stand::contains, canFire, jetzt);
                List<Shortcut> gesendet = ShortcutHandler.step(liste, stand::contains, canFire, jetzt);
                assertEquals(erwartet.size(), gesendet.size(), "Lauf " + lauf + ", Schritt " + schritt);
                for (int i = 0; i < erwartet.size(); i++) {
                    assertSame(erwartet.get(i), gesendet.get(i), "Lauf " + lauf + ", Schritt " + schritt);
                }
            }
        }
    }
}
