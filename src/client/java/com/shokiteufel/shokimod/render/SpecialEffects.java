package com.shokiteufel.shokimod.render;

import com.shokiteufel.shokimod.data.BannerDesign;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

/**
 * The big show next to the banner: the item flies up, sparks rise.
 *
 * Two things that the game can already do and that no banner can draw, because they
 * do not take place inside its box. The item flies large across the screen -
 * the same show that the Totem of Undying puts on - and sparks rise around the
 * player.
 *
 * Both belong to the {@link BannerDesign} and not to the tier: whoever passes on their
 * banner passes on the whole show. The sound stays with the tier, where it has
 * always been; otherwise two sounds from two sources would lie on top of each other.
 *
 * Inspired by Skyblocker's Special Effects (LGPL-3.0, hysky). What was adopted is the
 * insight as to which two game functions can do this - a fact about
 * Minecraft, not code.
 */
public final class SpecialEffects {

    /**
     * Two shows must not follow each other more closely than this.
     *
     * Five things drop from a loot bundle at the same moment. Without this
     * lock the item's flight path would restart five times - only the
     * last one would have been visible - and five spark sources would lie on top of each other. Just under
     * half a second is enough: whoever has the banners shown one after another has
     * seconds between two finds, and there it never takes effect.
     */
    private static final long COOLDOWN_MILLIS = 400L;

    private static long lastAt = 0L;

    private SpecialEffects() {
    }

    /**
     * Plays what the design wants - or nothing.
     *
     * @param icon the item that should fly; empty means: sparks only
     */
    public static void play(BannerDesign design, ItemStack icon) {
        if (design == null) return;
        boolean flug = design.itemFlourish && icon != null && !icon.isEmpty();
        BannerDesign.Particles funken = design.particles == null
                ? BannerDesign.Particles.NONE : design.particles;
        if (!flug && funken == BannerDesign.Particles.NONE) return;

        long now = Util.getMillis();
        if (now - lastAt < COOLDOWN_MILLIS) return;
        lastAt = now;

        Minecraft client = Minecraft.getInstance();
        client.execute(() -> {
            if (client.player == null || client.level == null) return;
            if (flug && client.gameRenderer != null) {
                client.player.displayItemActivation(icon.copy());
            }
            ParticleOptions art = particleFor(funken);
            if (art != null && client.particleEngine != null) {
                client.particleEngine.createTrackingEmitter(client.player, art,
                        Math.clamp(design.particleTicks, 1, 100));
            }
        });
    }

    /**
     * Find the spark for the name.
     *
     * Looked up instead of hard-wired: the design only carries the name with it,
     * so that a shared design has nothing from Minecraft in the clipboard.
     * If the game does not know the name - a later version cleans things up -, it stays
     * quiet instead of aborting with an exception in the middle of a find.
     *
     * Only the simple types are eligible. Dust and blocks additionally need
     * a color or a block; without it they could not be built.
     */
    private static ParticleOptions particleFor(BannerDesign.Particles choice) {
        if (choice == null || choice.particle.isEmpty()) return null;
        Identifier id = Identifier.tryParse("minecraft:" + choice.particle);
        if (id == null) return null;
        ParticleType<?> type = BuiltInRegistries.PARTICLE_TYPE.getOptional(id).orElse(null);
        return type instanceof SimpleParticleType simple ? simple : null;
    }
}
