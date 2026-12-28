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
 * The cooldown of an ability on its hotbar slot, as a number counting down (Misc > Hotbar cooldowns).
 *
 * The idea is SkyHanni's ("Item Ability Cooldown", LGPL-2.1): the item's slot shows how long it will be until the ability works again.
 * There the cast comes from a table of sounds and fixed times per item. Here it is solved differently, without a table: whoever uses an ability that costs
 * mana sees "-90 Mana (Cells Alignment)" in the action bar - that is the name of the ability. The time is in the item's
 * description ("Ability: Cells Alignment  RIGHT CLICK" ... "Cooldown: 10s"). The two together are enough for every item, new ones included, and for two
 * abilities of one item (Gyrokinetic Wand: left and right), without anyone maintaining a list.
 *
 * An ability without a mana cost (Shadow Fury) never appears in the action bar, and not every one with mana does. So every counter also starts with the click the description names
 * ("RIGHT CLICK", "SNEAK LEFT CLICK") while the item is held and no counter of it is running. The game does not say whether the ability
 * really fired (no target nearby), so this start is a guess; "This ability is on cooldown for 3s." in chat sets a missing counter right.
 *
 * Limits: the time is that of the description (a reduction from the Mage class in the dungeon or from equipment is not stated there and
 * is not factored in); only items in the hotbar get a number.
 *
 * The number: from two seconds on whole seconds (rounded up), below that with one decimal place ("1.3").
 */
public final class HotbarCooldown {

    /** Below this remaining time the number is shown with one decimal place (the user's request: "under 2 sec") */
    static final long DECIMAL_BELOW_MS = 2_000L;
    /** Below this remaining time the number turns red (as in SkyHanni) */
    static final long RED_BELOW_MS = 600L;

    /** The action bar without color codes: "... -24 Mana (Instant Transmission) ..." - the name of the ability is in parentheses */
    private static final Pattern ABILITY_USE = Pattern.compile("-[\\d,]+ Mana \\((.+?)\\)");
    /** "Ability: Cells Alignment  RIGHT CLICK" - the name without the click indication after it (also "Item Ability:" in older descriptions) */
    private static final Pattern ABILITY_LINE = Pattern.compile(
            "^(?:Item )?Ability: (.+?)(?:\\s+((?:SNEAK|RIGHT|LEFT|CLICK)(?:\\s+(?:SNEAK|RIGHT|LEFT|CLICK))*))?\\s*$");
    /** "This ability is on cooldown for 3s." - what the game answers to a click that came too early */
    private static final Pattern ON_COOLDOWN = Pattern.compile("^This ability is on cooldown for (\\d+(?:\\.\\d+)?)s\\.?$");
    private static final Pattern COOLDOWN_LINE = Pattern.compile("^Cooldown: (.+)$");
    private static final Pattern DURATION_PART = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*([hms])");

    /** An ability of an item as the description names it: name and cooldown (milliseconds, greater than zero) */
    public record Ability(String name, long cooldownMs) {
    }

    /** An ability with everything the description says about using it: whether it costs mana and which click casts it */
    public record Use(String name, long cooldownMs, boolean mana, boolean right, boolean left, boolean sneak) {
    }

    /** A line of the display: the text and whether it is red */
    public record Line(String text, boolean red) {
    }

    private record Timer(String itemKey, String ability, long endMs) {
    }

    /** A finished line for the frame: text, red or not, and its width - computed in the tick, the frame only reads it */
    public record Row(String text, boolean red, int width) {
    }

    /** The lines of a hotbar slot (0 to 8) */
    public record Shown(int slot, List<Row> rows) {
    }

    /** One counter per item and ability, in the order in which they started */
    private static final Map<String, Timer> TIMERS = new LinkedHashMap<>();
    /** The ability from the last action bar: the same line stays for several seconds and should only count once */
    private static String lastAbility = "";
    /** What the frame shows: rebuilt in the tick (every 50 ms is enough for tenths), only read by the frame */
    private static volatile List<Shown> shown = List.of();

    private HotbarCooldown() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(HotbarCooldown::tick);
    }

    /** The state for the frame: empty while no counter is running */
    public static List<Shown> shown() {
        return shown;
    }

    private static void tick(Minecraft client) {
        if (client.player == null || !FeatureGate.hotbarCooldown()) {
            // Off or not in the game: nothing remains that would later look fresh
            clear();
            return;
        }
        clicks(client);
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

    /** The action bar (without color codes): if an ability was used with mana, its counter starts. Only runs with the feature on, in SkyBlock */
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

    /**
     * The held item's counter starts with the click, as long as none of it is running. Also for abilities with mana: the action bar does not report every one (the
     * Ragnarock counts its cast there instead), and where it does, its line sets the counter again
     */
    private static void clicks(Minecraft client) {
        if (client.gui.screen() != null || !GameState.Server.isSkyblock()) return;
        boolean right = client.options.keyUse.isDown();
        boolean left = client.options.keyAttack.isDown();
        if (!right && !left) return;
        ItemStack held = client.player.getInventory().getItem(client.player.getInventory().getSelectedSlot());
        if (held.isEmpty()) return;
        List<Use> cast = clicked(SkyBlockItems.loreOf(held), right, left, client.player.isShiftKeyDown());
        if (cast.isEmpty()) return;
        String key = itemKey(held);
        long now = System.currentTimeMillis();
        for (Use use : cast) {
            if (!running(key, use.name(), now)) startTimer(key, use.name(), use.cooldownMs(), now);
        }
    }

    /** Chat without color codes: "This ability is on cooldown for 3s." gives the held item its counter if it has one ability and none is running */
    public static void onChatMessage(String plain) {
        if (plain == null || !plain.startsWith("This ability is on cooldown") || !FeatureGate.hotbarCooldown()) return;
        long rest = cooldownFromChat(plain);
        Minecraft client = Minecraft.getInstance();
        if (rest <= 0L || client.player == null) return;
        ItemStack held = client.player.getInventory().getItem(client.player.getInventory().getSelectedSlot());
        if (held.isEmpty()) return;
        List<Ability> abilities = abilitiesOf(SkyBlockItems.loreOf(held));
        if (abilities.size() != 1) return;   // with two abilities the line does not say which one
        String key = itemKey(held);
        long now = System.currentTimeMillis();
        if (!running(key, abilities.get(0).name(), now)) startTimer(key, abilities.get(0).name(), rest, now);
    }

    /** Which item in the hotbar has the ability? The held one first, otherwise the first - and the counter starts with its time */
    private static void start(Inventory inventory, String ability, long now) {
        int selected = inventory.getSelectedSlot();
        int slot = -1;
        long cooldown = 0L;
        for (int i = 0; i < 9; i++) {
            int index = (selected + i) % 9;   // starting from the held slot: the held item wins over a second one of the same kind
            ItemStack stack = inventory.getItem(index);
            if (stack.isEmpty()) continue;
            long ms = cooldownOf(SkyBlockItems.loreOf(stack), ability);
            if (ms > 0L) {
                slot = index;
                cooldown = ms;
                break;
            }
        }
        if (slot < 0) return;   // not an ability of a hotbar item (armor, pet, spell ...)
        startTimer(itemKey(inventory.getItem(slot)), ability, cooldown, now);
    }

    // ------------------------------------------------------------------ counters (without game classes, so that they can be tested)

    static void startTimer(String itemKey, String ability, long cooldownMs, long now) {
        if (itemKey == null || ability == null || cooldownMs <= 0L) return;
        synchronized (TIMERS) {
            TIMERS.put(itemKey + '\u0000' + ability, new Timer(itemKey, ability, now + cooldownMs));
        }
    }

    /** The lines for an item: one per ability with a running time, with the remainder at {@code now}. Expired counters are removed in the process */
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

    /** Is this ability of this item still counting at {@code now}? */
    static boolean running(String itemKey, String ability, long now) {
        if (itemKey == null || ability == null) return false;
        synchronized (TIMERS) {
            Timer t = TIMERS.get(itemKey + '\u0000' + ability);
            return t != null && t.endMs() > now;
        }
    }

    /** Is any counter running at all? The cheap look before the hotbar is examined */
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

    // ------------------------------------------------------------------ reading and writing

    /** The name of the ability from the action bar without color codes, or null if none was used with mana there */
    static String abilityFromActionBar(String plain) {
        if (plain == null || plain.indexOf("Mana (") < 0) return null;
        Matcher m = ABILITY_USE.matcher(plain);
        if (!m.find()) return null;
        String name = m.group(1).trim();
        return name.isEmpty() ? null : name;
    }

    /** The abilities of a description (lines without color codes), each with cooldown; one without "Cooldown:" is missing */
    static List<Ability> abilitiesOf(List<String> lore) {
        List<Ability> out = new ArrayList<>(2);
        for (Use use : usesOf(lore)) out.add(new Ability(use.name(), use.cooldownMs()));
        return out;
    }

    /** The abilities of a description with their click and whether a "Mana Cost:" line stands between name and cooldown */
    static List<Use> usesOf(List<String> lore) {
        List<Use> out = new ArrayList<>(2);
        String current = null;
        String click = "";
        boolean mana = false;
        for (String line : lore) {
            if (line == null) continue;
            String text = line.trim();
            Matcher a = ABILITY_LINE.matcher(text);
            if (a.matches()) {
                current = a.group(1).trim();
                click = a.group(2) == null ? "" : a.group(2);
                mana = false;
                continue;
            }
            if (current == null) continue;
            if (text.startsWith("Mana Cost:")) {
                mana = true;
                continue;
            }
            Matcher c = COOLDOWN_LINE.matcher(text);
            if (c.matches()) {
                long ms = parseDuration(c.group(1));
                if (ms > 0L) out.add(new Use(current, ms, mana, click.contains("RIGHT"), click.contains("LEFT"), click.contains("SNEAK")));
                current = null;
            }
        }
        return out;
    }

    /**
     * The abilities that these buttons cast. A sneak ability needs sneaking; while sneaking, the plain ability of the same
     * button stays out if the item has a sneak one for it.
     */
    static List<Use> clicked(List<String> lore, boolean right, boolean left, boolean sneaking) {
        if (lore.isEmpty() || (!right && !left)) return List.of();
        List<Use> all = usesOf(lore);
        List<Use> out = new ArrayList<>(1);
        for (Use use : all) {
            if (!((right && use.right()) || (left && use.left()))) continue;
            if (use.sneak() && !sneaking) continue;
            if (!use.sneak() && sneaking && hasSneakTwin(all, use)) continue;
            out.add(use);
        }
        return out;
    }

    private static boolean hasSneakTwin(List<Use> all, Use plain) {
        for (Use other : all) {
            if (other.sneak() && ((plain.right() && other.right()) || (plain.left() && other.left()))) return true;
        }
        return false;
    }

    /** "This ability is on cooldown for 3s." -> 3000, anything else -> -1 */
    static long cooldownFromChat(String plain) {
        if (plain == null) return -1L;
        Matcher m = ON_COOLDOWN.matcher(plain.trim());
        return m.matches() ? Math.round(Double.parseDouble(m.group(1)) * 1000.0) : -1L;
    }

    /** The cooldown of the ability with this name in the description, or 0 if the item does not have it */
    static long cooldownOf(List<String> lore, String ability) {
        if (lore.isEmpty()) return 0L;
        for (Ability a : abilitiesOf(lore)) {
            if (a.name().equalsIgnoreCase(ability)) return a.cooldownMs();
        }
        return 0L;
    }

    /** "10s", "1m 30s", "1.5s", "2h": the sum in milliseconds, or -1 if there is no time in it */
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
     * The number for the remaining time: from two seconds on whole seconds (rounded up: 2.4 s shows as "3"), below that with one decimal
     * place, also rounded up ("1.3" means: at most 1.3 s). A time down to zero shows as "0.1", never as "0.0".
     */
    static String format(long restMs) {
        if (restMs >= DECIMAL_BELOW_MS) return Long.toString((restMs + 999L) / 1000L);
        long tenths = Math.max(1L, (restMs + 99L) / 100L);
        return String.format(Locale.ROOT, "%d.%d", tenths / 10L, tenths % 10L);
    }

    /** How an item is recognized: its own number (two identical staffs are two items), otherwise the ID, otherwise the name */
    public static String itemKey(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        String uuid = SkyBlockItems.uuidOf(stack.get(DataComponents.CUSTOM_DATA));
        if (uuid != null && !uuid.isEmpty()) return "u:" + uuid;
        String id = SkyBlockItems.idOf(stack);
        if (id != null) return "i:" + id;
        return "n:" + TextCodes.strip(stack.getHoverName().getString());
    }
}
