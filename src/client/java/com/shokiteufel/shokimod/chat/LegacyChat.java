package com.shokiteufel.shokimod.chat;

import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

/**
 * Eine Chatzeile aus Text mit Farbcodes ("§a+1.2m"), mit Zeigen-Text und Klick - fuer alle, die nicht im Paket {@code chat} wohnen. {@link StyledText} ist dort
 * eingeschlossen; das hier ist die schmale oeffentliche Tuer (Corpse tracker, 2.7.4).
 */
public final class LegacyChat {

    private LegacyChat() {
    }

    /** Der Text mit Farbcodes als Komponente */
    public static MutableComponent of(String legacy) {
        return StyledText.ofLegacy(legacy == null ? "" : legacy).toComponent();
    }

    /**
     * Der Text mit Farbcodes, mit einem Text beim Zeigen und einem Befehl beim Klick.
     *
     * @param hoverLegacy Zeilen mit Farbcodes, mit {@code \n} getrennt; null ohne Zeigen-Text
     * @param command     der Befehl mit Schraegstrich ("/shoki corpsetracker"); null ohne Klick
     */
    public static MutableComponent of(String legacy, String hoverLegacy, String command) {
        StyledText text = StyledText.ofLegacy(legacy == null ? "" : legacy);
        ClickEvent click = command == null ? null : new ClickEvent.RunCommand(command);
        HoverEvent hover = hoverLegacy == null ? null : StyledText.hoverOf(hoverLegacy);
        return text.withEvents(click, hover).toComponent();
    }
}
