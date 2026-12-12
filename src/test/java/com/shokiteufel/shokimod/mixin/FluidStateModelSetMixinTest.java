package com.shokiteufel.shokimod.mixin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.block.FluidStateModelSet;
import net.minecraft.world.level.material.FluidState;

import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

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
 * Fishing > Lava fishing > Lava to Water: The mixin cannot be applied in the test (the game has to be running for that) - this covers what can be checked without the game and what breaks
 * first with a new version: Does the method in Minecraft still exist exactly like this, does the description in the mixin match it, and is the file listed in a configuration that is not mandatory (otherwise
 * an error there aborts the game launch). That it takes effect in the running client is NOT shown by this.
 */
class FluidStateModelSetMixinTest {

    private static final String TARGET = "get(Lnet/minecraft/world/level/material/FluidState;)Lnet/minecraft/client/renderer/block/FluidModel;";

    private static Method handler() throws Exception {
        return FluidStateModelSetMixin.class.getDeclaredMethod("shokimod$lavaToWater", FluidState.class, CallbackInfoReturnable.class);
    }

    @Test
    void theMethodItHooksExistsInMinecraftWithTheShapeTheDescriptionSays() throws Exception {
        Method target = FluidStateModelSet.class.getMethod("get", FluidState.class);
        assertEquals(FluidModel.class, target.getReturnType());
        // The description derived from the real method - it must be the text in the mixin, otherwise it does not take effect in this version
        String descriptor = "get" + java.lang.invoke.MethodType.methodType(target.getReturnType(), target.getParameterTypes()).toMethodDescriptorString();
        assertEquals(TARGET, descriptor);
    }

    @Test
    void theInjectionNamesThatMethodHooksTheReturnAndIsNotRequired() throws Exception {
        Inject inject = handler().getAnnotation(Inject.class);
        assertNotNull(inject, "@Inject must be readable at runtime");
        assertArrayEquals(new String[] {TARGET}, inject.method());
        assertEquals(0, inject.require(), "without this method nothing should happen, rather than the launch aborting");
        assertTrue(inject.cancellable(), "the model of water replaces that of lava");
        At at = inject.at()[0];
        assertEquals("RETURN", at.value(), "after the model that Minecraft chooses: only lava is swapped");
    }

    private static JsonObject read(String resource) throws Exception {
        try (InputStream in = FluidStateModelSetMixinTest.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(in, resource + " is missing");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void theConfigListsTheClassAndIsNotRequired() throws Exception {
        JsonObject config = read("shokimod-lava.mixins.json");
        assertFalse(config.get("required").getAsBoolean(), "an error in this file must not abort the launch");
        assertEquals(0, config.getAsJsonObject("injectors").get("defaultRequire").getAsInt());
        assertEquals("com.shokiteufel.shokimod.mixin", config.get("package").getAsString());
        boolean listed = false;
        for (JsonElement name : config.getAsJsonArray("client")) listed |= name.getAsString().equals("FluidStateModelSetMixin");
        assertTrue(listed, "FluidStateModelSetMixin is listed in the configuration");
    }

    @Test
    void theConfigIsRegisteredInTheModFileForTheClient() throws Exception {
        JsonArray mixins = read("fabric.mod.json").getAsJsonArray("mixins");
        boolean registered = false;
        for (JsonElement entry : mixins) {
            JsonObject object = entry.getAsJsonObject();
            if (object.get("config").getAsString().equals("shokimod-lava.mixins.json")) {
                registered = true;
                assertEquals("client", object.get("environment").getAsString());
            }
        }
        assertTrue(registered, "shokimod-lava.mixins.json is listed in fabric.mod.json");
    }

    @Test
    void theMainConfigDoesNotListItSoThisMixinCannotBreakTheStart() throws Exception {
        JsonObject main = read("shokimod.mixins.json");
        for (JsonElement name : main.getAsJsonArray("client")) {
            assertFalse(name.getAsString().equals("FluidStateModelSetMixin"), "not in the mandatory configuration");
        }
    }
}
