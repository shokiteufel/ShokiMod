package com.shokiteufel.shokimod.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.shokiteufel.shokimod.data.ModConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;

/**
 * Your own player model in a different size - only on your own screen.
 *
 * The idea and the trick come from Odin's "Player Size" (BSD-3-Clause, Odtheking): just
 * before the body is drawn, the matrix stack is scaled. Odin additionally attaches
 * a list of sizes that it fetches from the server for its developers; that is not
 * adopted here - there are only your own values.
 *
 * Hitbox, camera and name tag stay as they are: the server sees the model
 * unchanged, and other players see it that way too.
 *
 * It is hooked into {@code AvatarRenderer.scale(AvatarRenderState, PoseStack)} - the method
 * has the same signature in 26.1, 26.2 and 26.3 and is called by {@code LivingEntityRenderer.submit}
 * directly before the body.
 */
public final class PlayerSize {

    private PlayerSize() {
    }

    /** Called by the mixin at the beginning of {@code scale} */
    public static void apply(AvatarRenderState state, PoseStack pose) {
        ModConfig.PlayerSizeCategory size = ModConfig.INSTANCE.odin.playerSize;
        if (!size.enabled) return;
        if (state == null || !isSelf(state)) return;

        // At this point the stack is still upside down (the model is built with
        // the Y axis pointing downwards). Negative Y flips it over, then it hangs with its
        // head down - the translation lifts it back onto the ground. As in Odin.
        if (size.sizeY < 0f) pose.translate(0f, size.sizeY * 2f, 0f);
        pose.scale(size.sizeX, size.sizeY, size.sizeZ);
    }

    /** Whether this body is your own - the entity number is compared */
    private static boolean isSelf(AvatarRenderState state) {
        LocalPlayer self = Minecraft.getInstance().player;
        return self != null && state.id == self.getId();
    }
}
