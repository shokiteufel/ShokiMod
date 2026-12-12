package com.shokiteufel.shokimod.mixin;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The injections of Chat Tabs (2.12.10). They cannot be applied in the test - this covers what can be checked without the game: Do the methods, the field of the filter and the
 * calls still exist exactly like this in the real classes of 26.3, do the descriptions in the mixin match them, and is the file listed in a configuration that is not mandatory.
 */
class ChatComponentTabsMixinTest {

    private static final String ADD_MESSAGE = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;"
            + "Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V";
    private static final String TEST_CALL = "Ljava/util/function/Predicate;test(Ljava/lang/Object;)Z";
    private static final String DISPLAY_CALL = "Lnet/minecraft/client/gui/components/ChatComponent;addMessageToDisplayQueue(Lnet/minecraft/client/multiplayer/chat/GuiMessage;)V";

    @Test
    void theChatComponentHasTheMethodsAndTheFilterTheMixinAndTheFeatureNeed() throws Exception {
        Method add = ChatComponent.class.getDeclaredMethod("addMessage", Component.class, MessageSignature.class, GuiMessageSource.class, GuiMessageTag.class);
        assertEquals(void.class, add.getReturnType());
        assertEquals(void.class, ChatComponent.class.getDeclaredMethod("addMessageToDisplayQueue", GuiMessage.class).getReturnType());
        assertEquals(void.class, ChatComponent.class.getDeclaredMethod("addMessageToQueue", GuiMessage.class).getReturnType());
        Field filter = ChatComponent.class.getDeclaredField("visibleMessageFilter");
        assertEquals(Predicate.class, filter.getType(), "the filter that the game itself knows");
        assertEquals(void.class, ChatComponent.class.getMethod("setVisibleMessageFilter", Predicate.class).getReturnType());
        assertEquals(void.class, ChatComponent.class.getMethod("resetChatScroll").getReturnType());
    }

    @Test
    void theStorageHookReplacesTheFilterQuestionAndIsNotRequired() throws Exception {
        Method handler = ChatComponentTabsMixin.class.getDeclaredMethod("shokimod$storeEvenIfHidden", Predicate.class, Object.class);
        assertEquals(boolean.class, handler.getReturnType());
        Redirect redirect = handler.getAnnotation(Redirect.class);
        assertNotNull(redirect);
        assertArrayEquals(new String[] {ADD_MESSAGE}, redirect.method());
        assertEquals("INVOKE", redirect.at().value());
        assertEquals(TEST_CALL, redirect.at().target());
        assertEquals(0, redirect.require(), "without this spot nothing should happen, rather than the launch aborting");
    }

    @Test
    void theDisplayHookSkipsTheLinesTheFilterRefusedAndIsNotRequired() throws Exception {
        Method handler = ChatComponentTabsMixin.class.getDeclaredMethod("shokimod$showOnlyWhatTheFilterWants", ChatComponent.class, GuiMessage.class);
        assertEquals(void.class, handler.getReturnType());
        Redirect redirect = handler.getAnnotation(Redirect.class);
        assertNotNull(redirect);
        assertArrayEquals(new String[] {ADD_MESSAGE}, redirect.method());
        assertEquals(DISPLAY_CALL, redirect.at().target());
        assertEquals(0, redirect.require());
    }

    @Test
    void theHistoryHooksChangeTheHundredOfTheTwoQueuesAndAreNotRequired() throws Exception {
        for (String name : new String[] {"shokimod$longerHistory", "shokimod$longerDisplay"}) {
            Method handler = ChatComponentTabsMixin.class.getDeclaredMethod(name, int.class);
            assertEquals(int.class, handler.getReturnType(), name);
            ModifyConstant modify = handler.getAnnotation(ModifyConstant.class);
            assertNotNull(modify, name);
            Constant constant = modify.constant()[0];
            assertEquals(100, constant.intValue(), name);
            assertEquals(0, modify.require(), name);
        }
        assertArrayEquals(new String[] {"addMessageToQueue"}, ChatComponentTabsMixin.class.getDeclaredMethod("shokimod$longerHistory", int.class).getAnnotation(ModifyConstant.class).method());
        assertArrayEquals(new String[] {"addMessageToDisplayQueue"}, ChatComponentTabsMixin.class.getDeclaredMethod("shokimod$longerDisplay", int.class).getAnnotation(ModifyConstant.class).method());
    }

    private static JsonObject read(String resource) throws Exception {
        try (InputStream in = ChatComponentTabsMixinTest.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(in, resource + " is missing");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void theConfigListsTheClassAndIsNotRequired() throws Exception {
        JsonObject config = read("shokimod-chattabs.mixins.json");
        assertFalse(config.get("required").getAsBoolean(), "an error in this file must not abort the launch");
        assertEquals(0, config.getAsJsonObject("injectors").get("defaultRequire").getAsInt());
        assertEquals("com.shokiteufel.shokimod.mixin", config.get("package").getAsString());
        boolean listed = false;
        for (JsonElement name : config.getAsJsonArray("client")) listed |= name.getAsString().equals("ChatComponentTabsMixin");
        assertTrue(listed);
    }

    @Test
    void theConfigIsRegisteredInTheModFile() throws Exception {
        boolean registered = false;
        for (JsonElement entry : read("fabric.mod.json").getAsJsonArray("mixins")) {
            JsonObject object = entry.getAsJsonObject();
            if (object.get("config").getAsString().equals("shokimod-chattabs.mixins.json")) {
                registered = true;
                assertEquals("client", object.get("environment").getAsString());
            }
        }
        assertTrue(registered);
    }

    @Test
    void theMainConfigStaysAsItWasSoThatThisMixinCannotBreakTheStart() throws Exception {
        for (JsonElement name : read("shokimod.mixins.json").getAsJsonArray("client")) {
            assertFalse(name.getAsString().startsWith("ChatComponentTabs"), "not in the mandatory configuration");
        }
    }
}
