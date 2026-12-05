package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.QuickSearchButton;
import com.shokiteufel.shokimod.util.SearchOverlayRules.Place;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Quick search: welcher Ort es ist, und - was ohne Spiel pruefbar ist - ob es die Teile, auf denen die Knoepfe ruhen, in den echten Klassen von 26.3 und der Fabric-API noch genau
 * so gibt (Bauteil, Ereignis beim Aufbau eines Fensters, Menue des Spielers, Befehl senden).
 */
class QuickSearchTest {

    private static void withConfig(boolean bazaar, boolean auction, Runnable check) {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.inventory.bazaarAuction.quickSearch.enableBazaar = bazaar;
            c.inventory.bazaarAuction.quickSearch.enableAuctionHouse = auction;
            ModConfig.INSTANCE = c;
            check.run();
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    // ------------------------------------------------------------------ Ort

    @Test
    void theBazaarTitleNeedsTheBazaarSwitch() {
        withConfig(true, false, () -> {
            assertEquals(Place.BAZAAR, QuickSearch.placeOf("Bazaar ➜ Farming"));
            assertNull(QuickSearch.placeOf("Co-op Auction House"), "der Schalter fuer das Auktionshaus ist aus");
        });
        withConfig(false, true, () -> assertNull(QuickSearch.placeOf("Bazaar ➜ Farming")));
    }

    @Test
    void theAuctionHouseTitlesNeedTheAuctionSwitch() {
        withConfig(false, true, () -> {
            assertEquals(Place.AUCTION, QuickSearch.placeOf("Co-op Auction House"));
            assertEquals(Place.AUCTION, QuickSearch.placeOf("Auction House"));
            assertEquals(Place.AUCTION, QuickSearch.placeOf("Auctions Browser"));
        });
    }

    @Test
    void otherWindowsAndTheCosmeticsAuctionHouseGetNoButtons() {
        withConfig(true, true, () -> {
            assertNull(QuickSearch.placeOf("Chest"));
            assertNull(QuickSearch.placeOf("Large Chest"));
            assertNull(QuickSearch.placeOf("Cosmetics"));
            assertNull(QuickSearch.placeOf(""));
            assertNull(QuickSearch.placeOf(null));
        });
    }

    @Test
    void withBothSwitchesOffNothingIsShown() {
        withConfig(false, false, () -> {
            assertNull(QuickSearch.placeOf("Bazaar ➜ Farming"));
            assertNull(QuickSearch.placeOf("Co-op Auction House"));
        });
    }

    // ------------------------------------------------------------------ das Bauteil

    @Test
    void theWidgetBaseHasTheMethodsTheButtonOverrides() throws Exception {
        Method valid = AbstractWidget.class.getDeclaredMethod("isValidClickButton", MouseButtonInfo.class);
        assertEquals(boolean.class, valid.getReturnType());
        assertTrue(Modifier.isProtected(valid.getModifiers()));
        Method click = AbstractWidget.class.getMethod("onClick", MouseButtonEvent.class, boolean.class);
        assertEquals(void.class, click.getReturnType());
        Method draw = AbstractWidget.class.getDeclaredMethod("extractWidgetRenderState", GuiGraphicsExtractor.class, int.class, int.class, float.class);
        assertTrue(Modifier.isAbstract(draw.getModifiers()), "die Zeichnung ist Sache des Knopfes");
        Method narration = AbstractWidget.class.getDeclaredMethod("updateWidgetNarration", NarrationElementOutput.class);
        assertTrue(Modifier.isAbstract(narration.getModifiers()));
        assertNotNull(AbstractWidget.class.getDeclaredMethod("defaultButtonNarrationText", NarrationElementOutput.class));
        assertNotNull(AbstractWidget.class.getConstructor(int.class, int.class, int.class, int.class, Component.class));
        assertNotNull(AbstractWidget.class.getMethod("setTooltip", Tooltip.class));
        assertNotNull(Tooltip.class.getMethod("create", Component.class));
        assertNotNull(AbstractWidget.class.getMethod("isHovered"));
        assertNotNull(MouseButtonEvent.class.getMethod("button"));
        assertNotNull(MouseButtonInfo.class.getMethod("button"));
    }

    @Test
    void theButtonOverridesThem() throws Exception {
        assertEquals(AbstractWidget.class, QuickSearchButton.class.getSuperclass());
        assertNotNull(QuickSearchButton.class.getDeclaredMethod("isValidClickButton", MouseButtonInfo.class));
        assertNotNull(QuickSearchButton.class.getDeclaredMethod("onClick", MouseButtonEvent.class, boolean.class));
        assertNotNull(QuickSearchButton.class.getDeclaredMethod("extractWidgetRenderState", GuiGraphicsExtractor.class, int.class, int.class, float.class));
        assertNotNull(QuickSearchButton.class.getDeclaredMethod("updateWidgetNarration", NarrationElementOutput.class));
    }

    // ------------------------------------------------------------------ der Aufbau eines Fensters

    @Test
    void theFabricApiOffersTheEventAndTheWidgetList() throws Exception {
        assertNotNull(ScreenEvents.class.getField("AFTER_INIT"));
        Method widgets = Screens.class.getMethod("getWidgets", Screen.class);
        assertEquals(List.class, widgets.getReturnType(), "die Liste, in die der Knopf kommt");
    }

    @Test
    void theContainerKeepsItsMenuAndSwitchingScreensDoesNotCloseIt() throws Exception {
        assertNotNull(AbstractContainerScreen.class.getMethod("getMenu"));
        assertNotNull(Player.class.getField("containerMenu"));
        assertNotNull(Minecraft.class.getMethod("setScreenAndShow", Screen.class));
        // Schliesst das Fenster beim Server, tut es onClose (closeContainer); removed, das beim Wechsel des Fensters laeuft, ist dort nicht ueberschrieben
        assertNotNull(AbstractContainerScreen.class.getDeclaredMethod("onClose"));
        assertNotNull(AbstractContainerScreen.class.getDeclaredMethod("removed"));
    }

    @Test
    void aCommandCanBeSentFromTheConnection() throws Exception {
        assertNotNull(ClientPacketListener.class.getMethod("sendCommand", String.class));
    }
}
