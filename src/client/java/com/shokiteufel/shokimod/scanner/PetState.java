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
 * Welches Pet gerade heraussen ist, und wie weit es auf dem Weg zur nächsten Stufe ist.
 *
 * Zwei Quellen, weil keine allein genügt:
 *
 *   1. Die Autopet-Zeile im Chat. Sie kommt bei jedem Wechsel und nennt Stufe und Namen,
 *      aber nichts über den Fortschritt.
 *   2. Das Pet-Menü, sobald es offen ist. Dort steht in der Beschreibung des aktiven
 *      Pets, wie viel Erfahrung bis zur nächsten Stufe fehlt.
 *
 * Der Fortschritt bleibt also stehen, bis das Menü wieder geöffnet wird - so wie bei
 * jeder Mod, die ihn nicht selbst mitzählen kann. Was zuletzt erkannt wurde, steht in
 * {@link #status()}: der Tester sieht das Spiel, nicht den Code.
 */
public final class PetState {

    /**
     * Der Wechsel des Pets in beiden Schreibweisen: "Autopet equipped your
     * [Lvl 100] Golden Dragon!" beim selbsttätigen Wechsel, "You summoned your
     * Golden Dragon!" beim Ruf von Hand. Die zweite Zeile nennt keine Stufe - SkyHanni
     * kennt sie so (Test: "You summoned your Rabbit ✦!"); das Muster verlangte sie bis
     * 1.19.4 und las damit den Ruf von Hand nie.
     *
     * Der Anfang der Zeile entscheidet: Meldungen über fremde Funde lauten
     * "[MVP+] Spieler has obtained [Lvl 1] EPIC Bal!" und dürfen nie greifen -
     * sonst zeigte der Kasten das Pet eines Fremden.
     */
    private static final Pattern AUTOPET = Pattern.compile(
            "^(?:Autopet equipped your|You summoned your) (?:\\[Lvl (?<lvl>\\d+)\\] )?(?<name>.+?)!.*$", Pattern.CASE_INSENSITIVE);
    /** Dieselbe Angabe im Namen eines Pet-Feldes: "[Lvl 42] Ender Dragon" */
    /**
     * Der Name eines Feldes im Pet-Menü: "[Lvl 87] Enderman".
     *
     * Ein Favorit (Shift-Linksklick im Menü) trägt vorn einen Stern: "★ [Lvl 100] Ammonite ✦". Das Muster erwartete bis
     * 1.19.8 den Namen gleich mit "[Lvl" - Favoriten wurden übersehen: kein Bild, kein Item, nicht einmal im Protokoll.
     * So fehlten bei ShokiTeufels Ammonite mit Skin (ein Favorit) Skin-Bild und Item im Kasten.
     *
     * Zwischen Zahl und Klammer darf noch etwas stehen. Bei Pets auf Höchststufe
     * setzen Hypixel und andere Mods dort ein Zeichen ("[Lvl 100\u2726]"), und ein
     * Muster, das nur Ziffern duldet, übersprang das Feld stillschweigend. Getroffen
     * hat das genau ein Pet - das getragene mit Überschuss - während alle anderen
     * sauber gemerkt wurden: Deshalb standen dort siebenundachtzig Bilder und
     * ausgerechnet das gesuchte fehlte. Die Tab-Liste war längst so tolerant;
     * das Menü blieb streng, obwohl es dieselben Namen liest.
     */
    private static final Pattern MENU_NAME = Pattern.compile(
            "^(?:\\W{1,3}\\s*)?\\[Lvl (?<lvl>\\d+)[^\\]]*\\]\\s*(?<name>.+)$");
    /** "Progress to Level 41: 79.9%" */
    private static final Pattern PROGRESS = Pattern.compile(
            "^Progress to Level (?<next>\\d+): (?<percent>[\\d.,]+)%$", Pattern.CASE_INSENSITIVE);
    /** Die Zeile darunter: "18,532.1/23.2k" - erst gesammelt, dann nötig */
    private static final Pattern XP_LINE = Pattern.compile(
            "(?<have>[\\d.,]+[kKmMbB]?)\\s*/\\s*(?<need>[\\d.,]+[kKmMbB]?)\\s*$");
    /** Steht statt der Fortschrittszeile, sobald das Pet oben angekommen ist */
    private static final Pattern MAX_LEVEL = Pattern.compile("^MAX LEVEL$", Pattern.CASE_INSENSITIVE);
    /** Die Zeile darunter nennt die gesamte gesammelte Erfahrung: "> 18,617,563 XP" */
    private static final Pattern TOTAL_XP = Pattern.compile(
            "^[^0-9]{0,3}(?<xp>[0-9][0-9,.]*)\\s*XP$", Pattern.CASE_INSENSITIVE);
    /** Der Gegenstand, den das Pet trägt: "Held Item: Textbook" */
    private static final Pattern HELD_ITEM = Pattern.compile(
            "^Held Item:\\s*(?<item>.+)$", Pattern.CASE_INSENSITIVE);
    /**
     * Die Überschrift des Pet-Blocks in der Tab-Liste. Darunter stehen zwei Zeilen:
     * "[Lvl 200] [332*] Golden Dragon" und "+628,040,665.1 XP".
     *
     * Diese Quelle ist der Rechnung überlegen: Sie ist immer da, solange die
     * Tab-Liste steht, nennt den Überschuss fertig und sagt vor allem, welches Pet
     * WIRKLICH draussen ist - das Menü zeigt nur, was gerade angeklickt wurde.
     */
    private static final Pattern TAB_HEAD = Pattern.compile("^Pet:$", Pattern.CASE_INSENSITIVE);
    /**
     * Die Zeile mit Stufe, möglicher Überschuss-Stufe und Namen.
     *
     * Hinter der Zahl darf noch etwas stehen: Bei einem Pet auf Höchststufe setzt
     * Hypixel dort ein Zeichen, "[Lvl 100✦]". Das Muster im Menü war dafür
     * längst tolerant, dieses hier nicht - und weil ein Treffer Pflicht ist, kam aus
     * der Tab-Liste gar nichts mehr an. Die Anzeige blieb auf dem Stand des letzten
     * Menü-Besuchs stehen, während im Chat weiter Stufen gemeldet wurden.
     */
    private static final Pattern TAB_PET = Pattern.compile(
            "^\\[Lvl (?<lvl>\\d+)[^\\]]*\\]\\s*(?:\\[(?<over>\\d+)(?<altmark>[^\\]]*)\\]\\s*)?(?<name>.+)$");
    /** Die Erfahrung darunter: "+628,040,665.1 XP" */
    private static final Pattern TAB_XP = Pattern.compile(
            "^\\+?(?<xp>[0-9][0-9,.]*)\\s*XP$", Pattern.CASE_INSENSITIVE);
    /**
     * Der Fortschritt eines Pets unter der Höchststufe: "33,915/179.7k XP (18.9%)". Diese Zeile und "MAX LEVEL"
     * standen bis 1.19.4 für den Namen des Pet-Items - bei einem Pet ohne Item steht sie dort, wo sonst das Item
     * steht. Solange das Item nicht angezeigt wurde, fiel es nicht auf.
     */
    private static final Pattern TAB_PROGRESS = Pattern.compile(
            "^(?<have>[0-9][0-9,.]*[kKmMbB]?)\\s*/\\s*(?<need>[0-9][0-9,.]*[kKmMbB]?)\\s*XP(?:\\s*\\((?<pct>[0-9.]+)%\\))?$",
            Pattern.CASE_INSENSITIVE);
    /** Der Mauszeiger-Text der Autopet-Zeile nennt das Item: "Held Item: Poignant Lucky Clover" */
    private static final Pattern HOVER_ITEM = Pattern.compile(
            "Held Item:\\s*(?<item>.+?)\\s*$", Pattern.CASE_INSENSITIVE);

    /** Was eine Stufe oberhalb der Höchststufe kostet - für jedes Pet dasselbe */
    private static final int OVERFLOW_STEP = 1_886_700;
    /** Die Stufen, die Hypixel für Pets vergibt - in dieser Schreibweise */
    private static final java.util.Set<String> RARITIES = java.util.Set.of(
            "COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC", "DIVINE");
    /**
     * Was andere Mods dem Namen voranstellen, etwa "[332*]" für ihre eigene
     * Überschuss-Stufe. Ohne das Abstreifen hiesse das Pet später so, die eigene
     * Rechnung liefe daneben, und im Kasten stände die Zahl doppelt.
     */
    private static final Pattern FOREIGN_TAG = Pattern.compile("^(?:\\[[^\\]]*\\]\\s*)+");
    /** Nur beim aktiven Pet steht das in der Beschreibung */
    private static final String ACTIVE_HINT = "click to despawn";
    private static final Pattern COLOUR_CODE = Pattern.compile("§.");
    /** Öfter als das lohnt sich der Blick ins offene Menü nicht */
    private static final long MENU_GAP_MILLIS = 500L;

    private static volatile String name = "";
    /**
     * Derselbe Name, wie Hypixel ihn schreibt - mit dem Zeichen eines Pet-Skins.
     *
     * Getrennt gehalten, weil beide etwas anderes sollen: Zugeordnet wird über den
     * bloßen Namen, sonst findet ein Pet mit Skin sein Bild nicht wieder. Gezeigt
     * wird, was im Spiel steht - sonst sieht man dem Kasten nicht mehr an, dass das
     * Pet einen Skin trägt.
     */
    private static volatile String shown = "";
    private static volatile int level = 0;
    /**
     * Woran das Pet erkannt wird: Name, Skin-Zeichen und Item (siehe PetIdentity). Zwei Pets gleichen Namens haben
     * zwei Schlüssel - Bild und Überschuss gehören zum Schlüssel, nicht zum Namen.
     */
    private static volatile String key = "";
    /** Trägt das Pet einen Skin? Das Zeichen hinter dem Namen sagt es in jeder Quelle */
    private static volatile boolean skin = false;
    /** Wann die Autopet-Zeile oder das Pet-Menü zuletzt gesagt haben, welches Pet draussen ist - und welches */
    private static volatile long assertedAt = 0L;
    private static volatile String assertedKey = "";
    /**
     * So lange gilt die Autopet-Zeile oder das Menü mehr als die Tab-Liste. Die Tab-Liste braucht nach einem Wechsel
     * einen Augenblick und zeigt in der Zwischenzeit noch das alte Pet; ohne die Frist sprang der Kasten zurück und
     * zeigte die Erfahrung des einen beim anderen. SkyHanni wartet ebenso fünf Sekunden.
     */
    private static final long TAB_DELAY_MILLIS = 5000L;
    /** Für das Protokoll: was zuletzt aus der Tab-Liste gelesen und entschieden wurde */
    private static String lastTabSignature = "";
    private static String lastTabBlock = "";
    private static long lastTabXpLog = 0L;
    /**
     * Wann zuletzt etwas am Pet geschah (Autopet-Zeile, Menü, Wechsel des Schlüssels). Nach einem Ereignis schreibt das
     * Protokoll zwanzig Sekunden lang jeden neuen Stand der Tab-Liste mit - genau dort lässt sich ablesen, wie lange sie
     * hinterherhinkt und in welcher Reihenfolge ihre Zeilen umspringen.
     */
    private static volatile long lastPetEventAt = 0L;
    private static final long TAB_BURST_MILLIS = 20_000L;
    private static boolean menuOpen = false;
    private static final Set<String> menuLogged = new HashSet<>();
    private static volatile String rarity = "";
    /** Die Tab-Liste kennt die Seltenheit schon - dann zählt das Menü nicht dagegen */
    private static volatile boolean rarityFromTab = false;
    private static volatile double percent = -1.0;
    private static volatile double xpHave = -1.0;
    private static volatile double xpNeed = -1.0;
    private static volatile double totalXp = -1.0;
    /**
     * Zu welchem Pet die gesamte Erfahrung gehört.
     *
     * Die Zahl allein sagt das nicht, und wird sie mit der Stufentabelle eines anderen
     * verrechnet, kommt eine Stufe heraus, die es nie gab: Die 878.141.630 Erfahrung
     * eines Golden Dragon ergeben mit der Tabelle des Ammonite genau 452 - und so oft
     * stand "leveled up to level 452" im Chat.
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

    /** Für die Anzeige: mit dem Skin-Zeichen, falls eines dranhängt */
    public static String shownName() {
        return shown.isEmpty() ? name : shown;
    }

    public static String name() {
        return name;
    }

    /** Der Schlüssel des aktiven Pets (Name, Skin, Item) - für Bild und Überschuss */
    public static String key() {
        return key.isEmpty() ? name : key;
    }

    public static int level() {
        return level;
    }

    public static String rarity() {
        return rarity;
    }

    /** Fortschritt zur nächsten Stufe in Prozent, oder -1 wenn unbekannt */
    public static double percent() {
        return percent;
    }

    public static double xpHave() {
        return xpHave;
    }

    public static double xpNeed() {
        return xpNeed;
    }

    /** Gesamte gesammelte Erfahrung, oder -1 wenn unbekannt */
    public static double totalXp() {
        return totalXp;
    }

    /** Steht das Pet auf seiner Höchststufe? */
    public static boolean atMaxLevel() {
        return atMax;
    }

    /** Stufen über der Höchststufe - 0, wenn keine oder noch nicht ausgerechnet */
    public static int overflowLevel() {
        return overflowLevel;
    }

    /** Erfahrung oberhalb der Höchststufe */
    public static double overflowXp() {
        return overflowXp;
    }

    /**
     * Stufe und Überschuss zusammengezählt: aus [Lvl 200] und 332 darüber wird 532.
     *
     * Gilt für jedes Pet gleich - die Drachen zählen ab ihrer Höchststufe 200
     * weiter, alle anderen ab 100.
     */
    public static int combinedLevel() {
        return level + overflowLevel;
    }

    /** Der Gegenstand, den das Pet trägt, oder leer */
    public static String heldItem() {
        return heldItem;
    }

    /** Das Bild des Pets aus dem Menü, oder ein leerer Gegenstand */
    public static net.minecraft.world.item.ItemStack icon() {
        return icon;
    }

    /** Hypixel nennt beim Betreten von SkyBlock die Kennung des Profils: "Profile ID: 833f3e3c-..." */
    private static final Pattern PROFILE_ID = Pattern.compile("^Profile ID: ([0-9a-fA-F-]{36})$");
    private static volatile String profileId = "";

    /**
     * Die Kennung des Profils, in dem man gerade spielt (klein geschrieben), oder leer, solange Hypixel sie noch nicht genannt hat. Auch die Equipment-Plätze
     * neben dem Inventar (UI & Visuals) halten ihre Gegenstände je Profil auseinander und fragen hier.
     */
    public static String profileId() {
        return profileId;
    }

    /**
     * Ein neuer Server innerhalb der SkyBlock-Sitzung (Insel, Hub, Dungeon): Welches Pet draussen ist, bleibt, bis Autopet, ein Ruf von Hand oder
     * die Tab-Liste etwas anderes sagen. Vorher wurde alles vergessen; im Dungeon steht in der Tab-Liste kein Pet-Widget, und die Mod kannte das
     * Pet dort nicht mehr (Schiggy, 09.11.). Nur der Takt der Quellen (Frist der Tab-Liste, Menü) beginnt neu. Ein anderes Profil meldet sich mit
     * "Profile ID" (siehe {@link #profilGesehen}): Dann gilt der alte Stand wirklich nicht mehr.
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

    /** Die Kennung des Profils, in dem man gerade spielt: Wechselt sie, gehört das Pet zum anderen Profil und wird vergessen */
    static void profilGesehen(String id) {
        String neu = id == null ? "" : id.toLowerCase(Locale.ROOT);
        if (!neu.isEmpty() && !profileId.isEmpty() && !profileId.equals(neu)) {
            reset();
        }
        if (!neu.isEmpty()) profileId = neu;
    }

    /** Nach einem Profilwechsel (und in Tests) gilt der alte Stand nicht mehr */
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

    /** Eine Zeile für den Diagnosebericht */
    public static String status() {
        if (!known()) return "active pet: none seen yet";
        StringBuilder out = new StringBuilder("active pet: ")
                .append('[').append(level).append("] ").append(name);
        out.append(" {key ").append(key()).append('}');
        if (!rarity.isEmpty()) out.append(" (").append(rarity.toLowerCase(Locale.ROOT)).append(')');
        if (percent >= 0) out.append(String.format(Locale.US, ", %.1f%% to next", percent));
        if (atMax) out.append(", MAX");
        // Auch die Erfahrung nennen, nicht nur die Stufe: Ohne sie lässt sich "keine
        // Überschuss-Zeile im Tab" nicht von "Erfahrung reicht noch nicht" trennen -
        // und genau diese Frage stellt sich, wenn im Kasten nichts steht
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
        // Fehlt das Bild, sagt die bloße Anzahl nichts darüber, woran es liegt:
        // ob der Eintrag fehlt, ob er nur die Überschuss-Stufe trägt, oder ob er
        // da ist und sich bloß nicht bauen lässt. Das steht hier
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
     * Die Chatzeilen zum Pet. Der Wechsel per Autopet ist die einzige Meldung über das aktive Pet, die ohne offenes
     * Menü kommt.
     *
     * Die Zeile nennt Stufe, Namen und das Skin-Zeichen; das Item steht nur im Mauszeiger-Text hinter "VIEW RULE" (so
     * liest es auch SkyHanni). Damit ist bei zwei gleichnamigen Pets sofort das richtige gemeint - die Tab-Liste
     * braucht dafür eine Weile und zeigt in der Zwischenzeit noch das alte (siehe processTabList).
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

        // Nur die Autopet-Zeile hat einen Mauszeiger-Text; "You summoned your" sagt zum Item nichts
        String hoverItem = line.regionMatches(true, 0, "Autopet", 0, 7) ? heldItemFromHover(message, neu) : null;
        PetIdentity.Resolution res = PetIdentity.resolve(PetIcons.knownKeys(), neu, neuSkin, hoverItem);
        boolean wechsel = !res.key().equalsIgnoreCase(key);
        // Ein anderes Pet heißt: der alte Fortschritt gehört nicht mehr dazu. Was über das neue Pet schon bekannt
        // war, gilt sofort - beim Angeln mit Pet-Regeln wechselt es im Sekundentakt, und die Tab-Liste braucht länger
        // als der Chat
        if (wechsel) switchTo(res.key(), true);
        // Ist das Pet nur geraten (Ruf von Hand ohne Item bei mehreren gleichnamigen), steht unter dem Schlüssel ohne Item ein Platzhalter, dessen
        // gemerkter Überschuss von einem anderen Pet stammen kann: im Protokoll vom 27.10.2026 stand kurz die 331 des Pets mit Skin beim
        // Ammonite ohne. Lieber nichts zeigen, bis die Tab-Liste das Pet nennt
        if (res.ambiguous()) {
            overflowLevel = 0;
            overflowXp = 0.0;
            atMax = false;
        }
        name = neu;
        shown = neuGezeigt;
        skin = neuSkin;
        // Der Ruf von Hand nennt keine Stufe: die der Tab-Liste gilt weiter, solange es dasselbe Pet ist
        if (stufe > 0) level = stufe;
        else if (wechsel) level = 0;
        long now = System.currentTimeMillis();
        // Nur eine sichere Zuordnung hält die Tab-Liste auf Abstand: ein Mauszeiger-Text mit Item, oder genau ein
        // gemerktes Pet dieser Art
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

    /** Zeilen, die das Protokoll sehen soll: alles, was ein Pet wechselt oder ein Item ändert */
    private static boolean isPetLine(String line) {
        return line.startsWith("Autopet") || line.startsWith("You summoned your")
                || line.startsWith("You despawned your")
                || line.startsWith("Your pet is now holding")
                || (line.startsWith("You removed ") && line.endsWith(" from your pet!"))
                // Hypixels eigene Aufstiegsmeldung: Daneben lässt sich prüfen, ob die Mod dasselbe gemeldet hätte.
                // Nur die eigene Zeile ("Your ..."), keine Chatzeile eines anderen
                || (line.startsWith("Your ") && line.contains(" leveled up to level "));
    }

    private static void logChatLine(Component message, String line) {
        StringBuilder out = new StringBuilder("'").append(line).append('\'');
        // Mit den Farbcodes: Die Farbe hinter dem Namen sagt, welcher Skin es ist, und die Muster der Mod lesen sie mit
        out.append(" colours='").append(ScoreboardUtils.toLegacyString(message).replace('\u00a7', '&')).append('\'');
        List<String> hover = hoverLines(message);
        if (!hover.isEmpty()) out.append(" hover=").append(hover);
        String click = clickOf(message);
        if (!click.isEmpty()) out.append(" click=").append(click);
        // Die Aufstiegszeile der Mod selbst kommt durch dieselben Ereignisse - sie soll nicht für Hypixels gehalten werden
        PetLog.line(PetIcons.isOwnAnnouncement(line) ? "CHAT (written by the mod itself)" : "CHAT", out.toString());
    }

    /**
     * Das Item aus dem Mauszeiger-Text der Autopet-Zeile.
     *
     * @return null, wenn die Zeile keinen Text mitbringt, der das Pet betrifft - dann weiß die Quelle nichts zum
     *         Item; leer, wenn der Text das Pet nennt, aber kein Item; sonst der Name des Items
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

    /** Alle Mauszeiger-Texte einer Zeile, ohne Farbcodes, jede Zeile einmal - der Stil vererbt sich auf die Teile */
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

    /** Das Klick-Ziel der Zeile ("VIEW RULE"), so wie das Spiel es nennt - für das Protokoll */
    private static String clickOf(Component component) {
        if (component.getStyle().getClickEvent() != null) return String.valueOf(component.getStyle().getClickEvent());
        for (Component sibling : component.getSiblings()) {
            String found = clickOf(sibling);
            if (!found.isEmpty()) return found;
        }
        return "";
    }

    /**
     * Auf ein anderes Pet umstellen. Alles Gemerkte des alten gehört nicht mehr dazu; das Item kommt aus dem
     * Schlüssel, damit die Zeile unter dem Namen gleich stimmt.
     *
     * @param fromMemory auch die Überschuss-Stufe gleich vom gemerkten Stand holen (Chat) - die Tab-Liste nennt sie
     *                   selbst und braucht das nicht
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

    /** Das Skin-Zeichen in der Klammer vor dem Namen: "[438✦] Golden Dragon" */
    private static final Pattern ALT_SKIN = Pattern.compile("^\\[\\s*\\d+\\s*\u2726[^\\]]*\\]");

    /**
     * Hat das Pet einen Skin? Hypixel setzt ein Zeichen: hinter den Namen ("Ammonite ✦") oder, bei einem Pet mit
     * Überschuss-Stufe, in die Klammer davor ("[438✦] Golden Dragon"). Im Protokoll vom 26.10.2026 trugen alle 32 Pets
     * mit Skin (laut petInfo) eines der beiden Zeichen und keines ohne Skin. Bis 1.19.6 zählte nur das hintere: Die
     * Drachen hatten nie einen Skin, und ein Golden Dragon mit und einer ohne wären ein Pet gewesen.
     *
     * @param rawName der Name, wie die Quelle ihn nennt - mit der Klammer, wenn sie dasteht
     */
    private static boolean hasSkinMark(String rawName) {
        String text = clean(rawName);
        return SKIN_MARK.matcher(displayName(text)).find() || ALT_SKIN.matcher(text).find();
    }

    /**
     * Rein: Sieht diese Zeile der Tab-Liste wie der Name eines Pet-Items aus ("Lucky Clover", "Tier Boost", "Reinforced Scales")? Nein, wenn sie leer ist, mit einer eckigen Klammer
     * beginnt (die Zeile eines Spielers mit seiner Stufe, "[308] kenche_ ♣☃", oder ein Pet "[Lvl 100] ...") oder einen Doppelpunkt hat (die Zeile eines anderen Widgets wie
     * "Gems: 513"). Auch sehr lange Zeilen sind keine Item-Namen.
     */
    static boolean looksLikeItemName(String line) {
        if (line == null) return false;
        String text = line.trim();
        if (text.isEmpty() || text.length() > ITEM_NAME_MAX) return false;
        if (text.charAt(0) == '[') return false;
        return text.indexOf(':') < 0;
    }

    /** So lang ist der Name eines Pet-Items höchstens (der längste, "Reinforced Scales", hat 17 Zeichen) - mit Luft */
    private static final int ITEM_NAME_MAX = 40;

    /**
     * Das aktive Pet aus der Tab-Liste.
     *
     * Was hier steht, hat Vorrang vor dem Menü: Die Tab-Liste zeigt immer das Pet,
     * das gerade draussen ist, während im Menü auch ein anderes angeklickt sein
     * kann. Genau daran lag es, dass zwischendurch das falsche Pet im Kasten stand.
     *
     * Eine Ausnahme: Gleich nach einer Autopet-Zeile oder dem Menü zeigt sie noch das alte Pet. Fünf Sekunden lang
     * gilt dann, was Chat und Menü gesagt haben - sonst sprang der Kasten zurück und wieder vor, und die Erfahrung
     * des einen stand beim anderen.
     */
    public static void processTabList(java.util.List<String> lines, java.util.List<String> formatted) {
        for (int i = 0; i < lines.size() - 1; i++) {
            if (!TAB_HEAD.matcher(clean(lines.get(i))).matches()) continue;

            Matcher pet = TAB_PET.matcher(clean(lines.get(i + 1)));
            if (!pet.matches()) return;
            String neuerName = cleanName(pet.group("name"));
            String gezeigt = displayName(pet.group("name"));
            // Die Tab-Zeile zerlegt die Klammer in Zahl und Rest: Das Skin-Zeichen steht im Rest
            boolean neuSkin = hasSkinMark(pet.group("name"))
                    || (pet.group("altmark") != null && pet.group("altmark").contains("\u2726"));
            int stufe = parseInt(pet.group("lvl"));
            if (neuerName.isEmpty() || stufe <= 0) return;

            // Die Erfahrungszeile steht darunter - aber nicht immer unmittelbar.
            //
            // Hält das Pet ein Item, schiebt sich dessen Name dazwischen:
            //
            //     Pet:
            //     [Lvl 100] Black Cat
            //     Lucky Clover          <- nur bei Pets mit Item
            //     +31,545,449.2 XP
            //
            // Nachgesehen wurde bisher allein in der Zeile direkt darunter. Bei
            // einem Pet ohne Item stand die Erfahrung genau dort und alles stimmte;
            // mit Item stand dort das Item, und die Überschuss-Stufe fehlte immer.
            // Gesucht wird deshalb über die nächsten Zeilen, bis die Zahl kommt
            // oder der Abschnitt endet ("Pet Training:" fängt den nächsten an).
            //
            // Unter der Höchststufe steht dort statt der Zahl der Fortschritt ("33,915/179.7k XP (18.9%)") und auf
            // der Höchststufe "MAX LEVEL". Beides ist kein Item - bis 1.19.4 wurde es dafür gehalten
            double gefundeneXp = -1.0;
            double fortschrittHat = -1.0;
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
                Matcher fort = TAB_PROGRESS.matcher(zeile);
                if (fort.matches()) {
                    fortschrittHat = parseAmount(fort.group("have"));
                    abgeschlossen = true;
                    break;
                }
                if (MAX_LEVEL.matcher(zeile).matches()) {
                    abgeschlossen = true;
                    break;
                }
                // Weder Zahl noch Überschrift: das kann der Name des Items sein - aber nicht jede Zeile ist einer. Fehlt die Erfahrung einmal, ist die nächste Zeile der Tab-Liste
                // womöglich die eines Spielers ("[308] kenche_"): Bis 2.9.11 zeigte der Kasten dann den Namen dieses Spielers als gehaltenes Item
                if (!looksLikeItemName(zeile)) {
                    abgeschlossen = true;
                    break;
                }
                if (gefundenesItem.isEmpty()) gefundenesItem = zeile;
            }
            // Die Tab-Liste nennt das Item meist gar nicht: Im Protokoll vom 26.10.2026 steht unter dem Namen nie mehr als
            // die Erfahrung, auch bei Pets mit Item. Eine fehlende Zeile heißt also "weiß nicht", nicht "kein Item".
            // Bis 1.19.6 wurde sie als "kein Item" gelesen - und fünf Sekunden nach jeder Autopet-Zeile sprang der Kasten
            // auf das Pet ohne Item: Die Zeile "Held Item" verschwand, Bild und Erfahrung gehörten zum falschen Eintrag
            String itemGesehen = !gefundenesItem.isEmpty() ? gefundenesItem : null;
            // Welches Pet es ist, sagt sonst die Erfahrung: Sie steht in der Tab-Liste und im Menü auf die Stelle genau (siehe
            // PetBook) - auch bei drei Ammonites mit demselben Namen und ohne Skin
            String tabSeltenheit = rarityFromColour(formatted.get(i + 1), gezeigt);
            double gesamt = tabTotalExp(neuerName, tabSeltenheit, stufe, gefundeneXp, fortschrittHat);
            PetBook.Match nachErfahrung = gesamt > 0 ? PetBook.match(neuerName, neuSkin, tabSeltenheit, gesamt) : null;
            // Zeigt die Tab-Liste dasselbe Pet (Name und Skin) wie das, was Chat oder Menü gemeldet haben, bleibt es dabei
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

            // Ein anderes Pet heißt: alles Gemerkte gehört nicht mehr dazu
            if (anderes) switchTo(res.key(), false);
            name = neuerName;
            shown = gezeigt;
            skin = neuSkin;
            level = stufe;
            // Die Farbe des Namens in der Tab-Liste ist die Seltenheit - das gilt auch ohne
            // je das Pet-Menü geöffnet zu haben und stimmt immer für das Pet, das draussen ist
            String tabRarity = rarityFromColour(formatted.get(i + 1), gezeigt);
            if (!tabRarity.isEmpty()) rarity = tabRarity;
            rarityFromTab = !tabRarity.isEmpty();
            // Nach einem Neustart ist noch kein Bild da - das gemerkte springt ein
            if (icon.isEmpty()) icon = PetIcons.iconFor(key);

            String ueber = pet.group("over");
            overflowLevel = ueber == null ? 0 : parseInt(ueber);
            atMax = overflowLevel > 0 || atMax;

            // Nur wenn die Zahl in DIESEM Durchlauf dastand, gehört sie zu diesem Pet.
            // Fehlt sie - beim Wechsel baut die Tab-Liste einen Augenblick lang um -,
            // bleibt der alte Wert stehen, und der ist dann der des anderen Pets
            boolean frischeXp = gefundeneXp > 0;
            if (frischeXp) overflowXp = gefundeneXp;
            // Das Item nur setzen, nicht löschen - beim Pet-Wechsel räumt switchTo ohnehin auf, und das Menü
            // weiß es manchmal besser
            if (!gefundenesItem.isEmpty()) heldItem = gefundenesItem;
            // Für die drei Drachen nennt die Tab-Liste die Überschuss-Stufe selbst.
            // Für alle anderen steht dort nur die Erfahrung - die Stufe ergibt sich
            // daraus nach derselben Regel: je volle Kosten der letzten Stufe eine mehr.
            // Gerechnet wird nur mit Erfahrung, die eben dastand. Ein stehengebliebener
            // Wert gehört womöglich zum vorigen Pet, und aus dem würde hier eine
            // Stufe, die es nie gab
            if (overflowLevel <= 0 && overflowXp > 0 && frischeXp) {
                int schritt = overflowStep();
                if (schritt > 0) {
                    overflowLevel = (int) Math.floor(overflowXp / schritt);
                    atMax = atMax || overflowLevel > 0;
                }
            }
            // Gemerkt - und damit auch gemeldet - wird nur, was belegt ist: entweder
            // die Tab-Liste nennt die Stufe selbst, oder die Erfahrung dazu stand
            // eben in dieser Zeile.
            //
            // Ohne diese Bedingung wanderte beim Pet-Wechsel die Erfahrung des einen
            // unter den Namen des anderen. Wer im Sekundentakt zwischen Golden Dragon
            // und Ammonite wechselt, bekam dadurch endlos "leveled up to level 452"
            // gemeldet: Stufe 100 vom Ammonite, 664 Millionen Erfahrung vom Drachen.
            // Die gemerkte Zahl sprang zwischen 309 und 352 hin und her, und jeder
            // Sprung nach oben galt als Aufstieg
            if (overflowLevel > 0 && (frischeXp || ueber != null)) {
                PetIcons.rememberOverflow(key, name, overflowLevel, overflowXp, combinedLevel());
            } else {
                // Die Tab-Liste sagt gerade nichts Belegtes dazu - dann gilt der letzte
                // Stand DIESES Pets, statt eine Lücke zu zeigen oder eine Zahl, die vom
                // vorigen stammt
                int gemerkt = PetIcons.overflowLevelFor(key);
                overflowLevel = Math.max(0, gemerkt);
                overflowXp = gemerkt > 0 ? PetIcons.overflowXpFor(key) : 0.0;
            }
            seenAt = System.currentTimeMillis();
            from = "tab list";
            return;
        }
    }

    /**
     * Die gesamte Erfahrung des Pets aus seiner Tab-Zeile, oder -1.
     *
     * Über der Höchststufe nennt die Tab-Liste nur, was darüber liegt ("+171,772.5 XP"): Dazu kommt, was bis zur Höchststufe gesammelt
     * sein muss. Darunter nennt sie, wie weit das Pet in seiner Stufe ist ("33,915/179.7k XP"): Dazu kommt, was bis zu dieser Stufe
     * gesammelt sein muss. Beides braucht die Tabelle zur Seltenheit - fehlt sie noch (nicht geladen) oder ist die Farbe des Namens
     * unbekannt, gibt es keine Zahl.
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
     * Ein Pet des Menüs im PetBook festhalten: Kennung, genaue Erfahrung und Seltenheit aus seinen eigenen Daten ("petInfo").
     * Damit lässt sich später aus der Erfahrung der Tab-Liste sagen, welches von mehreren gleichnamigen Pets draussen ist.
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
            // Ein Pet mit unlesbaren Daten bleibt einfach aussen vor
        }
    }

    /**
     * Was die Tab-Liste gesagt und die Mod daraus gemacht hat - ins Protokoll, aber nur bei einer Änderung: Die
     * Erfahrung wandert mit jedem Kill und gehört nicht in jede Zeile (ein Stand je Minute reicht).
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
        // Gleich nach einem Wechsel zählt jeder neue Stand der Zeilen, auch wenn die Entscheidung dieselbe bleibt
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

    /** Der Blick ins offene Pet-Menü: nur dort steht der Fortschritt */
    public static void tick(Minecraft client) {
        if (client == null || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            menuOpen = false;
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastMenuLook < MENU_GAP_MILLIS) return;
        lastMenuLook = now;

        // Das Pet-Menü heißt "(1/5) Pets" - die Seitenzahl steht VOR dem Namen, ein
        // Anfangsvergleich geht deshalb ins Leere und schloss ab 1.3.13 das ganze Menü
        // aus. Der Plural genügt zur Abgrenzung: der Pet-Sitter heißt "Pet Sitter"
        // und trägt kein s, taucht hier also nicht auf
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
            // Jedes Pet im Menü merken, nicht nur das aktive: Wer später ein anderes
            // ausrüstet, hätte sonst wieder kein Bild und müsste das Menü erneut
            // öffnen - genau das soll das Merken ja ersparen.
            //
            // Unter seinem Schlüssel: Zwei Pets gleichen Namens - eines mit Skin, oder mit anderem Item - sind zwei
            // Einträge mit je eigenem Bild. Das Item steht in der Beschreibung des Feldes, das Skin-Zeichen im Namen
            String feldName = cleanName(named.group("name"));
            boolean feldSkin = hasSkinMark(named.group("name")) || petInfoHasSkin(stack);
            String feldItem = loreItem(lore);
            String feldKey = PetIdentity.resolve(PetIcons.knownKeys(), feldName, feldSkin, feldItem).key();
            PetIcons.remember(feldKey, stack);
            logMenuPet(slot.index, feldText, feldItem, feldKey, stack, lore);
            observePetBook(stack, feldKey);

            // Rückfall für das Bild: Trägt ein Feld den Schlüssel des getragenen Pets und
            // fehlt uns noch ein Bild, wird es genommen - auch ohne den Hinweis auf das
            // Absetzen in der Beschreibung. Ein Pet mit Skin sieht dort anders aus als
            // erwartet, und ein Kasten ohne Bild ist schlechter als eines vom richtigen
            // Pet mit womöglich falschem Skin
            if (icon.isEmpty() && !key.isEmpty() && feldKey.equalsIgnoreCase(key)) {
                icon = stack.copy();
                PetIcons.remember(key, icon, true);
            }

            if (lore == null) continue;
            if (!aktivesGefunden && readActive(named, lore, stack, feldKey, feldSkin)) aktivesGefunden = true;
        }
    }

    /**
     * Das Item aus der Beschreibung eines Feldes im Pet-Menü ("Held Item: Textbook").
     * Leer, wenn keines drinsteht - das Menü ist dort vollständig; null nur ohne Beschreibung.
     */
    private static String loreItem(ItemLore lore) {
        if (lore == null) return null;
        for (Component zeile : lore.lines()) {
            Matcher h = HELD_ITEM.matcher(clean(zeile.getString()).trim());
            if (h.matches()) return h.group("item").trim();
        }
        return "";
    }

    /** Ein Pet des Menüs ins Protokoll - je Öffnen einmal, mit den Daten, die das Item selbst mitbringt */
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
        // Ein Eintrag je Feld, und nochmal, wenn sich Erfahrung oder Aktiv-Zeichen ändern
        if (!menuLogged.add(slotIndex + "|" + fieldText + "|" + aktiv + "|" + info)) return;
        PetLog.line("MENU", "slot " + slotIndex + " '" + fieldText + "' item "
                + (item == null ? "unknown" : item.isEmpty() ? "none" : "'" + item + "'") + " key " + petKey
                + (aktiv ? " ACTIVE" : "") + " petInfo=" + (info.isEmpty() ? "(none on the item)" : info));
    }

    /**
     * Die Daten, die das Pet-Item selbst trägt (Schlüssel "petInfo" in den eigenen Daten): Art, Seltenheit,
     * genaue Erfahrung, Item, Skin, Kennung. SkyHanni liest die Pets daraus; hier erst einmal nur ins Protokoll, damit
     * sich belegen lässt, was Hypixel wirklich mitschickt.
     */
    private static String petInfoOf(ItemStack stack) {
        String info = petInfoRaw(stack);
        return info.length() > 600 ? info.substring(0, 600) + "..." : info;
    }

    private static String petInfoRaw(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? "" : data.copyTag().getStringOr("petInfo", "");
    }

    /** Trägt das Pet laut seinen eigenen Daten einen Skin ("skin":"GOLDEN_DRAGON_ANCIENT")? */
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

    /** Liest ein Feld aus, wenn es das aktive Pet ist. Wahr, sobald es passt */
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
            // Die Seltenheit steht als eine der letzten Zeilen. Gesucht wird sie als
            // ganzes Wort, nicht als ganze Zeile: andere Mods hängen dort gern etwas
            // an ("LEGENDARY PET"), und eine Zeile, die nur auf Großbuchstaben prüft,
            // schluckte auch "MAX LEVEL" - dann rechnete der Überschuss mit dem
            // Versatz von COMMON und läge weit daneben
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
            // Die Zahlenzeile steht direkt unter der Prozentzeile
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

        // Das Menü sagt, welches Pet draussen ist - sicherer als jede andere Quelle, solange es offen ist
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
        // Damit der Kasten sein Bild auch nach einem Neustart hat, ohne dass jemand
        // erst wieder das Pet-Menü öffnen muss
        com.shokiteufel.shokimod.util.PetIcons.remember(key, icon, true);
        // Nur selbst rechnen, wenn die Tab-Liste nichts geliefert hat - sie ist genauer
        if (overflowLevel <= 0) computeOverflow();
        seenAt = System.currentTimeMillis();
        from = "pet menu";
        return true;
    }

    /**
     * Was eine Überschuss-Stufe kostet: immer 1.886.700 Erfahrung.
     *
     * Das ist die Vorgabe von ShokiTeufel (10.09.2026) und gilt für jedes Pet gleich,
     * unabhängig von der Seltenheit - so wie es auch bei den drei Drachen gerechnet
     * wird. Die Seltenheit spielt nur bis zur Höchststufe eine Rolle; was darüber
     * gesammelt wird, zählt für alle nach demselben Maß.
     */
    private static int overflowStep() {
        return OVERFLOW_STEP;
    }

    /**
     * Stufen und Erfahrung oberhalb der Höchststufe.
     *
     * Hypixel zeigt sie nicht; sie sind eine Rechnung der Mods: Wer oben angekommen ist,
     * sammelt weiter, und je volle Kosten der letzten Stufe zählt eine Stufe darüber.
     * Nachgerechnet an einem Golden Dragon mit 627.958.704,5 Erfahrung im Überschuss -
     * geteilt durch 1.886.700 ergibt 332,8, und im Spiel stand [332].
     */
    private static void computeOverflow() {
        overflowLevel = 0;
        overflowXp = 0.0;
        if (!atMax || totalXp < 0) return;
        // Die Erfahrung muss zu diesem Pet gehören. Wer im Sekundentakt wechselt, hat
        // sonst die Zahl des einen und die Tabelle des anderen in derselben Rechnung
        if (!key.equalsIgnoreCase(totalXpPet)) return;
        // Ohne Seltenheit stimmt der Versatz nicht, und die Zahl wäre frei erfunden
        if (rarity.isEmpty()) return;

        PetLevels.Table table = PetLevels.tableFor(PetLevels.idFor(name), rarity);
        if (table == null) return;   // die Tabellen sind noch nicht geladen
        double bisOben = table.totalTo(table.maxLevel());
        // Über der Höchststufe zählt für jedes Pet dasselbe Maß
        int schritt = OVERFLOW_STEP;

        double ueber = totalXp - bisOben;
        if (ueber <= 0) return;
        overflowXp = ueber;
        overflowLevel = (int) Math.floor(ueber / schritt);
        if (overflowLevel > 0) {
            PetIcons.rememberOverflow(key, name, overflowLevel, overflowXp, combinedLevel());
        }
    }

    /** Die Farbcode-Stelle direkt vor dem Namen: f/a/9/5/6/d = COMMON bis MYTHIC */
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

    /** Der Name ohne was andere Mods davorgesetzt haben - für die Anzeige */
    private static String displayName(String text) {
        return FOREIGN_TAG.matcher(clean(text)).replaceFirst("").trim();
    }

    /** Derselbe Name ohne Skin-Zeichen - darüber wird zugeordnet */
    private static String cleanName(String text) {
        return SKIN_MARK.matcher(displayName(text)).replaceAll("").trim();
    }

    /**
     * Was hinter dem Namen steht, gehört nicht dazu.
     *
     * Ein Pet mit Skin trägt bei Hypixel ein Zeichen dahinter: "Ammonite ✦". Unter
     * diesem Namen fand weder das gemerkte Bild noch der gemerkte Überschuss sein Pet
     * wieder - im Kasten stand es deshalb ohne Bild da.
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

    /** "23.2k" sind 23200, "1.4M" sind 1400000 */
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
