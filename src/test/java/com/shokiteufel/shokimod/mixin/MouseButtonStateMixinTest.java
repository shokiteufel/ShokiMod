package com.shokiteufel.shokimod.mixin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.At;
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
 * Shortcuts auf einer Maustaste (2.9.4): Das Mixin laesst sich im Test nicht anwenden (dazu muss das Spiel laufen) - hier steht, was ohne Spiel pruefbar ist und bei einer neuen
 * Fassung als Erstes bricht: Gibt es {@code MouseHandler.onButton} in der echten Klasse noch genau so, passt die Beschreibung im Mixin dazu (ein Fehler dort ist der
 * "Invalid descriptor", der 2.1.5 den Start abbrach), und steht die Datei in einer Konfiguration, die nicht zwingend ist.
 */
class MouseButtonStateMixinTest {

    private static final String TARGET = "onButton(JLnet/minecraft/client/input/MouseButtonInfo;I)V";

    private static Method handler() throws Exception {
        return MouseButtonStateMixin.class.getDeclaredMethod("shokimod$noteButton", long.class, MouseButtonInfo.class, int.class, CallbackInfo.class);
    }

    @Test
    void theMethodItHooksExistsInTheGameWithTheShapeTheDescriptionSays() throws Exception {
        Method target = MouseHandler.class.getMethod("onButton", long.class, MouseButtonInfo.class, int.class);
        assertEquals(void.class, target.getReturnType());
        // Die Beschreibung aus der echten Methode abgeleitet - muss der Text im Mixin sein, sonst greift er in dieser Fassung nicht
        String descriptor = "onButton" + java.lang.invoke.MethodType.methodType(target.getReturnType(), target.getParameterTypes()).toMethodDescriptorString();
        assertEquals(TARGET, descriptor);
    }

    @Test
    void thereIsExactlyOneMethodOfThatNameSoTheDescriptionIsNotNeededToTellThemApart() {
        int count = 0;
        for (Method method : MouseHandler.class.getDeclaredMethods()) {
            if (method.getName().equals("onButton")) count++;
        }
        assertEquals(1, count, "bei mehr als einer waere der Einsprung auf die falsche gefaehrlich (siehe 2.1.5)");
    }

    @Test
    void theInjectionNamesThatMethodAtTheHeadAndIsNotRequired() throws Exception {
        Inject inject = handler().getAnnotation(Inject.class);
        assertNotNull(inject, "@Inject muss zur Laufzeit lesbar sein");
        assertArrayEquals(new String[] {TARGET}, inject.method());
        assertEquals(0, inject.require(), "ohne diese Methode soll nichts passieren, nicht der Start abbrechen");
        assertFalse(inject.cancellable(), "der Klick selbst bleibt unveraendert");
        assertEquals("HEAD", inject.at()[0].value());
        assertEquals(At.class, inject.at()[0].annotationType());
    }

    @Test
    void itTargetsTheMouseHandler() throws Exception {
        // @Mixin steht nur in der Klassendatei, nicht zur Laufzeit lesbar: also die Klassendatei selbst ansehen
        byte[] bytes;
        try (InputStream in = MouseButtonStateMixin.class.getResourceAsStream("MouseButtonStateMixin.class")) {
            assertNotNull(in);
            bytes = in.readAllBytes();
        }
        String text = new String(bytes, StandardCharsets.ISO_8859_1);
        assertTrue(text.contains("Lorg/spongepowered/asm/mixin/Mixin;"), "die Klasse ist ein Mixin");
        assertTrue(text.contains("Lnet/minecraft/client/MouseHandler;"), "mit dem Maus-Handler des Spiels als Ziel");
    }

    private static JsonObject read(String resource) throws Exception {
        try (InputStream in = MouseButtonStateMixinTest.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(in, resource + " fehlt");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void theConfigListsTheClassAndIsNotRequired() throws Exception {
        JsonObject config = read("shokimod-maus.mixins.json");
        assertFalse(config.get("required").getAsBoolean(), "ein Fehler in dieser Datei darf den Start nicht abbrechen");
        assertEquals(0, config.getAsJsonObject("injectors").get("defaultRequire").getAsInt());
        assertEquals("com.shokiteufel.shokimod.mixin", config.get("package").getAsString());
        boolean listed = false;
        for (JsonElement name : config.getAsJsonArray("client")) listed |= name.getAsString().equals("MouseButtonStateMixin");
        assertTrue(listed, "MouseButtonStateMixin steht in der Konfiguration");
    }

    @Test
    void theConfigIsRegisteredInTheModFile() throws Exception {
        JsonArray mixins = read("fabric.mod.json").getAsJsonArray("mixins");
        boolean registered = false;
        for (JsonElement entry : mixins) {
            JsonObject object = entry.getAsJsonObject();
            if (object.get("config").getAsString().equals("shokimod-maus.mixins.json")) {
                registered = true;
                assertEquals("client", object.get("environment").getAsString());
            }
        }
        assertTrue(registered, "shokimod-maus.mixins.json steht in fabric.mod.json");
    }

    @Test
    void theMainConfigStaysAsItWasSoThatThisMixinCannotBreakTheStart() throws Exception {
        JsonObject main = read("shokimod.mixins.json");
        for (JsonElement name : main.getAsJsonArray("client")) {
            assertFalse(name.getAsString().equals("MouseButtonStateMixin"), "nicht in der zwingenden Konfiguration");
        }
    }
}
