package com.shokiteufel.shokimod.mixin;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.environment.LavaFogEnvironment;

import org.joml.Vector3fc;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Fishing > Lava fishing > Lava to Water, the fog: The injections cannot be applied in the test (the game has to be running for that) - this covers what can be checked without the game and what
 * breaks first with a new version: Do the two methods in Minecraft still exist exactly like this (on 26.3 {@code getBaseColor} returns a {@code Vector3fc}, in NoammAddons' 26.1.2 it was still
 * an {@code int}), does the description in the mixins match them, and is the class listed in a configuration that is not mandatory. That they take effect in the running client is NOT shown by this.
 */
class LavaFogEnvironmentMixinTest {

    private static final String SETUP_FOG = "setupFog(Lnet/minecraft/client/renderer/fog/FogData;Lnet/minecraft/client/Camera;Lnet/minecraft/client/multiplayer/ClientLevel;FLnet/minecraft/client/DeltaTracker;)V";
    private static final String BASE_COLOR = "getBaseColor(Lnet/minecraft/client/multiplayer/ClientLevel;Lnet/minecraft/client/Camera;IF)Lorg/joml/Vector3fc;";

    private static Method hideFog() throws Exception {
        return LavaFogEnvironmentMixin.class.getDeclaredMethod("shokimod$hideFog", FogData.class, Camera.class, ClientLevel.class, float.class, DeltaTracker.class, CallbackInfo.class);
    }

    private static Method baseColor() throws Exception {
        return LavaFogEnvironmentMixin.class.getDeclaredMethod("shokimod$baseColor", ClientLevel.class, Camera.class, int.class, float.class, CallbackInfoReturnable.class);
    }

    private static String descriptor(Method m) {
        return m.getName() + MethodType.methodType(m.getReturnType(), m.getParameterTypes()).toMethodDescriptorString();
    }

    @Test
    void setupFogExistsInMinecraftWithTheShapeTheDescriptionSays() throws Exception {
        Method target = LavaFogEnvironment.class.getMethod("setupFog", FogData.class, Camera.class, ClientLevel.class, float.class, DeltaTracker.class);
        assertEquals(void.class, target.getReturnType());
        assertEquals(SETUP_FOG, descriptor(target));
    }

    @Test
    void getBaseColorExistsInMinecraftAndReturnsAVectorNotAnInt() throws Exception {
        Method target = LavaFogEnvironment.class.getMethod("getBaseColor", ClientLevel.class, Camera.class, int.class, float.class);
        assertEquals(Vector3fc.class, target.getReturnType(), "on 26.3 a Vector3fc - an int injection like in Noamm's 26.1.2 would not take effect here");
        assertEquals(BASE_COLOR, descriptor(target));
    }

    @Test
    void theHideFogInjectionNamesSetupFogAtTheHeadAndIsNotRequired() throws Exception {
        Inject inject = hideFog().getAnnotation(Inject.class);
        assertNotNull(inject);
        assertArrayEquals(new String[] {SETUP_FOG}, inject.method());
        assertEquals(0, inject.require(), "without this method nothing should happen, rather than the launch aborting");
        assertTrue(inject.cancellable(), "the lava fog is replaced, not supplemented");
        At at = inject.at()[0];
        assertEquals("HEAD", at.value(), "before the lava fog that would otherwise be set");
    }

    @Test
    void theBaseColorInjectionNamesGetBaseColorAtTheHeadAndIsNotRequired() throws Exception {
        Inject inject = baseColor().getAnnotation(Inject.class);
        assertNotNull(inject);
        assertArrayEquals(new String[] {BASE_COLOR}, inject.method());
        assertEquals(0, inject.require());
        assertTrue(inject.cancellable(), "the color of lava is replaced");
        assertEquals("HEAD", inject.at()[0].value());
    }

    @Test
    void theMixinTargetsLavaFogEnvironment() throws Exception {
        // @Mixin is only in the class file, not readable at runtime: so look at the class file itself
        byte[] bytes;
        try (InputStream in = LavaFogEnvironmentMixin.class.getResourceAsStream("LavaFogEnvironmentMixin.class")) {
            assertNotNull(in);
            bytes = in.readAllBytes();
        }
        String text = new String(bytes, StandardCharsets.ISO_8859_1);
        assertTrue(text.contains("Lorg/spongepowered/asm/mixin/Mixin;"), "the class is a mixin");
        assertTrue(text.contains("Lnet/minecraft/client/renderer/fog/environment/LavaFogEnvironment;"), "with the lava fog as the target");
    }

    @Test
    void theConfigListsTheClass() throws Exception {
        JsonObject config;
        try (InputStream in = LavaFogEnvironmentMixinTest.class.getClassLoader().getResourceAsStream("shokimod-lava.mixins.json")) {
            assertNotNull(in);
            config = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        assertFalse(config.get("required").getAsBoolean());
        boolean listed = false;
        for (JsonElement name : config.getAsJsonArray("client")) listed |= name.getAsString().equals("LavaFogEnvironmentMixin");
        assertTrue(listed, "LavaFogEnvironmentMixin is listed in the non-mandatory configuration");
    }

    @Test
    void theMainConfigDoesNotListIt() throws Exception {
        JsonObject main;
        try (InputStream in = LavaFogEnvironmentMixinTest.class.getClassLoader().getResourceAsStream("shokimod.mixins.json")) {
            assertNotNull(in);
            main = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        for (JsonElement name : main.getAsJsonArray("client")) {
            assertFalse(name.getAsString().equals("LavaFogEnvironmentMixin"), "not in the mandatory configuration");
        }
    }
}
