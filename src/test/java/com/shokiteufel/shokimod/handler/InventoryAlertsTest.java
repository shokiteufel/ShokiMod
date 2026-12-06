package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Rare Loot: Der Alarm des Inventarwegs und die Chatzeile desselben Funds (Meldung des Users 5.12.: "bei einem einzelnen boss kam jetzt 2x Loot nachricht und danach dann Doubled").
 * Mob-Beute kommt zuerst ins Inventar, die Chatzeile ein bis zwei Sekunden danach; die Chatzeile darf dann nicht noch einmal alarmieren.
 */
class InventoryAlertsTest {

    private static final long WINDOW = 10_000L;
    private static final List<String> OVERFLUX = List.of("OVERFLUX_CAPACITOR");

    private static InventoryAlerts<String> alerts() {
        return new InventoryAlerts<>(WINDOW);
    }

    @Test
    void theChatLineTakesTheAlertOfTheInventoryWayAndGetsItsBanner() {
        InventoryAlerts<String> a = alerts();
        a.remember(OVERFLUX, 1_000L, "banner#1");
        // die Chatzeile kommt eine Sekunde spaeter (so im Log vom 6.12.: 21:51:59 Zugang, 21:52:00 Zeile)
        InventoryAlerts.Taken<String> taken = a.take(OVERFLUX, 2_000L);
        assertNotNull(taken, "kein zweiter Alarm: der erste wird abgeholt");
        assertEquals("banner#1", taken.payload(), "Double or Nothing aendert den Banner des ersten Alarms");
    }

    @Test
    void anAlertIsTakenOnlyOnce() {
        InventoryAlerts<String> a = alerts();
        a.remember(OVERFLUX, 1_000L, "banner#1");
        assertNotNull(a.take(OVERFLUX, 2_000L));
        assertNull(a.take(OVERFLUX, 2_500L), "eine zweite Beute derselben Ware wird wieder gemeldet");
        assertEquals(0, a.size());
    }

    @Test
    void withoutAnEarlierAlertTheChatLineAlertsAsBefore() {
        assertNull(alerts().take(OVERFLUX, 2_000L), "Chat zuerst (oder nichts vorher): wie bisher");
    }

    @Test
    void anAlertWithoutABannerIsStillAnAlert() {
        InventoryAlerts<String> a = alerts();
        a.remember(OVERFLUX, 1_000L, null);
        InventoryAlerts.Taken<String> taken = a.take(OVERFLUX, 1_500L);
        assertNotNull(taken, "auch ein Alarm ohne Banner (nur Chatzeile, Ton) ist ein Alarm");
        assertNull(taken.payload());
    }

    @Test
    void anOldAlertIsNoLongerTaken() {
        InventoryAlerts<String> a = alerts();
        a.remember(OVERFLUX, 1_000L, "banner#1");
        assertNull(a.take(OVERFLUX, 1_000L + WINDOW + 1), "nach der Frist ist es eine neue Beute");
        assertNotNull(a.take(OVERFLUX, 1_000L + WINDOW), "genau an der Grenze gilt er noch");
    }

    @Test
    void aDifferentItemIsNotTaken() {
        InventoryAlerts<String> a = alerts();
        a.remember(OVERFLUX, 1_000L, "banner#1");
        assertNull(a.take(List.of("POINTY_EYE"), 1_500L));
        assertNotNull(a.take(OVERFLUX, 1_500L), "der Alarm der anderen Ware blieb stehen");
    }

    @Test
    void oneSpellingInCommonIsEnoughAndTheWholeAlertIsGone() {
        // Das Inventar kennt die Ware als Kennung mit mehreren Preis-Schreibweisen, die Chatzeile unter dem Namen
        InventoryAlerts<String> a = alerts();
        a.remember(List.of("PET_ITEM_FORAGING_SKILL_BOOST_COMMON", "PET_ITEM_FORAGING_SKILL_BOOST_RARE"), 1_000L, "banner#1");
        assertEquals("banner#1", a.take(List.of("SOMETHING_ELSE", "PET_ITEM_FORAGING_SKILL_BOOST_RARE"), 1_200L).payload());
        assertNull(a.take(List.of("PET_ITEM_FORAGING_SKILL_BOOST_COMMON"), 1_300L), "der Alarm ist fuer alle Schreibweisen weg");
        assertEquals(0, a.size());
    }

    @Test
    void aNewAlertForTheSameItemReplacesTheOldOne() {
        // Der Inventarweg meldet dieselbe Ware nicht zweimal in 20 s; kommt es doch vor, gilt der neuere
        InventoryAlerts<String> a = alerts();
        a.remember(OVERFLUX, 1_000L, "banner#1");
        a.remember(OVERFLUX, 5_000L, "banner#2");
        assertEquals("banner#2", a.take(OVERFLUX, 5_500L).payload());
        assertNull(a.take(OVERFLUX, 5_600L));
    }

    @Test
    void nothingAndEmptyListsDoNothing() {
        InventoryAlerts<String> a = alerts();
        a.remember(null, 1_000L, "x");
        a.remember(List.of(), 1_000L, "x");
        a.remember(java.util.Arrays.asList((String) null), 1_000L, "x");
        assertNull(a.take(null, 1_500L));
        assertNull(a.take(List.of(), 1_500L));
        assertEquals(0, a.size(), "nichts gemerkt, kein Fehler");
    }

    @Test
    void clearForgetsEverything() {
        InventoryAlerts<String> a = alerts();
        a.remember(OVERFLUX, 1_000L, "banner#1");
        a.clear();
        assertEquals(0, a.size());
        assertNull(a.take(OVERFLUX, 1_500L), "nach einem Weltwechsel gilt kein Alarm mehr");
    }

    @Test
    void theMemoryStaysSmallAndDropsWhatIsOldFirst() {
        InventoryAlerts<String> a = alerts();
        for (int i = 0; i < 150; i++) a.remember(List.of("OLD_" + i), 1_000L, "x");
        // alles Alte ist abgelaufen, wenn die Grenze ueberschritten wird
        long later = 1_000L + WINDOW + 5_000L;
        for (int i = 0; i < 150; i++) a.remember(List.of("NEW_" + i), later, "y");
        assertTrue(a.size() <= 200, "hoechstens 200 Eintraege, ist " + a.size());
        assertNotNull(a.take(List.of("NEW_149"), later + 100L));
        assertNull(a.take(List.of("OLD_0"), later + 100L));
    }
}
