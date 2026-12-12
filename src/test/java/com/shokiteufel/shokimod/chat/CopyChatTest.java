package com.shokiteufel.shokimod.chat;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Chat (part 3) > Copy Chat: what gets copied and which line is under the pointer. */
class CopyChatTest {

    private static MouseButtonEvent click(int button) {
        return new MouseButtonEvent(10, 20, new MouseButtonInfo(button, 0));
    }

    @Test
    void onlyTheRightMouseButtonCopies() {
        assertTrue(CopyChat.isCopyClick(click(InputConstants.MOUSE_BUTTON_RIGHT)));
        assertFalse(CopyChat.isCopyClick(click(InputConstants.MOUSE_BUTTON_LEFT)), "the left click does not copy (up to 2.5.18 it did: there button 1 was the left one)");
        assertFalse(CopyChat.isCopyClick(click(InputConstants.MOUSE_BUTTON_MIDDLE)));
    }

    @Test
    void theRightClickIsButtonThreeOnThisGameVersion() {
        assertTrue(CopyChat.isCopyClick(click(3)));
        assertFalse(CopyChat.isCopyClick(click(1)));
        assertFalse(CopyChat.isCopyClick(click(0)));
    }

    /** The message from the user's screenshot (27.11.): this is how it looks on Hypixel, with colour codes */
    private static final String MONTHLY_REWARD = "§f §e§lMONTHLY §6MVP§6++§6§l REWARDS§f §eYou've been given §a500 SkyBlock Gems §efor having an active§f "
            + "§6§6MVP§6++§6§e subscription this month!§f §eClick §6HERE";

    @Test
    void theWholeMessageIsCopiedWithoutColourCodes() {
        assertEquals(" MONTHLY MVP++ REWARDS You've been given 500 SkyBlock Gems for having an active MVP++ subscription this month! Click HERE",
                CopyChat.chooseText(MONTHLY_REWARD, "ignored", false));
    }

    @Test
    void theLineWithCtrlIsCleanedToo() {
        assertEquals("Click HERE", CopyChat.chooseText("whole", "§eClick §6HERE", true));
    }

    @Test
    void noSectionSignIsLeftAfterTheCleaning() {
        assertFalse(CopyChat.chooseText(MONTHLY_REWARD, "", false).contains("§"));
        assertEquals("Text", CopyChat.withoutColourCodes("Text§"), "a single § at the end");
        assertEquals("Text", CopyChat.withoutColourCodes("§x§1§2§3§4§5§6Text"), "a hex colour code");
        assertEquals("a b", CopyChat.withoutColourCodes("a§r §rb"));
    }

    @Test
    void textWithoutCodesStaysAsItIsAndNullGivesEmpty() {
        assertEquals("Level 6 f e l and 100%", CopyChat.withoutColourCodes("Level 6 f e l and 100%"), "letters and digits without § stay");
        assertEquals("", CopyChat.withoutColourCodes(""));
        assertEquals("", CopyChat.withoutColourCodes(null));
        assertEquals("Zeile 1\nZeile 2", CopyChat.withoutColourCodes("§eZeile 1\n§aZeile 2"), "line breaks stay");
    }

    @Test
    void ctrlCopiesTheLineAndNothingTheWholeMessage() {
        assertEquals("the whole message that wraps", CopyChat.chooseText("the whole message that wraps", "the whole message", false));
        assertEquals("the whole message", CopyChat.chooseText("the whole message that wraps", "the whole message", true));
    }

    @Test
    void aLineOfTheChatIsReadWithoutStylesOrColourCodes() {
        FormattedCharSequence styled = FormattedCharSequence.forward("Hello World", Style.EMPTY.withBold(true));
        assertEquals("Hello World", CopyChat.lineText(styled));
        assertEquals("", CopyChat.lineText(FormattedCharSequence.EMPTY));
    }

    @Test
    void thePointInsideTheRectangleOfATextHitsIt() {
        Matrix3x2f identity = new Matrix3x2f();
        assertTrue(CopyChat.hit(identity, 0, 0, 50, 9, 10, 4));
        assertTrue(CopyChat.hit(identity, 0, 0, 50, 9, 0, 0), "the top left corner is included");
        assertFalse(CopyChat.hit(identity, 0, 0, 50, 9, 60, 4), "to the right of it");
        assertFalse(CopyChat.hit(identity, 0, 0, 50, 9, 50, 4), "the right edge is no longer included");
        assertFalse(CopyChat.hit(identity, 0, 0, 50, 9, 10, 9), "the line below");
        assertFalse(CopyChat.hit(identity, 0, 0, 50, 9, 10, -1), "the line above");
    }

    @Test
    void theMatrixOfTheChatIsUndoneBeforeTheCheck() {
        // Chat size 50 percent: a text that is 0..50 wide in chat coordinates is 25 wide on the screen
        Matrix3x2f half = new Matrix3x2f().scale(0.5f, 0.5f);
        assertTrue(CopyChat.hit(half, 0, 0, 50, 9, 20, 2));
        assertFalse(CopyChat.hit(half, 0, 0, 50, 9, 40, 2));
        assertFalse(CopyChat.hit(half, 0, 0, 50, 9, 10, 6), "on the screen the line is only 4.5 high");

        // With an offset: the chat starts at (4|10)
        Matrix3x2f moved = new Matrix3x2f().translate(4f, 10f);
        assertTrue(CopyChat.hit(moved, 0, 0, 50, 9, 5, 12));
        assertFalse(CopyChat.hit(moved, 0, 0, 50, 9, 2, 12), "left of the chat");
        assertFalse(CopyChat.hit(moved, 0, 0, 50, 9, 5, 5), "above the chat");

        // One line further down in the chat: top = 18
        assertTrue(CopyChat.hit(moved, 0, 18, 50, 9, 5, 30));
        assertFalse(CopyChat.hit(moved, 0, 18, 50, 9, 5, 12));
    }

    @Test
    void aTextWithAnOffsetFromTheAlignmentIsHitWhereItStands() {
        Matrix3x2f identity = new Matrix3x2f();
        assertTrue(CopyChat.hit(identity, 100, 20, 30, 9, 110, 25));
        assertFalse(CopyChat.hit(identity, 100, 20, 30, 9, 90, 25));
    }
}
