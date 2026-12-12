package com.shokiteufel.shokimod.chat;

import net.minecraft.network.chat.Component;

/**
 * An incoming chat line for the rules that rewrite it: the plain text (the patterns run on it) and - only when a rule needs it - the line as
 * {@link StyledText} with colours, click and hover text. This way a line that no rule matches does not cost building the pieces.
 *
 * If the component does not come along (null) or its plain text differs from the one passed in, the line consists of the plain text alone, without style.
 */
final class Incoming {

    final String plain;
    private final Component message;
    private StyledText styled;

    Incoming(String plain, Component message) {
        this.plain = plain;
        this.message = message;
    }

    /** The line with styles; built once */
    StyledText styled() {
        if (styled == null) {
            StyledText fromMessage = message == null ? null : StyledText.of(message);
            styled = fromMessage != null && fromMessage.plain().equals(plain) ? fromMessage : StyledText.ofPlain(plain);
        }
        return styled;
    }
}
