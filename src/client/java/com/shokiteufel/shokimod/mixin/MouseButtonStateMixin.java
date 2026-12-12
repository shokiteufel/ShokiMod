package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.handler.MouseButtonState;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Remembers every press and every release of a mouse button, so that a shortcut can also be bound to a mouse button (since 2.9.4). The game itself only has the state for
 * left, middle and right; it does not query the side buttons anywhere.
 *
 * <p>{@code MouseHandler.onButton(long, MouseButtonInfo, int)} exists exactly once on 26.3 (checked via javap); the injection is at the start and changes nothing about the
 * click itself. The descriptor is given in full (standard since 2.1.5), and {@code MouseButtonStateMixinTest} compares it with the real class.
 *
 * <p>This file is listed in {@code shokimod-maus.mixins.json}, a configuration that is not required: if the method does not exist like this in some version,
 * nothing happens - only a mouse button as the key of a shortcut then does not react, and the game starts.
 */
@Mixin(MouseHandler.class)
public class MouseButtonStateMixin {

    @Inject(method = "onButton(JLnet/minecraft/client/input/MouseButtonInfo;I)V", at = @At("HEAD"), require = 0)
    private void shokimod$noteButton(long window, MouseButtonInfo buttonInfo, int action, CallbackInfo ci) {
        MouseButtonState.onButton(buttonInfo.button(), action);
    }
}
