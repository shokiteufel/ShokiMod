package com.shokiteufel.shokimod.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The slot the mouse is currently over.
 *
 * The field is protected, and the method that computes it is private. It is set anew in every frame, so at the click it is the
 * slot one currently sees.
 */
@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor {

    @Accessor("hoveredSlot")
    Slot shokimod$hoveredSlot();

    /** The left edge of the window on the screen: the slots (Slot.x) are counted from here */
    @Accessor("leftPos")
    int shokimod$leftPos();

    /** The top edge of the window on the screen: the slots (Slot.y) are counted from here */
    @Accessor("topPos")
    int shokimod$topPos();

    @Accessor("imageWidth")
    int shokimod$imageWidth();

    @Accessor("imageHeight")
    int shokimod$imageHeight();
}
