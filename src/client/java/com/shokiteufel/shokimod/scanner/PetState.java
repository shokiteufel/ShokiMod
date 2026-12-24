package com.shokiteufel.shokimod.scanner;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import com.shokiteufel.shokimod.util.PetBook;
import com.shokiteufel.shokimod.util.PetIcons;
import com.shokiteufel.shokimod.util.PetIdentity;
import com.shokiteufel.shokimod.util.PetLevels;
import com.shokiteufel.shokimod.util.PetLog;
import com.shokiteufel.shokimod.util.ScoreboardUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Which pet is currently out, and how far it is on the way to the next level.
 *
 * Two sources, because neither is enough on its own:
 *
 *   1. The Autopet line in chat. It comes with every switch and names level and name,
 *      but nothing about the progress.
 *   2. The pet menu, as soon as it is open. There the description of the active
 *      pet says how much experience is missing until the next level.
 *
 * So the progress stays as it is until the menu is opened again - as with
 * every mod that cannot count it itself. What was last recognised is in
 * {@link #status()}: the tester sees the game, not the code.
 */
public final class PetState {

    /**
     * The pet switch in both spellings: "Autopet equipped your
     * [Lvl 100] Golden Dragon!" on automatic switching, "You summoned your
     * Golden Dragon!" on a manual summon. The second line names no level - SkyHanni
     * knows it that way (test: "You summoned your Rabbit ✦!"); the pattern required it until
     * 1.19.4 and therefore never read the manual summon.
     *
     * The start of the line decides: messages about other people's finds read
     * "[MVP+] Spieler has obtained [Lvl 1] EPIC Bal!" and must never match -
     * otherwise the box would show a stranger's pet.
     */
    private static final Pattern AUTOPET = Pattern.compile(
            "^(?:Autopet equipped your|You summoned your) (?:\\[Lvl (?<lvl>\\d+)\\] )?(?<name>.+?)!.*$", Pattern.CASE_INSENSITIVE);
    /** The same information in the name of a pet slot: "[Lvl 42] Ender Dragon" */
    /**
     * The name of a slot in the pet menu: "[Lvl 87] Enderman".
     *
     * A favourite (shift-left-click in the menu) has a star in front: "★ [Lvl 100] Ammonite ✦". Until
     * 1.19.8 the pattern expected the name to start right with "[Lvl" - favourites were overlooked: no picture, no item, not even in the log.
     * That is why ShokiTeufel's Ammonite with skin (a favourite) was missing skin picture and item in the box.
     *
     * Something may also stand between number and bracket. For pets at maximum level
     * Hypixel and other mods put a symbol there ("[Lvl 100✦]"), and a
     * pattern that only tolerates digits silently skipped the slot. This hit
     * exactly one pet - the equipped one with overflow - while all others
     * were remembered cleanly: that is why there were eighty-seven pictures and
     * precisely the one looked for was missing. The tab list had long been that tolerant;
     * the menu stayed strict, although it reads the same names.
     */
    private static final Pattern MENU_NAME = Pattern.compile(
            "^(?:\\W{1,3}\\s*)?\\[Lvl (?<lvl>\\d+)[^\\]]*\\]\\s*(?<name>.+)$");
    /** "Progress to Level 41: 79.9%" */
    private static final Pattern PROGRESS = Pattern.compile(
            "^Progress to Level (?<next>\\d+): (?<percent>[\\d.,]+)%$", Pattern.CASE_INSENSITIVE);
    /** The line below: "18,532.1/23.2k" - first collected, then needed */
    private static final Pattern XP_LINE = Pattern.compile(
            "(?<have>[\\d.,]+[kKmMbB]?)\\s*/\\s*(?<need>[\\d.,]+[kKmMbB]?)\\s*$");
    /** Appears instead of the progress line as soon as the pet has reached the top */
    private static final Pattern MAX_LEVEL = Pattern.compile("^MAX LEVEL$", Pattern.CASE_INSENSITIVE);
    /** The line below names the total collected experience: "> 18,617,563 XP" */
    private static final Pattern TOTAL_XP = Pattern.compile(
            "^[^0-9]{0,3}(?<xp>[0-9][0-9,.]*)\\s*XP$", Pattern.CASE_INSENSITIVE);
    /** The item the pet holds: "Held Item: Textbook" */
    private static final Pattern HELD_ITEM = Pattern.compile(
            "^Held Item:\\s*(?<item>.+)$", Pattern.CASE_INSENSITIVE);
    /**
     * The heading of the pet block in the tab list. Below it are two lines:
     * "[Lvl 200] [332*] Golden Dragon" and "+628,040,665.1 XP".
     *
     * This source is superior to the calculation: it is always there as long as the
     * tab list exists, states the overflow ready-made and above all says which pet
     * is REALLY out - the menu only shows what was just clicked.
     */
    private static final Pattern TAB_HEAD = Pattern.compile("^Pet:$", Pattern.CASE_INSENSITIVE);
    /**
     * The line with level, possible overflow level and name.
     *
     * Something may also stand after the number: for a pet at maximum level
     * Hypixel puts a symbol there, "[Lvl 100✦]". The pattern in the menu had long been
     * tolerant of that, this one was not - and because a match is mandatory, nothing at all
     * arrived from the tab list any more. The display stayed at the state of the last
     * menu visit, while levels kept being reported in chat.
     */
    private static final Pattern TAB_PET = Pattern.compile(
            "^\\[Lvl (?<lvl>\\d+)[^\\]]*\\]\\s*(?:\\[(?<over>\\d+)(?<altmark>[^\\]]*)\\]\\s*)?(?<name>.+)$");
    /** The experience below it: "+628,040,665.1 XP" */
    private static final Pattern TAB_XP = Pattern.compile(
            "^\\+?(?<xp>[0-9][0-9,.]*)\\s*XP$", Pattern.CASE_INSENSITIVE);
    /**
     * The progress of a pet below maximum level: "33,915/179.7k XP (18.9%)". Until 1.19.4 this line and "MAX LEVEL"
     * were taken for the name of the pet item - for a pet without an item it stands where the item would otherwise
     * stand. As long as the item was not displayed, it went unnoticed.
     */
    private static final Pattern TAB_PROGRESS = Pattern.compile(
            "^(?<have>[0-9][0-9,.]*[kKmMbB]?)\\s*/\\s*(?<need>[0-9][0-9,.]*[kKmMbB]?)\\s*XP(?:\\s*\\((?<pct>[0-9.]+)%\\))?$",
            Pattern.CASE_INSENSITIVE);
    /** The hover text of the Autopet line names the item: "Held Item: Poignant Lucky Clover" */
    private static final Pattern HOVER_ITEM = Pattern.compile(
            "Held Item:\\s*(?<item>.+?)\\s*$", Pattern.CASE_INSENSITIVE);

    /** What a level above the maximum level costs - the same for every pet */
    private static final int OVERFLOW_STEP = 1_886_700;
    /** The rarities Hypixel assigns to pets - in this spelling */
    private static final java.util.Set<String> RARITIES = java.util.Set.of(
            "COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC", "DIVINE");
    /**
     * What other mods put in front of the name, for example "[332*]" for their own
     * overflow level. Without stripping it the pet would later be named that way, our own
     * calculation would run alongside it, and the number would appear twice in the box.
     */
    private static final Pattern FOREIGN_TAG = Pattern.compile("^(?:\\[[^\\]]*\\]\\s*)+");
    /** This is only in the description of the active pet */
    private static final String ACTIVE_HINT = "click to despawn";
    private static final Pattern COLOUR_CODE = Pattern.compile("§.");
    /** Looking into the open menu more often than this is not worth it */
    private static final long MENU_GAP_MILLIS = 500L;

    private static volatile String name = "";
    /**
     * The same name as Hypixel writes it - with the symbol of a pet skin.
     *
     * Kept separately because the two serve different purposes: assignment goes by the
     * bare name, otherwise a pet with a skin does not find its picture again. What is shown
     * is what stands in the game - otherwise one can no longer tell from the box that the
     * pet wears a skin.
     */
    private static volatile String shown = "";
    private static volatile int level = 0;
    /**
     * What the pet is recognised by: name, skin symbol and item (see PetIdentity). Two pets with the same name have
     * two keys - picture and overflow belong to the key, not to the name.
     */
    private static volatile String key = "";
    /** Does the pet wear a skin? The symbol after the name says so in every source */
    private static volatile boolean skin = false;
    /** When the Autopet line or the pet menu last said which pet is out - and which one */
    private static volatile long assertedAt = 0L;
    private static volatile String assertedKey = "";
    /**
     * This long the Autopet line or the menu counts for more than the tab list. The tab list needs a
     * moment after a switch and in the meantime still shows the old pet; without this period the box jumped back and
     * showed one pet's experience for the other. SkyHanni likewise waits five seconds.
     */
    private static final long TAB_DELAY_MILLIS = 5000L;
    /** For the log: what was last read from the tab list and decided */
    private static String lastTabSignature = "";
    private static String lastTabBlock = "";
    private static long lastTabXpLog = 0L;
    /**
     * When something last happened with the pet (Autopet line, menu, change of the key). After an event the
     * log records every new state of the tab list for twenty seconds - that is exactly where one can read off how long it
     * lags behind and in which order its lines flip.
     */
    private static volatile long lastPetEventAt = 0L;
    private static final long TAB_BURST_MILLIS = 20_000L;
    private static boolean menuOpen = false;
    private static final Set<String> menuLogged = new HashSet<>();
    private static volatile String rarity = "";
    /** The tab list already knows the rarity - then the menu does not count against it */
    private static volatile boolean rarityFromTab = false;
    private static volatile double percent = -1.0;
    private static volatile double xpHave = -1.0;
    private static volatile double xpNeed = -1.0;
    private static volatile double totalXp = -1.0;
    /**
     * Which pet the total experience belongs to.
     *
     * The number alone does not say that, and if it is calculated with the level table of another
     * pet, a level comes out that never existed: the 878,141,630 experience
     * of a Golden Dragon give exactly 452 with the Ammonite's table - and that often
     * "leveled up to level 452" appeared in chat.
     */
    private static volatile String totalXpPet = "";
    private static volatile boolean atMax = false;
    private static volatile int overflowLevel = 0;
    private static volatile double overflowXp = 0.0;
    private static volatile String heldItem = "";
    private static volatile net.minecraft.world.item.ItemStack icon =
            net.minecraft.world.item.ItemStack.EMPTY;
    private static volatile long seenAt = 0L;
    private static volatile String from = "nothing seen yet";
    private static long lastMenuLook = 0L;

    private PetState() {
    }

    public static boolean known() {
        return !name.isEmpty();
    }

    /** For the display: with the skin symbol, if one is attached */
    public static String shownName() {
        return shown.isEmpty() ? name : shown;
    }

    public static String name() {
        return name;
    }

    /** The key of the active pet (name, skin, item) - for picture and overflow */
    public static String key() {
        return key.isEmpty() ? name : key;
    }

    public static int level() {
        return level;
    }

    public static String rarity() {
        return rarity;
    }

    /** Progress to the next level in percent, or -1 if unknown */
    public static double percent() {
        return percent;
    }

    public static double xpHave() {
        return xpHave;
    }

    public static double xpNeed() {
        return xpNeed;
    }

    /** Total collected experience, or -1 if unknown */
    public static double totalXp() {
        return totalXp;
    }

    /** Is the pet at its maximum level? */
    public static boolean atMaxLevel() {
        return atMax;
    }

    /** Levels above the maximum level - 0 if none or not yet calculated */
    public static int overflowLevel() {
        return overflowLevel;
    }

    /** Experience above the maximum level */
    public static double overflowXp() {
        return overflowXp;
    }

    /**
     * Level and overflow added together: [Lvl 200] and 332 above it become 532.
     *
     * Applies the same to every pet - the dragons keep counting from their maximum level 200,
     * all others from 100.
     */
    public static int combinedLevel() {
        return level + overflowLevel;
    }

    /** The item the pet holds, or empty */
    public static String heldItem() {
        return heldItem;
    }

    /** The pet's picture from the menu, or an empty item */
    public static net.minecraft.world.item.ItemStack icon() {
        return icon;
    }

    /** When entering SkyBlock, Hypixel names the ID of the profile: "Profile ID: 833f3e3c-..." */
    private static final Pattern PROFILE_ID = Pattern.compile("^Profile ID: ([0-9a-fA-F-]{36})$");
    private static volatile String profileId = "";

    /**
     * The ID of the profile you are currently playing in (lower case), or empty as long as Hypixel has not named it yet. The equipment slots
     * next to the inventory (UI & Visuals) also keep their items apart per profile and ask here.
     */
    public static String profileId() {
        return profileId;
    }

    /**
     * A new server within the SkyBlock session (island, Hub, Dungeon): which pet is out stays until Autopet, a manual summon or
     * the tab list says otherwise. Previously everything was forgotten; in the Dungeon there is no pet widget in the tab list, and the mod no longer
     * knew the pet there (Schiggy, 09.11.). Only the timing of the sources (tab list period, menu) starts anew. A different profile announces itself with
     * "Profile ID" (see {@link #profilGesehen}): then the old state really no longer applies.
     */
    public static void worldJoined() {
        assertedAt = 0L;
        assertedKey = "";
        lastTabSignature = "";
        lastTabBlock = "";
        lastPetEventAt = 0L;
        menuOpen = false;
        menuLogged.clear();
        if (known() && !from.startsWith("kept")) from = "kept across the world change (" + from + ")";
    }

    /** The ID of the profile you are currently playing in: if it changes, the pet belongs to the other profile and is forgotten */
    static void profilGesehen(String id) {
        String neu = id == null ? "" : id.toLowerCase(Locale.ROOT);
        if (!neu.isEmpty() && !profileId.isEmpty() && !profileId.equals(neu)) {
            reset();
        }
        if (!neu.isEmpty()) profileId = neu;
    }

    /** After a profile switch (and in tests) the old state no longer applies */
    public static void reset() {
        name = "";
        shown = "";
        key = "";
        skin = false;
        assertedAt = 0L;
        assertedKey = "";
        lastTabSignature = "";
        lastTabBlock = "";
        lastPetEventAt = 0L;
        menuOpen = false;
        menuLogged.clear();
        level = 0;
        rarity = "";
        percent = -1.0;
        xpHave = -1.0;
        xpNeed = -1.0;
        totalXp = -1.0;
        totalXpPet = "";
        atMax = false;
        overflowLevel = 0;
        overflowXp = 0.0;
        heldItem = "";
        icon = net.minecraft.world.item.ItemStack.EMPTY;
        seenAt = 0L;
        from = "nothing seen yet";
    }

    /** A line for the diagnostic report */
    public static String status() {
        if (!known()) return "active pet: none seen yet";
        StringBuilder out = new StringBuilder("active pet: ")
                .append('[').append(level).append("] ").append(name);
        out.append(" {key ").append(key()).append('}');
        if (!rarity.isEmpty()) out.append(" (").append(rarity.toLowerCase(Locale.ROOT)).append(')');
        if (percent >= 0) out.append(String.format(Locale.US, ", %.1f%% to next", percent));
        if (atMax) out.append(", MAX");
        // Name the experience too, not only the level: without it "no
        // overflow line in the tab" cannot be separated from "experience not enough yet" -
        // and exactly this question arises when there is nothing in the box
        if (overflowXp > 0) {
            out.append(String.format(Locale.US, ", overflow %.0f xp = %d level(s) [%d per level]",
                    overflowXp, overflowLevel, OVERFLOW_STEP));
        } else {
            out.append(", no overflow xp in tab");
        }
        if (!heldItem.isEmpty()) out.append(", holding ").append(heldItem);
        out.append(icon.isEmpty() ? ", NO ICON" : ", icon ok");
        out.append(", ").append(com.shokiteufel.shokimod.util.PetIcons.withImage())
           .append(" image(s) of ").append(com.shokiteufel.shokimod.util.PetIcons.size())
           .append(" entries remembered");
        // If the picture is missing, the bare count says nothing about the cause:
        // whether the entry is missing, whether it only carries the overflow level, or whether it
        // is there and just cannot be built. That is stated here
        if (icon.isEmpty() && !name.isEmpty()) {
            out.append(", stored: ")
               .append(com.shokiteufel.shokimod.util.PetIcons.describe(key()));
        }
        out.append(", from ").append(from);
        if (seenAt > 0) {
            long seconds = Math.max(0, (System.currentTimeMillis() - seenAt) / 1000L);
            out.append(", seen ").append(seconds < 60 ? seconds + "s ago" : (seconds / 60) + "min ago");
        }
        return out.toString();
    }

    /**
     * The chat lines about the pet. The switch via Autopet is the only message about the active pet that comes without an open
     * menu.
     *
     * The line names level, name and the skin symbol; the item is only in the hover text behind "VIEW RULE" (that is
     * how SkyHanni reads it too). This way, with two pets of the same name, the right one is meant immediately - the tab list
     * takes a while for that and in the meantime still shows the old one (see processTabList).
     */
    public static void onChatMessage(Component message, String plain) {
        String line = plain.trim();
        Matcher profil = PROFILE_ID.matcher(line);
        if (profil.matches()) {
            profilGesehen(profil.group(1));
            return;
        }
        if (isPetLine(line)) {
            lastPetEventAt = System.currentTimeMillis();
            logChatLine(message, line);
        }
        Matcher m = AUTOPET.matcher(line);
        if (!m.matches()) return;
        String neu = cleanName(m.group("name"));
        String neuGezeigt = displayName(m.group("name"));
        boolean neuSkin = hasSkinMark(m.group("name"));
        int stufe = m.group("lvl") == null ? 0 : parseInt(m.group("lvl"));
        if (neu.isEmpty()) return;

        // Only the Autopet line has a hover text; "You summoned your" says nothing about the item
        String hoverItem = line.regionMatches(true, 0, "Autopet", 0, 7) ? heldItemFromHover(message, neu) : null;
        PetIdentity.Resolution res = PetIdentity.resolve(PetIcons.knownKeys(), neu, neuSkin, hoverItem);
        boolean wechsel = !res.key().equalsIgnoreCase(key);
        // A different pet means: the old progress no longer belongs to it. What was already known about the new pet
        // applies immediately - when fishing with pet rules it switches every second, and the tab list takes longer
        // than the chat
        if (wechsel) switchTo(res.key(), true);
        // If the pet is only guessed (manual summon without item with several of the same name), there is a placeholder under the key without item whose
        // remembered overflow can come from a different pet: in the log of 27.10.2026 the 331 of the pet with skin briefly showed for the
        // Ammonite without. Better to show nothing until the tab list names the pet
        if (res.ambiguous()) {
            overflowLevel = 0;
            overflowXp = 0.0;
            atMax = false;
        }
        name = neu;
        shown = neuGezeigt;
        skin = neuSkin;
        // The manual summon names no level: the one from the tab list stays valid as long as it is the same pet
        if (stufe > 0) level = stufe;
        else if (wechsel) level = 0;
        long now = System.currentTimeMillis();
        // Only a certain assignment keeps the tab list at a distance: a hover text with item, or exactly one
        // remembered pet of this kind
        boolean sicher = !res.ambiguous() && (hoverItem != null || res.known());
        assertedAt = sicher ? now : 0L;
        assertedKey = sicher ? res.key() : "";
        seenAt = now;
        from = "autopet";
        PetLog.line("ID", "autopet says " + neu + (neuSkin ? " (skin)" : "") + (stufe > 0 ? " [Lvl " + stufe + "]" : " (no level given)") + ", hover item "
                + (hoverItem == null ? "not given" : hoverItem.isEmpty() ? "none" : "'" + hoverItem + "'")
                + " -> key " + res.key() + (res.known() ? "" : " (new)") + (res.ambiguous() ? " (guessed)" : "")
                + (wechsel ? ", pet changed" : ", same pet") + ", tab ignored for " + (sicher ? TAB_DELAY_MILLIS + " ms" : "0 ms")
                + " | shown now: level " + level + ", overflow " + overflowLevel + ", item '" + heldItem + "', "
                + (icon.isEmpty() ? "no picture" : "picture"));
    }

    /** Lines the log should see: everything that switches a pet or changes an item */
    private static boolean isPetLine(String line) {
        return line.startsWith("Autopet") || line.startsWith("You summoned your")
                || line.startsWith("You despawned your")
                || line.startsWith("Your pet is now holding")
                || (line.startsWith("You removed ") && line.endsWith(" from your pet!"))
                // Hypixel's own level-up message: next to it one can check whether the mod would have reported the same.
                // Only your own line ("Your ..."), no chat line from someone else
                || (line.startsWith("Your ") && line.contains(" leveled up to level "));
    }

    private static void logChatLine(Component message, String line) {
        StringBuilder out = new StringBuilder("'").append(line).append('\'');
        // With the colour codes: the colour after the name says which skin it is, and the mod's patterns read it too
        out.append(" colours='").append(ScoreboardUtils.toLegacyString(message).replace('\u00a7', '&')).append('\'');
        List<String> hover = hoverLines(message);
        if (!hover.isEmpty()) out.append(" hover=").append(hover);
        String click = clickOf(message);
        if (!click.isEmpty()) out.append(" click=").append(click);
        // The mod's own level-up line comes through the same events - it should not be taken for Hypixel's
        PetLog.line(PetIcons.isOwnAnnouncement(line) ? "CHAT (written by the mod itself)" : "CHAT", out.toString());
    }

    /**
     * The item from the hover text of the Autopet line.
     *
     * @return null if the line carries no text concerning the pet - then the source knows nothing about the
     *         item; empty if the text names the pet but no item; otherwise the name of the item
     */
    private static String heldItemFromHover(Component message, String petName) {
        List<String> lines = hoverLines(message);
        if (lines.isEmpty()) return null;
        boolean umsPet = false;
        String item = "";
        String petLower = petName.toLowerCase(Locale.ROOT);
        for (String text : lines) {
            if (text.toLowerCase(Locale.ROOT).contains(petLower)) umsPet = true;
            Matcher h = HOVER_ITEM.matcher(text);
            if (h.find()) item = h.group("item").trim();
        }
        if (!item.isEmpty()) return item;
        return umsPet ? "" : null;
    }

    /** All hover texts of a line, without colour codes, each line once - the style is inherited by the parts */
    private static List<String> hoverLines(Component message) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        collectHover(message, out);
        return new ArrayList<>(out);
    }

    private static void collectHover(Component component, Set<String> out) {
        if (component.getStyle().getHoverEvent() instanceof HoverEvent.ShowText showText) {
            for (String part : showText.value().getString().split("\n")) {
                String text = clean(part);
                if (!text.isBlank()) out.add(text);
            }
        }
        for (Component sibling : component.getSiblings()) collectHover(sibling, out);
    }

    /** The click target of the line ("VIEW RULE"), as the game names it - for the log */
    private static String clickOf(Component component) {
        if (component.getStyle().getClickEvent() != null) return String.valueOf(component.getStyle().getClickEvent());
        for (Component sibling : component.getSiblings()) {
            String found = clickOf(sibling);
            if (!found.isEmpty()) return found;
        }
        return "";
    }

    /**
     * Switch over to another pet. Everything remembered about the old one no longer belongs to it; the item comes from the
     * key, so that the line below the name is right immediately.
     *
     * @param fromMemory also fetch the overflow level right away from the remembered state (chat) - the tab list states it
     *                   itself and does not need that
     */
    private static void switchTo(String newKey, boolean fromMemory) {
        key = newKey;
        lastPetEventAt = System.currentTimeMillis();
        percent = -1.0;
        xpHave = -1.0;
        xpNeed = -1.0;
        rarity = "";
        totalXp = -1.0;
        totalXpPet = "";
        atMax = false;
        heldItem = PetIdentity.itemOf(newKey);
        icon = PetIcons.iconFor(newKey);
        overflowLevel = PetIcons.overflowLevelFor(newKey);
        overflowXp = PetIcons.overflowXpFor(newKey);
        if (fromMemory) atMax = overflowLevel > 0;
    }

    /** The skin symbol in the bracket in front of the name: "[438✦] Golden Dragon" */
    private static final Pattern ALT_SKIN = Pattern.compile("^\\[\\s*\\d+\\s*\u2726[^\\]]*\\]");

    /**
     * Does the pet have a skin? Hypixel puts a symbol: after the name ("Ammonite ✦") or, for a pet with an
     * overflow level, into the bracket in front of it ("[438✦] Golden Dragon"). In the log of 26.10.2026 all 32 pets
     * with a skin (according to petInfo) carried one of the two symbols and none without a skin did. Until 1.19.6 only the rear one counted: the
     * dragons never had a skin, and a Golden Dragon with one and one without would have been one pet.
     *
     * @param rawName the name as the source states it - with the bracket, if it is there
     */
    private static boolean hasSkinMark(String rawName) {
        String text = clean(rawName);
        return SKIN_MARK.matcher(displayName(text)).find() || ALT_SKIN.matcher(text).find();
    }

    /**
     * Pure: does this line of the tab list look like the name of a pet item ("Lucky Clover", "Tier Boost", "Reinforced Scales")? No, if it is empty, starts with a
     * square bracket (the line of a player with their level, "[308] kenche_ ♣☃", or a pet "[Lvl 100] ...") or has a colon (the line of another widget such as
     * "Gems: 513"). Very long lines are not item names either.
     */
    static boolean looksLikeItemName(String line) {
        if (line == null) return false;
        String text = line.trim();
        if (text.isEmpty() || text.length() > ITEM_NAME_MAX) return false;
        if (text.charAt(0) == '[') return false;
        return text.indexOf(':') < 0;
    }

    /** A pet item name is at most this long (the longest, "Reinforced Scales", has 17 characters) - with leeway */
    private static final int ITEM_NAME_MAX = 40;

    /**
     * The active pet from the tab list.
     *
     * What stands here takes precedence over the menu: the tab list always shows the pet
     * that is currently out, while in the menu a different one may have been
     * clicked. That was exactly why the wrong pet was in the box now and then.
     *
     * One exception: right after an Autopet line or the menu it still shows the old pet. For five seconds
     * what chat and menu have said then applies - otherwise the box jumped back and forth, and one pet's
     * experience stood at the other.
     */
    public static void processTabList(java.util.List<String> lines, java.util.List<String> formatted) {
        for (int i = 0; i < lines.size() - 1; i++) {
            if (!TAB_HEAD.matcher(clean(lines.get(i))).matches()) continue;

            Matcher pet = TAB_PET.matcher(clean(lines.get(i + 1)));
            if (!pet.matches()) return;
            String neuerName = cleanName(pet.group("name"));
            String gezeigt = displayName(pet.group("name"));
            // The tab line splits the bracket into number and rest: the skin symbol is in the rest
            boolean neuSkin = hasSkinMark(pet.group("name"))
                    || (pet.group("altmark") != null && pet.group("altmark").contains("\u2726"));
            int stufe = parseInt(pet.group("lvl"));
            if (neuerName.isEmpty() || stufe <= 0) return;

            // The experience line is below it - but not always immediately.
            //
            // If the pet holds an item, its name slips in between:
            //
            //     Pet:
            //     [Lvl 100] Black Cat
            //     Lucky Clover          <- only for pets with an item
            //     +31,545,449.2 XP
            //
            // So far only the line directly below was checked. For
            // a pet without an item the experience was exactly there and everything was right;
            // with an item the item was there, and the overflow level was always missing.
            // That is why the search goes over the following lines until the number comes
            // or the section ends ("Pet Training:" starts the next one).
            //
            // Below maximum level the progress is there instead of the number ("33,915/179.7k XP (18.9%)") and at
            // maximum level "MAX LEVEL". Neither is an item - until 1.19.4 they were taken for one
            double gefundeneXp = -1.0;
            double fortschrittHat = -1.0;
            double[] fortschritt = null;
            String gefundenesItem = "";
            boolean abgeschlossen = false;
            for (int j = i + 2; j <= i + 4; j++) {
                if (j >= lines.size()) {
                    abgeschlossen = true;
                    break;
                }
                String zeile = clean(lines.get(j));
                if (zeile.isEmpty() || zeile.endsWith(":")) {
                    abgeschlossen = true;
                    break;
                }
                Matcher xp = TAB_XP.matcher(zeile);
                if (xp.matches()) {
                    gefundeneXp = parseAmount(xp.group("xp"));
                    abgeschlossen = true;
                    break;
                }
                fortschritt = tabProgress(zeile);
                if (fortschritt != null) {
                    fortschrittHat = fortschritt[0];
                    abgeschlossen = true;
                    break;
                }
                if (MAX_LEVEL.matcher(zeile).matches()) {
                    abgeschlossen = true;
                    break;
                }
                // Neither number nor heading: this can be the name of the item - but not every line is one. If the experience is ever missing, the next line of the tab list
                // may be that of a player ("[308] kenche_"): until 2.9.11 the box then showed this player's name as the held item
                if (!looksLikeItemName(zeile)) {
                    abgeschlossen = true;
                    break;
                }
                if (gefundenesItem.isEmpty()) gefundenesItem = zeile;
            }
            // The tab list mostly does not name the item at all: in the log of 26.10.2026 there is never more below the name than
            // the experience, even for pets with an item. So a missing line means "don't know", not "no item".
            // Until 1.19.6 it was read as "no item" - and five seconds after every Autopet line the box jumped
            // to the pet without an item: the "Held Item" line disappeared, picture and experience belonged to the wrong entry
            String itemGesehen = !gefundenesItem.isEmpty() ? gefundenesItem : null;
            // Which pet it is, the experience otherwise says: it is in the tab list and in the menu exact to the digit (see
            // PetBook) - even with three Ammonites with the same name and without a skin
            String tabSeltenheit = rarityFromColour(formatted.get(i + 1), gezeigt);
            double gesamt = tabTotalExp(neuerName, tabSeltenheit, stufe, gefundeneXp, fortschrittHat);
            PetBook.Match nachErfahrung = gesamt > 0 ? PetBook.match(neuerName, neuSkin, tabSeltenheit, gesamt) : null;
            // If the tab list shows the same pet (name and skin) as the one chat or menu have reported, it stays that way
            String aktuelleBasis = key.isEmpty() ? "" : PetIdentity.baseKey(PetIdentity.nameOf(key), PetIdentity.skinOf(key));
            boolean gleichesPet = itemGesehen == null && !aktuelleBasis.isEmpty()
                    && aktuelleBasis.equals(PetIdentity.baseKey(neuerName, neuSkin));
            PetIdentity.Resolution res;
            String wie;
            if (itemGesehen != null) {
                res = PetIdentity.resolve(PetIcons.knownKeys(), neuerName, neuSkin, itemGesehen);
                wie = "item line";
            } else if (nachErfahrung != null) {
                res = new PetIdentity.Resolution(nachErfahrung.entry().key(), true, false);
                wie = String.format(Locale.US, "by experience: %.1f = pet %s (menu said %.1f) + %.1f", gesamt,
                        shortId(nachErfahrung.entry().uid()), nachErfahrung.entry().exp(), nachErfahrung.gain());
            } else if (gleichesPet) {
                res = new PetIdentity.Resolution(key, true, false);
                wie = gesamt > 0 ? String.format(Locale.US, "same pet as before (xp %.1f matches no remembered pet)", gesamt)
                        : "same pet as before";
            } else {
                res = PetIdentity.resolve(PetIcons.knownKeys(), neuerName, neuSkin, null);
                wie = gesamt > 0 ? String.format(Locale.US, "by name (xp %.1f matches no remembered pet)", gesamt) : "by name";
            }
            long now = System.currentTimeMillis();
            boolean anderes = !res.key().equalsIgnoreCase(key);
            boolean wartet = anderes && assertedAt > 0 && now - assertedAt < TAB_DELAY_MILLIS
                    && !res.key().equalsIgnoreCase(assertedKey);
            logTab(lines, i, neuerName, neuSkin, itemGesehen, stufe, res, wartet, wie);
            if (wartet) return;

            // A different pet means: everything remembered no longer belongs to it
            if (anderes) switchTo(res.key(), false);
            name = neuerName;
            shown = gezeigt;
            skin = neuSkin;
            level = stufe;
            // The colour of the name in the tab list is the rarity - that applies even without
            // ever having opened the pet menu and is always right for the pet that is out
            String tabRarity = rarityFromColour(formatted.get(i + 1), gezeigt);
            if (!tabRarity.isEmpty()) rarity = tabRarity;
            rarityFromTab = !tabRarity.isEmpty();
            // After a restart there is no picture yet - the remembered one steps in
            if (icon.isEmpty()) icon = PetIcons.iconFor(key);

            String ueber = pet.group("over");
            overflowLevel = ueber == null ? 0 : parseInt(ueber);
            atMax = overflowLevel > 0 || atMax;

            // Only if the number was there in THIS pass does it belong to this pet.
            // If it is missing - during a switch the tab list rebuilds for a moment -,
            // the old value stays, and it is then that of the other pet
            boolean frischeXp = gefundeneXp > 0;
            if (frischeXp) overflowXp = gefundeneXp;
            // Below maximum level the tab list carries the progress, and it moves with every catch - the pet menu only
            // shows it when it is opened. A missing line leaves the last values
            if (fortschritt != null) {
                xpHave = fortschritt[0];
                xpNeed = fortschritt[1];
                percent = fortschritt[2];
                atMax = false;
            }
            // Only set the item, do not delete it - on a pet switch switchTo cleans up anyway, and the menu
            // sometimes knows better
            if (!gefundenesItem.isEmpty()) heldItem = gefundenesItem;
            // For the three dragons the tab list states the overflow level itself.
            // For all others only the experience is there - the level results
            // from it by the same rule: one more per full cost of the last level.
            // The calculation only uses experience that was just there. A leftover
            // value may belong to the previous pet, and from that a level
            // would arise here that never existed
            if (overflowLevel <= 0 && overflowXp > 0 && frischeXp) {
                int schritt = overflowStep();
                if (schritt > 0) {
                    overflowLevel = (int) Math.floor(overflowXp / schritt);
                    atMax = atMax || overflowLevel > 0;
                }
            }
            // Only what is proven is remembered - and thus also reported: either
            // the tab list states the level itself, or the experience for it was just
            // in this line.
            //
            // Without this condition, on a pet switch one pet's experience wandered
            // under the other's name. Whoever switches between Golden Dragon
            // and Ammonite every second got endless "leveled up to level 452"
            // messages as a result: level 100 from the Ammonite, 664 million experience from the dragon.
            // The remembered number jumped back and forth between 309 and 352, and every
            // jump upwards counted as a level-up
            if (overflowLevel > 0 && (frischeXp || ueber != null)) {
                PetIcons.rememberOverflow(key, name, overflowLevel, overflowXp, combinedLevel());
            } else {
                // The tab list currently says nothing proven about it - then the last
                // state of THIS pet applies, instead of showing a gap or a number that comes from the
                // previous one
                int gemerkt = PetIcons.overflowLevelFor(key);
                overflowLevel = Math.max(0, gemerkt);
                overflowXp = gemerkt > 0 ? PetIcons.overflowXpFor(key) : 0.0;
            }
            seenAt = System.currentTimeMillis();
            from = "tab list";
            return;
        }
    }

    /** "669.6/730 XP (91.7%)" as {have, need, percent}; null if the line is not a progress */
    static double[] tabProgress(String line) {
        Matcher m = TAB_PROGRESS.matcher(line);
        if (!m.matches()) return null;
        double have = parseAmount(m.group("have")), need = parseAmount(m.group("need"));
        if (have < 0 || need <= 0) return null;
        double pct = m.group("pct") != null ? parseDouble(m.group("pct")) : have * 100.0 / need;
        return new double[] {have, need, pct};
    }

    /**
     * The total experience of the pet from its tab line, or -1.
     *
     * Above maximum level the tab list only names what lies above it ("+171,772.5 XP"): to that is added what has to be collected
     * up to the maximum level. Below that it names how far the pet is within its level ("33,915/179.7k XP"): to that is added what has to be
     * collected up to this level. Both need the table for the rarity - if it is still missing (not loaded) or the colour of the name is
     * unknown, there is no number.
     */
    private static double tabTotalExp(String petName, String rarityName, int stufe, double ueberXp, double fortschrittHat) {
        if (rarityName == null || rarityName.isEmpty() || (ueberXp <= 0 && fortschrittHat < 0)) return -1.0;
        PetLevels.Table table = PetLevels.tableFor(PetLevels.idFor(petName), rarityName);
        if (table == null) return -1.0;
        if (ueberXp > 0) return table.totalTo(table.maxLevel()) + ueberXp;
        return table.totalTo(stufe) + fortschrittHat;
    }

    private static String shortId(String uid) {
        return uid == null ? "?" : uid.length() > 8 ? uid.substring(0, 8) : uid;
    }

    /**
     * Record a pet of the menu in the PetBook: ID, exact experience and rarity from its own data ("petInfo").
     * With this one can later tell from the experience of the tab list which of several pets of the same name is out.
     */
    private static void observePetBook(ItemStack stack, String petKey) {
        String info = petInfoRaw(stack);
        if (info.isEmpty()) return;
        try {
            com.google.gson.JsonObject pet = com.google.gson.JsonParser.parseString(info).getAsJsonObject();
            String uid = pet.has("uniqueId") ? pet.get("uniqueId").getAsString()
                    : pet.has("uuid") ? pet.get("uuid").getAsString() : "";
            if (uid.isEmpty() || !pet.has("exp")) return;
            PetBook.observe(uid, petKey, pet.get("exp").getAsDouble(), pet.has("tier") ? pet.get("tier").getAsString() : "");
        } catch (RuntimeException e) {
            // A pet with unreadable data is simply left out
        }
    }

    /**
     * What the tab list said and what the mod made of it - into the log, but only on a change: the
     * experience moves with every kill and does not belong in every line (one state per minute is enough).
     */
    private static void logTab(java.util.List<String> lines, int at, String petName, boolean petSkin, String item,
                               int stufe, PetIdentity.Resolution res, boolean wartet, String wie) {
        String signature = petName + "|" + petSkin + "|" + item + "|" + stufe + "|" + res.key() + "|" + wartet;
        long now = System.currentTimeMillis();
        StringBuilder block = new StringBuilder();
        for (int j = at; j < lines.size() && j <= at + 4; j++) {
            if (j > at) block.append(" | ");
            block.append(clean(lines.get(j)));
        }
        boolean changed = !signature.equals(lastTabSignature);
        // Right after a switch every new state of the lines counts, even if the decision stays the same
        boolean burst = lastPetEventAt > 0 && now - lastPetEventAt < TAB_BURST_MILLIS;
        boolean neuerStand = !block.toString().equals(lastTabBlock);
        if (!changed && !(burst && neuerStand) && now - lastTabXpLog < 60_000L) return;
        lastTabSignature = signature;
        lastTabBlock = block.toString();
        lastTabXpLog = now;
        String seit = lastPetEventAt > 0 ? " +" + (now - lastPetEventAt) + " ms after the last pet event" : "";
        PetLog.line("TAB", "[" + block + "]" + seit + " -> " + petName + (petSkin ? " (skin)" : "") + ", item "
                + (item == null ? "not shown by the tab list" : item.isEmpty() ? "none" : "'" + item + "'")
                + ", key " + res.key() + (res.known() ? "" : " (new)") + (res.ambiguous() ? " (guessed)" : "") + " [" + wie + "]"
                + (wartet ? " - NOT taken over, autopet/menu said " + assertedKey + " " + (now - assertedAt) + " ms ago"
                        : (changed ? " - taken over" : (burst ? " - new state" : " - xp sample"))));
    }

    /** The look into the open pet menu: only there is the progress */
    public static void tick(Minecraft client) {
        if (client == null || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            menuOpen = false;
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastMenuLook < MENU_GAP_MILLIS) return;
        lastMenuLook = now;

        // The pet menu is called "(1/5) Pets" - the page number is BEFORE the name, a
        // starts-with comparison therefore misses and from 1.3.13 on excluded the whole menu.
        // The plural is enough to tell it apart: the pet sitter is called "Pet Sitter"
        // and has no s, so it does not show up here
        String title = clean(screen.getTitle().getString()).toLowerCase(Locale.ROOT);
        if (!title.contains("pets")) {
            menuOpen = false;
            return;
        }
        if (!menuOpen) {
            menuOpen = true;
            menuLogged.clear();
            PetLog.line("MENU", "opened '" + title + "'");
        }

        boolean aktivesGefunden = false;
        for (Slot slot : screen.getMenu().slots) {
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            String feldText = clean(stack.getHoverName().getString());
            Matcher named = MENU_NAME.matcher(feldText);
            if (!named.matches()) continue;

            ItemLore lore = stack.get(DataComponents.LORE);
            // Remember every pet in the menu, not only the active one: whoever equips a different one
            // later would otherwise again have no picture and would have to open the menu
            // again - which is exactly what remembering is meant to spare.
            //
            // Under its key: two pets with the same name - one with a skin, or with a different item - are two
            // entries, each with its own picture. The item is in the description of the slot, the skin symbol in the name
            String feldName = cleanName(named.group("name"));
            boolean feldSkin = hasSkinMark(named.group("name")) || petInfoHasSkin(stack);
            String feldItem = loreItem(lore);
            String feldKey = PetIdentity.resolve(PetIcons.knownKeys(), feldName, feldSkin, feldItem).key();
            PetIcons.remember(feldKey, stack);
            logMenuPet(slot.index, feldText, feldItem, feldKey, stack, lore);
            observePetBook(stack, feldKey);

            // Fallback for the picture: if a slot carries the key of the equipped pet and
            // we are still missing a picture, it is taken - even without the hint about
            // despawning in the description. A pet with a skin looks different there than
            // expected, and a box without a picture is worse than one of the right
            // pet with a possibly wrong skin
            if (icon.isEmpty() && !key.isEmpty() && feldKey.equalsIgnoreCase(key)) {
                icon = stack.copy();
                PetIcons.remember(key, icon, true);
            }

            if (lore == null) continue;
            if (!aktivesGefunden && readActive(named, lore, stack, feldKey, feldSkin)) aktivesGefunden = true;
        }
    }

    /**
     * The item from the description of a slot in the pet menu ("Held Item: Textbook").
     * Empty if none is in it - the menu is complete there; null only without a description.
     */
    private static String loreItem(ItemLore lore) {
        if (lore == null) return null;
        for (Component zeile : lore.lines()) {
            Matcher h = HELD_ITEM.matcher(clean(zeile.getString()).trim());
            if (h.matches()) return h.group("item").trim();
        }
        return "";
    }

    /** A pet of the menu into the log - once per opening, with the data the item itself brings along */
    private static void logMenuPet(int slotIndex, String fieldText, String item, String petKey, ItemStack stack,
                                   ItemLore lore) {
        if (!PetLog.enabled()) return;
        boolean aktiv = false;
        if (lore != null) {
            for (Component zeile : lore.lines()) {
                if (clean(zeile.getString()).toLowerCase(Locale.ROOT).contains(ACTIVE_HINT)) aktiv = true;
            }
        }
        String info = petInfoOf(stack);
        // One entry per slot, and again when experience or the active marker change
        if (!menuLogged.add(slotIndex + "|" + fieldText + "|" + aktiv + "|" + info)) return;
        PetLog.line("MENU", "slot " + slotIndex + " '" + fieldText + "' item "
                + (item == null ? "unknown" : item.isEmpty() ? "none" : "'" + item + "'") + " key " + petKey
                + (aktiv ? " ACTIVE" : "") + " petInfo=" + (info.isEmpty() ? "(none on the item)" : info));
    }

    /**
     * The data the pet item itself carries (key "petInfo" in its own data): type, rarity,
     * exact experience, item, skin, ID. SkyHanni reads the pets from it; here for now only into the log, so that
     * it can be proven what Hypixel really sends along.
     */
    private static String petInfoOf(ItemStack stack) {
        String info = petInfoRaw(stack);
        return info.length() > 600 ? info.substring(0, 600) + "..." : info;
    }

    private static String petInfoRaw(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? "" : data.copyTag().getStringOr("petInfo", "");
    }

    /** Does the pet wear a skin according to its own data ("skin":"GOLDEN_DRAGON_ANCIENT")? */
    private static boolean petInfoHasSkin(ItemStack stack) {
        String info = petInfoRaw(stack);
        if (info.isEmpty()) return false;
        try {
            com.google.gson.JsonObject pet = com.google.gson.JsonParser.parseString(info).getAsJsonObject();
            return pet.has("skin") && !pet.get("skin").isJsonNull() && !pet.get("skin").getAsString().isBlank();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Reads a slot if it is the active pet. True as soon as it fits */
    private static boolean readActive(Matcher named, ItemLore lore, ItemStack stack, String feldKey, boolean feldSkin) {
        boolean active = false;
        String seltenheit = "";
        double prozent = -1.0;
        double haben = -1.0;
        double noetig = -1.0;
        String vorige = "";
        boolean maxErreicht = false;
        boolean naechsteIstGesamt = false;
        double gesamt = -1.0;
        String getragen = "";

        for (Component zeile : lore.lines()) {
            String text = clean(zeile.getString()).trim();
            String klein = text.toLowerCase(Locale.ROOT);
            if (klein.contains(ACTIVE_HINT)) active = true;
            // The rarity is one of the last lines. It is searched as a
            // whole word, not as a whole line: other mods like to append something
            // there ("LEGENDARY PET"), and a line that only checks for capital letters
            // also swallowed "MAX LEVEL" - then the overflow calculated with the
            // offset of COMMON and would be far off
            for (String stufe : RARITIES) {
                if (text.equals(stufe) || text.startsWith(stufe + " ") || text.endsWith(" " + stufe)) {
                    seltenheit = stufe;
                    break;
                }
            }

            if (MAX_LEVEL.matcher(text).matches()) {
                maxErreicht = true;
                naechsteIstGesamt = true;
                continue;
            }
            if (naechsteIstGesamt) {
                naechsteIstGesamt = false;
                Matcher t = TOTAL_XP.matcher(text);
                if (t.matches()) gesamt = parseAmount(t.group("xp"));
            }
            Matcher h = HELD_ITEM.matcher(text);
            if (h.matches()) {
                getragen = h.group("item").trim();
                continue;
            }

            Matcher p = PROGRESS.matcher(text);
            if (p.matches()) {
                prozent = parseDouble(p.group("percent"));
                vorige = text;
                continue;
            }
            // The number line is directly below the percent line
            if (!vorige.isEmpty()) {
                Matcher xp = XP_LINE.matcher(text);
                if (xp.find()) {
                    haben = parseAmount(xp.group("have"));
                    noetig = parseAmount(xp.group("need"));
                }
                vorige = "";
            }
        }
        if (!active) return false;

        // The menu says which pet is out - more reliable than any other source, as long as it is open
        boolean wechsel = !feldKey.equalsIgnoreCase(key);
        if (wechsel) switchTo(feldKey, false);
        long jetzt = System.currentTimeMillis();
        assertedAt = jetzt;
        assertedKey = feldKey;
        lastPetEventAt = jetzt;
        if (wechsel) PetLog.line("ID", "menu says the pet out is " + feldKey);
        skin = feldSkin;
        name = cleanName(named.group("name"));
        shown = displayName(named.group("name"));
        level = parseInt(named.group("lvl"));
        if (!seltenheit.isEmpty() && !rarityFromTab) rarity = seltenheit;
        percent = prozent;
        xpHave = haben;
        xpNeed = noetig;
        atMax = maxErreicht || atMax;
        totalXp = gesamt;
        totalXpPet = key;
        heldItem = getragen;
        icon = stack.copy();
        // So that the box has its picture even after a restart, without anyone
        // first having to open the pet menu again
        com.shokiteufel.shokimod.util.PetIcons.remember(key, icon, true);
        // Only calculate ourselves if the tab list delivered nothing - it is more accurate
        if (overflowLevel <= 0) computeOverflow();
        seenAt = System.currentTimeMillis();
        from = "pet menu";
        return true;
    }

    /**
     * What an overflow level costs: always 1,886,700 experience.
     *
     * This is ShokiTeufel's specification (10.09.2026) and applies the same to every pet,
     * regardless of rarity - just as it is calculated for the three
     * dragons too. Rarity only plays a role up to the maximum level; what is collected above
     * it counts by the same measure for all.
     */
    private static int overflowStep() {
        return OVERFLOW_STEP;
    }

    /**
     * Levels and experience above the maximum level.
     *
     * Hypixel does not show them; they are a calculation of the mods: whoever has reached the top
     * keeps collecting, and per full cost of the last level counts as one level above it.
     * Verified on a Golden Dragon with 627,958,704.5 overflow experience -
     * divided by 1,886,700 gives 332.8, and the game showed [332].
     */
    private static void computeOverflow() {
        overflowLevel = 0;
        overflowXp = 0.0;
        if (!atMax || totalXp < 0) return;
        // The experience has to belong to this pet. Whoever switches every second otherwise
        // has one pet's number and the other's table in the same calculation
        if (!key.equalsIgnoreCase(totalXpPet)) return;
        // Without a rarity the offset is wrong, and the number would be completely made up
        if (rarity.isEmpty()) return;

        PetLevels.Table table = PetLevels.tableFor(PetLevels.idFor(name), rarity);
        if (table == null) return;   // the tables are not loaded yet
        double bisOben = table.totalTo(table.maxLevel());
        // Above maximum level the same measure counts for every pet
        int schritt = OVERFLOW_STEP;

        double ueber = totalXp - bisOben;
        if (ueber <= 0) return;
        overflowXp = ueber;
        overflowLevel = (int) Math.floor(ueber / schritt);
        if (overflowLevel > 0) {
            PetIcons.rememberOverflow(key, name, overflowLevel, overflowXp, combinedLevel());
        }
    }

    /** The colour code position directly before the name: f/a/9/5/6/d = COMMON to MYTHIC */
    private static String rarityFromColour(String formatted, String shownName) {
        if (formatted == null || shownName.isEmpty()) return "";
        int at = formatted.indexOf(shownName);
        if (at < 2 || formatted.charAt(at - 2) != '§') return "";
        return switch (formatted.charAt(at - 1)) {
            case 'f' -> "COMMON";
            case 'a' -> "UNCOMMON";
            case '9' -> "RARE";
            case '5' -> "EPIC";
            case '6' -> "LEGENDARY";
            case 'd' -> "MYTHIC";
            default -> "";
        };
    }

    private static String clean(String text) {
        return COLOUR_CODE.matcher(text == null ? "" : text).replaceAll("").trim();
    }

    /** The name without what other mods have put in front - for the display */
    private static String displayName(String text) {
        return FOREIGN_TAG.matcher(clean(text)).replaceFirst("").trim();
    }

    /** The same name without the skin symbol - assignment goes by it */
    private static String cleanName(String text) {
        return SKIN_MARK.matcher(displayName(text)).replaceAll("").trim();
    }

    /**
     * What stands after the name does not belong to it.
     *
     * A pet with a skin carries a symbol after it at Hypixel: "Ammonite ✦". Under
     * this name neither the remembered picture nor the remembered overflow found its pet
     * again - that is why it stood in the box without a picture.
     */
    private static final Pattern SKIN_MARK = Pattern.compile("[^\\p{L}\\p{N}]+$");

    private static int parseInt(String raw) {
        try {
            return Integer.parseInt(raw.replace(",", "").replace(".", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static double parseDouble(String raw) {
        try {
            return Double.parseDouble(raw.replace(",", ""));
        } catch (NumberFormatException e) {
            return -1.0;
        }
    }

    /** "23.2k" is 23200, "1.4M" is 1400000 */
    private static double parseAmount(String raw) {
        if (raw == null || raw.isEmpty()) return -1.0;
        String text = raw.replace(",", "").trim();
        double faktor = switch (Character.toLowerCase(text.charAt(text.length() - 1))) {
            case 'k' -> 1_000d;
            case 'm' -> 1_000_000d;
            case 'b' -> 1_000_000_000d;
            default -> 1d;
        };
        if (faktor > 1d) text = text.substring(0, text.length() - 1);
        try {
            return Double.parseDouble(text) * faktor;
        } catch (NumberFormatException e) {
            return -1.0;
        }
    }
}
