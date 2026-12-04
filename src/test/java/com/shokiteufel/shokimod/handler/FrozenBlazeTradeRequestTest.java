package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Fishing > Frozen Blaze > Hide trade requests (2.10.7, Wunsch des Users mit zwei Bildern: "Apodosis has sent you a trade request. Click here to accept!" und "The /trade request from [VIP]
 * Apodosis expired!" - der Name wechselt): die Zeilen erkennen, die Einstellung.
 */
class FrozenBlazeTradeRequestTest {

    @Test
    void theRequestOfTheScreenshotIsRecognised() {
        assertTrue(FrozenBlaze.isTradeRequestLine("Apodosis has sent you a trade request. Click here to accept!"));
        assertTrue(FrozenBlaze.isTradeRequestLine("  Apodosis has sent you a trade request. Click here to accept!  "));
    }

    @Test
    void theRequestWithARankAndWithAnyNameIsRecognised() {
        assertTrue(FrozenBlaze.isTradeRequestLine("[VIP] Apodosis has sent you a trade request. Click here to accept!"));
        assertTrue(FrozenBlaze.isTradeRequestLine("[MVP+] Some_Name12 has sent you a trade request. Click here to accept!"));
        assertTrue(FrozenBlaze.isTradeRequestLine("[YOUTUBE] X has sent you a trade request. Click here to accept!"));
    }

    @Test
    void theExpiredLineOfTheScreenshotIsRecognised() {
        assertTrue(FrozenBlaze.isTradeRequestLine("The /trade request from [VIP] Apodosis expired!"));
        assertTrue(FrozenBlaze.isTradeRequestLine("The /trade request from Apodosis expired!"));
        assertTrue(FrozenBlaze.isTradeRequestLine("The /trade request from [MVP++] Some_Name12 expired!"));
    }

    @Test
    void aCounterOfAChatModDoesNotMatter() {
        assertTrue(FrozenBlaze.isTradeRequestLine("Apodosis has sent you a trade request. Click here to accept! (70)"));
        assertTrue(FrozenBlaze.isTradeRequestLine("The /trade request from [VIP] Apodosis expired! (13)"));
    }

    @Test
    void otherLinesStay() {
        assertFalse(FrozenBlaze.isTradeRequestLine("You caught an Agarimoo! (70)"));
        assertFalse(FrozenBlaze.isTradeRequestLine("DOUBLE HOOK! You caught a Bogged! (41)"));
        assertFalse(FrozenBlaze.isTradeRequestLine("You have sent a trade request to Apodosis."), "die eigene Anfrage bleibt");
        assertFalse(FrozenBlaze.isTradeRequestLine("Apodosis has accepted your trade request."));
        assertFalse(FrozenBlaze.isTradeRequestLine("[VIP] Bob: Apodosis has sent you a trade request. Click here to accept!"), "ein Spieler, der den Satz im Chat anfuehrt");
        assertFalse(FrozenBlaze.isTradeRequestLine("Apodosis has sent you a trade request."), "nur die ganze Zeile");
        assertFalse(FrozenBlaze.isTradeRequestLine(""));
        assertFalse(FrozenBlaze.isTradeRequestLine(null));
    }

    @Test
    void itIsOffFromTheStartAndCountsForTheSetDetection() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            assertFalse(c.fishing.frozenBlaze.hideTradeRequests);
            ModConfig.INSTANCE = c;
            assertFalse(FeatureGate.frozenBlaze(), "ohne eine eingeschaltete Funktion wird das Set nicht gesucht");
            c.fishing.frozenBlaze.hideTradeRequests = true;
            assertTrue(FeatureGate.frozenBlaze(), "die neue Einstellung allein genuegt, damit das Set erkannt wird");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void withoutTheSetNothingIsHidden() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.fishing.frozenBlaze.hideTradeRequests = true;
            ModConfig.INSTANCE = c;
            // Das Set ist im Test nie an: der billige Schalter vorweg haelt die Zeile
            assertFalse(FrozenBlaze.hidesTradeRequests("Apodosis has sent you a trade request. Click here to accept!"));
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
