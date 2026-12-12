package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.util.TextCodes;
import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.SkillProgressCategory;
import com.shokiteufel.shokimod.data.ModConfig.SkillProgressCategory.SkillInfo;
import com.shokiteufel.shokimod.scanner.TabListScanner;
import com.shokiteufel.shokimod.util.SkillLevels;
import com.shokiteufel.shokimod.util.SkillLevels.Skill;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Level and progress of the skill that is currently gaining experience - including overflow beyond the cap.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, "Skill Progress", {@code SkillApi}, {@code SkillProgress}, {@code SkillTooltip}). The rule comes from there:
 * <ul>
 * <li>On every gain the action bar writes "+3.5 Mining (12,345/40,000)" - current amount and cost of the next level - or
 * "+1.1 Mining (48.39%)". The level follows from the cost of the next level (the table of costs is unambiguous), and for the percentage form
 * the level comes from the widget of the tab list ("Farming 35: 12.4%").</li>
 * <li>For a maxed skill the target is 0 and the current amount is the experience above the cap; the total experience then additionally includes the experience up to the cap.</li>
 * <li>The skills menu ("Your Skills") supplies the current state before the first experience arrives.</li>
 * <li>Overflow: levels above the cap keep counting ({@link SkillLevels}).</li>
 * </ul>
 * The implementation is our own work: Java, the display in two boxes of the HUD editor, the numbers saved in the mod setting, our own
 * wording and our own tests. Not adopted are the line with all skills, the time until the next level, the goal level and the
 * experience from gifts (Jerry-Box, Lily-Splosion).
 */
public final class SkillProgress {

    /** Two or more spaces separate the parts of the action bar (health, mana, experience ...) */
    private static final Pattern PART_SPLIT = Pattern.compile("\\s{2,}");
    private static final Pattern PERCENT = Pattern.compile(
            "^\\+(?<gained>[\\d.,]+) (?<skill>.+?) \\((?<progress>[\\d.,]+)%\\)$");
    private static final Pattern FRACTION = Pattern.compile(
            "^\\+(?<gained>[\\d.,]+) (?<skill>.+?) \\((?<current>[\\d.,]+)/(?<needed>[\\d,.]+[kKmMbB]?)\\)$");
    private static final Pattern TAB_PERCENT = Pattern.compile(
            "^(?<type>\\w+)(?: (?<level>\\d+))?: (?<progress>[0-9.]+)%$");
    private static final Pattern TAB_MAX = Pattern.compile("^(?<type>\\w+) (?<level>\\d+): MAX$");
    private static final Pattern TAB_FRACTION = Pattern.compile(
            "^(?<type>\\w+)(?: (?<level>\\d+))?: (?<current>[0-9,.]+)/(?<needed>[\\d,.]+[kKmMbB]?)$");
    private static final Pattern MENU_FRACTION = Pattern.compile("^[\\d,.]+/[\\d,.]+[kKmMbB]?$");
    private static final Pattern MENU_NUMBER = Pattern.compile("^[\\d,.]+$");

    private static final String MAX_REACHED = "Max Skill level reached!";
    private static final String SKILLS_MENU = "Your Skills";
    /** This long the field stays after a gain */
    public static final long SHOW_MILLIS = 3_000L;
    /** The cost of the next level beyond the table, if the tab list says nothing else (SkyHanni: 7,6 million) */
    private static final long FALLBACK_NEXT_COST = 7_600_000L;
    private static final long SAVE_EVERY_MILLIS = 60_000L;
    private static final int MENU_WAIT_TICKS = 20;
    private static final int MAX_STACK_COUNT = 99_999;

    /** What a gain that was read has changed */
    record Update(Skill skill, SkillInfo info, int oldOverflowLevel, boolean overflowLevelUp) {
    }

    private static Skill active = null;
    private static long lastUpdateAt = 0L;
    private static boolean dirty = false;
    private static long savedAt = 0L;
    private static String menuTitle = null;
    private static int menuTicks = 0;
    /** Counts every change, so that the box rebuilds exactly then */
    private static int version = 0;
    /** Counts with every tick - the bar in rainbow colours is rebuilt according to it */
    private static long tickClock = 0L;

    private SkillProgress() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(SkillProgress::tick);
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> adjustTooltip(stack, lines));
    }

    private static SkillProgressCategory cfg() {
        return ModConfig.INSTANCE.skillProgress;
    }

    // ------------------------------------------------------------------ State

    /** The skill that last gained experience - from this session or, as long as none came, from the setting */
    public static Skill activeSkill() {
        if (active == null) active = Skill.byName(cfg().lastSkill);
        return active;
    }

    public static long lastUpdateAt() {
        return lastUpdateAt;
    }

    public static int version() {
        return version;
    }

    /** The clock of the last tick */
    public static long tickTime() {
        return tickClock;
    }

    /** The read state of a skill, or null if nothing has been read yet */
    public static SkillInfo infoOf(Skill skill) {
        if (skill == null) return null;
        SkillInfo info = cfg().skills.get(key(skill));
        return info == null || (info.level == 0 && info.currentXpMax == 0L && info.totalXp == 0L) ? null : info;
    }

    private static String key(Skill skill) {
        return skill.displayName().toLowerCase(Locale.ROOT);
    }

    /** For the trial: forget everything */
    static void resetForTest() {
        active = null;
        lastUpdateAt = 0L;
        dirty = false;
        savedAt = 0L;
        version = 0;
        menuTitle = null;
        menuTicks = 0;
    }

    // ------------------------------------------------------------------ Reading the action bar

    /**
     * An action bar has arrived (the text without colour codes). With Skill progress switched off it is not even read.
     *
     * @return whether the bar carried a gain that went into the box - only then is the number shown there and may "Hide in action bar" take it out of the bar
     */
    public static boolean onActionBar(String plain) {
        if (plain == null || plain.indexOf('+') < 0) return false;
        Update update = apply(plain, TabListScanner.lastLines(), cfg().skills);
        if (update == null) return false;
        long now = System.currentTimeMillis();
        active = update.skill();
        cfg().lastSkill = update.skill().displayName();
        lastUpdateAt = now;
        version++;
        dirty = true;
        if (update.overflowLevelUp() && cfg().overflow.inChat) announceLevelUp(update.skill(), update.oldOverflowLevel(), update.info().overflowLevel);
        return true;
    }

    // ------------------------------------------------------------------ Hide in action bar

    /** Is this part of the action bar (without colour codes, without surrounding spaces) the gain of a known skill: "+881.8 Fishing (99.61%)" or "(1,234/0)"? */
    static boolean isGainSegment(String part) {
        if (part == null) return false;
        Matcher fraction = FRACTION.matcher(part);
        if (fraction.matches()) return Skill.byName(fraction.group("skill")) != null;
        Matcher percent = PERCENT.matcher(part);
        return percent.matches() && Skill.byName(percent.group("skill")) != null;
    }

    private static boolean isCodeLetter(char c) {
        return "0123456789abcdefklmnorABCDEFKLMNOR".indexOf(c) >= 0;
    }

    /**
     * Cuts the skill's gain out of the text of an action bar - "Hide in action bar". The bar is text WITH colour codes ({@code §3+881.8 Fishing (99.61%)});
     * the gain is recognised in the plain text (two or more spaces separate the parts, as when reading in {@link #apply}), it is removed along with its colour codes and the
     * spaces before it, and the rest is trimmed. Everything else (health, mana, Defense ...) stays with its codes. If there is no gain in it, the same text
     * (the same string) is returned.
     *
     * The idea is SkyHanni's ({@code SkillProgress.onActionBar}: remove the piece with the spaces before it, then trim); there the search uses a pattern with
     * colour codes between the characters, here it uses the mapping from plain text position to position in the text with codes.
     */
    public static String stripSkillGain(String legacyText) {
        if (legacyText == null || legacyText.indexOf('+') < 0) return legacyText;
        int length = legacyText.length();
        // The plain text and, for each of its characters, the position in the text with codes
        StringBuilder plain = new StringBuilder(length);
        int[] at = new int[length + 1];
        for (int i = 0; i < length; i++) {
            char c = legacyText.charAt(i);
            if (c == '§' && i + 1 < length && isCodeLetter(legacyText.charAt(i + 1))) {
                i++;
                continue;
            }
            at[plain.length()] = i;
            plain.append(c);
        }
        at[plain.length()] = length;
        String clear = plain.toString();

        // The parts with their position in the plain text (without surrounding spaces)
        List<int[]> gains = new ArrayList<>();
        Matcher separator = PART_SPLIT.matcher(clear);
        int from = 0;
        while (true) {
            boolean found = separator.find();
            int to = found ? separator.start() : clear.length();
            int a = from;
            int b = to;
            while (a < b && Character.isWhitespace(clear.charAt(a))) a++;
            while (b > a && Character.isWhitespace(clear.charAt(b - 1))) b--;
            if (a < b && isGainSegment(clear.substring(a, b))) gains.add(new int[] {a, b});
            if (!found) break;
            from = separator.end();
        }
        if (gains.isEmpty()) return legacyText;

        StringBuilder out = new StringBuilder(legacyText);
        // From back to front, so that the positions at the front stay correct
        for (int g = gains.size() - 1; g >= 0; g--) {
            int[] part = gains.get(g);
            int start = at[part[0]];
            int end = at[part[1] - 1] + 1;
            // The codes immediately before the piece belong to it, then the spaces before those
            while (start >= 2 && legacyText.charAt(start - 2) == '§' && isCodeLetter(legacyText.charAt(start - 1))) start -= 2;
            while (start > 0 && Character.isWhitespace(legacyText.charAt(start - 1))) start--;
            out.delete(start, end);
        }
        // If the gain was at the front, the spaces after it stay - they lie after the codes that did not belong to it
        String rest = out.toString().replaceFirst("^((?:§[0-9a-fk-orA-FK-OR])*)\\s+", "$1");
        return rest.trim();
    }

    /**
     * Reads an action bar and changes the state of the affected skill in {@code store}. Null if there is nothing suitable in it.
     *
     * @param tabLines the tab list without colour codes - needed for the percentage form, which does not state the level
     */
    static Update apply(String plain, List<String> tabLines, Map<String, SkillInfo> store) {
        for (String part : PART_SPLIT.split(plain.trim())) {
            Matcher fraction = FRACTION.matcher(part);
            if (fraction.matches()) {
                Skill skill = Skill.byName(fraction.group("skill"));
                if (skill == null) continue;
                return fromFraction(skill, store, fraction.group("gained"), fraction.group("current"), fraction.group("needed"));
            }
            Matcher percent = PERCENT.matcher(part);
            if (percent.matches()) {
                Skill skill = Skill.byName(percent.group("skill"));
                if (skill == null) continue;
                Update update = fromPercent(skill, store, percent.group("gained"), percent.group("progress"), tabLines);
                if (update != null) return update;
            }
        }
        return null;
    }

    private static SkillInfo infoIn(Map<String, SkillInfo> store, Skill skill) {
        return store.computeIfAbsent(skill.displayName().toLowerCase(Locale.ROOT), k -> new SkillInfo());
    }

    /** "(12,345/40,000)": current amount and cost of the next level - from that the level, then the total experience */
    private static Update fromFraction(Skill skill, Map<String, SkillInfo> store, String gained, String currentText, String neededText) {
        Long current = SkillLevels.parseAmount(currentText);
        Long needed = SkillLevels.parseAmount(neededText);
        if (current == null || needed == null) return null;
        SkillInfo info = infoIn(store, skill);
        // For a maxed skill the target is 0 - then there is no "next level" to subtract
        int minus = needed == 0L ? 0 : 1;
        int costLevel = SkillLevels.levelWithCost(needed);
        if (costLevel < 0) costLevel = skill.maxLevel();
        int level = costLevel - minus;
        long total = SkillLevels.xpRequiredForLevel(level) + current;
        SkillLevels.Level calc = SkillLevels.calculate(total, skill.maxLevel());

        int oldOverflow = info.overflowLevel;
        boolean up = info.overflowLevel > skill.maxLevel() && calc.level() == info.overflowLevel + 1;
        info.overflowCurrentXp = calc.xpCurrent();
        info.overflowCurrentXpMax = calc.xpForNext();
        info.overflowTotalXp = calc.overflowXp();
        info.overflowLevel = calc.level();
        info.currentXp = current;
        info.currentXpMax = needed;
        info.totalXp = total;
        info.level = level;
        info.lastGain = gained;
        return new Update(skill, info, oldOverflow, up);
    }

    /** "(48.39%)": the level is in the widget of the tab list, the progress in percent of the next level */
    private static Update fromPercent(Skill skill, Map<String, SkillInfo> store, String gained, String progressText, List<String> tabLines) {
        double percent;
        try {
            percent = Double.parseDouble(progressText.replace(",", ""));
        } catch (NumberFormatException e) {
            return null;
        }
        Integer tabLevel = null;
        boolean percentFound = false;
        long current = 0L;
        long needed = 0L;
        for (String line : tabLines) {
            Matcher tp = TAB_PERCENT.matcher(line);
            if (tp.matches() && tp.group("type").equals(skill.displayName())) {
                tabLevel = tp.group("level") == null ? null : Integer.valueOf(tp.group("level"));
                percentFound = true;
                break;
            }
            // "Farming 60: MAX": the percentage form says nothing reliable beyond the cap - the fraction form ("(.../0)") does
            Matcher tm = TAB_MAX.matcher(line);
            if (tm.matches() && tm.group("type").equals(skill.displayName())) return null;
            Matcher tf = TAB_FRACTION.matcher(line);
            if (tf.matches() && tf.group("type").equals(skill.displayName())) {
                tabLevel = tf.group("level") == null ? null : Integer.valueOf(tf.group("level"));
                Long c = SkillLevels.parseAmount(tf.group("current"));
                Long n = SkillLevels.parseAmount(tf.group("needed"));
                if (c != null) current = c;
                if (n != null) needed = n;
                break;
            }
        }
        if (tabLevel == null) return null;
        int level = tabLevel;
        SkillInfo info = infoIn(store, skill);
        long levelXp = SkillLevels.xpRequiredForLevel(level);
        long xpNow;
        long xpMax;
        long total;
        if (percentFound) {
            long nextCost = SkillLevels.costOfLevelUncapped(level + 1);
            if (nextCost == 0L) nextCost = FALLBACK_NEXT_COST;
            xpMax = nextCost;
            xpNow = Math.round(nextCost * percent / 100.0);
            total = levelXp + xpNow;
        } else {
            xpNow = current;
            xpMax = needed;
            total = levelXp + current;
        }
        return finish(skill, info, level, xpNow, xpMax, total, gained);
    }

    /** Set the fields and compute the overflow; {@code total} is the entire experience, not that above the cap */
    private static Update finish(Skill skill, SkillInfo info, int level, long xpNow, long xpMax, long total, String gained) {
        SkillLevels.Level calc = SkillLevels.calculate(total, skill.maxLevel());
        int oldOverflow = info.overflowLevel;
        boolean up = info.overflowLevel > skill.maxLevel() && calc.level() == info.overflowLevel + 1;
        info.totalXp = total;
        info.currentXp = xpNow;
        info.currentXpMax = xpMax;
        info.level = level;
        info.overflowTotalXp = calc.overflowXp();
        info.overflowCurrentXp = calc.xpCurrent();
        info.overflowCurrentXpMax = calc.xpForNext();
        info.overflowLevel = calc.level();
        info.lastGain = gained;
        return new Update(skill, info, oldOverflow, up);
    }

    // ------------------------------------------------------------------ the skills menu

    /** An item of the menu: its name and the lines below it, both without colour codes */
    record MenuItem(String name, List<String> lore) {
    }

    /**
     * Reads an item of the "Your Skills" menu: name "Mining XIV" (skill and level as a Roman numeral) and the lines
     * "Progress to Level XV: 48.4%" and below that "12,345/40,000" - or, for a maxed skill, "Max Skill level reached!" and below that
     * the total experience. Null if it is not an entry of a skill.
     */
    static Skill readMenuItem(MenuItem item, Map<String, SkillInfo> store) {
        List<String> lore = item.lore();
        boolean clickable = false;
        for (String line : lore) {
            if (line.contains("Click to view!") || line.contains("Not unlocked!")) {
                clickable = true;
                break;
            }
        }
        if (!clickable) return null;
        String[] words = item.name().trim().split(" ");
        Skill skill = Skill.byName(words[0]);
        if (skill == null) return null;
        int level = words.length > 1 ? SkillLevels.romanToDecimal(words[words.length - 1]) : 0;
        SkillInfo info = infoIn(store, skill);
        for (int i = 0; i < lore.size(); i++) {
            String line = lore.get(i).trim();
            String previous = i > 0 ? lore.get(i - 1).trim() : "";
            if (previous.equals(MAX_REACHED) && MENU_NUMBER.matcher(line).matches()) {
                Long totalXp = SkillLevels.parseAmount(line);
                if (totalXp == null) continue;
                menuMax(skill, info, level, totalXp);
                return skill;
            }
            if (MENU_FRACTION.matcher(line).matches()) {
                String[] parts = line.split("/");
                Long current = SkillLevels.parseAmount(parts[0]);
                Long needed = SkillLevels.parseAmount(parts[1]);
                if (current == null || needed == null) continue;
                menuNotMax(skill, info, level, current, needed);
                return skill;
            }
        }
        return null;
    }

    /** A maxed skill: the number in the menu is the total experience */
    private static void menuMax(Skill skill, SkillInfo info, int level, long totalXp) {
        long atCap = SkillLevels.xpRequiredForLevel(skill.maxLevel());
        SkillLevels.Level calc = SkillLevels.calculate(totalXp, skill.maxLevel());
        info.overflowLevel = calc.level();
        info.overflowCurrentXp = calc.xpCurrent();
        info.overflowCurrentXpMax = calc.xpForNext();
        info.overflowTotalXp = calc.overflowXp();
        info.totalXp = totalXp;
        info.level = level;
        info.currentXp = Math.max(0L, totalXp - atCap);
        info.currentXpMax = 0L;
    }

    private static void menuNotMax(Skill skill, SkillInfo info, int level, long current, long needed) {
        long levelXp = SkillLevels.xpRequiredForLevel(level);
        info.currentXp = current;
        info.level = level;
        info.currentXpMax = needed;
        info.totalXp = levelXp + current;
        info.overflowCurrentXp = current;
        info.overflowLevel = level;
        info.overflowCurrentXpMax = needed;
        info.overflowTotalXp = levelXp + current;
    }

    // ------------------------------------------------------------------ Tick

    private static void tick(Minecraft client) {
        tickClock++;
        if (!FeatureGate.skillProgress()) {
            menuTitle = null;
            return;
        }
        long now = System.currentTimeMillis();
        // What was read is saved at most once per minute (and on exit) - the bar arrives every tick
        if (dirty && now - savedAt >= SAVE_EVERY_MILLIS) {
            dirty = false;
            savedAt = now;
            ModConfig.INSTANCE.saveNow();
        }
        if (client.player == null || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            menuTitle = null;
            return;
        }
        String title = TextCodes.strip(screen.getTitle().getString()).trim();
        if (!title.equals(SKILLS_MENU) || !GameState.Server.isSkyblock()) {
            menuTitle = null;
            return;
        }
        if (!title.equals(menuTitle)) {
            menuTitle = title;
            menuTicks = 0;
        }
        // Read once one second after opening: the server delivers the slots shortly after the window
        if (menuTicks >= 0 && ++menuTicks >= MENU_WAIT_TICKS) {
            menuTicks = -1;
            readMenu(client, screen);
        }
        if (menuTicks < 0 && cfg().overflow.inSkillMenuStackSize) applyStackSizes(client, screen);
    }

    private static void readMenu(Minecraft client, AbstractContainerScreen<?> screen) {
        int read = 0;
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container == client.player.getInventory()) continue;
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            MenuItem item = new MenuItem(TextCodes.strip(stack.getHoverName().getString()).trim(), SkyBlockItems.loreOf(stack));
            if (readMenuItem(item, cfg().skills) != null) read++;
        }
        if (read > 0) {
            version++;
            dirty = true;
            ShokiMod.LOGGER.info("[SkillProgress] read {} skill(s) from the skills menu", read);
        }
    }

    /** The number on the item is the level (with overflow): otherwise it is 1 in the menu */
    private static void applyStackSizes(Minecraft client, AbstractContainerScreen<?> screen) {
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container == client.player.getInventory()) continue;
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            String[] words = TextCodes.strip(stack.getHoverName().getString()).trim().split(" ");
            Skill skill = Skill.byName(words[0]);
            if (skill == null) continue;
            SkillInfo info = infoOf(skill);
            if (info == null || info.overflowLevel <= 0) continue;
            int count = Math.max(1, Math.min(MAX_STACK_COUNT, info.overflowLevel));
            if (stack.getCount() != count) stack.setCount(count);
        }
    }

    // ------------------------------------------------------------------ Tooltips in the menu

    private static void adjustTooltip(ItemStack stack, List<Component> lines) {
        if (!FeatureGate.skillProgress() || !cfg().overflow.inSkillMenuTooltip) return;
        Minecraft client = Minecraft.getInstance();
        if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)
                || !TextCodes.strip(screen.getTitle().getString()).trim().equals(SKILLS_MENU)) {
            return;
        }
        String[] words = TextCodes.strip(stack.getHoverName().getString()).trim().split(" ");
        Skill skill = Skill.byName(words[0]);
        if (skill == null) return;
        SkillInfo info = infoOf(skill);
        if (info == null) return;
        boolean roman = words.length > 1 && SkillLevels.romanToDecimal(words[words.length - 1]) > 0
                && !words[words.length - 1].chars().allMatch(Character::isDigit);
        List<String> plain = new ArrayList<>(lines.size());
        for (Component line : lines) plain.add(TextCodes.strip(line.getString()));
        List<Component> out = overflowTooltip(plain, lines, skill, info, roman);
        if (out != null) {
            lines.clear();
            lines.addAll(out);
        }
    }

    /**
     * The lines of the tooltip with the overflow: "Max Skill level reached!" becomes the progress to the next level, below it is the bar with
     * the numbers and the experience above the cap. Null if the skill is not maxed yet (then the game's tooltip applies).
     */
    static List<Component> overflowTooltip(List<String> plain, List<Component> original, Skill skill, SkillInfo info, boolean roman) {
        int at = -1;
        for (int i = 0; i < plain.size(); i++) {
            if (plain.get(i).contains(MAX_REACHED)) {
                at = i;
                break;
            }
        }
        if (at < 0 || info.overflowCurrentXpMax <= 0L) return null;
        double fraction = (double) info.overflowCurrentXp / info.overflowCurrentXpMax;
        int level = info.overflowLevel;
        String now = roman ? SkillLevels.toRoman(level) : Integer.toString(level);
        String next = roman ? SkillLevels.toRoman(level + 1) : Integer.toString(level + 1);
        List<Component> out = new ArrayList<>(original);
        out.set(at, Component.literal("§7Progress to Level " + next + ": §e" + percentText(fraction)));
        // The bar is in the line below (Hypixel writes it with struck-through spaces)
        for (int i = at + 1; i < plain.size(); i++) {
            if (plain.get(i).startsWith("          ") || plain.get(i).contains("/")) {
                out.set(i, Component.literal(bar(fraction) + " §e" + format(info.overflowCurrentXp) + "§6/§e" + format(info.overflowCurrentXpMax)));
                out.add(i + 1, Component.empty());
                out.add(i + 2, Component.literal("§b§lOVERFLOW XP:"));
                out.add(i + 3, Component.literal("§7▸ " + format(info.overflowTotalXp)));
                break;
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ Text

    /** A bar made of characters for the tooltip: twenty positions, as many of them green as the share */
    static String bar(double fraction) {
        int filled = (int) Math.round(Math.max(0.0, Math.min(1.0, fraction)) * 20);
        return "§2§m" + " ".repeat(filled) + "§f§m" + " ".repeat(20 - filled) + "§r";
    }

    static String percentText(double fraction) {
        return String.format(Locale.US, "%.1f%%", fraction * 100.0);
    }

    static String format(long number) {
        return String.format(Locale.US, "%,d", number);
    }

    /** The share of the bar: full for target 0, otherwise current amount divided by target (with or without overflow depending on the setting) */
    public static double barFraction(SkillInfo info, boolean overflow) {
        long cur = overflow ? info.overflowCurrentXp : info.currentXp;
        long max = overflow ? info.overflowCurrentXpMax : info.currentXpMax;
        if (max == 0L) return 1.0;
        return Math.max(0.0, Math.min(1.0, (double) cur / max));
    }

    /**
     * The text of the box: "[35] +12.4 Mining (12,345/40,000)". The parts result from the settings; {@code name} (with colour) is only shown if
     * "Use skill name" is on, level and progress up to the cap or with overflow depending on "Overflow > Display".
     */
    public static String displayText(Skill skill, SkillInfo info, SkillProgressCategory c) {
        boolean overflow = c.overflow.inDisplay;
        int level = overflow ? info.overflowLevel : info.level;
        long cur = overflow ? info.overflowCurrentXp : info.currentXp;
        long max = overflow ? info.overflowCurrentXpMax : info.currentXpMax;
        StringBuilder sb = new StringBuilder();
        if (c.showLevel) sb.append("§9[§d").append(level).append("§9] ");
        sb.append("§b+").append(info.lastGain).append(' ');
        if (c.useSkillName) sb.append(skill.displayName()).append(' ');
        double percent = max == 0L ? 100.0 : 100.0 * cur / max;
        if (c.usePercentage) {
            sb.append("§7(§6").append(String.format(Locale.US, "%.2f", percent)).append("%§7)");
        } else if (max == 0L) {
            sb.append("§7(§6").append(format(cur)).append("§7)");
        } else {
            sb.append("§7(§6").append(format(cur)).append("§7/§6").append(format(max)).append("§7)");
        }
        if (c.showActionLeft && percent != 100.0) sb.append(" - ").append(actionsLeft(info.lastGain, max, cur));
        return sb.toString();
    }

    /** How many actions of the size of the last gain are still needed until the next level */
    static String actionsLeft(String lastGain, long max, long cur) {
        if (lastGain != null && !lastGain.isEmpty()) {
            try {
                double gain = Double.parseDouble(lastGain.replace(",", ""));
                if (gain > 0.0) {
                    long left = (long) (Math.ceil(max - cur) / gain) + 1;
                    if (left >= 0) return "§6" + format(left) + " Left";
                }
            } catch (NumberFormatException e) {
                // falls through
            }
        }
        return "§6∞ Left";
    }

    // ------------------------------------------------------------------ Message on a new level above the cap

    private static void announceLevelUp(Skill skill, int oldLevel, int newLevel) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;
        client.player.sendSystemMessage(Component.literal("§3§l---------------------------------------------"));
        client.player.sendSystemMessage(Component.literal("  §b§lSKILL LEVEL UP §3" + skill.displayName() + " §8" + oldLevel + "➜§3" + newLevel));
        client.player.sendSystemMessage(Component.literal("§3§l---------------------------------------------"));
        com.shokiteufel.shokimod.util.ModSound.play(client.player, SoundEvents.PLAYER_LEVELUP, 1.0f, 1.0f);
        ShokiMod.LOGGER.info("[SkillProgress] {} overflow level {} -> {}", skill.displayName(), oldLevel, newLevel);
    }
}
