package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;

import java.lang.reflect.Method;

/**
 * Forces a particle - for "Show always".
 *
 * Sodium Extra switches off particles per type by aborting {@code ParticleEngine.createParticle} right at the start.
 * Whoever has a switch "dust off" there does not see the dust of the Divan armor either - no matter what this mod
 * is set to. For an item that is set to "Show always", this should not apply.
 *
 * This is how it works: the mixin on {@code handleParticleEvent} sets the mark ({@link #arm()}) as soon as a packet belongs to such
 * an item, and removes it again after processing. While it is set, the injection
 * {@code ParticleEngineForceMixin} takes effect - with a higher priority than Sodium Extra, so before its abort - and creates the
 * particle itself, exactly as {@code createParticle} does: {@code makeParticle}, then {@code add}.
 *
 * {@code makeParticle} is private and therefore only accessible via reflection - no {@code @Shadow}: a mixin that
 * points at a renamed method makes the game crash on startup; a reflection that reaches into the void only switches off
 * this one feature ("Show always" then does nothing) and writes a line into the log.
 */
public final class ParticleForce {

    private static boolean armed = false;
    private static boolean broken = false;
    private static Method make;
    private static Method add;
    /** How many particles were created this way - for the check and the recorder */
    private static int created = 0;

    private ParticleForce() {
    }

    /** The next particles the engine receives are forced - until {@link #disarm()} */
    public static void arm() {
        armed = true;
    }

    public static void disarm() {
        armed = false;
    }

    public static boolean armed() {
        return armed;
    }

    public static int created() {
        return created;
    }

    /** Whether forcing works on this version (no if the reflection found nothing) */
    public static boolean works() {
        return !broken;
    }

    /**
     * Create the particle itself and put it into the engine. Null if it does not work - then the original keeps running,
     * and what Sodium Extra aborts stays aborted.
     */
    public static Particle create(ParticleEngine engine, ParticleOptions options, double x, double y, double z,
                                  double xd, double yd, double zd) {
        if (broken) return null;
        try {
            if (make == null) {
                make = ParticleEngine.class.getDeclaredMethod("makeParticle", ParticleOptions.class,
                        double.class, double.class, double.class, double.class, double.class, double.class);
                make.setAccessible(true);
                add = ParticleEngine.class.getMethod("add", Particle.class);
            }
            Particle particle = (Particle) make.invoke(engine, options, x, y, z, xd, yd, zd);
            if (particle != null) {
                add.invoke(engine, particle);
                created++;
            }
            return particle;
        } catch (ReflectiveOperationException | RuntimeException e) {
            broken = true;
            ShokiMod.LOGGER.warn("[Particles] Show always cannot create particles on its own on this version - it does nothing", e);
            return null;
        }
    }
}
