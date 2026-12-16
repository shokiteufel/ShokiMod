package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.chat.PlayerNames;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.MouseButtons;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Guild / Party > Party > Chat name menu: a left click on a player's name in the chat opens a small menu - "Party invite", "View Profile", "Guild invite", "Msg Player" - instead of running
 * the click of the name right away.
 *
 * The user's request (14.12., with a picture of the chat and the hover "Click to open ...'s profile in SkyBlock Profile Viewer"): "when a player writes something and you left click
 * on their name, the list should appear as with the party HUD".
 *
 * A name is recognized by what the chat line itself carries: the click of the piece under the pointer is a profile command of Hypixel or of a profile viewer mod ({@code /socialoptions Name},
 * {@code /viewprofile <ID>}, {@code /pv Name} ...). The name is the argument of the command; where that is an ID, it is in the hover ("Click here to view Name's profile"). Every other
 * click - a link, a command of another feature - stays as it is. Shift + click stays with the game too (it inserts the text).
 *
 * The menu looks like the one of the party panel ({@link PartyHud}) and lives as long as the chat window in which it opened.
 */
public final class ChatNameMenu {

    /** A line of the menu, in the order in which it appears there */
    public enum Action {
        PARTY_INVITE("Party invite"),
        VIEW_PROFILE("View Profile"),
        GUILD_INVITE("Guild invite"),
        MESSAGE("Msg Player");

        private final String label;

        Action(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    static final List<Action> ACTIONS = List.of(Action.values());

    private static final float MENU_ALPHA = 0.85f;
    /** The commands whose click means "this player": Hypixel's own and those of the profile viewer mods */
    private static final Set<String> PROFILE_COMMANDS = Set.of(
            "socialoptions", "viewprofile", "pv", "sbpv", "skyblockpv", "profileviewer", "sbprofile");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern COLOUR_CODE = Pattern.compile("§.");
    /** "Click here to view Name's profile", "Click to open Name's profile in SkyBlock Profile Viewer." */
    private static final Pattern HOVER_NAME = Pattern.compile("([A-Za-z0-9_]{1,16})['’]s (?:SkyBlock )?profile", Pattern.CASE_INSENSITIVE);

    private static String menuName = null;
    private static double menuX = 0;
    private static double menuY = 0;
    private static WeakReference<Object> menuScreen = null;

    private ChatNameMenu() {
    }

    // ------------------------------------------------------------------ pure

    /**
     * Pure: the player this click means, or null if it is not the click of a player's name. {@code command} is the command of the click (with or without slash), {@code hover} the
     * hover text of the same piece (may be null).
     */
    static String nameFrom(String command, String hover) {
        if (command == null) return null;
        String text = command.trim();
        if (text.startsWith("/")) text = text.substring(1);
        String[] words = WHITESPACE.split(text);
        if (words.length == 0 || !PROFILE_COMMANDS.contains(words[0].toLowerCase(Locale.ROOT))) return null;
        if (words.length >= 2) {
            String last = words[words.length - 1];
            if (last.length() <= 16 && PlayerNames.isName(last)) return last;
        }
        if (hover != null) {
            // Hypixel writes colour codes into the hover text ("§bName§e's profile"): without removing them the "e" of the code would be read as the name
            Matcher m = HOVER_NAME.matcher(COLOUR_CODE.matcher(hover).replaceAll(""));
            if (m.find() && PlayerNames.isName(m.group(1))) return m.group(1);
        }
        return null;
    }

    /** Pure: the command for a line, without slash, as {@code sendCommand} takes it - or null for "Msg Player" (that one only fills the input line) and for a name that is none */
    static String command(Action action, String name) {
        if (action == null || !PlayerNames.isName(name)) return null;
        return switch (action) {
            case PARTY_INVITE -> "party invite " + name;
            case VIEW_PROFILE -> "pv " + name;
            case GUILD_INVITE -> "guild invite " + name;
            case MESSAGE -> null;
        };
    }

    /** Pure: what "Msg Player" writes into the input line */
    static String messageDraft(String name) {
        return PlayerNames.isName(name) ? "/msg " + name + " " : null;
    }

    // ------------------------------------------------------------------ opening

    /**
     * The click on a piece of a chat line (left button, called before the game handles it). Opens the menu and returns true if the piece is a player's name; false leaves the click
     * to the game.
     */
    public static boolean openFor(Style style, boolean insertionMode) {
        if (!ModConfig.INSTANCE.guild.party.chatNameMenu || insertionMode || style == null) return false;
        // A guild join request: the click opens the profile right away
        if (com.shokiteufel.shokimod.chat.GuildRequestClick.isOwn(style)) return false;
        String command;
        ClickEvent click = style.getClickEvent();
        if (click instanceof ClickEvent.RunCommand run) command = run.command();
        else if (click instanceof ClickEvent.SuggestCommand suggest) command = suggest.command();
        else return false;
        String hover = style.getHoverEvent() instanceof HoverEvent.ShowText show ? show.value().getString() : null;
        String name = nameFrom(command, hover);
        if (name == null) return false;
        Minecraft client = Minecraft.getInstance();
        if (client.getWindow() == null) return false;
        // Your own name: nothing of the menu fits - the click stays what it was
        if (client.player != null && name.equalsIgnoreCase(client.player.getName().getString())) return false;
        menuName = name;
        menuX = client.mouseHandler.xpos() * client.getWindow().getGuiScaledWidth() / client.getWindow().getScreenWidth();
        menuY = client.mouseHandler.ypos() * client.getWindow().getGuiScaledHeight() / client.getWindow().getScreenHeight();
        menuScreen = new WeakReference<>(client.gui.screen());
        return true;
    }

    private static void close() {
        menuName = null;
        menuScreen = null;
    }

    /** The name whose menu is open in this window, or null (and then it is closed) */
    private static String openName(Object screen) {
        String name = menuName;
        if (name == null) return null;
        WeakReference<Object> at = menuScreen;
        if (at == null || at.get() != screen || !ModConfig.INSTANCE.guild.party.chatNameMenu) {
            close();
            return null;
        }
        return name;
    }

    static HudPanel panel(String name, int hovered) {
        HudPanel panel = new HudPanel();
        panel.title(name, HudColours.AQUA);
        for (int i = 0; i < ACTIONS.size(); i++) {
            panel.line(ACTIONS.get(i).label(), i == hovered ? HudColours.YELLOW : HudColours.WHITE);
        }
        return panel;
    }

    // ------------------------------------------------------------------ drawing and clicks

    /** Drawn at the end of the chat window, so above the chat lines */
    public static void draw(GuiGraphicsExtractor graphics, ChatScreen screen, int mouseX, int mouseY) {
        String name = openName(screen);
        Minecraft client = Minecraft.getInstance();
        if (name == null || client.getWindow() == null) return;
        HudPanel plain = panel(name, -1);
        int left = PartyHud.fit(menuX, plain.width(client.font), client.getWindow().getGuiScaledWidth());
        int top = PartyHud.fit(menuY, plain.height(), client.getWindow().getGuiScaledHeight());
        int row = plain.rowAt(client.font, left, top, 1f, mouseX, mouseY);
        panel(name, row - 1).render(graphics, client.font, left, top, MENU_ALPHA);
    }

    /**
     * A click in the chat window while the menu is open: on a line it acts and closes the menu; on the heading it is consumed; next to the menu it closes it and the click goes on
     * (a click on another name opens that one's menu right away).
     */
    public static boolean handleClick(ChatScreen screen, double mouseX, double mouseY, int button) {
        String name = openName(screen);
        Minecraft client = Minecraft.getInstance();
        if (name == null || client.getWindow() == null) return false;
        HudPanel plain = panel(name, -1);
        int left = PartyHud.fit(menuX, plain.width(client.font), client.getWindow().getGuiScaledWidth());
        int top = PartyHud.fit(menuY, plain.height(), client.getWindow().getGuiScaledHeight());
        int row = plain.rowAt(client.font, left, top, 1f, mouseX, mouseY);
        if (row < 0) {
            close();
            return false;
        }
        if (row >= 1 && row - 1 < ACTIONS.size() && MouseButtons.isLeft(button)) {
            Action action = ACTIONS.get(row - 1);
            close();
            if (action == Action.MESSAGE) {
                String draft = messageDraft(name);
                if (draft != null) screen.insertText(draft, true);
            } else {
                String command = command(action, name);
                if (command != null && client.getConnection() != null) client.getConnection().sendCommand(command);
            }
        }
        return true;
    }
}
