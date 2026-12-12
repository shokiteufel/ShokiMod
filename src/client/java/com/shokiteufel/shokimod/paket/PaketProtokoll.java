package com.shokiteufel.shokimod.paket;

import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;

/**
 * Determines the connection phase of an <b>outgoing</b> packet.
 *
 * <p>The connection's listener alone is not enough: on a phase change the game swaps the listener before it sends the
 * last packet of the old phase (LoginAcknowledged goes out in the login phase, but the listener is already that of
 * configuration). Therefore the packet itself decides first: the classes of the phases are in their own packages
 * ({@code ...protocol.login}, {@code ...configuration}, {@code ...game}, ...). Only packets that occur in several phases
 * ({@code ...common}, {@code ...cookie}, {@code ...ping}, for example KeepAlive and CustomPayload) ask the listener.
 */
final class PaketProtokoll {
    private static final ClassValue<ConnectionProtocol> NACH_KLASSE = new ClassValue<>() {
        @Override
        protected ConnectionProtocol computeValue(Class<?> klasse) {
            return nachName(klasse.getName());
        }
    };

    private PaketProtokoll() {
    }

    static ConnectionProtocol von(Packet<?> paket, PacketListener empfaenger) {
        ConnectionProtocol eigene = NACH_KLASSE.get(paket.getClass());
        if (eigene != null) {
            return eigene;
        }
        return empfaenger == null ? null : empfaenger.protocol();
    }

    /** The phase that the packet name determines; {@code null} if the packet occurs in several phases or is unknown. */
    static ConnectionProtocol nachName(String klassenName) {
        String wurzel = "net.minecraft.network.protocol.";
        if (!klassenName.startsWith(wurzel)) {
            return null;
        }
        String rest = klassenName.substring(wurzel.length());
        if (rest.startsWith("handshake.")) {
            return ConnectionProtocol.HANDSHAKING;
        }
        if (rest.startsWith("login.")) {
            return ConnectionProtocol.LOGIN;
        }
        if (rest.startsWith("status.")) {
            return ConnectionProtocol.STATUS;
        }
        if (rest.startsWith("configuration.")) {
            return ConnectionProtocol.CONFIGURATION;
        }
        if (rest.startsWith("game.")) {
            return ConnectionProtocol.PLAY;
        }
        return null;
    }
}
