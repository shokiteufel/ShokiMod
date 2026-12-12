package com.shokiteufel.shokimod.handler;

import net.hypixel.modapi.HypixelModAPI;
import net.hypixel.modapi.packet.impl.clientbound.ClientboundHelloPacket;
import net.hypixel.modapi.packet.impl.clientbound.ClientboundPartyInfoPacket;
import net.hypixel.modapi.packet.impl.serverbound.ServerboundPartyInfoPacket;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The only place that knows classes of Hypixel's Mod API (Fabric mod "Hypixel Mod API", Maven {@code net.hypixel:mod-api}, MIT). {@link PartyInfoApi} only loads this class once the Fabric mod
 * is there: without it, it is never touched, and the mod runs without the classes of the Mod API. Only registering, asking and converting the answer - everything else is in {@link PartyInfoApi}.
 */
final class PartyInfoBridge {

    private PartyInfoBridge() {
    }

    /** Registers the handlers: the Hello packet (Hypixel is there) and the answer to the question about the party */
    static void register() {
        HypixelModAPI api = HypixelModAPI.getInstance();
        api.createHandler(ClientboundHelloPacket.class, packet -> PartyInfoApi.onHello());
        api.createHandler(ClientboundPartyInfoPacket.class, PartyInfoBridge::onParty);
    }

    /** Asks Hypixel about the party (the answer arrives as {@link ClientboundPartyInfoPacket}) */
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
