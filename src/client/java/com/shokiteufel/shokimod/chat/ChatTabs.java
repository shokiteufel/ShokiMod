package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.chat.ChatTabLayout.Bounds;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.ChatTabButton;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.chat.GuiMessage;

import java.util.ArrayList;
import java.util.List;

/**
 * Chat > Chat Tabs (since 2.12.10): a bar of tabs on the chat, each showing only part of the lines - All, General (only what players write), Party, Guild, DM, NPC
 * (everything no player wrote).
 *
 * <p>The user's wish (6 December): "please look at Skysoft's chat tabs, copy them that far, but also add a 'General' chat in which you only see what was written by players ...
 * as default tabs (All / General / Party / Guild / NPC), NPC then being the opposite of General". Looked up in Skysoft ({@code ChatTabs}, {@code ChatTabMessageRouter},
 * {@code ChatScreenMixin}, {@code ChatComponentMixin}; read in the clone):
 * <ul>
 *   <li><b>Filter:</b> Since 26.1 the chat itself has a filter ({@code ChatComponent.setVisibleMessageFilter}); setting it rebuilds the display. The filter also runs while
 *       the chat is closed - whoever has selected Party sees only the party in the game view as well.</li>
 *   <li><b>Everything is stored:</b> The game throws away a line the filter rejects entirely ({@code addMessage}). So that switching to All brings it back, a small
 *       hook ({@code ChatComponentTabsMixin}) keeps the rejected lines in the history too and shows only the matching ones; with tabs switched on the history is longer than the game's 100
 *       lines ({@link #historyLimit()}). If the hook does not take effect, the filter is never set ({@link #noteStorageHook()}): better no tabs than lost lines.</li>
 *   <li><b>Buttons:</b> real widgets ({@link ChatTabButton}) that are added when the chat screen is built (event {@code ScreenEvents.AFTER_INIT} of the Fabric API) - without another
 *       hook into the screen.</li>
 * </ul>
 *
 * <p>{@link ChatLineClassifier} reads the kind of a line, {@link ChatTabRouter} which line belongs in which tab. Messages of this mod ("[ShokiMod] ...") appear
 * only in All and NPC (they are not written by a player) and in the Custom tab if "Other" is on there ({@link #ownLineVisible}); General, Party, Guild and DM show only their own chat.
 *
 * <p>Its own feature under the Chat tab, therefore with the 26.3 switch ({@link FeatureGate#chatTabs()}); off by default; only in SkyBlock.
 */
public final class ChatTabs {

    /** The mod's messages appear in every tab */
    static final String OWN_PREFIX = "[ShokiMod] ";

    private static ChatTab selected = ChatTab.ALL;
    /** Has the hook in {@code addMessage} been called at least once? Only then is it certain that rejected lines are not lost */
    private static boolean hookSeen = false;
    private static boolean warnedAboutHook = false;
    private static boolean applied = false;
    private static ChatTab appliedTab = ChatTab.ALL;
    private static ChatTabRouter.Custom appliedCustom = ChatTabRouter.Custom.NONE;
    private static boolean failedOnce = false;

    private ChatTabs() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(ChatTabs::tick);
        // The connection ends: the chat stays in the game's version (all lines), the selection starts at All again
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> onInit(client, screen));
    }

    private static ModConfig.ChatTabsCategory cfg() {
        return ModConfig.INSTANCE.chatTab.channelTabs;
    }

    // ------------------------------------------------------------------ pure (for tests)

    /** Pure: The tabs of the bar in their order, according to the switches */
    static List<ChatTab> shownTabs(ModConfig.ChatTabsCategory c) {
        List<ChatTab> out = new ArrayList<>(ChatTab.values().length);
        if (c.showAll) out.add(ChatTab.ALL);
        if (c.showGeneral) out.add(ChatTab.GENERAL);
        if (c.showParty) out.add(ChatTab.PARTY);
        if (c.showGuild) out.add(ChatTab.GUILD);
        if (c.showDirect) out.add(ChatTab.DIRECT);
        if (c.showNpc) out.add(ChatTab.NPC);
        if (c.showCustom) out.add(ChatTab.CUSTOM);
        return out;
    }

    /** This is how long the name of the Custom tab may be */
    static final int MAX_CUSTOM_NAME = 12;

    /** Pure: The label of the button; for the Custom tab its own name (at most twelve characters; empty: "Custom") */
    static String labelOf(ChatTab tab, String customName) {
        if (tab != ChatTab.CUSTOM) return tab.label();
        String name = customName == null ? "" : customName.trim();
        if (name.isEmpty()) return ChatTab.CUSTOM.label();
        return name.length() > MAX_CUSTOM_NAME ? name.substring(0, MAX_CUSTOM_NAME).trim() : name;
    }

    /** Pure: What the Custom tab shows, according to the switches */
    static ChatTabRouter.Custom customOf(ModConfig.ChatTabsCategory c) {
        return new ChatTabRouter.Custom(c.customPublic, c.customParty, c.customGuild, c.customDirect, c.customCoop, c.customOther);
    }

    /**
     * Pure: Which command switches the chat on Hypixel when you click this tab? Party: {@code chat party}, Guild: {@code chat guild}, All and General: {@code chat all} - each
     * depending on its switch. DM, NPC and Custom have no chat on Hypixel: null. Also null if the tab was already the selected one (a second click sends nothing). The command without
     * slash, as {@code sendCommand} takes it.
     */
    static String channelCommand(ChatTab before, ChatTab clicked, boolean party, boolean guild, boolean all) {
        if (before == clicked) return null;
        return switch (clicked) {
            case PARTY -> party ? "chat party" : null;
            case GUILD -> guild ? "chat guild" : null;
            case ALL, GENERAL -> all ? "chat all" : null;
            case DIRECT, NPC, CUSTOM -> null;
        };
    }

    /** Pure: Which tab applies? The selected one if it is in the bar, otherwise the first one of the bar (if none is on: All) */
    static ChatTab effective(List<ChatTab> shown, ChatTab chosen) {
        if (shown.contains(chosen)) return chosen;
        return shown.isEmpty() ? ChatTab.ALL : shown.get(0);
    }

    // ------------------------------------------------------------------ called by the game

    /** Are the tabs running now? Switched on and in SkyBlock (the line patterns are those of Hypixel) */
    public static boolean active() {
        return FeatureGate.chatTabs() && GameState.Server.isSkyblock();
    }

    /** The tab that applies now */
    public static ChatTab currentTab() {
        return effective(shownTabs(cfg()), selected);
    }

    /** Is the filter set (a tab other than All)? Then the hook keeps the rejected lines in the history too. */
    public static boolean filterApplied() {
        return applied;
    }

    /** Called by the hook in {@code addMessage}: It works, rejected lines are not lost */
    public static void noteStorageHook() {
        hookSeen = true;
    }

    /**
     * How many lines the history holds: the game has 100, with the tabs as many as are set (at least 100). The hook asks this for every new line, hence only two
     * numbers and one question.
     */
    public static int historyLimit() {
        if (!FeatureGate.chatTabs()) return 100;
        return Math.max(100, cfg().historyLines);
    }

    /**
     * Pure: Does a message of the mod ("[ShokiMod] ...") appear in this tab? It counts like any line no player wrote ({@link ChatLineKind#OTHER}): in All and NPC, in the Custom tab
     * with "Other", otherwise not. The user's wish: on 7 December "Shokimod messages are currently still in the DM tab" (2.13.8: not in DM), then "only in All and npc sounds good" (2.13.12). The
     * mod's warning therefore appears in the All tab - whoever is reading in Party or Guild does not see it there.
     */
    static boolean ownLineVisible(ChatTab tab, ChatTabRouter.Custom custom) {
        return ChatTabRouter.visible(tab, ChatLineKind.OTHER, custom);
    }

    /** Does the line appear in this tab? An error while reading shows the line (better one too many than one swallowed) */
    static boolean visible(ChatTab tab, GuiMessage message) {
        return visible(tab, customOf(cfg()), message);
    }

    /** Like {@link #visible(ChatTab, GuiMessage)}, with what the Custom tab shows (the filter remembers this when it is set) */
    static boolean visible(ChatTab tab, ChatTabRouter.Custom custom, GuiMessage message) {
        try {
            StyledText line = StyledText.of(message.content());
            if (line.plain().startsWith(OWN_PREFIX)) return ownLineVisible(tab, custom);
            // A rewritten line (Player Messages) already knows its kind: its parts are in free order, a pattern for it would be guesswork
            ChatLineKind kind = ChatLineMemory.recall(line.plain());
            if (kind == null) kind = ChatLineClassifier.classify(line, ownName(), ChatPlace.isPrivateIsland(GameState.Server.map));
            return ChatTabRouter.visible(tab, kind, custom);
        } catch (RuntimeException e) {
            warnOnce("reading a chat line failed", e);
            return true;
        }
    }

    private static String ownName() {
        Minecraft client = Minecraft.getInstance();
        return client == null || client.getUser() == null ? "" : client.getUser().getName();
    }

    // ------------------------------------------------------------------ filter

    private static void tick(Minecraft client) {
        if (client.player == null) return;
        boolean running = active();
        ChatTab tab = running ? currentTab() : ChatTab.ALL;
        boolean wantFilter = running && tab != ChatTab.ALL;
        ChatTabRouter.Custom custom = customOf(cfg());
        if (wantFilter && !hookSeen) {
            // Without the hook the filter would throw lines away for good: It is only set once a line has come through the hook
            if (!warnedAboutHook && client.level != null && ++waitingTicks > WAIT_FOR_HOOK_TICKS) {
                warnedAboutHook = true;
                ShokiMod.LOGGER.warn("[ChatTabs] no chat line came through the storage hook after {} ticks - the filter stays off so no line is lost", waitingTicks);
            }
            return;
        }
        // For the Custom tab, a changed selection in the settings also sets the filter anew
        if (wantFilter == applied && (!wantFilter || (tab == appliedTab && (tab != ChatTab.CUSTOM || custom.equals(appliedCustom))))) return;
        apply(client, wantFilter, tab, custom);
    }

    private static int waitingTicks = 0;
    private static final int WAIT_FOR_HOOK_TICKS = 1200;

    private static void apply(Minecraft client, boolean filter, ChatTab tab, ChatTabRouter.Custom custom) {
        try {
            ChatComponent chat = client.gui.hud.getChat();
            if (filter) {
                // Remember first, then set: From the moment it is set every new line should stay in the history, the rejected ones too
                applied = true;
                appliedTab = tab;
                appliedCustom = custom;
                chat.setVisibleMessageFilter(message -> visible(tab, custom, message));
            } else {
                chat.setVisibleMessageFilter(message -> true);
                applied = false;
                appliedTab = ChatTab.ALL;
                appliedCustom = ChatTabRouter.Custom.NONE;
            }
            chat.resetChatScroll();
        } catch (RuntimeException e) {
            warnOnce("setting the chat filter failed", e);
        }
    }

    /** The connection ends or the selection is reset: the filter is dropped, the selection is All again */
    static void reset() {
        ChatLineMemory.clear();
        selected = ChatTab.ALL;
        waitingTicks = 0;
        if (!applied) return;
        Minecraft client = Minecraft.getInstance();
        if (client != null) apply(client, false, ChatTab.ALL, ChatTabRouter.Custom.NONE);
        else applied = false;
    }

    // ------------------------------------------------------------------ bar

    private static void onInit(Minecraft client, Screen screen) {
        if (!(screen instanceof ChatScreen)) return;
        try {
            if (!active()) return;
            ModConfig.ChatTabsCategory c = cfg();
            List<ChatTab> shown = shownTabs(c);
            if (shown.isEmpty()) return;
            List<Integer> widths = new ArrayList<>(shown.size());
            for (ChatTab tab : shown) widths.add(ChatTabLayout.buttonWidth(client.font.width(labelOf(tab, c.customName))));
            double scale = client.options.chatScale().get();
            int chatWidth = (int) Math.round(ChatComponent.getWidth(client.options.chatWidth().get()) * scale);
            int chatHeight = (int) Math.round(ChatComponent.getHeight(client.options.chatHeightFocused().get()) * scale);
            List<Bounds> bounds = ChatTabLayout.layout(c.position, widths, client.getWindow().getGuiScaledHeight(), chatWidth, chatHeight);
            List<AbstractWidget> widgets = Screens.getWidgets(screen);
            for (int i = 0; i < shown.size(); i++) {
                ChatTab tab = shown.get(i);
                Bounds b = bounds.get(i);
                widgets.add(new ChatTabButton(b.x(), b.y(), b.width(), b.height(), labelOf(tab, c.customName), () -> currentTab() == tab, () -> select(tab, screen)));
            }
        } catch (RuntimeException e) {
            warnOnce("adding the tab buttons failed", e);
        }
    }

    /** A click on a button: the tab applies, the filter is set right away, and the input field gets the focus back */
    static void select(ChatTab tab, Screen screen) {
        Minecraft client = Minecraft.getInstance();
        ChatTab before = currentTab();
        selected = tab;
        tick(client);
        sendChannelCommand(client, before, tab);
        client.execute(() -> refocus(client, screen));
    }

    /**
     * The click also switches the chat on Hypixel: Party and Guild send {@code /chat party} and {@code /chat guild} so that what you type goes there; All and General
     * send {@code /chat all} if the switch is on (not by default). Exactly one command goes out per click on another tab, never on its own. Hypixel's answer ("You are now
     * in the PARTY channel") is read by Current Chat Display too, if it is on.
     */
    private static void sendChannelCommand(Minecraft client, ChatTab before, ChatTab clicked) {
        ModConfig.ChatTabsCategory c = cfg();
        String command = channelCommand(before, clicked, c.autoChatParty, c.autoChatGuild, c.autoChatAll);
        if (command == null || client.getConnection() == null) return;
        client.getConnection().sendCommand(command);
    }

    /** After the click the focus is back in the chat's input field (whoever is typing keeps typing) */
    private static void refocus(Minecraft client, Screen screen) {
        if (client.gui.screen() != screen) return;
        for (GuiEventListener child : screen.children()) {
            if (child instanceof EditBox box) {
                screen.setFocused(box);
                return;
            }
        }
    }

    private static void warnOnce(String what, RuntimeException e) {
        if (failedOnce) return;
        failedOnce = true;
        ShokiMod.LOGGER.warn("[ChatTabs] {}: {}", what, e.toString());
    }
}
