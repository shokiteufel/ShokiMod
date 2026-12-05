package com.shokiteufel.shokimod.mixin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundSignUpdatePacket;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Der Einsprung von Search overlay (2.11.7). Er laesst sich im Test nicht anwenden - hier steht, was ohne Spiel pruefbar ist: Gibt es die Methode und die Teile, die das Fenster
 * braucht, in den echten Klassen von 26.3 noch genau so, passt die Beschreibung im Mixin dazu, und steht die Datei in einer Konfiguration, die nicht zwingend ist.
 */
class SearchOverlayMixinTest {

    private static final String TARGET = "openTextEdit(Lnet/minecraft/world/level/block/entity/SignBlockEntity;Lnet/minecraft/world/level/block/entity/SignTextSlot;)V";

    @Test
    void theSignMethodExistsInThePlayerWithTheShapeTheDescriptionSays() throws Exception {
        Method target = LocalPlayer.class.getDeclaredMethod("openTextEdit", SignBlockEntity.class, SignTextSlot.class);
        assertEquals(void.class, target.getReturnType());
        String descriptor = "openTextEdit" + java.lang.invoke.MethodType.methodType(target.getReturnType(), target.getParameterTypes()).toMethodDescriptorString();
        assertEquals(TARGET, descriptor);
    }

    @Test
    void theHookCancelsAtTheHeadAndIsNotRequired() throws Exception {
        Method handler = SearchOverlayMixin.class.getDeclaredMethod("shokimod$searchOverlay", SignBlockEntity.class, SignTextSlot.class, CallbackInfo.class);
        Inject inject = handler.getAnnotation(Inject.class);
        assertNotNull(inject);
        assertArrayEquals(new String[] {TARGET}, inject.method());
        assertEquals("HEAD", inject.at()[0].value());
        assertTrue(inject.cancellable(), "das Schild soll nicht aufgehen, wenn das Fenster es uebernimmt");
        assertEquals(0, inject.require(), "ohne diese Methode soll nichts passieren, nicht der Start abbrechen");
    }

    @Test
    void theSignCanBeReadLineByLine() throws Exception {
        Method text = SignBlockEntity.class.getMethod("getText", SignTextSlot.class);
        assertEquals(SignText.class, text.getReturnType());
        Method lines = SignText.class.getMethod("getMessages", boolean.class);
        assertEquals(List.class, lines.getReturnType(), "die vier Zeilen als Liste von Texten");
        assertNotNull(Component.class.getMethod("getString"));
    }

    @Test
    void theUpdatePacketTakesThePositionTheLinesAndTheSide() throws Exception {
        Constructor<ServerboundSignUpdatePacket> packet = ServerboundSignUpdatePacket.class.getConstructor(BlockPos.class, List.class, SignTextSlot.class);
        assertNotNull(packet);
        assertNotNull(SignBlockEntity.class.getMethod("getBlockPos"));
    }

    private static JsonObject read(String resource) throws Exception {
        try (InputStream in = SearchOverlayMixinTest.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(in, resource + " fehlt");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void theConfigListsTheClassAndIsNotRequired() throws Exception {
        JsonObject config = read("shokimod-suche.mixins.json");
        assertFalse(config.get("required").getAsBoolean(), "ein Fehler in dieser Datei darf den Start nicht abbrechen");
        assertEquals(0, config.getAsJsonObject("injectors").get("defaultRequire").getAsInt());
        assertEquals("com.shokiteufel.shokimod.mixin", config.get("package").getAsString());
        boolean listed = false;
        for (JsonElement name : config.getAsJsonArray("client")) listed |= name.getAsString().equals("SearchOverlayMixin");
        assertTrue(listed);
    }

    @Test
    void theConfigIsRegisteredInTheModFile() throws Exception {
        JsonArray mixins = read("fabric.mod.json").getAsJsonArray("mixins");
        boolean registered = false;
        for (JsonElement entry : mixins) {
            JsonObject object = entry.getAsJsonObject();
            if (object.get("config").getAsString().equals("shokimod-suche.mixins.json")) {
                registered = true;
                assertEquals("client", object.get("environment").getAsString());
            }
        }
        assertTrue(registered);
    }

    @Test
    void theMainConfigStaysAsItWasSoThatThisMixinCannotBreakTheStart() throws Exception {
        for (JsonElement name : read("shokimod.mixins.json").getAsJsonArray("client")) {
            assertFalse(name.getAsString().startsWith("SearchOverlay"), "nicht in der zwingenden Konfiguration");
        }
    }
}
