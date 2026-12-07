package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.handler.LavaFishing;

import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.block.FluidStateModelSet;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * ikohS > Lava to Water (see-through) und Fishing > Lava to Water (SkyHanni): Gibt für Lava das Modell von Wasser zurück - durchsichtig oder undurchsichtig (siehe {@link LavaFishing}).
 *
 * <p>Dieselbe Stelle, die NoammAddons für "Lava to Water" nimmt: {@code FluidStateModelSet#get(FluidState)} liefert das {@code FluidModel} - die Texturen, die Schicht und die Färbung -
 * mit dem ein Flüssigkeits-Block gezeichnet wird. Der Mixin hängt sich an den Rückgabewert; ohne die Funktion kostet der Aufruf eine Abfrage des Schalters, und er läuft beim Bauen der
 * Abschnitte, nicht in jedem Bild. Am Bytecode von 26.3 nachgesehen: Methode und Rückgabewert (public FluidModel get(FluidState)) stehen so da. Das Modell von Wasser holt der Mixin mit
 * demselben Aufruf; für Wasser greift er nicht ein, es gibt also keine Schleife.
 *
 * <p>Der Mixin steht in einer eigenen, nicht zwingenden Konfiguration ({@code shokimod-lava.mixins.json}), wie der von Tab Complete: Er greift in das Zeichnen der Welt ein, und passt die
 * Methode in einer Fassung nicht, fehlt nur diese Funktion - der Spielstart bricht nicht ab ({@code require = 0}).
 */
@Mixin(FluidStateModelSet.class)
public abstract class FluidStateModelSetMixin {

    @Inject(method = "get(Lnet/minecraft/world/level/material/FluidState;)Lnet/minecraft/client/renderer/block/FluidModel;",
            at = @At("RETURN"), cancellable = true, require = 0)
    private void shokimod$lavaToWater(FluidState state, CallbackInfoReturnable<FluidModel> cir) {
        boolean lava = LavaFishing.isLava(state.getType());
        // Die durchsichtige Fassung (ikohS) gewinnt, wenn beide an sind
        boolean seeThrough = LavaFishing.shouldReplace(FeatureGate.lavaToWater(), lava);
        boolean opaque = !seeThrough && LavaFishing.shouldReplace(LavaFishing.opaqueActive(), lava);
        if (!seeThrough && !opaque) return;
        FluidModel water = ((FluidStateModelSet) (Object) this).get(Fluids.WATER.defaultFluidState());
        cir.setReturnValue(seeThrough ? LavaFishing.tinted(water) : LavaFishing.opaque(water));
    }
}
