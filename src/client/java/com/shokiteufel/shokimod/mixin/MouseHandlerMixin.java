package com.shokiteufel.shokimod.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import com.shokiteufel.shokimod.handler.NoCursorReset;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * For "No Cursor Reset" (tab Odin): remembers where the pointer was when the last window closed, and can put it back there.
 *
 * For this, Odin hooks into the middle of {@code grabMouse} (at the first write of {@code xpos}) and into {@code releaseMouse} (at the
 * call of {@code getWindow}) - spots that shift with every reshaping of the methods. Here the injections are at
 * the edges of the methods: at the start of {@code grabMouse} (the mouse is about to be grabbed if the window is active and it was
 * not grabbed yet - then the pointer is still where the player last had it) and at the start and end of
 * {@code releaseMouse} (if the mouse was grabbed before, a window is just opening). All with {@code require = 0}, and the file
 * is in the non-required mixin configuration: if a method does not match, only this feature is missing.
 */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin implements NoCursorReset.Restorer {

    @Shadow
    private double xpos;
    @Shadow
    private double ypos;
    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    public abstract boolean isMouseGrabbed();

    @Unique
    private boolean shokimod$wasGrabbed;

    @Inject(method = "grabMouse", at = @At("HEAD"), require = 0)
    private void shokimod$rememberCursor(CallbackInfo ci) {
        if (!this.isMouseGrabbed() && this.minecraft.isWindowActive()) NoCursorReset.onGrab(this.xpos, this.ypos);
    }

    @Inject(method = "releaseMouse", at = @At("HEAD"), require = 0)
    private void shokimod$noteGrabbed(CallbackInfo ci) {
        this.shokimod$wasGrabbed = this.isMouseGrabbed();
    }

    @Inject(method = "releaseMouse", at = @At("RETURN"), require = 0)
    private void shokimod$noteRelease(CallbackInfo ci) {
        if (!this.shokimod$wasGrabbed) return;
        this.shokimod$wasGrabbed = false;
        NoCursorReset.onRelease();
    }

    @Override
    public void shokimod$restoreCursor(double x, double y) {
        this.xpos = x;
        this.ypos = y;
        // 26.3 no longer has GLFW (SDL): there the pointer is set by the same method that the game itself calls when releasing the mouse
        InputConstants.releaseMouse(this.minecraft.getWindow(), x, y);
    }
}
