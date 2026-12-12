package com.shokiteufel.shokimod.mixin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Chat > Tab Complete: The mixin cannot be applied in the test (the game has to be running for that) - this covers what can be checked without the game and what breaks
 * first with a new version: Does the method in Brigadier still exist exactly like this, does the description in the mixin match it, and is the file listed in a configuration
 * that is not mandatory (otherwise an error there aborts the game launch). The development client showed on 28.11.2026 that it takes effect in the running 26.3 client
 * (Brigadier's class got {@code handler$...$shokimod$tabComplete}; a parse over Hypixel-like commands delivered the mod's suggestions).
 */
class CommandDispatcherMixinTest {

    private static final String TARGET = "getCompletionSuggestions(Lcom/mojang/brigadier/ParseResults;I)Ljava/util/concurrent/CompletableFuture;";

    private static Method handler() throws Exception {
        return CommandDispatcherMixin.class.getDeclaredMethod("shokimod$tabComplete", ParseResults.class, int.class, CallbackInfoReturnable.class);
    }

    @Test
    void theMethodItHooksExistsInBrigadierWithTheShapeTheDescriptionSays() throws Exception {
        Method target = CommandDispatcher.class.getMethod("getCompletionSuggestions", ParseResults.class, int.class);
        assertEquals(CompletableFuture.class, target.getReturnType());
        // The description derived from the real method - it must be the text in the mixin, otherwise it does not take effect in this version
        String descriptor = "getCompletionSuggestions"
                + java.lang.invoke.MethodType.methodType(target.getReturnType(), target.getParameterTypes()).toMethodDescriptorString();
        assertEquals(TARGET, descriptor);
    }

    @Test
    void theInjectionNamesThatMethodAndIsNotRequired() throws Exception {
        Inject inject = handler().getAnnotation(Inject.class);
        assertNotNull(inject, "@Inject must be readable at runtime");
        assertArrayEquals(new String[]{TARGET}, inject.method());
        assertEquals(0, inject.require(), "without this method nothing should happen, rather than the launch aborting");
        assertTrue(inject.cancellable(), "the mod's list replaces the server's");
        At at = inject.at()[0];
        assertEquals("HEAD", at.value(), "ask before the server's list");
    }

    @Test
    void theShortWarpsAreAddedBehindTheSameMethodAndAreNotRequiredEither() throws Exception {
        Method second = CommandDispatcherMixin.class.getDeclaredMethod("shokimod$shortWarps", ParseResults.class, int.class, CallbackInfoReturnable.class);
        Inject inject = second.getAnnotation(Inject.class);
        assertNotNull(inject);
        assertArrayEquals(new String[]{TARGET}, inject.method());
        assertEquals(0, inject.require());
        assertTrue(inject.cancellable());
        assertEquals("RETURN", inject.at()[0].value(), "first the server's list, then add to it");
    }

    @Test
    void itTargetsBrigadierWithoutRemapping() throws Exception {
        // @Mixin is only in the class file, not readable at runtime: so look at the class file itself
        byte[] bytes;
        try (InputStream in = CommandDispatcherMixin.class.getResourceAsStream("CommandDispatcherMixin.class")) {
            assertNotNull(in);
            bytes = in.readAllBytes();
        }
        String text = new String(bytes, StandardCharsets.ISO_8859_1);
        assertTrue(text.contains("Lorg/spongepowered/asm/mixin/Mixin;"), "the class is a mixin");
        assertTrue(text.contains("Lcom/mojang/brigadier/CommandDispatcher;"), "with Brigadier's dispatcher as the target");
        assertTrue(text.contains("remap"), "and explicitly without remapping the names (remap = false)");
    }

    private static JsonObject read(String resource) throws Exception {
        try (InputStream in = CommandDispatcherMixinTest.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(in, resource + " is missing");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void theConfigListsTheClassAndIsNotRequired() throws Exception {
        JsonObject config = read("shokimod-tab.mixins.json");
        assertFalse(config.get("required").getAsBoolean(), "an error in this file must not abort the launch");
        assertEquals(0, config.getAsJsonObject("injectors").get("defaultRequire").getAsInt());
        assertEquals("com.shokiteufel.shokimod.mixin", config.get("package").getAsString());
        boolean listed = false;
        for (JsonElement name : config.getAsJsonArray("client")) listed |= name.getAsString().equals("CommandDispatcherMixin");
        assertTrue(listed, "CommandDispatcherMixin is listed in the configuration");
    }

    @Test
    void theConfigIsRegisteredInTheModFile() throws Exception {
        JsonArray mixins = read("fabric.mod.json").getAsJsonArray("mixins");
        boolean registered = false;
        for (JsonElement entry : mixins) {
            JsonObject object = entry.getAsJsonObject();
            if (object.get("config").getAsString().equals("shokimod-tab.mixins.json")) {
                registered = true;
                assertEquals("client", object.get("environment").getAsString());
            }
        }
        assertTrue(registered, "shokimod-tab.mixins.json is listed in fabric.mod.json");
    }

    @Test
    void theMainConfigStaysAsItWasSoThatThisMixinCannotBreakTheStart() throws Exception {
        JsonObject main = read("shokimod.mixins.json");
        for (JsonElement name : main.getAsJsonArray("client")) {
            assertFalse(name.getAsString().equals("CommandDispatcherMixin"), "not in the mandatory configuration");
        }
    }
}
