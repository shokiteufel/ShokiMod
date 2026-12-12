package com.shokiteufel.shokimod.paket.mixin;

import com.shokiteufel.shokimod.paket.PaketAbgriff;

import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The spot where the game processes a packet on the main thread: {@code packet.handle(listener)} in
 * {@code PacketProcessor.ListenerAndPacket.handle()}. Reports {@link PaketAbgriff#vor} immediately before and
 * {@link PaketAbgriff#nach} immediately after. Together with {@link PaketAbgriff} the only file that can differ per
 * Minecraft version.
 *
 * <p>Not required ({@code shokimod-pakete.mixins.json}): if hooking in fails, the rest of the mod keeps running
 * without the packet layer.
 */
@Mixin(targets = "net.minecraft.network.PacketProcessor$ListenerAndPacket")
public abstract class ListenerAndPacketMixin {

    @Shadow
    @Final
    private PacketListener listener;

    @Shadow
    @Final
    private Packet<?> packet;

    @Inject(method = "handle", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/Packet;handle(Lnet/minecraft/network/PacketListener;)V",
            shift = At.Shift.BEFORE))
    private void shokimod$paketVor(CallbackInfo ci) {
        PaketAbgriff.vor(this.packet, this.listener);
    }

    @Inject(method = "handle", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/Packet;handle(Lnet/minecraft/network/PacketListener;)V",
            shift = At.Shift.AFTER))
    private void shokimod$paketNach(CallbackInfo ci) {
        PaketAbgriff.nach(this.packet);
    }
}
