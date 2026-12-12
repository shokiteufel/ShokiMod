package com.shokiteufel.shokimod.mixin;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The injection of Custom icons (2.11.11). It cannot be applied in the test - this covers what can be checked without the game: Do the method and the call still exist exactly like this in the real
 * classes of 26.3, does the description in the mixin match them, do the items that are recognized and drawn exist, and is the file listed in a configuration that is not mandatory.
 */
class BazaarIconsMixinTest {

    private static final String METHOD = "extractSlot(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/inventory/Slot;II)V";
    private static final String CALL = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;item(Lnet/minecraft/world/item/ItemStack;III)V";

    @Test
    void theSlotMethodAndTheItemCallExistWithTheShapeTheDescriptionsSay() throws Exception {
        Method slot = AbstractContainerScreen.class.getDeclaredMethod("extractSlot", GuiGraphicsExtractor.class, Slot.class, int.class, int.class);
        assertEquals(void.class, slot.getReturnType());
        Method item = GuiGraphicsExtractor.class.getMethod("item", ItemStack.class, int.class, int.class, int.class);
        assertEquals(void.class, item.getReturnType());
    }

    @Test
    void theHookChangesTheFirstValueOfTheItemCallAndIsNotRequired() throws Exception {
        Method handler = BazaarIconsMixin.class.getDeclaredMethod("shokimod$customIcon", ItemStack.class);
        assertEquals(ItemStack.class, handler.getReturnType(), "it returns the item that gets drawn");
        ModifyArg modify = handler.getAnnotation(ModifyArg.class);
        assertNotNull(modify);
        assertArrayEquals(new String[] {METHOD}, modify.method());
        assertEquals(0, modify.index(), "the item is the first value of the call");
        At at = modify.at();
        assertEquals("INVOKE", at.value());
        assertEquals(CALL, at.target());
        assertEquals(0, modify.require(), "without this spot nothing should happen, rather than the launch aborting");
    }

    @Test
    void theItemsTheFeatureRecognizesAndDrawsExist() throws Exception {
        for (String name : new String[] {"FILLED_MAP", "MAP", "TORCH", "REDSTONE_TORCH", "PAPER", "CLOCK"}) {
            assertNotNull(Items.class.getField(name), name);
        }
    }

    private static JsonObject read(String resource) throws Exception {
        try (InputStream in = BazaarIconsMixinTest.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(in, resource + " is missing");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void theConfigListsTheClassAndIsNotRequired() throws Exception {
        JsonObject config = read("shokimod-symbole.mixins.json");
        assertFalse(config.get("required").getAsBoolean(), "an error in this file must not abort the launch");
        assertEquals(0, config.getAsJsonObject("injectors").get("defaultRequire").getAsInt());
        assertEquals("com.shokiteufel.shokimod.mixin", config.get("package").getAsString());
        boolean listed = false;
        for (JsonElement name : config.getAsJsonArray("client")) listed |= name.getAsString().equals("BazaarIconsMixin");
        assertTrue(listed);
    }

    @Test
    void theConfigIsRegisteredInTheModFile() throws Exception {
        boolean registered = false;
        for (JsonElement entry : read("fabric.mod.json").getAsJsonArray("mixins")) {
            JsonObject object = entry.getAsJsonObject();
            if (object.get("config").getAsString().equals("shokimod-symbole.mixins.json")) {
                registered = true;
                assertEquals("client", object.get("environment").getAsString());
            }
        }
        assertTrue(registered);
    }

    @Test
    void theMainConfigStaysAsItWasSoThatThisMixinCannotBreakTheStart() throws Exception {
        for (JsonElement name : read("shokimod.mixins.json").getAsJsonArray("client")) {
            assertFalse(name.getAsString().startsWith("BazaarIcons"), "not in the mandatory configuration");
        }
    }
}
