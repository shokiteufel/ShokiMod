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
 * Fishing > Lava fishing > Water to Lava: Der Mixin laesst sich im Test nicht anwenden (dazu muss das Spiel laufen) - hier steht, was ohne Spiel pruefbar ist und bei einer neuen Fassung als
 * Erstes bricht: Gibt es die Methode in Minecraft noch genau so, passt die Beschreibung im Mixin dazu, und steht die Datei in einer Konfiguration, die nicht zwingend ist (sonst bricht
 * ein Fehler dort den Spielstart ab). Dass er im laufenden Client greift, ist damit NICHT gezeigt.
 */
class FluidStateModelSetMixinTest {

    private static final String TARGET = "get(Lnet/minecraft/world/level/material/FluidState;)Lnet/minecraft/client/renderer/block/FluidModel;";

    private static Method handler() throws Exception {
        return FluidStateModelSetMixin.class.getDeclaredMethod("shokimod$waterToLava", FluidState.class, CallbackInfoReturnable.class);
    }

    @Test
    void theMethodItHooksExistsInMinecraftWithTheShapeTheDescriptionSays() throws Exception {
        Method target = FluidStateModelSet.class.getMethod("get", FluidState.class);
        assertEquals(FluidModel.class, target.getReturnType());
        // Die Beschreibung aus der echten Methode abgeleitet - muss der Text im Mixin sein, sonst greift er in dieser Fassung nicht
        String descriptor = "get" + java.lang.invoke.MethodType.methodType(target.getReturnType(), target.getParameterTypes()).toMethodDescriptorString();
        assertEquals(TARGET, descriptor);
    }

    @Test
    void theInjectionNamesThatMethodHooksTheReturnAndIsNotRequired() throws Exception {
        Inject inject = handler().getAnnotation(Inject.class);
        assertNotNull(inject, "@Inject muss zur Laufzeit lesbar sein");
        assertArrayEquals(new String[] {TARGET}, inject.method());
        assertEquals(0, inject.require(), "ohne diese Methode soll nichts passieren, nicht der Start abbrechen");
        assertTrue(inject.cancellable(), "das Modell von Lava ersetzt das von Wasser");
        At at = inject.at()[0];
        assertEquals("RETURN", at.value(), "nach dem Modell, das Minecraft waehlt: nur das Wasser wird getauscht");
    }

    private static JsonObject read(String resource) throws Exception {
        try (InputStream in = FluidStateModelSetMixinTest.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(in, resource + " fehlt");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void theConfigListsTheClassAndIsNotRequired() throws Exception {
        JsonObject config = read("shokimod-lava.mixins.json");
        assertFalse(config.get("required").getAsBoolean(), "ein Fehler in dieser Datei darf den Start nicht abbrechen");
        assertEquals(0, config.getAsJsonObject("injectors").get("defaultRequire").getAsInt());
        assertEquals("com.shokiteufel.shokimod.mixin", config.get("package").getAsString());
        boolean listed = false;
        for (JsonElement name : config.getAsJsonArray("client")) listed |= name.getAsString().equals("FluidStateModelSetMixin");
        assertTrue(listed, "FluidStateModelSetMixin steht in der Konfiguration");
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
        assertTrue(registered, "shokimod-lava.mixins.json steht in fabric.mod.json");
    }

    @Test
    void theMainConfigDoesNotListItSoThisMixinCannotBreakTheStart() throws Exception {
        JsonObject main = read("shokimod.mixins.json");
        for (JsonElement name : main.getAsJsonArray("client")) {
            assertFalse(name.getAsString().equals("FluidStateModelSetMixin"), "nicht in der zwingenden Konfiguration");
        }
    }
}
