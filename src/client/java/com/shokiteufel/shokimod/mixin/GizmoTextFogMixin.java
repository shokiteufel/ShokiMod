package com.shokiteufel.shokimod.mixin;

import net.minecraft.client.gui.Font;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * In vanilla, in-world text drawn via Gizmo (boss coordinate labels etc.) is rendered
 * with Font.DisplayMode.NORMAL, which uses a pipeline that has the FOG bind group,
 * so the text color gets pulled toward the fog color.
 * DisplayMode.SEE_THROUGH has no FOG bind group,
 * so the display mode is swapped here to keep the text unaffected by fog.
 */
// 26.2: The text no longer goes through DrawableGizmoPrimitives$Group#renderTexts,
// but through the glyph visitor of the GizmoFeatureRenderer
@Mixin(targets = "net.minecraft.client.renderer.feature.GizmoFeatureRenderer$1")
public class GizmoTextFogMixin {

    @ModifyArg(
            method = "acceptRenderable",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/font/TextRenderable;renderType(Lnet/minecraft/client/gui/Font$DisplayMode;)Lnet/minecraft/client/renderer/rendertype/RenderType;"
            )
    )
    private Font.DisplayMode shokimod$disableFogForGizmoText(Font.DisplayMode mode) {
        return Font.DisplayMode.SEE_THROUGH;
    }
}
