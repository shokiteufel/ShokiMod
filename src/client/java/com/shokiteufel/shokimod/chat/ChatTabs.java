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
 * Chat > Chat Tabs (seit 2.12.10): eine Leiste mit Reitern am Chat, die jeweils nur einen Teil der Zeilen zeigen - All, General (nur was Spieler schreiben), Party, Guild, DM, NPC
 * (alles, was kein Spieler schrieb).
 *
 * <p>Wunsch des Users (6.12.): "guck dir bitte Chat tabs von Skysoft an das soweit kopieren aber noch ein 'General' Chat einfuegen in dem man nur von spielern geschriebenes sieht ...
 * als standart tabs (All / General / Party / Guild / NPC), NPC dann das Gegenteil zu General". Nachgesehen bei Skysoft ({@code ChatTabs}, {@code ChatTabMessageRouter},
 * {@code ChatScreenMixin}, {@code ChatComponentMixin}; am Klon gelesen):
 * <ul>
 *   <li><b>Filter:</b> Seit 26.1 kennt der Chat selbst einen Filter ({@code ChatComponent.setVisibleMessageFilter}); er baut beim Setzen die Anzeige neu. Der Filter laeuft auch bei
 *       geschlossenem Chat - wer Party gewaehlt hat, sieht auch im Spielbild nur die Party.</li>
 *   <li><b>Gespeichert wird alles:</b> Das Spiel wirft eine Zeile, die der Filter ablehnt, ganz weg ({@code addMessage}). Damit der Wechsel zu All sie zurueckbringt, haelt ein kleiner
 *       Einsprung ({@code ChatComponentTabsMixin}) auch die abgelehnten Zeilen im Verlauf und zeigt nur die passenden; der Verlauf ist bei eingeschalteten Reitern laenger als die 100
 *       Zeilen des Spiels ({@link #historyLimit()}). Greift der Einsprung nicht, wird der Filter nie gesetzt ({@link #noteStorageHook()}): lieber keine Reiter als verlorene Zeilen.</li>
 *   <li><b>Knoepfe:</b> echte Bauteile ({@link ChatTabButton}), die beim Aufbau des Chat-Fensters dazukommen (Ereignis {@code ScreenEvents.AFTER_INIT} der Fabric-API) - ohne weiteren
 *       Einsprung in das Fenster.</li>
 * </ul>
 *
 * <p>Die Art einer Zeile liest {@link ChatLineClassifier}, welche Zeile in welchen Reiter gehoert, {@link ChatTabRouter}. Mitteilungen dieser Mod ("[ShokiMod] ...") stehen
 * nur in All und NPC (sie sind nicht von einem Spieler geschrieben) und im Custom-Reiter, wenn dort "Other" an ist ({@link #ownLineVisible}); General, Party, Guild und DM zeigen nur ihren Chat.
 *
 * <p>Eigene Funktion unter dem Reiter Chat, also mit dem 26.3-Schalter ({@link FeatureGate#chatTabs()}); von Haus aus aus; nur in SkyBlock.
 */
public final class ChatTabs {

    /** Mitteilungen der Mod stehen in jedem Reiter */
    static final String OWN_PREFIX = "[ShokiMod] ";

    private static ChatTab selected = ChatTab.ALL;
    /** Hat der Einsprung in {@code addMessage} schon einmal gerufen? Erst dann ist sicher, dass abgelehnte Zeilen nicht verloren gehen */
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
        // Die Verbindung endet: der Chat bleibt in der Fassung des Spiels (alle Zeilen), die Wahl beginnt wieder bei All
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> onInit(client, screen));
    }

    private static ModConfig.ChatTabsCategory cfg() {
        return ModConfig.INSTANCE.chatTab.channelTabs;
    }

    // ------------------------------------------------------------------ rein (fuer Pruefungen)

    /** Rein: Die Reiter der Leiste in ihrer Reihenfolge, nach den Schaltern */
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

    /** So lang darf der Name des Custom-Reiters sein */
    static final int MAX_CUSTOM_NAME = 12;

    /** Rein: Die Beschriftung des Knopfes; beim Custom-Reiter der eigene Name (hoechstens zwoelf Zeichen; leer: "Custom") */
    static String labelOf(ChatTab tab, String customName) {
        if (tab != ChatTab.CUSTOM) return tab.label();
        String name = customName == null ? "" : customName.trim();
        if (name.isEmpty()) return ChatTab.CUSTOM.label();
        return name.length() > MAX_CUSTOM_NAME ? name.substring(0, MAX_CUSTOM_NAME).trim() : name;
    }

    /** Rein: Was der Custom-Reiter zeigt, nach den Schaltern */
    static ChatTabRouter.Custom customOf(ModConfig.ChatTabsCategory c) {
        return new ChatTabRouter.Custom(c.customPublic, c.customParty, c.customGuild, c.customDirect, c.customCoop, c.customOther);
    }

    /**
     * Rein: Welcher Befehl wechselt den Chat bei Hypixel, wenn man auf diesen Reiter klickt? Party: {@code chat party}, Guild: {@code chat guild}, All und General: {@code chat all} - je
     * nach Schalter. DM, NPC und Custom haben keinen Chat bei Hypixel: null. Auch null, wenn der Reiter schon der gewaehlte war (ein zweiter Klick schickt nichts). Der Befehl ohne
     * Schraegstrich, wie ihn {@code sendCommand} nimmt.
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

    /** Rein: Welcher Reiter gilt? Der gewaehlte, wenn er in der Leiste steht, sonst der erste der Leiste (ist keiner an: All) */
    static ChatTab effective(List<ChatTab> shown, ChatTab chosen) {
        if (shown.contains(chosen)) return chosen;
        return shown.isEmpty() ? ChatTab.ALL : shown.get(0);
    }

    // ------------------------------------------------------------------ vom Spiel gerufen

    /** Laufen die Reiter jetzt? Eingeschaltet und in SkyBlock (die Muster der Zeilen sind die von Hypixel) */
    public static boolean active() {
        return FeatureGate.chatTabs() && GameState.Server.isSkyblock();
    }

    /** Der Reiter, der jetzt gilt */
    public static ChatTab currentTab() {
        return effective(shownTabs(cfg()), selected);
    }

    /** Steht der Filter (ein anderer Reiter als All)? Dann haelt der Einsprung auch die abgelehnten Zeilen im Verlauf. */
    public static boolean filterApplied() {
        return applied;
    }

    /** Vom Einsprung in {@code addMessage} gerufen: Er arbeitet, abgelehnte Zeilen gehen nicht verloren */
    public static void noteStorageHook() {
        hookSeen = true;
    }

    /**
     * Wie viele Zeilen der Verlauf haelt: das Spiel hat 100, mit den Reitern so viele, wie eingestellt sind (mindestens 100). Der Einsprung fragt das bei jeder neuen Zeile, darum nur zwei
     * Zahlen und eine Frage.
     */
    public static int historyLimit() {
        if (!FeatureGate.chatTabs()) return 100;
        return Math.max(100, cfg().historyLines);
    }

    /**
     * Rein: Steht eine Mitteilung der Mod ("[ShokiMod] ...") in diesem Reiter? Sie zaehlt wie jede Zeile, die kein Spieler schrieb ({@link ChatLineKind#OTHER}): in All und NPC, im Custom-Reiter
     * mit "Other", sonst nicht. Wunsch des Users: am 7.12. "Shokimod nachrichten sind aktuell noch im DM tab drinne" (2.13.8: nicht in DM), danach "nur in All und npc klingt gut" (2.13.12). Die
     * Warnung der Mod steht also im Reiter All - wer in Party oder Guild liest, sieht sie dort nicht.
     */
    static boolean ownLineVisible(ChatTab tab, ChatTabRouter.Custom custom) {
        return ChatTabRouter.visible(tab, ChatLineKind.OTHER, custom);
    }

    /** Steht die Zeile in diesem Reiter? Ein Fehler beim Lesen zeigt die Zeile (lieber eine zu viel als eine verschluckte) */
    static boolean visible(ChatTab tab, GuiMessage message) {
        return visible(tab, customOf(cfg()), message);
    }

    /** Wie {@link #visible(ChatTab, GuiMessage)}, mit dem, was der Custom-Reiter zeigt (der Filter merkt es sich beim Setzen) */
    static boolean visible(ChatTab tab, ChatTabRouter.Custom custom, GuiMessage message) {
        try {
            StyledText line = StyledText.of(message.content());
            if (line.plain().startsWith(OWN_PREFIX)) return ownLineVisible(tab, custom);
            // Eine umgeschriebene Zeile (Player Messages) kennt ihre Art schon: ihre Teile stehen in freier Reihenfolge, ein Muster dafuer waere geraten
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

    // ------------------------------------------------------------------ Filter

    private static void tick(Minecraft client) {
        if (client.player == null) return;
        boolean running = active();
        ChatTab tab = running ? currentTab() : ChatTab.ALL;
        boolean wantFilter = running && tab != ChatTab.ALL;
        ChatTabRouter.Custom custom = customOf(cfg());
        if (wantFilter && !hookSeen) {
            // Ohne den Einsprung wuerde der Filter Zeilen fuer immer wegwerfen: Er wird erst gesetzt, wenn eine Zeile durch ihn gekommen ist
            if (!warnedAboutHook && client.level != null && ++waitingTicks > WAIT_FOR_HOOK_TICKS) {
                warnedAboutHook = true;
                ShokiMod.LOGGER.warn("[ChatTabs] no chat line came through the storage hook after {} ticks - the filter stays off so no line is lost", waitingTicks);
            }
            return;
        }
        // Beim Custom-Reiter setzt auch eine geaenderte Auswahl in den Einstellungen den Filter neu
        if (wantFilter == applied && (!wantFilter || (tab == appliedTab && (tab != ChatTab.CUSTOM || custom.equals(appliedCustom))))) return;
        apply(client, wantFilter, tab, custom);
    }

    private static int waitingTicks = 0;
    private static final int WAIT_FOR_HOOK_TICKS = 1200;

    private static void apply(Minecraft client, boolean filter, ChatTab tab, ChatTabRouter.Custom custom) {
        try {
            ChatComponent chat = client.gui.hud.getChat();
            if (filter) {
                // Zuerst merken, dann setzen: Ab dem Setzen soll jede neue Zeile im Verlauf bleiben, auch die abgelehnte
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

    /** Die Verbindung endet oder die Wahl wird zurueckgesetzt: der Filter faellt weg, die Wahl ist wieder All */
    static void reset() {
        ChatLineMemory.clear();
        selected = ChatTab.ALL;
        waitingTicks = 0;
        if (!applied) return;
        Minecraft client = Minecraft.getInstance();
        if (client != null) apply(client, false, ChatTab.ALL, ChatTabRouter.Custom.NONE);
        else applied = false;
    }

    // ------------------------------------------------------------------ Leiste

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

    /** Ein Klick auf einen Knopf: der Reiter gilt, der Filter wird gleich gesetzt, und das Eingabefeld bekommt den Fokus zurueck */
    static void select(ChatTab tab, Screen screen) {
        Minecraft client = Minecraft.getInstance();
        ChatTab before = currentTab();
        selected = tab;
        tick(client);
        sendChannelCommand(client, before, tab);
        client.execute(() -> refocus(client, screen));
    }

    /**
     * Der Klick wechselt auch den Chat bei Hypixel: Party und Guild schicken {@code /chat party} und {@code /chat guild}, damit das, was man tippt, dorthin geht; All und General
     * schicken {@code /chat all}, wenn der Schalter an ist (von Haus aus nicht). Es geht genau ein Befehl je Klick auf einen anderen Reiter, nie von selbst. Hypixels Antwort ("You are now
     * in the PARTY channel") liest Current Chat Display mit, falls es an ist.
     */
    private static void sendChannelCommand(Minecraft client, ChatTab before, ChatTab clicked) {
        ModConfig.ChatTabsCategory c = cfg();
        String command = channelCommand(before, clicked, c.autoChatParty, c.autoChatGuild, c.autoChatAll);
        if (command == null || client.getConnection() == null) return;
        client.getConnection().sendCommand(command);
    }

    /** Nach dem Klick steht der Fokus wieder im Eingabefeld des Chats (wer tippt, tippt weiter) */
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
