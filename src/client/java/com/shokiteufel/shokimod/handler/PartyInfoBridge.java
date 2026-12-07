package com.shokiteufel.shokimod.handler;

import net.hypixel.modapi.HypixelModAPI;
import net.hypixel.modapi.packet.impl.clientbound.ClientboundHelloPacket;
import net.hypixel.modapi.packet.impl.clientbound.ClientboundPartyInfoPacket;
import net.hypixel.modapi.packet.impl.serverbound.ServerboundPartyInfoPacket;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Die einzige Stelle, die Klassen von Hypixels Mod API kennt (Fabric-Mod "Hypixel Mod API", Maven {@code net.hypixel:mod-api}, MIT). {@link PartyInfoApi} laedt diese Klasse erst, wenn die Fabric-Mod
 * da ist: ohne sie wird sie nie angefasst, und die Mod laeuft ohne die Klassen der Mod API. Nur Anmelden, Fragen und Antwort umsetzen - alles andere steht in {@link PartyInfoApi}.
 */
final class PartyInfoBridge {

    private PartyInfoBridge() {
    }

    /** Meldet die Handler an: das Hello-Paket (Hypixel ist da) und die Antwort auf die Frage nach der Party */
    static void register() {
        HypixelModAPI api = HypixelModAPI.getInstance();
        api.createHandler(ClientboundHelloPacket.class, packet -> PartyInfoApi.onHello());
        api.createHandler(ClientboundPartyInfoPacket.class, PartyInfoBridge::onParty);
    }

    /** Fragt Hypixel nach der Party (die Antwort kommt als {@link ClientboundPartyInfoPacket}) */
    static void request() {
        HypixelModAPI.getInstance().sendPacket(new ServerboundPartyInfoPacket());
    }

    private static void onParty(ClientboundPartyInfoPacket packet) {
        Map<UUID, PartyInfoApi.Role> members = new LinkedHashMap<>();
        if (packet.isInParty()) {
            for (var member : packet.getMemberMap().values()) {
                PartyInfoApi.Role role = PartyInfoApi.roleNamed(member.getRole() == null ? null : member.getRole().name());
                if (role != null) members.put(member.getUuid(), role);
            }
        }
        PartyInfoApi.update(packet.isInParty(), members);
    }
}
