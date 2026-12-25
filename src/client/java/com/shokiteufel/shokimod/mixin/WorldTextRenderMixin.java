package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.render.BoxHighlightRenderer;
import com.shokiteufel.shokimod.render.EntityTracerRenderer;
import com.shokiteufel.shokimod.render.FireVeilRenderer;
import com.shokiteufel.shokimod.render.HotspotRenderer;
import com.shokiteufel.shokimod.render.WorldTextRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.debug.DebugRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DebugRenderer.class)
public class WorldTextRenderMixin {

    /**
     * Minecraft 26.1.2 specification:
     * In the DebugRenderer class the render method was removed and merged into emitGizmos.
     *
     * Method signature (arguments):
     * Frustum frustum, double camX, double camY, double camZ, float partialTicks
     */
    @Inject(at = @At("TAIL"), method = "emitGizmos")
    private void onEmitGizmos(Frustum frustum, double camX, double camY, double camZ, float partialTicks, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        // The shortcut keys in every frame, not only in the tick: shorter waiting time, no key tap gets lost between two ticks
        com.shokiteufel.shokimod.handler.ShortcutHandler.pollFrame(client);
        WorldTextRenderer.render(client);
        EntityTracerRenderer.emitGizmos(client, partialTicks);
        BoxHighlightRenderer.emitGizmos(client, partialTicks);
        com.shokiteufel.shokimod.render.HiddenCritterRenderer.emitGizmos(client, partialTicks);
        HotspotRenderer.emitGizmos(client);
        // Dojo > Force helper: the time above the zombies
        com.shokiteufel.shokimod.handler.DojoForce.emitLabels(client, partialTicks);
        // Dojo > Swiftness helper: the box around the newest green block
        com.shokiteufel.shokimod.handler.DojoSwiftness.emitGizmos(client);
        // Dojo > Mastery helper: the path to the green blocks and the time to release
        com.shokiteufel.shokimod.handler.DojoMastery.emitGizmos(client);
        // Dojo > Control helper: the target box on the wither skeleton
        com.shokiteufel.shokimod.handler.DojoControl.emitGizmos(client, partialTicks);
        // Dojo > Tenacity helper: the paths of the fireballs
        com.shokiteufel.shokimod.handler.DojoTenacity.emitGizmos(client);
        // Dojo > Stamina helper: the holes in the walls
        com.shokiteufel.shokimod.handler.DojoStamina.emitGizmos(client);
        com.shokiteufel.shokimod.render.DeployableRangeRenderer.emitGizmos(client);
        FireVeilRenderer.emitGizmos(client, partialTicks);
        com.shokiteufel.shokimod.render.SeaCreatureBoxRenderer.emitGizmos(client, partialTicks);
    }
}