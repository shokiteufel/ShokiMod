package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.util.SkyBlockItems;
import com.shokiteufel.shokimod.util.TextCache;
import com.shokiteufel.shokimod.util.TextCodes;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Die Abklingzeit einer Fähigkeit auf ihrem Platz der Schnellzugriffsleiste, als Zahl, die herunterläuft (Misc > Hotbar cooldowns).
 *
 * Die Idee ist SkyHannis ("Item Ability Cooldown", LGPL-2.1): Auf dem Platz des Items steht, wie lange die Fähigkeit noch nicht wieder geht.
 * Dort kommt der Wurf aus einer Tabelle von Klängen und festen Zeiten je Item. Hier ist es anders gelöst, ohne Tabelle: Wer eine Fähigkeit mit
 * Mana nutzt, sieht in der Aktionsleiste "-90 Mana (Cells Alignment)" - das ist der Name der Fähigkeit. Die Zeit steht in der Beschreibung des
 * Items ("Ability: Cells Alignment  RIGHT CLICK" ... "Cooldown: 10s"). Beides zusammen genügt für jedes Item, auch für neue, und für zwei
 * Fähigkeiten eines Items (Gyrokinetic Wand: links und rechts), ohne dass jemand eine Liste pflegt.
 *
 * Grenzen: Fähigkeiten ohne Mana-Kosten stehen nicht in der Aktionsleiste und bleiben ohne Zahl; die Zeit ist die der Beschreibung (eine
 * Verkürzung durch die Klasse Mage im Dungeon oder durch Ausrüstung steht dort nicht und wird nicht eingerechnet); nur Items in der
 * Schnellzugriffsleiste bekommen eine Zahl.
 *
 * Die Zahl: ab zwei Sekunden ganze Sekunden (aufgerundet), darunter mit einer Stelle nach dem Punkt ("1.3").
 */
public final class HotbarCooldown {

    /** Unter dieser Restzeit steht die Zahl mit einer Stelle nach dem Punkt (Wunsch des Users: "unter 2 Sek") */
    static final long DECIMAL_BELOW_MS = 2_000L;
    /** Unter dieser Restzeit wird die Zahl rot (wie bei SkyHanni) */
    static final long RED_BELOW_MS = 600L;

    /** Die Aktionsleiste ohne Farbcodes: "... -24 Mana (Instant Transmission) ..." - der Name der Fähigkeit steht in Klammern */
    private static final Pattern ABILITY_USE = Pattern.compile("-[\\d,]+ Mana \\((.+?)\\)");
    /** "Ability: Cells Alignment  RIGHT CLICK" - der Name ohne die Klick-Angabe dahinter (auch "Item Ability:" in älteren Beschreibungen) */
    private static final Pattern ABILITY_LINE = Pattern.compile(
            "^(?:Item )?Ability: (.+?)(?:\\s+(?:SNEAK|RIGHT|LEFT|CLICK)(?:\\s+(?:SNEAK|RIGHT|LEFT|CLICK))*)?\\s*$");
    private static final Pattern COOLDOWN_LINE = Pattern.compile("^Cooldown: (.+)$");
    private static final Pattern DURATION_PART = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*([hms])");

    /** Eine Fähigkeit eines Items, wie die Beschreibung sie nennt: Name und Abklingzeit (Millisekunden, größer als null) */
    public record Ability(String name, long cooldownMs) {
    }

    /** Eine Zeile der Anzeige: der Text und ob er rot ist */
    public record Line(String text, boolean red) {
    }

    private record Timer(String itemKey, String ability, long endMs) {
    }

    /** Eine fertige Zeile für das Bild: Text, rot oder nicht, und seine Breite - im Tick gerechnet, das Bild liest sie nur */
    public record Row(String text, boolean red, int width) {
    }

    /** Die Zeilen eines Platzes der Leiste (0 bis 8) */
    public record Shown(int slot, List<Row> rows) {
    }

    /** Je Item und Fähigkeit ein Zähler, in der Reihenfolge, in der sie anfingen */
    private static final Map<String, Timer> TIMERS = new LinkedHashMap<>();
    /** Die Fähigkeit aus der letzten Aktionsleiste: Dieselbe Zeile steht mehrere Sekunden da und soll nur einmal zählen */
    private static String lastAbility = "";
    /** Was das Bild zeigt: im Tick neu gebaut (alle 50 ms genügen für Zehntel), vom Bild nur gelesen */
    private static volatile List<Shown> shown = List.of();

    private HotbarCooldown() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(HotbarCooldown::tick);
    }

    /** Der Stand für das Bild: leer, solange kein Zähler läuft */
    public static List<Shown> shown() {
        return shown;
    }

    private static void tick(Minecraft client) {
        if (client.player == null || !FeatureGate.hotbarCooldown()) {
            // Aus oder nicht im Spiel: nichts bleibt stehen, das später wie frisch aussähe
            clear();
            return;
        }
        if (!anyRunning()) {
            if (!shown.isEmpty()) shown = List.of();
            return;
        }
        long now = System.currentTimeMillis();
        Inventory inventory = client.player.getInventory();
        List<Shown> next = null;
        for (int slot = 0; slot < 9; slot++) {
            List<Line> lines = linesFor(itemKey(inventory.getItem(slot)), now);
            if (lines.isEmpty()) continue;
            List<Row> rows = new ArrayList<>(lines.size());
            for (Line line : lines) rows.add(new Row(line.text(), line.red(), TextCache.breite(client.font, line.text())));
            if (next == null) next = new ArrayList<>(2);
            next.add(new Shown(slot, List.copyOf(rows)));
        }
        shown = next == null ? List.of() : List.copyOf(next);
    }

    /** Die Aktionsleiste (ohne Farbcodes): Wurde eine Fähigkeit mit Mana genutzt, beginnt ihr Zähler. Läuft nur mit der Funktion an, in SkyBlock */
    public static void onActionBar(String plain) {
        if (!FeatureGate.hotbarCooldown() || !GameState.Server.isSkyblock()) return;
        String name = abilityFromActionBar(plain);
        synchronized (TIMERS) {
            if (name == null) {
                lastAbility = "";
                return;
            }
            if (name.equals(lastAbility)) return;
            lastAbility = name;
        }
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;
        start(client.player.getInventory(), name, System.currentTimeMillis());
    }

    /** Welches Item der Leiste hat die Fähigkeit? Das gehaltene zuerst, sonst das erste - und mit seiner Zeit beginnt der Zähler */
    private static void start(Inventory inventory, String ability, long now) {
        int selected = inventory.getSelectedSlot();
        int slot = -1;
        long cooldown = 0L;
        for (int i = 0; i < 9; i++) {
            int index = (selected + i) % 9;   // vom gehaltenen Platz an: das gehaltene Item gewinnt gegen ein zweites gleicher Art
            ItemStack stack = inventory.getItem(index);
            if (stack.isEmpty()) continue;
            long ms = cooldownOf(SkyBlockItems.loreOf(stack), ability);
            if (ms > 0L) {
                slot = index;
                cooldown = ms;
                break;
            }
        }
        if (slot < 0) return;   // keine Fähigkeit eines Items der Leiste (Rüstung, Pet, Zauber ...)
        startTimer(itemKey(inventory.getItem(slot)), ability, cooldown, now);
    }

    // ------------------------------------------------------------------ Zähler (ohne Spielklassen, damit sie sich prüfen lassen)

    static void startTimer(String itemKey, String ability, long cooldownMs, long now) {
        if (itemKey == null || ability == null || cooldownMs <= 0L) return;
        synchronized (TIMERS) {
            TIMERS.put(itemKey + '\u0000' + ability, new Timer(itemKey, ability, now + cooldownMs));
        }
    }

    /** Die Zeilen für ein Item: je Fähigkeit mit laufender Zeit eine, mit dem Rest zu {@code now}. Abgelaufene Zähler gehen dabei weg */
    public static List<Line> linesFor(String itemKey, long now) {
        if (itemKey == null) return List.of();
        synchronized (TIMERS) {
            if (TIMERS.isEmpty()) return List.of();
            TIMERS.values().removeIf(t -> t.endMs() <= now);
            List<Line> out = null;
            for (Timer t : TIMERS.values()) {
                if (!t.itemKey().equals(itemKey)) continue;
                long rest = t.endMs() - now;
                if (out == null) out = new ArrayList<>(2);
                out.add(new Line(format(rest), rest < RED_BELOW_MS));
            }
            return out == null ? List.of() : out;
        }
    }

    /** Läuft überhaupt ein Zähler? Der billige Blick, bevor die Leiste angesehen wird */
    public static boolean anyRunning() {
        synchronized (TIMERS) {
            return !TIMERS.isEmpty();
        }
    }

    public static void clear() {
        synchronized (TIMERS) {
            if (TIMERS.isEmpty() && lastAbility.isEmpty() && shown.isEmpty()) return;
            TIMERS.clear();
            lastAbility = "";
            shown = List.of();
        }
    }

    // ------------------------------------------------------------------ Lesen und Schreiben

    /** Der Name der Fähigkeit aus der Aktionsleiste ohne Farbcodes, oder null wenn dort keine mit Mana genutzt wurde */
    static String abilityFromActionBar(String plain) {
        if (plain == null || plain.indexOf("Mana (") < 0) return null;
        Matcher m = ABILITY_USE.matcher(plain);
        if (!m.find()) return null;
        String name = m.group(1).trim();
        return name.isEmpty() ? null : name;
    }

    /** Die Fähigkeiten einer Beschreibung (Zeilen ohne Farbcodes), je mit Abklingzeit; eine ohne "Cooldown:" fehlt */
    static List<Ability> abilitiesOf(List<String> lore) {
        List<Ability> out = new ArrayList<>(2);
        String current = null;
        for (String line : lore) {
            if (line == null) continue;
            String text = line.trim();
            Matcher a = ABILITY_LINE.matcher(text);
            if (a.matches()) {
                current = a.group(1).trim();
                continue;
            }
            Matcher c = COOLDOWN_LINE.matcher(text);
            if (c.matches() && current != null) {
                long ms = parseDuration(c.group(1));
                if (ms > 0L) out.add(new Ability(current, ms));
                current = null;
            }
        }
        return out;
    }

    /** Die Abklingzeit der Fähigkeit mit diesem Namen in der Beschreibung, oder 0, wenn das Item sie nicht hat */
    static long cooldownOf(List<String> lore, String ability) {
        if (lore.isEmpty()) return 0L;
        for (Ability a : abilitiesOf(lore)) {
            if (a.name().equalsIgnoreCase(ability)) return a.cooldownMs();
        }
        return 0L;
    }

    /** "10s", "1m 30s", "1.5s", "2h": die Summe in Millisekunden, oder -1 wenn keine Zeit darin steht */
    static long parseDuration(String text) {
        if (text == null) return -1L;
        Matcher m = DURATION_PART.matcher(text);
        double ms = 0;
        boolean any = false;
        while (m.find()) {
            double value = Double.parseDouble(m.group(1));
            ms += switch (m.group(2)) {
                case "h" -> value * 3_600_000.0;
                case "m" -> value * 60_000.0;
                default -> value * 1_000.0;
            };
            any = true;
        }
        return any ? Math.round(ms) : -1L;
    }

    /**
     * Die Zahl für die Restzeit: ab zwei Sekunden ganze Sekunden (aufgerundet: 2,4 s stehen als "3"), darunter mit einer Stelle nach dem
     * Punkt, ebenfalls aufgerundet ("1.3" heißt: höchstens 1,3 s). Eine Zeit bis null steht als "0.1", nie als "0.0".
     */
    static String format(long restMs) {
        if (restMs >= DECIMAL_BELOW_MS) return Long.toString((restMs + 999L) / 1000L);
        long tenths = Math.max(1L, (restMs + 99L) / 100L);
        return String.format(Locale.ROOT, "%d.%d", tenths / 10L, tenths % 10L);
    }

    /** Woran ein Item erkannt wird: seine eigene Nummer (zwei gleiche Stäbe sind zwei Items), sonst die Kennung, sonst der Name */
    public static String itemKey(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        String uuid = SkyBlockItems.uuidOf(stack.get(DataComponents.CUSTOM_DATA));
        if (uuid != null && !uuid.isEmpty()) return "u:" + uuid;
        String id = SkyBlockItems.idOf(stack);
        if (id != null) return "i:" + id;
        return "n:" + TextCodes.strip(stack.getHoverName().getString());
    }
}
