package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.data.ColourText;
import io.github.notenoughupdates.moulconfig.gui.GuiContext;
import io.github.notenoughupdates.moulconfig.gui.component.CenterComponent;
import io.github.notenoughupdates.moulconfig.gui.component.ColorSelectComponent;
import io.github.notenoughupdates.moulconfig.platform.MoulConfigScreenComponent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.IntConsumer;

/**
 * The small window for picking a color: color wheel, brightness and a hex field in it - the same component that the
 * settings (MoulConfig) open for every color field.
 *
 * The settings attach it to their own rows; the windows of this mod have no such row and
 * get it here as a separate window in the middle. Every change goes to the recipient immediately; a click
 * beside it or Esc brings you back to the window before.
 */
public final class ColourPopup {

    private ColourPopup() {
    }

    /**
     * @param parent the window it goes back to
     * @param rgb    the color it opens with
     * @param picked receives the chosen color (RGB) as soon as it changes
     */
    public static Screen create(Screen parent, int rgb, IntConsumer picked) {
        Minecraft client = Minecraft.getInstance();
        // A banner design has no opacity here, but it does have brightness
        ColorSelectComponent selector = new ColorSelectComponent(0, 0, ColourText.ofRgb(rgb),
                text -> picked.accept(ColourText.rgb(text, rgb)),
                () -> client.setScreenAndShow(parent),
                false, true);
        GuiContext context = new GuiContext(new CenterComponent(selector));
        return new MoulConfigScreenComponent(Component.literal("Pick a colour"), context, parent);
    }
}
