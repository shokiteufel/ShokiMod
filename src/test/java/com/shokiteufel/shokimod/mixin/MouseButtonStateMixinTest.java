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
 * Shortcuts on a mouse button (2.9.4): The mixin cannot be applied in the test (the game has to be running for that) - this covers what can be checked without the game and what
 * breaks first with a new version: Does {@code MouseHandler.onButton} still exist exactly like this in the real class, does the description in the mixin match it (an error there is the
 * "Invalid descriptor" that aborted the launch in 2.1.5), and is the file listed in a configuration that is not mandatory.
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
        // The description derived from the real method - it must be the text in the mixin, otherwise it does not take effect in this version
        String descriptor = "onButton" + java.lang.invoke.MethodType.methodType(target.getReturnType(), target.getParameterTypes()).toMethodDescriptorString();
        assertEquals(TARGET, descriptor);
    }

    @Test
    void thereIsExactlyOneMethodOfThatNameSoTheDescriptionIsNotNeededToTellThemApart() {
        int count = 0;
        for (Method method : MouseHandler.class.getDeclaredMethods()) {
            if (method.getName().equals("onButton")) count++;
        }
        assertEquals(1, count, "with more than one, the injection into the wrong one would be dangerous (see 2.1.5)");
    }

    @Test
    void theInjectionNamesThatMethodAtTheHeadAndIsNotRequired() throws Exception {
        Inject inject = handler().getAnnotation(Inject.class);
        assertNotNull(inject, "@Inject must be readable at runtime");
        assertArrayEquals(new String[] {TARGET}, inject.method());
        assertEquals(0, inject.require(), "without this method nothing should happen, rather than the launch aborting");
        assertFalse(inject.cancellable(), "the click itself stays unchanged");
        assertEquals("HEAD", inject.at()[0].value());
        assertEquals(At.class, inject.at()[0].annotationType());
    }

    @Test
    void itTargetsTheMouseHandler() throws Exception {
        // @Mixin is only in the class file, not readable at runtime: so look at the class file itself
        byte[] bytes;
        try (InputStream in = MouseButtonStateMixin.class.getResourceAsStream("MouseButtonStateMixin.class")) {
            assertNotNull(in);
            bytes = in.readAllBytes();
        }
        String text = new String(bytes, StandardCharsets.ISO_8859_1);
        assertTrue(text.contains("Lorg/spongepowered/asm/mixin/Mixin;"), "the class is a mixin");
        assertTrue(text.contains("Lnet/minecraft/client/MouseHandler;"), "with the game's mouse handler as the target");
    }

    private static JsonObject read(String resource) throws Exception {
        try (InputStream in = MouseButtonStateMixinTest.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(in, resource + " is missing");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void theConfigListsTheClassAndIsNotRequired() throws Exception {
        JsonObject config = read("shokimod-maus.mixins.json");
        assertFalse(config.get("required").getAsBoolean(), "an error in this file must not abort the launch");
        assertEquals(0, config.getAsJsonObject("injectors").get("defaultRequire").getAsInt());
        assertEquals("com.shokiteufel.shokimod.mixin", config.get("package").getAsString());
        boolean listed = false;
        for (JsonElement name : config.getAsJsonArray("client")) listed |= name.getAsString().equals("MouseButtonStateMixin");
        assertTrue(listed, "MouseButtonStateMixin is listed in the configuration");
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
        assertTrue(registered, "shokimod-maus.mixins.json is listed in fabric.mod.json");
    }

    @Test
    void theMainConfigStaysAsItWasSoThatThisMixinCannotBreakTheStart() throws Exception {
        JsonObject main = read("shokimod.mixins.json");
        for (JsonElement name : main.getAsJsonArray("client")) {
            assertFalse(name.getAsString().equals("MouseButtonStateMixin"), "not in the mandatory configuration");
        }
    }
}
