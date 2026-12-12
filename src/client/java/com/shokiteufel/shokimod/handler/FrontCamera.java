package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;

/**
 * Switches off the front view - after Odin's "Camera".
 *
 * Origin: Odin (BSD-3-Clause, Odtheking), {@code features/impl/render/Camera.kt}. The same rule: if at the end of a
 * tick the camera is in third person from the front, it returns to first person. The key press (F5) cycles through in the game in
 * a sequence - first person, third person from behind, third person from the front -, and the tick runs before drawing; the front
 * view is therefore never drawn, and the next press starts again with the one from behind.
 *
 * Costs nothing while the feature is off: one switch, nothing more is read.
 */
public final class FrontCamera {

    private FrontCamera() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(FrontCamera::tick);
    }

    private static void tick(Minecraft client) {
        if (!ModConfig.INSTANCE.odin.noFrontCamera) return;
        if (client.options.getCameraType() == CameraType.THIRD_PERSON_FRONT) {
            client.options.setCameraType(CameraType.FIRST_PERSON);
        }
    }
}
