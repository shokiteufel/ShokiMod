package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.util.TextCodes;
import com.shokiteufel.shokimod.util.ShopValue;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chocolate Factory stats (Inventory > Chocolate Factory, since 2.10.17): the pure part - the patterns of the descriptions, reading into a data packet and the lines of the box. Without the game,
 * so that it can be tested; reading the slots and drawing are in {@link ChocolateFactory} and {@code ChocolateFactoryHud}.
 *
 * <p>The model is SkyHanni's "Chocolate Factory Stats" ({@code features/inventory/chocolatefactory/CFStats.kt}, fed by {@code CFDataLoader}, {@code CFTimeTowerManager} and {@code HitmanApi}).
 * The patterns of the lines are SkyHanni's (there with colour codes, here without: {@code SkyBlockItems.loreOf} returns the lines without colour codes), but not tied to fixed slot numbers - every
 * slot of the window that a pattern matches is read. The "time until prestige" calculation is SkyHanni's ({@code CFApi.timeUntilNeed}) without the rabbit Mu (+0.7 for the Time Tower),
 * whose ownership the window does not reveal.
 *
 * <p><b>Not adopted</b> (SkyHanni has it, here it is missing): the time until the best upgrade (needs the table of how much chocolate each rabbit brings), "Full Hitman Slots" and
 * "Hitman Claims" (need the schedule of the eggs), the Chocolate-until-Prestige and Raw-Per-Second lines.
 */
final class ChocolateFactoryStats {

    /** Which window is open? */
    enum Window { NONE, FACTORY, PAUSED, HITMAN }

    /** Which groups of the list are shown (the header lines with the chocolate and the prestige always) */
    record Groups(boolean production, boolean barn, boolean timeTower, boolean leaderboard, boolean hitman) {
        static final Groups ALL = new Groups(true, true, true, true, true);
    }

    /** A Time Tower charge lasts 8 hours (with the rabbit Einstein 7: the window does not reveal it) */
    static final long CHARGE_MILLIS = 8L * 3_600_000L;
    /** A Hitman slot is free again after 20 real minutes (one SkyBlock day) */
    static final long HITMAN_SLOT_MILLIS = 20L * 60_000L;
    /** The highest prestige level (SkyHanni: maxPrestige from the repo's data, default 6) */
    static final int MAX_PRESTIGE = 6;
    /** Without a read value the first threshold applies (SkyHanni: chocolateForPrestige = 150,000,000) */
    static final long FIRST_PRESTIGE_COST = 150_000_000L;

    // ------------------------------------------------------------------ Patterns (without colour codes; case is ignored, only the slot names are strict)

    /** "74.15 per second" in the Chocolate slot; name of the slot "5,272,230 Chocolate" */
    private static final Pattern NAME_CHOCOLATE = Pattern.compile("^([\\d,.]+[kKmMbBtT]?) Chocolate$");
    private static final Pattern PER_SECOND = Pattern.compile("^([\\d,.]+) per second$", Pattern.CASE_INSENSITIVE);
    private static final Pattern ALL_TIME = Pattern.compile("^All-time Chocolate: ([\\d,]+)$", Pattern.CASE_INSENSITIVE);
    /** Name of the prestige slot "Chocolate Factory III" */
    private static final Pattern NAME_PRESTIGE = Pattern.compile("^Chocolate Factory ([IVX]+)$");
    private static final Pattern THIS_PRESTIGE = Pattern.compile("^Chocolate this Prestige: ([\\d,]+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern MAX_CHOCOLATE = Pattern.compile("^Max Chocolate: (.+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern FOR_PRESTIGE = Pattern.compile("^Requires (\\w+) Chocolate this.*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern MULTIPLIER = Pattern.compile("^Total Multiplier: ([\\d.]+)x$", Pattern.CASE_INSENSITIVE);
    private static final Pattern LB_PLACE = Pattern.compile("^You are #([\\d,]+)(?: in all-time)?(?: Chocolate\\.)?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern LB_PERCENT = Pattern.compile("^You are in the top ([\\d.]+)% of players!$", Pattern.CASE_INSENSITIVE);
    private static final Pattern BARN = Pattern.compile("^Your Barn: (\\d+)/(\\d+) Rabbits$", Pattern.CASE_INSENSITIVE);
    /** Name of the Time Tower slot "Time Tower III" (the level of the upgrade) */
    private static final Pattern NAME_TOWER = Pattern.compile("^Time Tower ([IVX]+)$");
    private static final Pattern TOWER_CHARGES = Pattern.compile("^Charges: (\\d+)/(\\d+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern TOWER_EMPTY = Pattern.compile("^What does it do\\? Nobody knows\\.\\.\\.$", Pattern.CASE_INSENSITIVE);
    private static final Pattern TOWER_STATUS = Pattern.compile("^Status: (ACTIVE|INACTIVE)\\s*([\\w ]*)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern TOWER_NEXT = Pattern.compile("^Next Charge: ([\\w ]+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern HITMAN_EGGS = Pattern.compile("^Available eggs: (\\d+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern HITMAN_PURCHASED = Pattern.compile("^Purchased slots: (\\d+)/\\d+$", Pattern.CASE_INSENSITIVE);
    private static final Pattern HITMAN_SLOT_CD = Pattern.compile("^Slot cooldown: ([\\w ]+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern HITMAN_ALL_CD = Pattern.compile("^All slots in: ([\\w ]+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern DURATION_PART = Pattern.compile("(\\d{1,9})\\s*([dhms])");
    /** Name of an employee: "Rabbit Bro - [14] Employee" (a rabbit without a level is called "Rabbit Bro - Unemployed") */
    private static final Pattern EMPLOYEE = Pattern.compile("^Rabbit \\S+ - \\[(\\d+)\\].*$");
    /** Name of an upgrade with the level as a Roman numeral at the end: "Time Tower III", "Rabbit Barn CCXXI", also "Chocolate Factory VI" (the prestige) */
    private static final Pattern TIERED = Pattern.compile("^(.+)\\s([IVXLCDM]+)$");

    private static final DateTimeFormatter HAPPENS_AT = DateTimeFormatter.ofPattern("EEEE, MMM d h:mm a", Locale.ENGLISH);

    // ------------------------------------------------------------------ Data

    /** What has been read from the slots so far; -1 (times 0) means: not read. Times are milliseconds of the system clock */
    static final class Data {
        /** When the Chocolate slot was last read: from then on the chocolate keeps running */
        long readAt;
        long chocolate = -1;
        double perSecond = -1;
        long allTime = -1;
        long thisPrestige = -1;
        long maxChocolate = -1;
        long forPrestige = -1;
        int prestige;
        double multiplier = -1;
        int barnCurrent = -1;
        int barnMax = -1;
        int towerCharges = -1;
        int towerMax = -1;
        int towerLevel;
        long towerEndsAt;
        long towerNextAt;
        int leaderboard = -1;
        double percentile = -1;
        boolean hitmanSeen;
        int eggs;
        int purchased;
        long slotCooldownAt;
        long allSlotsAt;

        /** Has anything at all been read yet? */
        boolean any() {
            return chocolate >= 0 || perSecond >= 0 || barnCurrent >= 0 || towerCharges >= 0 || hitmanSeen || prestige > 0 || leaderboard >= 0 || multiplier >= 0;
        }

        void reset() {
            readAt = 0;
            chocolate = -1;
            perSecond = -1;
            allTime = -1;
            thisPrestige = -1;
            maxChocolate = -1;
            forPrestige = -1;
            prestige = 0;
            multiplier = -1;
            barnCurrent = -1;
            barnMax = -1;
            towerCharges = -1;
            towerMax = -1;
            towerLevel = 0;
            towerEndsAt = 0;
            towerNextAt = 0;
            leaderboard = -1;
            percentile = -1;
            resetHitman();
        }

        void resetHitman() {
            hitmanSeen = false;
            eggs = 0;
            purchased = 0;
            slotCooldownAt = 0;
            allSlotsAt = 0;
        }

        /** A line for the log: the state, showing what was read */
        String summary() {
            return "chocolate=" + chocolate + " perSecond=" + perSecond + " prestige=" + prestige + " multiplier=" + multiplier + " barn=" + barnCurrent + "/" + barnMax
                    + " tower=" + towerCharges + "/" + towerMax + " level=" + towerLevel + " leaderboard=" + leaderboard + " hitman=" + (hitmanSeen ? eggs + " eggs, " + purchased + " slots" : "none");
        }
    }

    // ------------------------------------------------------------------ Windows

    /** Pure: Which window is this? "Chocolate Factory" is the main window; "Hoppity" and "Chocolate Factory Milestones" keep showing the last state; "Rabbit Hitman" provides the eggs */
    static Window windowOf(String title) {
        if (title == null) return Window.NONE;
        String clean = TextCodes.strip(title).trim();
        if (clean.equals("Chocolate Factory")) return Window.FACTORY;
        if (clean.equals("Hoppity") || clean.equals("Chocolate Factory Milestones")) return Window.PAUSED;
        if (clean.equals("Rabbit Hitman")) return Window.HITMAN;
        return Window.NONE;
    }

    // ------------------------------------------------------------------ Reading

    /** Pure: The number of an amount such as "4B", "60B", "150M", "1.5M", "12k" or "1,234,567"; -1 if it is not one */
    static long parseAmount(String text) {
        if (text == null) return -1;
        String t = text.trim().replace(",", "");
        if (t.isEmpty()) return -1;
        double factor = 1.0;
        char last = Character.toLowerCase(t.charAt(t.length() - 1));
        if (last == 'k') factor = 1_000.0;
        else if (last == 'm') factor = 1_000_000.0;
        else if (last == 'b') factor = 1_000_000_000.0;
        else if (last == 't') factor = 1_000_000_000_000.0;
        if (factor != 1.0) t = t.substring(0, t.length() - 1);
        try {
            double value = Double.parseDouble(t) * factor;
            if (value < 0 || value > 9.0e18) return -1;
            return Math.round(value);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Pure: The duration from "7h59m58s", "8h 8m 6s" or "59m58s" in milliseconds; -1 if it contains no unit */
    static long parseDuration(String text) {
        if (text == null) return -1;
        Matcher m = DURATION_PART.matcher(text);
        long total = 0;
        boolean any = false;
        while (m.find()) {
            long n = Long.parseLong(m.group(1));
            switch (m.group(2).charAt(0)) {
                case 'd' -> total += n * 86_400_000L;
                case 'h' -> total += n * 3_600_000L;
                case 'm' -> total += n * 60_000L;
                default -> total += n * 1_000L;
            }
            any = true;
        }
        return any ? total : -1;
    }

    private static int toInt(String digits) {
        try {
            return Integer.parseInt(digits.replace(",", ""));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static boolean has(List<String> lore, Pattern... patterns) {
        for (String raw : lore) {
            if (raw == null) continue;
            String line = raw.trim();
            for (Pattern p : patterns) {
                if (p.matcher(line).matches()) return true;
            }
        }
        return false;
    }

    /**
     * Pure: Reads a slot into the data packet. Returns whether a pattern matched.
     *
     * <p>The Chocolate slot (name "N Chocolate") and the prestige slot (name "Chocolate Factory III") read their lines only under this name; the lines of the other slots are so
     * distinctive that their wording is enough. The Hitman slot of the main window starts from scratch on every read (as in SkyHanni): if a timer's line is missing, it has expired.
     */
    static boolean apply(Data d, Window window, String rawName, List<String> lore, long now) {
        if (d == null || window == Window.NONE) return false;
        String name = rawName == null ? "" : TextCodes.strip(rawName).trim();
        List<String> lines = lore == null ? List.of() : lore;
        boolean hit = false;

        Matcher chocolate = NAME_CHOCOLATE.matcher(name);
        boolean chocolateItem = false;
        if (chocolate.matches()) {
            long value = parseAmount(chocolate.group(1));
            if (value >= 0) {
                d.chocolate = value;
                d.readAt = now;
                chocolateItem = true;
                hit = true;
            }
        }
        Matcher prestige = NAME_PRESTIGE.matcher(name);
        boolean prestigeItem = false;
        if (prestige.matches()) {
            int level = BookLevels.romanValue(prestige.group(1));
            if (level > 0) {
                d.prestige = level;
                prestigeItem = true;
                hit = true;
            }
        }
        Matcher tower = NAME_TOWER.matcher(name);
        boolean towerItem = false;
        if (tower.matches()) {
            int level = BookLevels.romanValue(tower.group(1));
            if (level > 0) {
                d.towerLevel = level;
                towerItem = true;
                hit = true;
            }
        }
        // The Time Tower slot: its name states the level, its lines the charges; "Status" alone is too generic
        towerItem = towerItem || has(lines, TOWER_CHARGES, TOWER_EMPTY, TOWER_NEXT);
        if (window == Window.FACTORY && has(lines, HITMAN_EGGS, HITMAN_PURCHASED, HITMAN_SLOT_CD, HITMAN_ALL_CD)) d.resetHitman();
        if (has(lines, LB_PLACE)) d.percentile = -1;

        for (String raw : lines) {
            if (raw == null) continue;
            String line = raw.trim();
            Matcher m;
            if (chocolateItem) {
                if ((m = PER_SECOND.matcher(line)).matches()) {
                    try {
                        d.perSecond = Double.parseDouble(m.group(1).replace(",", ""));
                        hit = true;
                    } catch (NumberFormatException ignored) {
                        // no number: stays as it was
                    }
                    continue;
                }
                if ((m = ALL_TIME.matcher(line)).matches()) {
                    d.allTime = parseAmount(m.group(1));
                    hit = true;
                    continue;
                }
            }
            if (prestigeItem) {
                if ((m = THIS_PRESTIGE.matcher(line)).matches()) {
                    d.thisPrestige = parseAmount(m.group(1));
                    hit = true;
                    continue;
                }
                if ((m = MAX_CHOCOLATE.matcher(line)).matches()) {
                    d.maxChocolate = parseAmount(m.group(1));
                    hit = true;
                    continue;
                }
                if ((m = FOR_PRESTIGE.matcher(line)).matches()) {
                    d.forPrestige = parseAmount(m.group(1));
                    hit = true;
                    continue;
                }
            }
            if ((m = MULTIPLIER.matcher(line)).matches()) {
                try {
                    d.multiplier = Double.parseDouble(m.group(1));
                    hit = true;
                } catch (NumberFormatException ignored) {
                    // no number: stays
                }
                continue;
            }
            if ((m = LB_PLACE.matcher(line)).matches()) {
                d.leaderboard = toInt(m.group(1));
                hit = true;
                continue;
            }
            if ((m = LB_PERCENT.matcher(line)).matches()) {
                try {
                    d.percentile = Double.parseDouble(m.group(1));
                    hit = true;
                } catch (NumberFormatException ignored) {
                    // no number: stays
                }
                continue;
            }
            if ((m = BARN.matcher(line)).matches()) {
                d.barnCurrent = toInt(m.group(1));
                d.barnMax = toInt(m.group(2));
                hit = true;
                continue;
            }
            if ((m = TOWER_CHARGES.matcher(line)).matches()) {
                d.towerCharges = toInt(m.group(1));
                d.towerMax = toInt(m.group(2));
                hit = true;
                continue;
            }
            if (TOWER_EMPTY.matcher(line).matches()) {
                d.towerCharges = 0;
                d.towerMax = 0;
                hit = true;
                continue;
            }
            if (towerItem && (m = TOWER_STATUS.matcher(line)).matches()) {
                long active = m.group(1).equalsIgnoreCase("ACTIVE") ? parseDuration(m.group(2)) : -1;
                d.towerEndsAt = active > 0 ? now + active : 0;
                hit = true;
                continue;
            }
            if ((m = TOWER_NEXT.matcher(line)).matches()) {
                long next = parseDuration(m.group(1));
                if (next >= 0) {
                    d.towerNextAt = now + next;
                    hit = true;
                }
                continue;
            }
            if ((m = HITMAN_EGGS.matcher(line)).matches()) {
                d.eggs = toInt(m.group(1));
                d.hitmanSeen = true;
                hit = true;
                continue;
            }
            if (window == Window.HITMAN) continue;
            if ((m = HITMAN_PURCHASED.matcher(line)).matches()) {
                d.purchased = toInt(m.group(1));
                d.hitmanSeen = true;
                hit = true;
                continue;
            }
            if ((m = HITMAN_SLOT_CD.matcher(line)).matches()) {
                long cd = parseDuration(m.group(1));
                if (cd >= 0) d.slotCooldownAt = now + cd;
                d.hitmanSeen = true;
                hit = true;
                continue;
            }
            if ((m = HITMAN_ALL_CD.matcher(line)).matches()) {
                long cd = parseDuration(m.group(1));
                if (cd >= 0) d.allSlotsAt = now + cd;
                d.hitmanSeen = true;
                hit = true;
            }
        }
        return hit;
    }

    // ------------------------------------------------------------------ Calculating

    /** Pure: The chocolate added since reading: the amount per second times the seconds - except at the maximum (SkyHanni: chocolateSinceUpdate) */
    static long sinceRead(Data d, long now) {
        if (d.perSecond <= 0 || d.readAt <= 0 || (d.maxChocolate >= 0 && d.maxChocolate == d.chocolate)) return 0;
        long seconds = Math.max(0, (now - d.readAt) / 1000);
        return (long) (d.perSecond * seconds);
    }

    /** Pure: The production without the multiplier, as an integer (SkyHanni: rawChocPerSecond) */
    static int rawPerSecond(Data d) {
        if (d.perSecond <= 0 || d.multiplier <= 0) return 0;
        return (int) (d.perSecond / d.multiplier + 0.01);
    }

    /**
     * Pure: Seconds until {@code goal} is reached (counting from the prestige state at reading time); {@code +Unendlich} if nothing is produced. Port of {@code CFApi.timeUntilNeed} and
     * {@code ChocolateAmount.timeUntilGoal}: while the Time Tower is running, production with it applies, afterwards without it; what has elapsed since reading is subtracted.
     */
    static double secondsUntil(Data d, long goal, long now) {
        int raw = rawPerSecond(d);
        if (raw == 0 || d.thisPrestige < 0) return Double.POSITIVE_INFINITY;
        double towerBonus = d.towerLevel * 0.1;
        boolean activeAtRead = d.towerEndsAt > d.readAt;
        double baseMultiplier = d.multiplier - (activeAtRead ? towerBonus : 0.0);
        double secondsTowerLeft = activeAtRead ? (d.towerEndsAt - d.readAt) / 1000.0 : 0.0;
        double needed = goal - d.thisPrestige;
        double withTower = raw * (baseMultiplier + towerBonus);
        double atRate = withTower > 0 ? needed / withTower : Double.POSITIVE_INFINITY;
        double seconds;
        if (atRate < secondsTowerLeft) {
            seconds = atRate;
        } else {
            double rest = needed - secondsTowerLeft * withTower;
            double base = raw * baseMultiplier;
            seconds = base > 0 ? rest / base + secondsTowerLeft : Double.POSITIVE_INFINITY;
        }
        double sinceRead = d.readAt > 0 ? (now - d.readAt) / 1000.0 : 0.0;
        return seconds - sinceRead;
    }

    /** Pure: The Time Tower's charges now: since reading, another one may have been added (one every 8 hours), at most up to the maximum */
    static int chargesNow(Data d, long now) {
        if (d.towerCharges < 0) return -1;
        int charges = d.towerCharges;
        if (d.towerNextAt > 0 && now >= d.towerNextAt && d.towerMax > 0) {
            charges += 1 + (int) Math.min(1000, (now - d.towerNextAt) / CHARGE_MILLIS);
        }
        return d.towerMax > 0 ? Math.min(charges, d.towerMax) : charges;
    }

    /** Pure: When the Time Tower is full (milliseconds), or 0 if it already is or the state is missing */
    static long towerFullAt(Data d, long now) {
        int charges = chargesNow(d, now);
        if (charges < 0 || d.towerMax <= 0 || charges >= d.towerMax || d.towerNextAt <= 0) return 0;
        long next = d.towerNextAt;
        // A charge added in the meantime has shifted the next one
        while (next <= now) next += CHARGE_MILLIS;
        return next + CHARGE_MILLIS * (d.towerMax - (charges + 1));
    }

    /** Pure: The Hitman's open slots now: bought ones, minus the eggs to claim, minus those on cooldown (20 minutes each); never below zero (port of getOpenSlots) */
    static int openSlots(Data d, long now) {
        int base = d.purchased - Math.max(0, d.eggs);
        if (d.allSlotsAt > now) {
            double minutes = (d.allSlotsAt - now) / 60_000.0;
            base -= (int) Math.ceil(minutes / (HITMAN_SLOT_MILLIS / 60_000.0));
        }
        return Math.max(0, base);
    }

    // ------------------------------------------------------------------ Writing

    /** Pure: A whole number with thousands separators ("5,272,230") */
    static String separated(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }

    /** Pure: A number with at most two decimals and thousands separators, without trailing zeros ("3,780.72", "226,843.2", "13,610,592") */
    static String number(double value) {
        if (value == Math.rint(value) && Math.abs(value) < 1e15) return separated((long) value);
        String s = String.format(Locale.ROOT, "%,.2f", value);
        if (s.contains(".")) {
            s = s.replaceAll("0+$", "");
            if (s.endsWith(".")) s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    /** Pure: The multiplier with at most three decimals ("1.399", "1.77") */
    static String multiplierText(double value) {
        String s = String.format(Locale.ROOT, "%.3f", value);
        s = s.replaceAll("0+$", "");
        if (s.endsWith(".")) s = s.substring(0, s.length() - 1);
        return s;
    }

    /** Pure: A duration such as "1d 13h 59m 4s"; units of zero are omitted, a duration under one second is "0s" */
    static String duration(long millis) {
        long total = Math.max(0, millis / 1000);
        long days = total / 86_400;
        long hours = (total % 86_400) / 3_600;
        long minutes = (total % 3_600) / 60;
        long seconds = total % 60;
        StringBuilder sb = new StringBuilder();
        if (days > 0) sb.append(days).append("d ");
        if (hours > 0) sb.append(hours).append("h ");
        if (minutes > 0) sb.append(minutes).append("m ");
        if (seconds > 0 || sb.length() == 0) sb.append(seconds).append('s');
        return sb.toString().trim();
    }

    /** Pure: A Roman numeral up to 3999 ("III"); otherwise the number */
    static String roman(int n) {
        if (n <= 0 || n >= 4000) return Integer.toString(n);
        int[] values = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};
        String[] symbols = {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};
        StringBuilder sb = new StringBuilder();
        int rest = n;
        for (int i = 0; i < values.length; i++) {
            while (rest >= values[i]) {
                sb.append(symbols[i]);
                rest -= values[i];
            }
        }
        return sb.toString();
    }

    /** Pure: The text for a time until the goal: "Never" without production, "Now" if reached, otherwise the duration (colours as in SkyHanni) */
    static String goalText(double seconds) {
        if (Double.isInfinite(seconds) || Double.isNaN(seconds)) return "§cNever";
        if (seconds <= 0) return "§aNow";
        return "§b" + duration((long) (seconds * 1000));
    }

    /**
     * Pure: The lines of the box (with colour codes as in SkyHanni; an empty line is a blank line), in the order of SkyHanni's default list: header, chocolate, prestige,
     * production, multiplier, barn, Time Tower, leaderboard - and below that the Hitman. Empty if nothing has been read yet.
     */
    static List<String> lines(Data d, long now, Groups groups) {
        List<String> out = new ArrayList<>();
        if (d == null || !d.any()) return out;
        long since = sinceRead(d, now);

        // Header, chocolate and prestige
        out.add("§6§lChocolate Factory" + (d.prestige > 0 ? " " + roman(d.prestige) : ""));
        if (d.chocolate >= 0) {
            boolean max = d.maxChocolate >= 0 && d.maxChocolate == d.chocolate;
            out.add("§eCurrent Chocolate: §6" + separated(d.chocolate + since) + (max ? " §cMax!" : ""));
        }
        if (d.prestige != 1 && d.thisPrestige >= 0) out.add("§eThis Prestige: §6" + separated(d.thisPrestige + since));
        if (d.allTime >= 0) out.add("§eAll-time: §6" + separated(d.allTime + since));
        if (d.prestige > 0 && d.prestige < MAX_PRESTIGE && d.thisPrestige >= 0) {
            long goal = d.forPrestige >= 0 ? d.forPrestige : FIRST_PRESTIGE_COST;
            out.add("§eTime To Prestige: " + goalText(secondsUntil(d, goal, now)));
        }

        // Production
        if (groups.production() && d.perSecond >= 0) {
            out.add("");
            out.add("§ePer Second: §6" + number(d.perSecond));
            out.add("§ePer Minute: §6" + number(d.perSecond * 60));
            out.add("§ePer Hour: §6" + number(d.perSecond * 3_600));
            out.add("§ePer Day: §6" + number(d.perSecond * 86_400));
        }

        // Multiplier, barn, Time Tower, leaderboard
        List<String> middle = new ArrayList<>();
        if (d.multiplier >= 0) middle.add("§eChocolate Multiplier: §6" + multiplierText(d.multiplier));
        if (groups.barn() && d.barnCurrent >= 0) middle.add("§eBarn: §6" + d.barnCurrent + "/" + d.barnMax + " Rabbits");
        if (groups.timeTower() && d.towerCharges >= 0) middle.addAll(towerLines(d, now));
        if (groups.leaderboard() && d.leaderboard >= 0) {
            middle.add("§ePosition: §b#" + separated(d.leaderboard) + (d.percentile >= 0 ? " §7Top §a" + multiplierText(d.percentile) + "%" : ""));
        }
        if (!middle.isEmpty()) {
            out.add("");
            out.addAll(middle);
        }

        // Hitman
        if (groups.hitman() && d.hitmanSeen) {
            out.add("");
            out.add("§c§lRabbit Hitman");
            out.add("§eAvailable Hitman Eggs: §6" + (d.eggs > 0 ? Integer.toString(d.eggs) : "§7None"));
            out.add("§eOpen Hitman Slots: §6" + openSlots(d, now));
            out.add("§eHitman Slot Cooldown: §b" + (d.slotCooldownAt > now ? duration(d.slotCooldownAt - now) : "§aAll Ready"));
            out.add("§eAll Hitman Slots Cooldown: §b" + (d.allSlotsAt > now ? duration(d.allSlotsAt - now) : "§aAll Ready"));
        }
        return out;
    }

    /** Pure: The lines about the Time Tower: how many charges, whether it is running, when it is full */
    static List<String> towerLines(Data d, long now) {
        List<String> out = new ArrayList<>();
        int charges = chargesNow(d, now);
        if (charges < 0) return out;
        String count = charges + "/" + Math.max(d.towerMax, charges) + " Charges";
        boolean active = d.towerEndsAt > now;
        // With a running Time Tower SkyHanni only writes "Active"; here the number of charges follows, so that you always see it
        out.add("§eTime Tower: " + (active ? "§d§lActive §6(" + count + ")" : "§6" + count));
        if (d.towerMax <= 0) return out;
        long fullAt = towerFullAt(d, now);
        if (charges >= d.towerMax) {
            out.add("§eFull Tower Charges: §a§lNow");
            out.add("§eHappens at: §a§lNow");
        } else if (fullAt > 0) {
            out.add("§eFull Tower Charges: §b" + duration(fullAt - now));
            out.add("§eHappens at: §b" + HAPPENS_AT.format(Instant.ofEpochMilli(fullAt).atZone(ZoneId.systemDefault())));
        }
        return out;
    }

    // ------------------------------------------------------------------ Numbers on the icons

    /** What is written on an icon: the text and its colour (ARGB) */
    record Tip(String text, int colour) {
    }

    static final int TIP_WHITE = 0xFFFFFFFF;
    /** The check mark at the highest level (SkyHanni: "§a✔") */
    static final Tip MAXED = new Tip("✔", 0xFF55FF55);

    /** Pure: The colour of an employee's level according to its rank (SkyHanni: stackTip of a rabbit); white below 10 */
    static int employeeColour(int level) {
        if (level < 10) return TIP_WHITE;
        if (level <= 74) return 0xFF55FF55;
        if (level <= 124) return 0xFF5555FF;
        if (level <= 174) return 0xFFAA00AA;
        if (level <= 199) return 0xFFFFAA00;
        if (level <= 219) return 0xFFFF55FF;
        if (level <= 225) return 0xFF55FFFF;
        return 0xFFFF5555;
    }

    /** Pure: The Roman numeral up to 3999 ("CCXXI" becomes 221); 0 if it is not a valid one */
    static int romanToInt(String token) {
        if (token == null || token.isEmpty()) return 0;
        int total = 0;
        int previous = 0;
        for (int i = token.length() - 1; i >= 0; i--) {
            int value = switch (token.charAt(i)) {
                case 'I' -> 1;
                case 'V' -> 5;
                case 'X' -> 10;
                case 'L' -> 50;
                case 'C' -> 100;
                case 'D' -> 500;
                case 'M' -> 1000;
                default -> 0;
            };
            if (value == 0) return 0;
            if (value < previous) {
                total -= value;
            } else {
                total += value;
                previous = value;
            }
        }
        // "MIX" or "IIII" are not numbers: only the usual spelling is valid
        return total > 0 && roman(total).equals(token) ? total : 0;
    }

    /** Pure: Does the item still cost chocolate? Then there is a line with "Chocolate" under "Cost"; an upgrade at the highest level has none (SkyHanni: price == null) */
    static boolean hasChocolateCost(List<String> lines) {
        for (ShopValue.Cost cost : ShopValue.readCosts(lines)) {
            if (cost.name().toLowerCase(Locale.ROOT).contains("chocolate")) return true;
        }
        return false;
    }

    /** Pure: The first line that matches the pattern, or null */
    private static Matcher firstMatch(List<String> lines, Pattern pattern) {
        for (String raw : lines) {
            if (raw == null) continue;
            Matcher m = pattern.matcher(raw.trim());
            if (m.matches()) return m;
        }
        return null;
    }

    static final int TIP_GREEN = 0xFF55FF55;
    static final int TIP_RED = 0xFFFF5555;

    /**
     * Pure: The number on a slot's icon, or null (SkyHanni: "Show Stack Sizes", {@code CFUpgrade.stackTip}). An employee ("Rabbit Bro - [14] Employee") shows its level in the colour of its
     * rank (white, green, blue, purple, gold, light red, aqua, red); an upgrade with a Roman level in the name ("Time Tower III") and the prestige ("Chocolate Factory VI") show the level in white. At the
     * highest level there is a green check mark: for employees and upgrades when it no longer costs chocolate; for the prestige when the line "Requires ... Chocolate this Prestige" is missing. A rabbit
     * without a level and everything else gets nothing. Two slots go their own way (request from the user, 5.12.): the Time Tower shows its charges "1/3" - green while it is running, otherwise red - and the Hitman
     * the eggs to claim (only if there are any). SkyHanni has neither. Unlike SkyHanni, these are not fixed slot numbers from the repo but the names of the slots.
     */
    static Tip stackTip(String rawName, List<String> lore) {
        String name = rawName == null ? "" : TextCodes.strip(rawName).trim();
        if (name.isEmpty()) return null;
        List<String> lines = lore == null ? List.of() : lore;

        // The Time Tower: its charges instead of the level, green while it is running ("Status: ACTIVE ..."), otherwise red
        Matcher charges = firstMatch(lines, TOWER_CHARGES);
        if (charges != null) {
            int current = toInt(charges.group(1));
            int max = toInt(charges.group(2));
            if (current < 0 || max < 0) return null;
            Matcher status = firstMatch(lines, TOWER_STATUS);
            boolean active = status != null && status.group(1).equalsIgnoreCase("ACTIVE");
            return new Tip(current + "/" + max, active ? TIP_GREEN : TIP_RED);
        }
        // The Hitman: the eggs that can be claimed
        Matcher eggs = firstMatch(lines, HITMAN_EGGS);
        if (eggs != null) {
            int count = toInt(eggs.group(1));
            return count > 0 ? new Tip(Integer.toString(count), TIP_GREEN) : null;
        }

        Matcher employee = EMPLOYEE.matcher(name);
        if (employee.matches()) {
            int level = toInt(employee.group(1));
            if (level <= 0) return null;
            return hasChocolateCost(lines) ? new Tip(Integer.toString(level), employeeColour(level)) : MAXED;
        }
        Matcher tiered = TIERED.matcher(name);
        if (tiered.matches()) {
            int level = romanToInt(tiered.group(2));
            if (level <= 0) return null;
            boolean going = NAME_PRESTIGE.matcher(name).matches() ? has(lines, FOR_PRESTIGE) : hasChocolateCost(lines);
            return going ? new Tip(Integer.toString(level), TIP_WHITE) : MAXED;
        }
        return null;
    }

    private ChocolateFactoryStats() {
    }
}
