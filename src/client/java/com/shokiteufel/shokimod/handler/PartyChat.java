package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;

import net.minecraft.client.multiplayer.ClientPacketListener;

import java.util.function.Consumer;

/**
 * The way the mod writes into party chat ({@code /pc ...}): Rare Loot, Shiny alert, Mineshaft, Cocoon, Leap menu and the others. With "Skip party chat without party" (Guild / Party >
 * Party) the mod sends nothing as long as Hypixel has said that you are in no party - otherwise Hypixel answers with "You are not in a party" (request from the user, 7.12.: "5. ja, wäre gut,
 * dann hat man die Meldung nicht mit 'you are not in a party'").
 *
 * <p>The information comes from Hypixel's Mod API ({@link PartyInfoApi}); without the Fabric mod, without an answer or with the switch off, everything goes out as before. Only messages from the mod pass
 * through here, never a command the player types themselves.
 */
public final class PartyChat {

    private PartyChat() {
    }

    /** Pure: May the mod write into party chat? Only not if Hypixel has said that you are in no party (no state, no answer: yes - Hypixel then says itself when it does not work) */
    static boolean allowed(PartyInfoApi.State state) {
        return state == null || !state.loaded() || state.inParty();
    }

    /** May the mod write into party chat now? Without the switch always */
    public static boolean allowed() {
        return !FeatureGate.partySkipChat() || allowed(PartyInfoApi.state());
    }

    /** Sends {@code text} to party chat if that is allowed ({@link #allowed()}); {@code connection} is the game's connection. @return whether it was sent */
    public static boolean send(ClientPacketListener connection, String text) {
        return sendVia(connection == null ? null : connection::sendCommand, text);
    }

    /** Like {@link #send}, with the way a command (without slash) goes out; null means: no connection */
    static boolean sendVia(Consumer<String> sender, String text) {
        if (sender == null || text == null) return false;
        if (!allowed()) {
            ShokiMod.LOGGER.info("[PartyChat] Hypixel says you are in no party, not sent: {}", text);
            return false;
        }
        sender.accept("pc " + text);
        return true;
    }
}
