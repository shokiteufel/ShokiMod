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
 * Fishing > Lava fishing > Lava to Water, der Nebel: Die Einspruenge lassen sich im Test nicht anwenden (dazu muss das Spiel laufen) - hier steht, was ohne Spiel pruefbar ist und bei einer
 * neuen Fassung als Erstes bricht: Gibt es die beiden Methoden in Minecraft noch genau so (auf 26.3 liefert {@code getBaseColor} einen {@code Vector3fc}, bei NoammAddons' 26.1.2 war es noch
 * ein {@code int}), passt die Beschreibung in den Mixins dazu, und steht die Klasse in einer Konfiguration, die nicht zwingend ist. Dass sie im laufenden Client greifen, ist damit NICHT gezeigt.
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
        assertEquals(Vector3fc.class, target.getReturnType(), "auf 26.3 ein Vector3fc - ein int-Einsprung wie bei Noamms 26.1.2 griffe hier nicht");
        assertEquals(BASE_COLOR, descriptor(target));
    }

    @Test
    void theHideFogInjectionNamesSetupFogAtTheHeadAndIsNotRequired() throws Exception {
        Inject inject = hideFog().getAnnotation(Inject.class);
        assertNotNull(inject);
        assertArrayEquals(new String[] {SETUP_FOG}, inject.method());
        assertEquals(0, inject.require(), "ohne diese Methode soll nichts passieren, nicht der Start abbrechen");
        assertTrue(inject.cancellable(), "der Lava-Nebel wird ersetzt, nicht ergaenzt");
        At at = inject.at()[0];
        assertEquals("HEAD", at.value(), "vor dem Lava-Nebel, der sonst gesetzt wuerde");
    }

    @Test
    void theBaseColorInjectionNamesGetBaseColorAtTheHeadAndIsNotRequired() throws Exception {
        Inject inject = baseColor().getAnnotation(Inject.class);
        assertNotNull(inject);
        assertArrayEquals(new String[] {BASE_COLOR}, inject.method());
        assertEquals(0, inject.require());
        assertTrue(inject.cancellable(), "die Farbe von Lava wird ersetzt");
        assertEquals("HEAD", inject.at()[0].value());
    }

    @Test
    void theMixinTargetsLavaFogEnvironment() throws Exception {
        // @Mixin steht nur in der Klassendatei, nicht zur Laufzeit lesbar: also die Klassendatei selbst ansehen
        byte[] bytes;
        try (InputStream in = LavaFogEnvironmentMixin.class.getResourceAsStream("LavaFogEnvironmentMixin.class")) {
            assertNotNull(in);
            bytes = in.readAllBytes();
        }
        String text = new String(bytes, StandardCharsets.ISO_8859_1);
        assertTrue(text.contains("Lorg/spongepowered/asm/mixin/Mixin;"), "die Klasse ist ein Mixin");
        assertTrue(text.contains("Lnet/minecraft/client/renderer/fog/environment/LavaFogEnvironment;"), "mit dem Lava-Nebel als Ziel");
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
        assertTrue(listed, "LavaFogEnvironmentMixin steht in der nicht zwingenden Konfiguration");
    }

    @Test
    void theMainConfigDoesNotListIt() throws Exception {
        JsonObject main;
        try (InputStream in = LavaFogEnvironmentMixinTest.class.getClassLoader().getResourceAsStream("shokimod.mixins.json")) {
            assertNotNull(in);
            main = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        for (JsonElement name : main.getAsJsonArray("client")) {
            assertFalse(name.getAsString().equals("LavaFogEnvironmentMixin"), "nicht in der zwingenden Konfiguration");
        }
    }
}
