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
 * Das kleine Fenster zum Farbe-Aussuchen: Farbrad, Helligkeit und ein Hexfeld darin - derselbe Baustein, den die
 * Einstellungen (MoulConfig) bei jedem Farbfeld öffnen.
 *
 * Die Einstellungen hängen ihn an ihre eigenen Zeilen; die Fenster dieser Mod haben keine solche Zeile und
 * bekommen ihn hier als eigenes Fenster in der Mitte. Jede Änderung geht sofort an den Empfänger; ein Klick
 * daneben oder Esc bringt zum Fenster davor zurück.
 */
public final class ColourPopup {

    private ColourPopup() {
    }

    /**
     * @param parent das Fenster, zu dem es zurückgeht
     * @param rgb    die Farbe, mit der es aufgeht
     * @param picked bekommt die gewählte Farbe (RGB), sobald sie sich ändert
     */
    public static Screen create(Screen parent, int rgb, IntConsumer picked) {
        Minecraft client = Minecraft.getInstance();
        // Die Deckkraft hat ein Banner-Design hier nicht, die Helligkeit schon
        ColorSelectComponent selector = new ColorSelectComponent(0, 0, ColourText.ofRgb(rgb),
                text -> picked.accept(ColourText.rgb(text, rgb)),
                () -> client.setScreenAndShow(parent),
                false, true);
        GuiContext context = new GuiContext(new CenterComponent(selector));
        return new MoulConfigScreenComponent(Component.literal("Pick a colour"), context, parent);
    }
}
