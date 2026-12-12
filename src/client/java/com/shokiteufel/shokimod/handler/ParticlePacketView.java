package com.shokiteufel.shokimod.handler;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;

/**
 * The fields of a particle packet, read in one single place.
 *
 * The packet names its fields differently depending on the Minecraft version (on 26.1 and 26.2 getX(), on 26.3 x() - a record).
 * Instead of knowing this in every class that reads a packet, it is only here: on each branch this file is the
 * only one that differs, and carrying over a new version to another branch no longer collides
 * in the classes that evaluate the packet.
 */
public final class ParticlePacketView {

    private ParticlePacketView() {
    }

    public static double x(ClientboundLevelParticlesPacket packet) {
        return packet.x();
    }

    public static double y(ClientboundLevelParticlesPacket packet) {
        return packet.y();
    }

    public static double z(ClientboundLevelParticlesPacket packet) {
        return packet.z();
    }

    public static ParticleOptions particle(ClientboundLevelParticlesPacket packet) {
        return packet.particle();
    }

    public static int count(ClientboundLevelParticlesPacket packet) {
        return packet.count();
    }

    public static double maxSpeed(ClientboundLevelParticlesPacket packet) {
        return packet.xMaxSpeed();
    }

    public static double xDist(ClientboundLevelParticlesPacket packet) {
        return packet.xDist();
    }

    public static double yDist(ClientboundLevelParticlesPacket packet) {
        return packet.yDist();
    }

    public static double zDist(ClientboundLevelParticlesPacket packet) {
        return packet.zDist();
    }

    public static boolean overrideLimiter(ClientboundLevelParticlesPacket packet) {
        return packet.overrideLimiter();
    }
}
