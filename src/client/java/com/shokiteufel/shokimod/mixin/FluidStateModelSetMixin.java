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
 * Fishing > Lava fishing > Water to Lava: Gibt fuer Wasser das Modell von Lava zurueck (siehe {@link LavaFishing}).
 *
 * <p>Dieselbe Stelle, die NoammAddons fuer die Umkehrung ("Lava to Water") nimmt: {@code FluidStateModelSet#get(FluidState)} liefert das {@code FluidModel} - die Texturen, die Schicht
 * und die Faerbung - mit dem ein Fluessigkeits-Block gezeichnet wird. Der Mixin haengt sich an den Rueckgabewert; ohne die Funktion kostet der Aufruf eine Abfrage des Schalters, und
 * er laeuft beim Bauen der Abschnitte, nicht in jedem Bild. Am Bytecode von 26.3 nachgesehen: Methode und Rueckgabewert (public FluidModel get(FluidState)) stehen so da. Das Modell von Lava
 * holt der Mixin mit demselben Aufruf; fuer Lava greift er nicht ein, es gibt also keine Schleife.
 *
 * <p>Der Mixin steht in einer eigenen, nicht zwingenden Konfiguration ({@code shokimod-lava.mixins.json}), wie der von Tab Complete: Er greift in das Zeichnen der Welt ein, und passt die
 * Methode in einer Fassung nicht, fehlt nur diese Funktion - der Spielstart bricht nicht ab ({@code require = 0}).
 */
@Mixin(FluidStateModelSet.class)
public abstract class FluidStateModelSetMixin {

    @Inject(method = "get(Lnet/minecraft/world/level/material/FluidState;)Lnet/minecraft/client/renderer/block/FluidModel;",
            at = @At("RETURN"), cancellable = true, require = 0)
    private void shokimod$waterToLava(FluidState state, CallbackInfoReturnable<FluidModel> cir) {
        if (!LavaFishing.shouldReplace(FeatureGate.waterToLava(), LavaFishing.isWater(state.getType()))) return;
        cir.setReturnValue(((FluidStateModelSet) (Object) this).get(Fluids.LAVA.defaultFluidState()));
    }
}
