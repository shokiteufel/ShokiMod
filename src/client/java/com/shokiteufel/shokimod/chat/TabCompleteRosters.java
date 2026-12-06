package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.TabCompleteCategory;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;

/**
 * Haelt die Listen der Party, der Gilde und der Freunde aus den Chatzeilen auf dem Laufenden - die Quellen fuer die Namen hinter {@code /p}, {@code /g} und {@code
 * /f} (Chat > Tab Complete) und fuer die Zeile "Party (3 members)" im Kasten "Current Chat Display".
 *
 * Herkunft der Idee: SkyHanni (LGPL-2.1, {@code PartyApi}, {@code GuildApi}, {@code FriendApi}); die Regeln stehen in {@link PartyRoster}, {@link GuildRoster} und
 * {@link FriendRoster}. Hier steht nur das Anschliessen: die Zeile kommt aus dem Chat-Weg, die Eintraege der Freundesliste werden aus den Klicks der Zeile gelesen
 * (jeder Eintrag von {@code /friend list} traegt den Klick {@code /viewprofile <Kennung>} und im Hover "Click here to view Name's profile"), die Listen der Freunde
 * und der Gilde liegen in der Einstellungsdatei.
 */
public final class TabCompleteRosters {

    private static boolean loaded = false;

    // Was zuletzt mit der Freundesliste geschah - nur zum Anzeigen (/shoki friends), nichts hier haengt davon ab
    /** Wann zuletzt eine Seite von /friend list gelesen wurde (Millisekunden), 0: noch nie seit dem Start */
    private static long pageAt = 0;
    /** Wie viele Eintraege mit Namen auf dieser Seite standen */
    private static int pageEntries = 0;
    /** Davon neue */
    private static int pageNew = 0;
    /** Eine Zeile mit "Friends (Page ...", die nicht als Titel einer Liste galt - sonst null */
    private static String missedTitle = null;
    /** Zaehler waehrend einer Seite: Eintraege, aus denen ein Name gelesen wurde */
    private static int entriesRead = 0;

    private TabCompleteRosters() {
    }

    /** Die gespeicherten Listen der Freunde und der Gilde einsetzen (einmal; ein zweiter Aufruf ersetzt sie nicht noch einmal) */
    public static void load() {
        if (loaded) return;
        loaded = true;
        TabCompleteCategory c = ModConfig.INSTANCE.chatTab.tabComplete;
        if (c == null) return;
        FriendRoster.INSTANCE.load(c.knownFriends, c.knownBestFriends);
        GuildRoster.INSTANCE.load(c.knownGuildMembers);
    }

    /** Eine Chatzeile mit ihrer Komponente: aendert sie etwas an den Listen? */
    public static void onChatMessage(Component message, String plain) {
        if (plain == null || plain.isEmpty()) return;
        TabCompleteCategory c = ModConfig.INSTANCE.chatTab.tabComplete;
        if (c == null) return;
        load();

        onPartyLine(plain);

        if (GuildRoster.INSTANCE.mightConcern(plain) && GuildRoster.INSTANCE.onLine(plain)) {
            c.knownGuildMembers = new ArrayList<>(GuildRoster.INSTANCE.members());
            ModConfig.INSTANCE.saveNow();
        }

        readFriends(message, plain, c);
    }

    /** Eine Chatzeile nur auf die Freunde hin lesen - ohne Gilde und Party (fuer "Add Friend" im Menue des Party-Kastens, siehe {@code ChatLineReaders}) */
    public static void onFriendLine(Component message, String plain) {
        if (plain == null || plain.isEmpty()) return;
        TabCompleteCategory c = ModConfig.INSTANCE.chatTab.tabComplete;
        if (c == null) return;
        load();
        readFriends(message, plain, c);
    }

    private static void readFriends(Component message, String plain, TabCompleteCategory c) {
        if (!FriendRoster.mightConcern(plain)) return;
        boolean changed = FriendRoster.INSTANCE.onLine(plain);
        if (message != null) {
            if (FriendRoster.isFriendListBlock(plain)) changed |= readPage(message);
            else noteMissedTitle(plain);
        }
        if (changed) {
            c.knownFriends = FriendRoster.INSTANCE.friends();
            c.knownBestFriends = FriendRoster.INSTANCE.bestFriends();
            ModConfig.INSTANCE.saveNow();
        }
    }

    /** Eine Chatzeile nur auf die Party hin lesen - ohne Gilde und Freunde (fuer den Party-Kasten und Only party members, siehe {@code ChatLineReaders}) */
    public static void onPartyLine(String plain) {
        if (plain == null || plain.isEmpty()) return;
        if (PartyRoster.mightConcern(plain)) PartyRoster.INSTANCE.onLine(plain, selfName());
    }

    /** Eine Seite von {@code /friend list} lesen und merken, was daraus wurde (fuer {@code /shoki friends}) */
    private static boolean readPage(Component message) {
        int before = FriendRoster.INSTANCE.friends().size();
        entriesRead = 0;
        boolean changed = readFriendList(message, false);
        pageAt = System.currentTimeMillis();
        pageEntries = entriesRead;
        int known = FriendRoster.INSTANCE.friends().size();
        pageNew = Math.max(0, known - before);
        ShokiMod.LOGGER.info("[Friends] a page of the friend list was read: {} entries, {} new, {} known", pageEntries, pageNew, known);
        return changed;
    }

    /** Die Zeile "Friends (Page ...", die nicht als Titel galt, fuer die Anzeige merken: Genau daran scheiterte Tab Complete bis 2.9.1 */
    static void noteMissedTitle(String plain) {
        if (plain == null) return;
        for (String raw : plain.split("\n")) {
            String line = raw.trim();
            if (line.contains("Friends") && line.contains("(Page ")) {
                missedTitle = line.length() > 80 ? line.substring(0, 80) : line;
                return;
            }
        }
    }

    /** Alles zurueck auf "noch nichts gesehen" (fuer die Pruefungen) */
    static void resetPageState() {
        pageAt = 0;
        pageEntries = 0;
        pageNew = 0;
        missedTitle = null;
        entriesRead = 0;
    }

    /** Was mit der letzten Seite von {@code /friend list} geschah, als eine Zeile fuer {@code /shoki friends} */
    static String pageStatus(long now) {
        String missed = missedTitle == null ? "" : " (a title line that was not recognised: \"" + missedTitle + "\")";
        if (pageAt == 0) {
            return (missedTitle == null ? "no page of /friend list seen since the game started" : "no page was read, but one was seen whose title line was not recognised: \"" + missedTitle + "\"");
        }
        long seconds = Math.max(0, (now - pageAt) / 1000);
        String when = seconds < 120 ? seconds + " s ago" : (seconds / 60) + " min ago";
        if (pageEntries == 0) return "last page " + when + ": title recognised, but no entry could be read (no /viewprofile click with a name in its hover)" + missed;
        return "last page " + when + ": " + pageEntries + " entries read, " + pageNew + " new" + missed;
    }

    /** Ist das der Klick auf das Profil, den jeder Eintrag der Liste traegt? Hypixel schickt ihn mit Schraegstrich; ohne ginge er auch */
    private static boolean isProfileCommand(String command) {
        return command != null && (command.startsWith("/viewprofile") || command.startsWith("viewprofile"));
    }

    /**
     * Ein bester Freund steht fett: Hypixel schreibt das "§l" in den Text des Eintrags, und so liest es auch SkyHanni ({@code FriendApi.readFriendsList}: das erste Wort des Textes
     * enthaelt "§l"). Bis 2.9.1 galt nur die Formatierung des Eintrags; die Funktion unten lesen beide.
     */
    static boolean boldCodeInFirstWord(Component entry) {
        String text = entry.getString().trim();
        int space = text.indexOf(' ');
        return (space < 0 ? text : text.substring(0, space)).contains("§l");
    }

    /** Die Eintraege der Freundesliste einer Seite von {@code /friend list}: Name aus dem Hover, "bester Freund" wenn der Eintrag fett geschrieben ist */
    static boolean readFriendList(Component component, boolean parentBold) {
        boolean changed = false;
        Style style = component.getStyle();
        boolean bold = parentBold || style.isBold();
        if (style.getClickEvent() instanceof ClickEvent.RunCommand run && isProfileCommand(run.command())) {
            String hover = style.getHoverEvent() instanceof HoverEvent.ShowText show ? show.value().getString() : null;
            String name = FriendRoster.nameFromHover(hover);
            if (name != null) {
                entriesRead++;
                changed |= FriendRoster.INSTANCE.addFriend(name, bold || boldCodeInFirstWord(component));
            }
        }
        for (Component sibling : component.getSiblings()) changed |= readFriendList(sibling, bold);
        return changed;
    }

    private static String selfName() {
        Minecraft client = Minecraft.getInstance();
        return client == null || client.player == null ? null : client.player.getName().getString();
    }
}
