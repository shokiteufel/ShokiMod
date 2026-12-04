package com.shokiteufel.shokimod.mixin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.gui.font.TextFieldHelper;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Die zwei Einspruenge von Auction duration (2.9.18). Sie lassen sich im Test nicht anwenden - hier steht, was ohne Spiel pruefbar ist: Gibt es die Methoden und Felder in den echten
 * Klassen von 26.3 noch genau so, passt die Beschreibung im Mixin dazu, und stehen die Dateien in einer Konfiguration, die nicht zwingend ist.
 */
class AuctionDurationMixinTest {

    private static final String CLICK_TARGET = "slotClicked(Lnet/minecraft/world/inventory/Slot;IILnet/minecraft/world/inventory/ContainerInput;)V";
    private static final String INIT_TARGET = "init()V";

    @Test
    void theClickMethodExistsInTheGameWithTheShapeTheDescriptionSays() throws Exception {
        Method target = AbstractContainerScreen.class.getDeclaredMethod("slotClicked", Slot.class, int.class, int.class, ContainerInput.class);
        assertEquals(void.class, target.getReturnType());
        String descriptor = "slotClicked" + java.lang.invoke.MethodType.methodType(target.getReturnType(), target.getParameterTypes()).toMethodDescriptorString();
        assertEquals(CLICK_TARGET, descriptor);
    }

    @Test
    void theSignScreenHasTheFieldsAndTheMethodTheMixinNeeds() throws Exception {
        Field messages = AbstractSignEditScreen.class.getDeclaredField("messages");
        assertEquals(String[].class, messages.getType());
        Field signField = AbstractSignEditScreen.class.getDeclaredField("signField");
        assertEquals(TextFieldHelper.class, signField.getType());
        Method init = AbstractSignEditScreen.class.getDeclaredMethod("init");
        assertEquals(void.class, init.getReturnType());
        assertEquals("init" + java.lang.invoke.MethodType.methodType(init.getReturnType(), init.getParameterTypes()).toMethodDescriptorString(), INIT_TARGET);
    }

    @Test
    void theTextFieldCanSelectAllAndInsert() throws Exception {
        assertNotNull(TextFieldHelper.class.getMethod("selectAll"));
        assertNotNull(TextFieldHelper.class.getMethod("insertText", String.class));
    }

    @Test
    void theClickHookCancelsAndIsNotRequired() throws Exception {
        Method handler = AuctionDurationClickMixin.class.getDeclaredMethod("shokimod$slotClicked", Slot.class, int.class, int.class, ContainerInput.class, CallbackInfo.class);
        Inject inject = handler.getAnnotation(Inject.class);
        assertNotNull(inject);
        assertArrayEquals(new String[] {CLICK_TARGET}, inject.method());
        assertEquals("HEAD", inject.at()[0].value());
        assertTrue(inject.cancellable(), "der Klick auf den Knopf soll nicht an den Server gehen");
        assertEquals(0, inject.require(), "ohne diese Methode soll nichts passieren, nicht der Start abbrechen");
    }

    @Test
    void theSignHookFillsAtTheEndOfInitAndIsNotRequired() throws Exception {
        Method handler = AuctionDurationSignMixin.class.getDeclaredMethod("shokimod$prefill", CallbackInfo.class);
        Inject inject = handler.getAnnotation(Inject.class);
        assertNotNull(inject);
        assertArrayEquals(new String[] {INIT_TARGET}, inject.method());
        assertEquals("TAIL", inject.at()[0].value());
        assertFalse(inject.cancellable(), "das Schild geht ganz normal auf");
        assertEquals(0, inject.require());
    }

    private static JsonObject read(String resource) throws Exception {
        try (InputStream in = AuctionDurationMixinTest.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(in, resource + " fehlt");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void theConfigListsBothClassesAndIsNotRequired() throws Exception {
        JsonObject config = read("shokimod-dauer.mixins.json");
        assertFalse(config.get("required").getAsBoolean(), "ein Fehler in dieser Datei darf den Start nicht abbrechen");
        assertEquals(0, config.getAsJsonObject("injectors").get("defaultRequire").getAsInt());
        assertEquals("com.shokiteufel.shokimod.mixin", config.get("package").getAsString());
        boolean click = false;
        boolean sign = false;
        for (JsonElement name : config.getAsJsonArray("client")) {
            click |= name.getAsString().equals("AuctionDurationClickMixin");
            sign |= name.getAsString().equals("AuctionDurationSignMixin");
        }
        assertTrue(click);
        assertTrue(sign);
    }

    @Test
    void theConfigIsRegisteredInTheModFile() throws Exception {
        JsonArray mixins = read("fabric.mod.json").getAsJsonArray("mixins");
        boolean registered = false;
        for (JsonElement entry : mixins) {
            JsonObject object = entry.getAsJsonObject();
            if (object.get("config").getAsString().equals("shokimod-dauer.mixins.json")) {
                registered = true;
                assertEquals("client", object.get("environment").getAsString());
            }
        }
        assertTrue(registered);
    }

    @Test
    void theMainConfigStaysAsItWasSoThatTheseMixinsCannotBreakTheStart() throws Exception {
        for (JsonElement name : read("shokimod.mixins.json").getAsJsonArray("client")) {
            assertFalse(name.getAsString().startsWith("AuctionDuration"), "nicht in der zwingenden Konfiguration");
        }
    }
}
