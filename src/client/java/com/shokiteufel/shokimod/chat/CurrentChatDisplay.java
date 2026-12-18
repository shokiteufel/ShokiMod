package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;

/**
 * Chat > Current Chat Display: a box in the HUD editor that says which chat you are writing in (All, Party, Guild, Officer, Private, Co-op).
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code CurrentChatDisplay}). The rule comes from there (Hypixel's messages say which chat you are in: see
 * {@link ChatChannelTracker}), the line "Chat: Party (3 members)" and that the box is only there while the chat is open and shortly after - in SkyHanni the part
 * "shortly after" is prepared in the code but never connected ("this is currently never called"); here it applies: two seconds after closing the chat. The
 * implementation is our own work: Java, the box is a box of the HUD editor ({@code SafariHud.Panel.CURRENT_CHAT}).
 *
 * <p>Location: default as in SkyHanni just above the chat input (see {@code CurrentChatHud}). After joining, "All" applies until Hypixel reports otherwise.
 *
 * <p>Deviations: The chat is not forgotten on every world or server change, only when the connection ends. On Hypixel the chat persists across
 * the switches between servers (the party carries on); forgetting on every switch would leave the box almost always empty in SkyBlock. It is only remembered
 * in memory - SkyHanni saves the chat in the player's file.
 */
public final class CurrentChatDisplay {

    /** The box stays this long after closing the chat */
    static final long LINGER_MILLIS = 2000L;

    private static final ChatChannelTracker TRACKER = new ChatChannelTracker();
    private static boolean chatWasOpen = false;
    private static long closedAt = 0L;

    private CurrentChatDisplay() {
    }

    /** This many lines that look like a channel message and yet are not recognised are written to the log by the mod per start - the diagnosis needs no more */
    private static final int MAX_UNRECOGNISED_LOGGED = 20;
    private static int unrecognisedLogged = 0;

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(CurrentChatDisplay::tick);
        // The connection ends: the next switch Hypixel reports is the first one again
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
        // Newly connected: until Hypixel reports otherwise, you are in the "All" chat
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> TRACKER.assumeAllIfUnknown());
        // Your own command "/chat party": an anticipation that Hypixel's answer confirms or corrects (only observed, nothing about the command is changed)
        ClientSendMessageEvents.COMMAND.register(CurrentChatDisplay::onOwnCommand);
    }

    /** A chat line (plain text): does it say which chat you are in? */
    public static void onChatMessage(String plain) {
        ChatChannel before = TRACKER.channel();
        boolean changed = TRACKER.onLine(plain, System.currentTimeMillis());
        if (changed) {
            ShokiMod.LOGGER.info("[Chat] Chat read: {} (previously {}) from \"{}\"", TRACKER.channel(), before, plain);
        } else if (unrecognisedLogged < MAX_UNRECOGNISED_LOGGED && plain != null && plain.contains(" channel") && plain.startsWith("You")) {
            // Looks like a message about the chat but was not read: exactly the line you need when the box is wrong
            unrecognisedLogged++;
            ShokiMod.LOGGER.info("[Chat] Line about a chat not recognised: \"{}\"", plain);
        }
    }

    /** A command you send yourself (without slash) */
    static void onOwnCommand(String command) {
        if (!FeatureGate.currentChatDisplay()) return;
        ChatChannel before = TRACKER.channel();
        if (TRACKER.onOwnCommand(command)) {
            ShokiMod.LOGGER.info("[Chat] Command /{}: chat now {} (previously {}, Hypixel will confirm shortly)", command, TRACKER.channel(), before);
        }
    }

    /** Forget everything */
    public static void reset() {
        TRACKER.reset();
        chatWasOpen = false;
        closedAt = 0L;
    }

    /** The line for the box, with colour codes; empty as long as nothing has been read */
    public static String line() {
        return TRACKER.text(System.currentTimeMillis(), PartyRoster.INSTANCE.members().size());
    }

    /** Chat > Current Chat Display In Chat Bar: the word in front of the typed text ("§9Party: "), or empty if it is off or nothing is to be shown */
    public static String barPrefix(String typed) {
        if (!FeatureGate.currentChatDisplay() || !com.shokiteufel.shokimod.data.ModConfig.INSTANCE.chatTab.currentChatInBar || !com.shokiteufel.shokimod.data.GameState.Server.isSkyblock()) return "";
        return TRACKER.barPrefix(typed, System.currentTimeMillis());
    }

    /** Is the box shown now: with the chat open, and shortly after? */
    public static boolean visibleNow() {
        Minecraft client = Minecraft.getInstance();
        boolean open = client != null && client.gui.screen() instanceof ChatScreen;
        return visible(open, closedAt, System.currentTimeMillis());
    }

    /** The rule, pure: open, or closed less than two seconds ago */
    static boolean visible(boolean chatOpen, long closedAt, long now) {
        return chatOpen || (closedAt > 0L && now - closedAt <= LINGER_MILLIS);
    }

    private static void tick(Minecraft client) {
        if (!FeatureGate.currentChatDisplay()) {
            chatWasOpen = false;
            return;
        }
        boolean open = client.gui.screen() instanceof ChatScreen;
        if (chatWasOpen && !open) closedAt = System.currentTimeMillis();
        chatWasOpen = open;
    }
}
