package com.shokiteufel.shokimod.mixin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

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
 * Der Rueckfall fuer die Kaesten (2.9.13): Skysofts Lager-Uebersicht bricht {@code Screen.extractRenderState} ab, der Einsprung am Ende lief dort nie. Das Mixin laesst sich im Test
 * nicht anwenden - hier steht, was ohne Spiel pruefbar ist: Gibt es die Methode in der echten Klasse noch genau so, passt die Beschreibung im Mixin dazu, und steht die Datei in einer
 * Konfiguration, die nicht zwingend ist.
 */
class ScreenFallbackMixinTest {

    private static final String TARGET = "extractRenderStateWithTooltipAndSubtitles(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V";

    private static Method handler(String name) throws Exception {
        return ScreenFallbackMixin.class.getDeclaredMethod(name, GuiGraphicsExtractor.class, int.class, int.class, float.class, CallbackInfo.class);
    }

    @Test
    void theMethodItHooksExistsInTheGameWithTheShapeTheDescriptionSays() throws Exception {
        Method target = Screen.class.getMethod("extractRenderStateWithTooltipAndSubtitles", GuiGraphicsExtractor.class, int.class, int.class, float.class);
        assertEquals(void.class, target.getReturnType());
        String descriptor = "extractRenderStateWithTooltipAndSubtitles"
                + java.lang.invoke.MethodType.methodType(target.getReturnType(), target.getParameterTypes()).toMethodDescriptorString();
        assertEquals(TARGET, descriptor);
    }

    @Test
    void thereIsExactlyOneMethodOfThatName() {
        int count = 0;
        for (Method method : Screen.class.getDeclaredMethods()) {
            if (method.getName().equals("extractRenderStateWithTooltipAndSubtitles")) count++;
        }
        assertEquals(1, count);
    }

    @Test
    void theHeadAndTheReturnAreHookedAndNeitherIsRequired() throws Exception {
        Inject head = handler("shokimod$frameStart").getAnnotation(Inject.class);
        Inject tail = handler("shokimod$drawIfMissed").getAnnotation(Inject.class);
        assertNotNull(head);
        assertNotNull(tail);
        assertArrayEquals(new String[] {TARGET}, head.method());
        assertArrayEquals(new String[] {TARGET}, tail.method());
        assertEquals("HEAD", head.at()[0].value());
        assertEquals("RETURN", tail.at()[0].value());
        assertEquals(0, head.require(), "ohne diese Methode soll nichts passieren, nicht der Start abbrechen");
        assertEquals(0, tail.require());
        assertFalse(head.cancellable());
        assertFalse(tail.cancellable(), "der Rueckfall aendert den Ablauf des Fensters nicht");
    }

    private static final String BEHIND_TARGET = "Lnet/minecraft/client/gui/screens/Screen;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V";

    @Test
    void theCallOfTheWindowItselfExistsWithTheShapeTheHookNames() throws Exception {
        Method call = Screen.class.getMethod("extractRenderState", GuiGraphicsExtractor.class, int.class, int.class, float.class);
        assertEquals(void.class, call.getReturnType());
        String descriptor = "L" + Screen.class.getName().replace('.', '/') + ";extractRenderState"
                + java.lang.invoke.MethodType.methodType(call.getReturnType(), call.getParameterTypes()).toMethodDescriptorString();
        assertEquals(BEHIND_TARGET, descriptor);
    }

    @Test
    void theBehindHookSitsAtThatCallSoItRunsBeforeSkysoftsLayerAndIsNotRequired() throws Exception {
        Inject behind = handler("shokimod$drawBehindOverlay").getAnnotation(Inject.class);
        assertNotNull(behind);
        assertArrayEquals(new String[] {TARGET}, behind.method());
        assertEquals("INVOKE", behind.at()[0].value());
        assertEquals(BEHIND_TARGET, behind.at()[0].target(), "der Aufruf des Fensters selbst, nicht der der verzoegerten Elemente, an dem Skysoft haengt");
        assertEquals(0, behind.require(), "ohne diesen Aufruf soll nichts passieren, nicht der Start abbrechen");
        assertFalse(behind.cancellable());
    }

    private static JsonObject read(String resource) throws Exception {
        try (InputStream in = ScreenFallbackMixinTest.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(in, resource + " fehlt");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void theConfigListsTheClassAndIsNotRequired() throws Exception {
        JsonObject config = read("shokimod-overlay.mixins.json");
        assertFalse(config.get("required").getAsBoolean(), "ein Fehler in dieser Datei darf den Start nicht abbrechen");
        assertEquals(0, config.getAsJsonObject("injectors").get("defaultRequire").getAsInt());
        assertEquals("com.shokiteufel.shokimod.mixin", config.get("package").getAsString());
        boolean listed = false;
        for (JsonElement name : config.getAsJsonArray("client")) listed |= name.getAsString().equals("ScreenFallbackMixin");
        assertTrue(listed);
    }

    @Test
    void theConfigIsRegisteredInTheModFile() throws Exception {
        JsonArray mixins = read("fabric.mod.json").getAsJsonArray("mixins");
        boolean registered = false;
        for (JsonElement entry : mixins) {
            JsonObject object = entry.getAsJsonObject();
            if (object.get("config").getAsString().equals("shokimod-overlay.mixins.json")) {
                registered = true;
                assertEquals("client", object.get("environment").getAsString());
            }
        }
        assertTrue(registered);
    }

    @Test
    void theMainConfigStaysAsItWasSoThatThisMixinCannotBreakTheStart() throws Exception {
        for (JsonElement name : read("shokimod.mixins.json").getAsJsonArray("client")) {
            assertFalse(name.getAsString().equals("ScreenFallbackMixin"), "nicht in der zwingenden Konfiguration");
        }
    }
}
