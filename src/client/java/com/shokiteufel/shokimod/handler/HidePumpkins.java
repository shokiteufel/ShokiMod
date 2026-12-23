package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

/**
 * Hides the little pumpkins of the Halloween 2026 cosmetics that other players spawn around them.
 *
 * <p>They are not particles but objects carrying one of the pack's models
 * {@code cosmetic/bundles/halloween26/pumpkin_1..3_tintable}. Only the drawing is left out.
 */
public final class HidePumpkins {

    private static final String MODEL = "cosmetic/bundles/halloween26/pumpkin_";

    private HidePumpkins() {
    }

    /** Should this entity not be drawn? Called for every entity in every frame - the switch first */
    public static boolean hides(Entity entity) {
        if (!ModConfig.INSTANCE.particles.hidePumpkins) return false;
        String model = modelOf(entity);
        return model != null && isPumpkin(model);
    }

    static boolean isPumpkin(String model) {
        return model.startsWith("hypixel_skyblock:") && model.contains(MODEL);
    }

    /** The item model an object shows, or null if it shows none */
    static String modelOf(Entity entity) {
        ItemStack stack = null;
        if (entity instanceof Display.ItemDisplay display) {
            Display.ItemDisplay.ItemRenderState state = display.itemRenderState();
            if (state != null) stack = state.itemStack();
        } else if (entity instanceof ItemEntity item) {
            stack = item.getItem();
        } else if (entity instanceof ArmorStand stand) {
            stack = stand.getItemBySlot(EquipmentSlot.HEAD);
            if (stack.isEmpty()) stack = stand.getItemBySlot(EquipmentSlot.MAINHAND);
        }
        if (stack == null || stack.isEmpty()) return null;
        Object model = stack.get(DataComponents.ITEM_MODEL);
        return model == null ? null : model.toString();
    }
}
