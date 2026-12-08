package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.AreaFilter;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.EffectEntry;
import com.shokiteufel.shokimod.render.DropBanner;
import com.shokiteufel.shokimod.scanner.TabListScanner;
import com.shokiteufel.shokimod.util.AlertVolume;
import com.shokiteufel.shokimod.util.CustomSoundPlayer;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Merkt sich die Tränke und Effekte, die keine God Potion sind, und sagt Bescheid, wenn einer
 * ausgeht - nach dem Vorbild "Non-God Pot Effects" von SkyHanni (LGPL-3.0).
 *
 * Gelesen wird auf zwei Wegen, die SkyHanni auch nimmt: das Menü /effects ("Active Effects"),
 * in dem zu jedem Effekt "Remaining: 12:34:56" steht, und die Tab-Liste, die die Zeit
 * bei jedem Takt grob nachführt. Jeder Effekt, der im Menü auftaucht, wird gemerkt;
 * was angezeigt wird und wann es Alarm gibt, stellt man je Effekt ein (/shoki effects). Die Liste dort
 * trennt, was die God Potion verleiht, von allem anderen (siehe groups).
 *
 * Gespeichert wird der Zeitpunkt des Endes, nicht die Restzeit: So läuft die Uhr auch,
 * während das Spiel zu ist, und ein Effekt, der inzwischen aus ist, steht auch so da.
 */
public final class EffectsTracker {

    private static final Pattern INVENTORY_TITLE = Pattern.compile("^(?:\\(\\d+/\\d+\\) )?Active Effects$");
    private static final Pattern REMAINING = Pattern.compile("^Remaining: (?<time>[\\d:]+)$");
    private static final Pattern TAB_EFFECT = Pattern.compile(
            " *(?<effect>[\\w\\-' ]+ (?<tier>[IVXLC]+)) ?(?:|[: ])+(?<time>[dhms0-9 ]+)");
    private static final Pattern DURATION_PART = Pattern.compile("(\\d+)([dhms])");
    private static final Pattern COLOUR_CODE = Pattern.compile("(?i)§[0-9A-FK-OR]");
    private static final String GOD_FILTER = "▶ God Potion Effects";
    private static final String CLEARED = "You cleared all of your active effects!";

    private static final long MENU_GAP_MILLIS = 500L;
    private static long lastMenuLook = 0L;
    private static long lastSecond = 0L;
    private static String lastOddTitle = "";

    /** Der Vorab-Alarm ("noch x Minuten") ist für diesen Effekt schon gekommen */
    private static final Set<String> earlyFired = new HashSet<>();
    /** Der Alarm "ist aus" ist schon gekommen */
    private static final Set<String> expiredFired = new HashSet<>();
    /** Wann zuletzt wiederholt wurde */
    private static final Map<String, Long> lastRepeat = new HashMap<>();

    private EffectsTracker() {
    }

    private static ModConfig.EffectsCategory cfg() {
        return ModConfig.INSTANCE.effects;
    }

    // ------------------------------------------------------------------ Zugriff

    /** Alle gemerkten Effekte, die nicht versteckt sind, nach Namen */
    public static List<EffectEntry> entries() {
        return sorted(false);
    }

    /** Die versteckten Effekte, nach Namen */
    public static List<EffectEntry> hiddenEntries() {
        return sorted(true);
    }

    private static List<EffectEntry> sorted(boolean hidden) {
        List<EffectEntry> out = new ArrayList<>();
        for (EffectEntry e : cfg().list.values()) {
            if (e.hidden == hidden) out.add(e);
        }
        out.sort(Comparator.comparing((EffectEntry e) -> e.name.toLowerCase(Locale.ROOT)));
        return out;
    }

    /** Eine Gruppe der Liste: ihr Name und die Effekte darunter */
    public record Group(String name, List<EffectEntry> entries) {
    }

    public static final String NON_GOD_GROUP = "Non-God Potion";
    public static final String GOD_GROUP = "God Potion";

    /**
     * Was die God Potion verleiht, mit Stufe - so steht es im Wiki (hypixelskyblock.minecraft.wiki/w/God_Potion)
     * und so heißen die Effekte auch im Menü und in der Tab-Liste. Kleingeschrieben, damit ein Vergleich
     * nicht an der Schreibweise hängt.
     */
    private static final Set<String> GOD_POTION_EFFECTS = Set.of(
            "critical iv", "regeneration ix", "strength viii", "agility iv", "night vision i", "absorption viii",
            "burning iv", "stun iv", "dodge iv", "experience iv", "mana viii", "speed viii", "water breathing vi",
            "alchemy xp boost iii", "combat xp boost iii", "enchanting xp boost iii", "farming xp boost iii",
            "fishing xp boost iii", "foraging xp boost iii", "mining xp boost iii", "rabbit vi", "resistance viii",
            "archery iv", "jump boost iv", "magic find iv", "spirit iv", "spelunker v",
            "adrenaline viii", "fire resistance i", "haste iv", "true resistance iv",
            // Rückmeldung 08.12.: Pet Growth gehört zur God Potion; Pet Luck, das hier stand, gibt es nicht mehr (siehe GONE)
            "pet growth iv",
            // Das Wiki führt Regeneration IX; im Spiel steht es auch als Healing IX (Rückmeldung Cobnick 2026-11-11: gleiche Restzeit wie Jerry Candy)
            "healing ix");

    /**
     * Effekte, die das Wiki ohne Stufe führt: Im Spiel steht "Jerry Candy I", das Wiki schreibt nur "Jerry Candy".
     * Hier zählt der Name allein, welche Stufe auch dahinter steht.
     */
    private static final Set<String> GOD_POTION_ANY_LEVEL = Set.of("jerry candy");

    /**
     * Gehört der Effekt zur God Potion? Name und Stufe müssen stimmen: Ein "Speed VI" aus einem
     * gewöhnlichen Trank bleibt bei den anderen, ein "Speed VIII" zählt zur God Potion.
     * Ausnahme: Effekte ohne Stufe im Wiki (GOD_POTION_ANY_LEVEL) zählen mit jeder Stufe.
     */
    public static boolean isGodPotion(String name) {
        if (name == null) return false;
        String n = name.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        return GOD_POTION_EFFECTS.contains(n) || GOD_POTION_ANY_LEVEL.contains(baseOf(n));
    }

    /** Die Effekte in zwei Gruppen: was die God Potion verleiht und alles andere. Eine leere Gruppe fehlt */
    public static List<Group> groups(boolean hidden) {
        return groups(hidden, Tab.ALL);
    }

    /** Die Reiter der Liste. "All" ist die Liste mit beiden Gruppen, die anderen zeigen je eine Art */
    public enum Tab {
        ALL("All"),
        MIXINS("Mixins"),
        OTHER("Other"),
        GOD("God Potion");

        public final String label;

        Tab(String label) {
            this.label = label;
        }
    }

    /**
     * Die Mixins, wie das Wiki sie führt (hypixelskyblock.minecraft.wiki/w/Mixins), samt den Tonics, Gläsern, Flaschen und Flasks, die es dort
     * mit aufzählt, und was SkyHanni als Mixin führt. Das Menü /effects schreibt die Namen mit Stufe ("Spider Egg Mixin I"); verglichen wird
     * ohne Stufe und ohne das Wort "Mixin" (siehe baseOf), denn nicht jeder Name trägt es.
     */
    private static final List<String> MIXINS = List.of(
            "Zombie Brain Mixin", "Spider Egg Mixin", "Wolf Fur Mixin", "End Portal Fumes", "Gabagoey", "Deepterror",
            "Glowing Mush Mixin", "Hot Chocolate Mixin", "Blended Fish Mixin", "Pig Brain Mixin", "Melon Juice Mixin",
            "Hotspot Tonic", "Scatha-in-a-Bottle", "Blizzard in a Bottle", "Celestial Mason Jar", "Fiesta Flask");

    private static final Set<String> MIXIN_BASES = new HashSet<>();

    static {
        for (String name : MIXINS) MIXIN_BASES.add(baseOf(name));
    }

    /** Welche Fassung der Liste oben gilt: Kommen Mixins dazu, wird sie hochgezählt, und die neuen werden einmal eingetragen */
    private static final int CATALOGUE_VERSION = 1;

    /** Der Name ohne Stufe ("I", "IV") und ohne das Wort "Mixin", kleingeschrieben: "Spider Egg Mixin I" und "Spider Egg" sind derselbe Effekt */
    static String baseOf(String name) {
        if (name == null) return "";
        String s = name.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
        s = s.replaceAll(" [ivxlc]+$", "");
        s = s.replaceAll(" mixin$", "");
        return s;
    }

    /**
     * Ist das ein Mixin? Die Liste oben entscheidet; was sie nicht kennt, aber "Mixin" im Namen trägt oder ein Glas, eine Flasche, eine
     * Flasche ist, zählt mit - Hypixel bringt neue, und sie gehören in denselben Reiter.
     */
    public static boolean isMixin(String name) {
        if (name == null) return false;
        if (MIXIN_BASES.contains(baseOf(name))) return true;
        String n = name.toLowerCase(Locale.ROOT);
        return n.contains("mixin") || n.contains(" jar") || n.contains("in-a-bottle") || n.contains("in a bottle") || n.contains(" flask");
    }

    /**
     * Die Mixins der Liste eintragen, damit sie im Reiter stehen, bevor man sie getrunken hat: Ein Eintrag je Mixin, ohne Haken (weder Kasten
     * noch Alarm), mit Zeit "?" - bis /effects oder die Tab-Liste ihn zum ersten Mal nennt. Einmal je Fassung der Liste.
     */
    public static void seedCatalogue() {
        ModConfig.EffectsCategory c = cfg();
        removeGoneOnce(c);
        if (c.catalogueVersion >= CATALOGUE_VERSION) return;

        Set<String> have = new HashSet<>();
        for (EffectEntry e : c.list.values()) have.add(baseOf(e.name));
        int added = 0;
        for (String name : MIXINS) {
            if (have.contains(baseOf(name))) continue;
            EffectEntry e = new EffectEntry();
            e.name = name + " I";
            e.hud = false;
            e.alert = false;
            e.seeded = true;
            c.list.put(key(e.name), e);
            added++;
        }
        c.catalogueVersion = CATALOGUE_VERSION;
        ModConfig.INSTANCE.saveNow();
        ShokiMod.LOGGER.info("[Effects] {} known mixins listed from the start", added);
    }

    /** Effekte, deren Tränke es nicht mehr gibt (ohne Stufe): Was davon noch in der Liste steht, kommt heraus */
    private static final Set<String> GONE = Set.of("pet luck");

    private static boolean goneRemoved = false;

    /** Einmal je Spielstart */
    private static void removeGoneOnce(ModConfig.EffectsCategory c) {
        if (goneRemoved) return;
        goneRemoved = true;
        List<String> removed = removeGone(c.list, System.currentTimeMillis());
        if (removed.isEmpty()) return;
        for (ModConfig.EffectPreset p : c.presets) {
            p.hud.removeAll(removed);
            p.alert.removeAll(removed);
        }
        ModConfig.INSTANCE.saveNow();
        ShokiMod.LOGGER.info("[Effects] removed effects that no longer exist: {}", removed);
    }

    /** Rein: Nimmt die Effekte aus {@link #GONE} heraus, die nicht gerade laufen, und nennt ihre Schlüssel */
    static List<String> removeGone(Map<String, EffectEntry> list, long now) {
        List<String> removed = new ArrayList<>();
        for (java.util.Iterator<Map.Entry<String, EffectEntry>> it = list.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, EffectEntry> found = it.next();
            EffectEntry e = found.getValue();
            if (!GONE.contains(baseOf(e.name)) || e.expiry > now) continue;
            removed.add(found.getKey());
            it.remove();
        }
        return removed;
    }

    /**
     * Das Spiel nennt einen Effekt, der in der Liste schon als Mixin steht (noch nie gesehen): Er bekommt den echten Namen. Wer ihn vorher
     * weder angehakt noch versteckt hat, bekommt ihn wie jeden neu gemerkten Effekt mit Kasten und Alarm.
     */
    private static EffectEntry adoptSeeded(String realName) {
        String base = baseOf(realName);
        for (java.util.Iterator<Map.Entry<String, EffectEntry>> it = cfg().list.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, EffectEntry> found = it.next();
            EffectEntry e = found.getValue();
            if (!e.seeded || !baseOf(e.name).equals(base)) continue;
            String oldKey = found.getKey();
            it.remove();
            boolean untouched = !e.hud && !e.alert && !e.hidden;
            e.name = realName;
            e.seeded = false;
            if (untouched) {
                e.hud = true;
                e.alert = true;
            }
            cfg().list.put(key(realName), e);
            // Die Voreinstellungen kennen den Effekt unter dem alten Namen; und ein neu gesehener Mixin ist in keinem Platz angehakt
            renameInPresets(oldKey, key(realName));
            if (untouched) captureQuiet();
            return e;
        }
        return null;
    }

    /** Die Effekte nach Reiter: "All" zeigt beide Gruppen, die anderen nur ihre Art. Eine leere Gruppe fehlt */
    public static List<Group> groups(boolean hidden, Tab tab) {
        List<EffectEntry> god = new ArrayList<>();
        List<EffectEntry> mixins = new ArrayList<>();
        List<EffectEntry> other = new ArrayList<>();
        for (EffectEntry e : sorted(hidden)) {
            if (isGodPotion(e.name)) god.add(e);
            else {
                (isMixin(e.name) ? mixins : other).add(e);
            }
        }
        List<Group> out = new ArrayList<>();
        switch (tab) {
            case MIXINS -> {
                if (!mixins.isEmpty()) out.add(new Group("Mixins", mixins));
            }
            case OTHER -> {
                if (!other.isEmpty()) out.add(new Group("Other effects", other));
            }
            case GOD -> {
                if (!god.isEmpty()) out.add(new Group(GOD_GROUP, god));
            }
            default -> {
                // Zuerst die Effekte, um die es hier geht: die Tränke ohne God Potion
                List<EffectEntry> nonGod = new ArrayList<>(mixins);
                nonGod.addAll(other);
                nonGod.sort(Comparator.comparing((EffectEntry e) -> e.name.toLowerCase(Locale.ROOT)));
                if (!nonGod.isEmpty()) out.add(new Group(NON_GOD_GROUP, nonGod));
                if (!god.isEmpty()) out.add(new Group(GOD_GROUP, god));
            }
        }
        return out;
    }

    /** Wie viele Effekte in einem Reiter stehen */
    public static int count(boolean hidden, Tab tab) {
        int n = 0;
        for (Group g : groups(hidden, tab)) n += g.entries().size();
        return n;
    }

    /** Wie lange der Effekt noch läuft, in Millisekunden - negativ, wenn er aus ist; null, wenn unbekannt */
    public static Long remaining(EffectEntry entry) {
        return entry.expiry <= 0L ? null : entry.expiry - System.currentTimeMillis();
    }

    /** Die Gebiete (Maps) eines Effekts, immer vorhanden - zum Bearbeiten im Wähler */
    public static List<String> areasOf(EffectEntry entry) {
        if (entry.areas == null) entry.areas = new ArrayList<>();
        return entry.areas;
    }

    /**
     * Darf der Effekt auf der Map, auf der man gerade ist, im Kasten stehen?
     *
     * Ohne Auswahl überall. Mit Auswahl nur dort, und ist die Map noch nicht bekannt, nirgends - wie bei den
     * Kästen im HUD-Editor. Der Alarm fragt das nicht: Eine Map-Wahl verschiebt, was man sieht, nicht, wovor man gewarnt wird.
     */
    public static boolean showsHere(EffectEntry entry) {
        Boolean chosen = AreaFilter.allows(entry.areas, GameState.Server.map);
        return chosen == null || chosen;
    }

    public static void remove(EffectEntry entry) {
        cfg().list.remove(key(entry.name));
        forget(key(entry.name));
        ModConfig.INSTANCE.saveNow();
    }

    /**
     * Versteckt einen Effekt: weg aus Liste und Kasten, kein Alarm mehr. Der Eintrag bleibt, damit
     * /effects ihn nicht noch einmal als neu merkt - Entfernen allein brachte ihn beim nächsten
     * Öffnen zurück.
     */
    public static void hide(EffectEntry entry) {
        hideQuietly(entry);
        captureQuiet();
        ModConfig.INSTANCE.saveNow();
    }

    private static void hideQuietly(EffectEntry entry) {
        entry.hidden = true;
        entry.hud = false;
        entry.alert = false;
        forget(key(entry.name));
    }

    /** Holt einen versteckten Effekt zurück. HUD und Alarm bleiben aus, bis man sie wieder anhakt */
    public static void unhide(EffectEntry entry) {
        entry.hidden = false;
        captureQuiet();
        ModConfig.INSTANCE.saveNow();
    }

    /**
     * Versteckt alles, was weder im Kasten steht noch Alarm gibt - also alles, was man nie
     * ausgesucht hat. Gedacht für den Fall, dass /effects eine lange Liste auf einmal gemerkt hat.
     *
     * @return wie viele versteckt wurden
     */
    public static int hideUnused() {
        int hidden = 0;
        for (EffectEntry e : cfg().list.values()) {
            if (e.hidden || e.hud || e.alert) continue;
            hideQuietly(e);
            hidden++;
        }
        if (hidden > 0) {
            captureQuiet();
            ModConfig.INSTANCE.saveNow();
        }
        return hidden;
    }

    public static void toggleHud(EffectEntry entry) {
        entry.hud = !entry.hud;
        captureQuiet();
        ModConfig.INSTANCE.saveNow();
    }

    public static void toggleAlert(EffectEntry entry) {
        entry.alert = !entry.alert;
        forget(key(entry.name));
        captureQuiet();
        ModConfig.INSTANCE.saveNow();
    }

    // ------------------------------------------------------------------ Voreinstellungen

    /** So viele Plätze gibt es von Anfang an */
    public static final int PRESET_SLOTS = 5;
    /** So viele werden es höchstens - mehr passen nicht in die Spalte links im Fenster */
    public static final int PRESET_MAX = 8;
    public static final int PRESET_NAME_MAX = 14;

    /**
     * Die Plätze der Voreinstellungen, mindestens fünf. Beim ersten Mal wird der laufende Stand der erste Platz: Wer schon Haken gesetzt
     * hat, verliert sie nicht.
     */
    public static List<ModConfig.EffectPreset> presets() {
        ModConfig.EffectsCategory c = cfg();
        boolean first = c.presets.isEmpty();
        while (c.presets.size() < PRESET_SLOTS) {
            ModConfig.EffectPreset p = new ModConfig.EffectPreset();
            p.name = "Preset " + (c.presets.size() + 1);
            c.presets.add(p);
        }
        c.activePreset = Math.clamp(c.activePreset, 0, c.presets.size() - 1);
        if (first) snapshot(c.presets.get(c.activePreset));
        return c.presets;
    }

    public static int activePreset() {
        presets();
        return cfg().activePreset;
    }

    /** Der laufende Stand (Kasten und Alarm je Effekt) in einen Platz schreiben. Versteckte Effekte gehören zu keinem Platz */
    private static void snapshot(ModConfig.EffectPreset p) {
        p.hud.clear();
        p.alert.clear();
        for (EffectEntry e : cfg().list.values()) {
            if (e.hidden) continue;
            String k = key(e.name);
            if (e.hud) p.hud.add(k);
            if (e.alert) p.alert.add(k);
        }
        p.used = true;
    }

    /** Haken oder Verstecken haben sich geändert: der gewählte Platz folgt. Gibt es noch keine Plätze, ist nichts zu sichern */
    private static void captureQuiet() {
        ModConfig.EffectsCategory c = cfg();
        if (c.presets.isEmpty()) return;
        snapshot(presets().get(c.activePreset));
    }

    /** Den gewählten Platz sichern, zum Beispiel beim Schließen des Fensters */
    public static void captureActive() {
        snapshot(presets().get(cfg().activePreset));
        ModConfig.INSTANCE.saveNow();
    }

    /**
     * Einen anderen Platz wählen: Der bisherige sichert den laufenden Stand, dann gelten die Haken des neuen. Ein Platz, der noch nie
     * benutzt wurde, schaltet erst einmal alles ab - wer für Mining andere Effekte sehen will, füllt ihn von da aus.
     */
    public static void selectPreset(int index) {
        List<ModConfig.EffectPreset> slots = presets();
        if (index < 0 || index >= slots.size() || index == cfg().activePreset) return;

        snapshot(slots.get(cfg().activePreset));
        ModConfig.EffectPreset target = slots.get(index);
        cfg().activePreset = index;
        for (EffectEntry e : cfg().list.values()) {
            if (e.hidden) continue;
            String k = key(e.name);
            boolean hud = target.hud.contains(k);
            boolean alert = target.alert.contains(k);
            // Ein Alarm, der neu eingeschaltet wird, darf gleich wieder losgehen
            if (e.alert != alert) forget(k);
            e.hud = hud;
            e.alert = alert;
        }
        target.used = true;
        ModConfig.INSTANCE.saveNow();
        ShokiMod.LOGGER.info("[Effects] preset {} \"{}\" selected: {} in the panel, {} with alert", index + 1, target.name,
                target.hud.size(), target.alert.size());
    }

    /** Einen weiteren Platz anlegen und wählen. False, wenn es schon so viele sind, wie in die Spalte passen */
    public static boolean addPreset() {
        List<ModConfig.EffectPreset> slots = presets();
        if (slots.size() >= PRESET_MAX) return false;
        ModConfig.EffectPreset p = new ModConfig.EffectPreset();
        p.name = "Preset " + (slots.size() + 1);
        slots.add(p);
        selectPreset(slots.size() - 1);
        return true;
    }

    /** Den Namen eines Platzes ändern - gespeichert wird beim Schließen des Fensters (der Name wird beim Tippen laufend gemeldet) */
    public static void renamePreset(int index, String name) {
        List<ModConfig.EffectPreset> slots = presets();
        if (index < 0 || index >= slots.size()) return;
        String clean = name == null ? "" : name.trim();
        if (clean.length() > PRESET_NAME_MAX) clean = clean.substring(0, PRESET_NAME_MAX);
        slots.get(index).name = clean.isEmpty() ? "Preset " + (index + 1) : clean;
    }

    /** Ein Effekt bekommt einen anderen Namen (ein Mixin aus der Liste wird zum ersten Mal gesehen): Die Plätze folgen ihm */
    private static void renameInPresets(String from, String to) {
        for (ModConfig.EffectPreset p : cfg().presets) {
            for (List<String> names : List.of(p.hud, p.alert)) {
                int i = names.indexOf(from);
                if (i >= 0) names.set(i, to);
            }
        }
    }

    private static void forget(String key) {
        earlyFired.remove(key);
        expiredFired.remove(key);
        lastRepeat.remove(key);
    }

    /** Um so viel muss das Ende nach hinten rutschen, damit es als neu aufgefrischt gilt */
    private static final long REFRESH_MILLIS = 15_000L;

    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT).trim();
    }

    // ------------------------------------------------------------------ Takt

    public static void tick(Minecraft client) {
        if (client == null || client.player == null || client.level == null) return;
        long now = System.currentTimeMillis();
        if (cfg().enabled) seedCatalogue();

        if (client.gui.screen() instanceof AbstractContainerScreen<?> screen && now - lastMenuLook >= MENU_GAP_MILLIS) {
            lastMenuLook = now;
            // Das Menü wird auch bei ausgeschalteter Funktion gelesen: Wer /effects öffnet,
            // will, dass es gemerkt wird, und schaltet den Rest danach ein
            readMenu(screen, now);
        }
        if (!cfg().enabled) return;

        if (now - lastSecond < 1000L) return;
        lastSecond = now;
        if (!GameState.Server.isSkyblock()) return;
        readTab(now);
        checkAlerts(now);
    }

    public static void onChatMessage(String plain) {
        if (plain == null || !cfg().enabled || !CLEARED.equals(plain.trim())) return;
        for (EffectEntry e : cfg().list.values()) e.expiry = 0L;
        earlyFired.clear();
        expiredFired.clear();
        lastRepeat.clear();
        ModConfig.INSTANCE.saveNow();
    }

    // ------------------------------------------------------------------ Lesen

    /** Das Menü /effects: jeder Effekt mit "Remaining: ..." wird gemerkt oder aufgefrischt */
    private static void readMenu(AbstractContainerScreen<?> screen, long now) {
        String title = clean(screen.getTitle().getString());
        if (!INVENTORY_TITLE.matcher(title).matches()) {
            if (title.toLowerCase(Locale.ROOT).contains("effect") && !title.equals(lastOddTitle)) {
                lastOddTitle = title;
                ShokiMod.LOGGER.info("[Effects] menu title not recognised: '{}'", title);
            }
            return;
        }

        // Zeigt der Filter die God Potion, sind das nicht die gesuchten Effekte
        for (Slot slot : screen.getMenu().slots) {
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            if (clean(stack.getHoverName().getString()).equals("Filter")
                    && lore(stack).stream().anyMatch(GOD_FILTER::equals)) {
                return;
            }
        }

        boolean changed = false;
        for (Slot slot : screen.getMenu().slots) {
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            Long ms = remainingOf(lore(stack));
            if (ms == null) continue;

            String name = clean(stack.getHoverName().getString());
            if (name.isEmpty()) continue;
            EffectEntry entry = cfg().list.get(key(name));
            if (entry == null) {
                // Ein Mixin, der schon aus der Liste dastand: Er bekommt den Namen, den das Spiel ihm gibt
                entry = adoptSeeded(name);
                if (entry != null) {
                    ShokiMod.LOGGER.info("[Effects] remembered {} - it was listed from the start", name);
                    changed = true;
                }
            }
            if (entry == null) {
                entry = new EffectEntry();
                entry.name = name;
                cfg().list.put(key(name), entry);
                ShokiMod.LOGGER.info("[Effects] remembered {} ({})", name, isGodPotion(name) ? GOD_GROUP : NON_GOD_GROUP);
                changed = true;
            }
            long end = now + ms;
            if (Math.abs(entry.expiry - end) > 2000L) {
                entry.expiry = end;
                forget(key(name));
                changed = true;
            }
        }
        if (changed) {
            captureQuiet();
            ModConfig.INSTANCE.saveNow();
        }
    }

    /** Die Tab-Liste: nur bei Effekten, die schon gemerkt sind. Die Zeit dort ist auf die letzte Einheit gekürzt */
    private static void readTab(long now) {
        boolean changed = false;
        for (String line : TabListScanner.lastLines()) {
            Matcher m = TAB_EFFECT.matcher(line);
            if (!m.matches()) continue;
            EffectEntry entry = cfg().list.get(key(m.group("effect")));
            // Ein Mixin aus der Liste, der in der Tab-Liste zum ersten Mal steht: ab jetzt mit dem Namen aus dem Spiel
            if (entry == null && isMixin(m.group("effect"))) {
                entry = adoptSeeded(m.group("effect"));
                if (entry != null) changed = true;
            }
            if (entry == null) continue;

            long shown = durationOf(m.group("time"));
            if (shown <= 0L) continue;
            long unit = shown % 60_000L != 0L ? 1000L
                    : shown % 3_600_000L != 0L ? 60_000L
                    : shown % 86_400_000L != 0L ? 3_600_000L : 86_400_000L;
            long upper = shown + unit;
            long estimate = entry.expiry <= 0L ? 0L : entry.expiry - now;
            // Die Schätzung bleibt, solange sie in dem Bereich liegt, den die Anzeige zulässt
            long fixed = estimate < shown ? shown : estimate >= upper ? upper - 1000L : estimate;
            if (Math.abs(fixed - estimate) > 1000L || entry.expiry <= 0L) {
                long before = entry.expiry;
                entry.expiry = now + fixed;
                // Die Alarme gelten wieder, wenn der Effekt wirklich aufgefrischt wurde. Eine Anzeige,
                // die stehen bleibt (Smoldering Polarization zählt nicht immer herunter), schiebt
                // das Ende nur Sekunde um Sekunde nach hinten - das ist kein neuer Effekt, und
                // jedes Vergessen liess den Alarm jede Sekunde neu auslösen
                if (before <= 0L || entry.expiry - before > REFRESH_MILLIS) forget(key(entry.name));
                changed = true;
            }
        }
        if (changed) {
            captureQuiet();
            ModConfig.INSTANCE.saveNow();
        }
    }

    /** "Remaining: 105:01:34" aus der Beschreibung, in Millisekunden */
    static Long remainingOf(List<String> lore) {
        for (String line : lore) {
            Matcher m = REMAINING.matcher(line.trim());
            if (!m.matches()) continue;
            String[] parts = m.group("time").split(":");
            long total = 0L;
            try {
                if (parts.length == 4) {
                    // Tage:Stunden:Minuten:Sekunden
                    total = ((Long.parseLong(parts[0]) * 24L + Long.parseLong(parts[1])) * 60L
                            + Long.parseLong(parts[2])) * 60L + Long.parseLong(parts[3]);
                } else {
                    for (String part : parts) total = total * 60L + Long.parseLong(part);
                }
            } catch (NumberFormatException e) {
                return null;
            }
            return total * 1000L;
        }
        return null;
    }

    /** "1d 2h 3m 4s" in Millisekunden, 0 wenn nichts erkannt wird */
    static long durationOf(String text) {
        long total = 0L;
        Matcher m = DURATION_PART.matcher(text == null ? "" : text);
        while (m.find()) {
            long n = Long.parseLong(m.group(1));
            total += switch (m.group(2)) {
                case "d" -> n * 86_400_000L;
                case "h" -> n * 3_600_000L;
                case "m" -> n * 60_000L;
                default -> n * 1000L;
            };
        }
        return total;
    }

    private static List<String> lore(ItemStack stack) {
        List<String> out = new ArrayList<>();
        net.minecraft.world.item.component.ItemLore lore =
                stack.get(net.minecraft.core.component.DataComponents.LORE);
        if (lore == null) return out;
        for (Component line : lore.lines()) out.add(clean(line.getString()));
        return out;
    }

    private static String clean(String text) {
        return text == null ? "" : COLOUR_CODE.matcher(text).replaceAll("").trim();
    }

    // ------------------------------------------------------------------ Alarm

    private static void checkAlerts(long now) {
        ModConfig.EffectsCategory c = cfg();
        long early = c.alertMinutes * 60_000L;
        for (EffectEntry e : c.list.values()) {
            if (e.hidden || !e.alert || e.expiry <= 0L) continue;
            String k = key(e.name);
            long left = e.expiry - now;

            if (left > 0L) {
                expiredFired.remove(k);
                lastRepeat.remove(k);
                if (early > 0L && left <= early) {
                    if (earlyFired.add(k)) {
                        fire(e, "Effect running out", minutes(left) + " left", 0xFFAA00,
                                " runs out in " + minutesLong(left) + ".");
                    }
                } else {
                    earlyFired.remove(k);
                }
                continue;
            }

            if (!c.alertOnExpire && !c.repeatExpired) continue;
            if (expiredFired.add(k)) {
                lastRepeat.put(k, now);
                if (c.alertOnExpire) fire(e, "Effect ran out", "renew it", 0xFF5555, " has run out.");
            } else if (c.repeatExpired
                    && now - lastRepeat.getOrDefault(k, 0L) >= Math.max(5, c.repeatSeconds) * 1000L) {
                lastRepeat.put(k, now);
                fire(e, "Effect is still off", "renew it", 0xFF5555, " is still off.");
            }
            earlyFired.add(k);
        }
    }

    /** "5 minutes", "1 minute" - für die Chatzeile */
    private static String minutesLong(long millis) {
        long minutes = Math.max(1L, Math.round(millis / 60_000.0));
        return minutes + (minutes == 1L ? " minute" : " minutes");
    }

    private static String minutes(long millis) {
        long minutes = Math.max(1L, Math.round(millis / 60_000.0));
        return minutes + " min";
    }

    private static void fire(EffectEntry entry, String headline, String detail, int rgb, String chatText) {
        ModConfig.EffectsCategory c = cfg();
        if (c.banner) {
            DropBanner.show(ModConfig.INSTANCE.chat.banner.designOrDefault(c.bannerDesign),
                    headline, entry.name, detail, rgb, ItemStack.EMPTY);
        }
        if (c.chatLine) {
            Minecraft client = Minecraft.getInstance();
            if (client != null && client.player != null) {
                client.player.sendSystemMessage(Component.literal("[ShokiMod] ")
                        .withStyle(ChatFormatting.DARK_AQUA)
                        .append(Component.literal(entry.name).withStyle(ChatFormatting.WHITE))
                        .append(Component.literal(chatText).withStyle(ChatFormatting.YELLOW)));
            }
        }
        String ton = c.sound;
        if (ton != null && !ton.isBlank()) {
            CustomSoundPlayer.play(ton, AlertVolume.factor(), EffectsTracker.class);
        }
        ShokiMod.LOGGER.info("[Effects] {}: {} - {}", entry.name, headline, detail);
    }

    /** Der Knopf in den Einstellungen: einmal vorführen */
    public static void test() {
        EffectEntry probe = new EffectEntry();
        probe.name = "Spelunker V";
        fire(probe, "Effect running out", "5 min left", 0xFFAA00, " runs out in 5 minutes.");
    }
}
