package com.shokiteufel.shokimod.paket.mixin;

import com.shokiteufel.shokimod.paket.PaketDirekt;
import net.minecraft.network.PacketListener;
import net.minecraft.network.PacketProcessor;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Records on the network thread which packet the game is currently putting into the main thread's queue. This way
 * {@link PaketDirekt} knows which packets the game has already dealt with on the network thread. Read only; changes nothing about the enqueuing.
 *
 * <p>Not required ({@code shokimod-pakete.mixins.json}, require 0).
 */
@Mixin(PacketProcessor.class)
public abstract class PacketProcessorMixin {

    @Inject(method = "scheduleIfPossible(Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/protocol/Packet;)V",
            at = @At("HEAD"), require = 0)
    private void shokimod$eingereiht(PacketListener listener, Packet<?> packet, CallbackInfo ci) {
        PaketDirekt.eingereiht(packet);
    }
}
