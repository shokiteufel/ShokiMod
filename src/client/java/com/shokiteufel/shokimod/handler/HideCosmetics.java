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
 * Hides the small objects that cosmetics spawn around players: pumpkins, snowflakes, gifts, ornaments, candy,
 * petals, leaves, orbs and flames.
 *
 * <p>They are not particles but objects carrying one of the pack's models under {@code item/cosmetic/}.
 * Only the drawing is left out.
 */
public final class HideCosmetics {

    private static final String FOLDER = "hypixel_skyblock:item/cosmetic/";

    private HideCosmetics() {
    }

    /** Should this entity not be drawn? Called for every entity in every frame - the switch first */
    public static boolean hides(Entity entity) {
        if (!ModConfig.INSTANCE.particles.hideCosmetics) return false;
        String model = modelOf(entity);
        return model != null && isCosmetic(model);
    }

    static boolean isCosmetic(String model) {
        return model.startsWith(FOLDER);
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
