package com.shokiteufel.shokimod.handler;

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
 * Chocolate Factory stats (Inventory > Chocolate Factory, seit 2.10.17): der reine Teil - die Muster der Beschreibungen, das Lesen in ein Datenpaket und die Zeilen des Kastens. Ohne Spiel,
 * damit er sich pruefen laesst; das Lesen der Plaetze und das Zeichnen stehen in {@link ChocolateFactory} und {@code ChocolateFactoryHud}.
 *
 * <p>Vorbild ist SkyHannis "Chocolate Factory Stats" ({@code features/inventory/chocolatefactory/CFStats.kt}, gespeist von {@code CFDataLoader}, {@code CFTimeTowerManager} und {@code HitmanApi}).
 * Die Muster der Zeilen sind die von SkyHanni (dort mit Farbcodes, hier ohne: {@code SkyBlockItems.loreOf} liefert die Zeilen ohne Farbcodes), aber nicht an feste Platznummern gebunden - gelesen
 * wird jeder Platz des Fensters, den ein Muster trifft. Die Rechnung "Zeit bis zum Prestige" ist die von SkyHanni ({@code CFApi.timeUntilNeed}) ohne das Kaninchen Mu (+0,7 beim Time Tower),
 * dessen Besitz das Fenster nicht verraet.
 *
 * <p><b>Nicht uebernommen</b> (SkyHanni hat es, hier fehlt es): die Zeit bis zum besten Upgrade (braucht die Tabelle, wie viel Schokolade jedes Kaninchen bringt), "Full Hitman Slots" und
 * "Hitman Claims" (brauchen den Plan der Eier), die Chocolate-bis-Prestige- und Raw-Per-Second-Zeile.
 */
final class ChocolateFactoryStats {

    /** Welches Fenster ist offen? */
    enum Window { NONE, FACTORY, PAUSED, HITMAN }

    /** Welche Gruppen der Liste stehen (die Kopfzeilen mit der Schokolade und dem Prestige immer) */
    record Groups(boolean production, boolean barn, boolean timeTower, boolean leaderboard, boolean hitman) {
        static final Groups ALL = new Groups(true, true, true, true, true);
    }

    /** Ein Time-Tower-Ladung dauert 8 Stunden (mit dem Kaninchen Einstein 7: das Fenster verraet es nicht) */
    static final long CHARGE_MILLIS = 8L * 3_600_000L;
    /** Ein Hitman-Platz ist nach 20 echten Minuten (ein SkyBlock-Tag) wieder frei */
    static final long HITMAN_SLOT_MILLIS = 20L * 60_000L;
    /** Die hoechste Prestige-Stufe (SkyHanni: maxPrestige aus den Daten des Repos, Vorgabe 6) */
    static final int MAX_PRESTIGE = 6;
    /** Ohne gelesenen Wert gilt die erste Schwelle (SkyHanni: chocolateForPrestige = 150.000.000) */
    static final long FIRST_PRESTIGE_COST = 150_000_000L;

    // ------------------------------------------------------------------ Muster (ohne Farbcodes; Gross- und Kleinschreibung gilt gleich, nur die Namen der Plaetze sind streng)

    /** "74.15 per second" im Chocolate-Platz; Name des Platzes "5,272,230 Chocolate" */
    private static final Pattern NAME_CHOCOLATE = Pattern.compile("^([\\d,.]+[kKmMbBtT]?) Chocolate$");
    private static final Pattern PER_SECOND = Pattern.compile("^([\\d,.]+) per second$", Pattern.CASE_INSENSITIVE);
    private static final Pattern ALL_TIME = Pattern.compile("^All-time Chocolate: ([\\d,]+)$", Pattern.CASE_INSENSITIVE);
    /** Name des Prestige-Platzes "Chocolate Factory III" */
    private static final Pattern NAME_PRESTIGE = Pattern.compile("^Chocolate Factory ([IVX]+)$");
    private static final Pattern THIS_PRESTIGE = Pattern.compile("^Chocolate this Prestige: ([\\d,]+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern MAX_CHOCOLATE = Pattern.compile("^Max Chocolate: (.+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern FOR_PRESTIGE = Pattern.compile("^Requires (\\w+) Chocolate this.*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern MULTIPLIER = Pattern.compile("^Total Multiplier: ([\\d.]+)x$", Pattern.CASE_INSENSITIVE);
    private static final Pattern LB_PLACE = Pattern.compile("^You are #([\\d,]+)(?: in all-time)?(?: Chocolate\\.)?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern LB_PERCENT = Pattern.compile("^You are in the top ([\\d.]+)% of players!$", Pattern.CASE_INSENSITIVE);
    private static final Pattern BARN = Pattern.compile("^Your Barn: (\\d+)/(\\d+) Rabbits$", Pattern.CASE_INSENSITIVE);
    /** Name des Time-Tower-Platzes "Time Tower III" (die Stufe des Upgrades) */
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
    /** Name eines Mitarbeiters: "Rabbit Bro - [14] Employee" (ein Kaninchen ohne Stufe heisst "Rabbit Bro - Unemployed") */
    private static final Pattern EMPLOYEE = Pattern.compile("^Rabbit \\S+ - \\[(\\d+)\\].*$");
    /** Name eines Upgrades mit Stufe als roemischer Zahl hinten: "Time Tower III", "Rabbit Barn CCXXI", auch "Chocolate Factory VI" (das Prestige) */
    private static final Pattern TIERED = Pattern.compile("^(.+)\\s([IVXLCDM]+)$");

    private static final DateTimeFormatter HAPPENS_AT = DateTimeFormatter.ofPattern("EEEE, MMM d h:mm a", Locale.ENGLISH);

    // ------------------------------------------------------------------ Daten

    /** Was bisher aus den Plaetzen gelesen ist; -1 (Zeiten 0) heisst: nicht gelesen. Zeiten sind Millisekunden der Systemuhr */
    static final class Data {
        /** Wann der Chocolate-Platz zuletzt gelesen wurde: ab da laeuft die Schokolade weiter */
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

        /** Ist schon irgendetwas gelesen? */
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

        /** Eine Zeile fuers Log: der Stand, an dem man sieht, was gelesen wurde */
        String summary() {
            return "chocolate=" + chocolate + " perSecond=" + perSecond + " prestige=" + prestige + " multiplier=" + multiplier + " barn=" + barnCurrent + "/" + barnMax
                    + " tower=" + towerCharges + "/" + towerMax + " level=" + towerLevel + " leaderboard=" + leaderboard + " hitman=" + (hitmanSeen ? eggs + " eggs, " + purchased + " slots" : "none");
        }
    }

    // ------------------------------------------------------------------ Fenster

    /** Rein: Welches Fenster ist das? "Chocolate Factory" ist das Hauptfenster; "Hoppity" und "Chocolate Factory Milestones" zeigen den letzten Stand weiter; "Rabbit Hitman" liefert die Eier */
    static Window windowOf(String title) {
        if (title == null) return Window.NONE;
        String clean = title.replaceAll("§.", "").trim();
        if (clean.equals("Chocolate Factory")) return Window.FACTORY;
        if (clean.equals("Hoppity") || clean.equals("Chocolate Factory Milestones")) return Window.PAUSED;
        if (clean.equals("Rabbit Hitman")) return Window.HITMAN;
        return Window.NONE;
    }

    // ------------------------------------------------------------------ Lesen

    /** Rein: Die Zahl einer Menge wie "4B", "60B", "150M", "1.5M", "12k" oder "1,234,567"; -1, wenn es keine ist */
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

    /** Rein: Die Dauer aus "7h59m58s", "8h 8m 6s" oder "59m58s" in Millisekunden; -1, wenn keine Einheit darin steht */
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
     * Rein: Liest einen Platz in das Datenpaket. Gibt zurueck, ob ein Muster getroffen hat.
     *
     * <p>Der Chocolate-Platz (Name "N Chocolate") und der Prestige-Platz (Name "Chocolate Factory III") lesen ihre Zeilen nur unter diesem Namen; die Zeilen der uebrigen Plaetze sind so
     * eigen, dass ihr Wortlaut genuegt. Der Hitman-Platz des Hauptfensters beginnt bei jedem Lesen von vorn (wie bei SkyHanni): Fehlt die Zeile eines Zeitgebers, ist er abgelaufen.
     */
    static boolean apply(Data d, Window window, String rawName, List<String> lore, long now) {
        if (d == null || window == Window.NONE) return false;
        String name = rawName == null ? "" : rawName.replaceAll("§.", "").trim();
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
        // Der Time-Tower-Platz: sein Name nennt die Stufe, seine Zeilen die Ladungen; "Status" allein ist zu allgemein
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
                        // keine Zahl: bleibt, wie es war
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
                    // keine Zahl: bleibt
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
                    // keine Zahl: bleibt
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

    // ------------------------------------------------------------------ Rechnen

    /** Rein: Die Schokolade, die seit dem Lesen dazugekommen ist: die Menge je Sekunde mal die Sekunden - ausser auf dem Hoechststand (SkyHanni: chocolateSinceUpdate) */
    static long sinceRead(Data d, long now) {
        if (d.perSecond <= 0 || d.readAt <= 0 || (d.maxChocolate >= 0 && d.maxChocolate == d.chocolate)) return 0;
        long seconds = Math.max(0, (now - d.readAt) / 1000);
        return (long) (d.perSecond * seconds);
    }

    /** Rein: Die Produktion ohne den Multiplikator, ganzzahlig (SkyHanni: rawChocPerSecond) */
    static int rawPerSecond(Data d) {
        if (d.perSecond <= 0 || d.multiplier <= 0) return 0;
        return (int) (d.perSecond / d.multiplier + 0.01);
    }

    /**
     * Rein: Sekunden, bis {@code goal} erreicht ist (zaehlend ab dem Prestige-Stand beim Lesen); {@code +Unendlich}, wenn nichts produziert wird. Port von {@code CFApi.timeUntilNeed} und
     * {@code ChocolateAmount.timeUntilGoal}: Solange der Time Tower laeuft, gilt die Produktion mit ihm, danach die ohne ihn; abgezogen wird, was seit dem Lesen vergangen ist.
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

    /** Rein: Die Ladungen des Time Towers jetzt: Seit dem Lesen kann eine weitere dazugekommen sein (alle 8 Stunden eine), hoechstens bis zum Maximum */
    static int chargesNow(Data d, long now) {
        if (d.towerCharges < 0) return -1;
        int charges = d.towerCharges;
        if (d.towerNextAt > 0 && now >= d.towerNextAt && d.towerMax > 0) {
            charges += 1 + (int) Math.min(1000, (now - d.towerNextAt) / CHARGE_MILLIS);
        }
        return d.towerMax > 0 ? Math.min(charges, d.towerMax) : charges;
    }

    /** Rein: Wann der Time Tower voll ist (Millisekunden), oder 0, wenn er es schon ist oder der Stand fehlt */
    static long towerFullAt(Data d, long now) {
        int charges = chargesNow(d, now);
        if (charges < 0 || d.towerMax <= 0 || charges >= d.towerMax || d.towerNextAt <= 0) return 0;
        long next = d.towerNextAt;
        // Eine Ladung, die inzwischen dazukam, hat die naechste verschoben
        while (next <= now) next += CHARGE_MILLIS;
        return next + CHARGE_MILLIS * (d.towerMax - (charges + 1));
    }

    /** Rein: Die offenen Plaetze des Hitmans jetzt: gekaufte, minus die Eier zum Abholen, minus die auf Wartezeit (je 20 Minuten); nie unter null (Port von getOpenSlots) */
    static int openSlots(Data d, long now) {
        int base = d.purchased - Math.max(0, d.eggs);
        if (d.allSlotsAt > now) {
            double minutes = (d.allSlotsAt - now) / 60_000.0;
            base -= (int) Math.ceil(minutes / (HITMAN_SLOT_MILLIS / 60_000.0));
        }
        return Math.max(0, base);
    }

    // ------------------------------------------------------------------ Schreiben

    /** Rein: Eine ganze Zahl mit Tausenderpunkten ("5,272,230") */
    static String separated(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }

    /** Rein: Eine Zahl mit hoechstens zwei Stellen und Tausenderpunkten, ohne nachlaufende Nullen ("3,780.72", "226,843.2", "13,610,592") */
    static String number(double value) {
        if (value == Math.rint(value) && Math.abs(value) < 1e15) return separated((long) value);
        String s = String.format(Locale.ROOT, "%,.2f", value);
        if (s.contains(".")) {
            s = s.replaceAll("0+$", "");
            if (s.endsWith(".")) s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    /** Rein: Der Multiplikator mit hoechstens drei Stellen ("1.399", "1.77") */
    static String multiplierText(double value) {
        String s = String.format(Locale.ROOT, "%.3f", value);
        s = s.replaceAll("0+$", "");
        if (s.endsWith(".")) s = s.substring(0, s.length() - 1);
        return s;
    }

    /** Rein: Eine Dauer wie "1d 13h 59m 4s"; Einheiten mit null fehlen, eine Dauer unter einer Sekunde ist "0s" */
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

    /** Rein: Eine roemische Zahl bis 3999 ("III"); sonst die Zahl */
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

    /** Rein: Der Text zu einer Zeit bis zum Ziel: "Never" ohne Produktion, "Now" wenn erreicht, sonst die Dauer (Farben wie bei SkyHanni) */
    static String goalText(double seconds) {
        if (Double.isInfinite(seconds) || Double.isNaN(seconds)) return "§cNever";
        if (seconds <= 0) return "§aNow";
        return "§b" + duration((long) (seconds * 1000));
    }

    /**
     * Rein: Die Zeilen des Kastens (mit Farbcodes wie bei SkyHanni; eine leere Zeile ist eine Leerzeile), in der Reihenfolge von SkyHannis Standardliste: Kopf, Schokolade, Prestige,
     * Produktion, Multiplikator, Barn, Time Tower, Leaderboard - und darunter der Hitman. Leer, wenn noch nichts gelesen ist.
     */
    static List<String> lines(Data d, long now, Groups groups) {
        List<String> out = new ArrayList<>();
        if (d == null || !d.any()) return out;
        long since = sinceRead(d, now);

        // Kopf, Schokolade und Prestige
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

        // Produktion
        if (groups.production() && d.perSecond >= 0) {
            out.add("");
            out.add("§ePer Second: §6" + number(d.perSecond));
            out.add("§ePer Minute: §6" + number(d.perSecond * 60));
            out.add("§ePer Hour: §6" + number(d.perSecond * 3_600));
            out.add("§ePer Day: §6" + number(d.perSecond * 86_400));
        }

        // Multiplikator, Barn, Time Tower, Leaderboard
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

    /** Rein: Die Zeilen zum Time Tower: wie viele Ladungen, ob er laeuft, wann er voll ist */
    static List<String> towerLines(Data d, long now) {
        List<String> out = new ArrayList<>();
        int charges = chargesNow(d, now);
        if (charges < 0) return out;
        String count = charges + "/" + Math.max(d.towerMax, charges) + " Charges";
        boolean active = d.towerEndsAt > now;
        // SkyHanni schreibt bei laufendem Time Tower nur "Active"; hier steht die Zahl der Ladungen dahinter, damit man sie immer sieht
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

    // ------------------------------------------------------------------ Zahlen auf den Icons

    /** Was auf ein Icon geschrieben wird: der Text und seine Farbe (ARGB) */
    record Tip(String text, int colour) {
    }

    static final int TIP_WHITE = 0xFFFFFFFF;
    /** Das Haekchen auf der hoechsten Stufe (SkyHanni: "§a✔") */
    static final Tip MAXED = new Tip("✔", 0xFF55FF55);

    /** Rein: Die Farbe der Stufe eines Mitarbeiters nach seinem Rang (SkyHanni: stackTip eines Kaninchens); unter 10 weiss */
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

    /** Rein: Die roemische Zahl bis 3999 ("CCXXI" wird 221); 0, wenn es keine gueltige ist */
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
        // "MIX" oder "IIII" sind keine Zahlen: gueltig ist nur die uebliche Schreibweise
        return total > 0 && roman(total).equals(token) ? total : 0;
    }

    /** Rein: Kostet das Stueck noch Schokolade? Dann steht unter "Cost" eine Zeile mit "Chocolate"; ein Upgrade auf der hoechsten Stufe hat keine (SkyHanni: price == null) */
    static boolean hasChocolateCost(List<String> lines) {
        for (ShopValue.Cost cost : ShopValue.readCosts(lines)) {
            if (cost.name().toLowerCase(Locale.ROOT).contains("chocolate")) return true;
        }
        return false;
    }

    /** Rein: Die erste Zeile, die das Muster trifft, oder null */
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
     * Rein: Die Zahl auf dem Icon eines Platzes, oder null (SkyHanni: "Show Stack Sizes", {@code CFUpgrade.stackTip}). Ein Mitarbeiter ("Rabbit Bro - [14] Employee") zeigt seine Stufe in der Farbe seines
     * Ranges (weiss, gruen, blau, lila, gold, hellrot, aqua, rot); ein Upgrade mit roemischer Stufe im Namen ("Time Tower III") und das Prestige ("Chocolate Factory VI") zeigen die Stufe in Weiss. Auf der
     * hoechsten Stufe steht ein gruenes Haekchen: bei Mitarbeitern und Upgrades, wenn keine Schokolade mehr kostet; beim Prestige, wenn die Zeile "Requires ... Chocolate this Prestige" fehlt. Ein Kaninchen
     * ohne Stufe und alles andere bekommt nichts. Zwei Plaetze gehen eigene Wege (Wunsch des Users, 5.12.): Der Time Tower zeigt seine Ladungen "1/3" - gruen, solange er laeuft, sonst rot - und der Hitman
     * die Eier zum Abholen (nur, wenn es welche gibt). Beides hat SkyHanni nicht. Anders als bei SkyHanni sind es keine festen Platznummern aus dem Repo, sondern die Namen der Plaetze.
     */
    static Tip stackTip(String rawName, List<String> lore) {
        String name = rawName == null ? "" : rawName.replaceAll("§.", "").trim();
        if (name.isEmpty()) return null;
        List<String> lines = lore == null ? List.of() : lore;

        // Der Time Tower: seine Ladungen statt der Stufe, gruen solange er laeuft ("Status: ACTIVE ..."), sonst rot
        Matcher charges = firstMatch(lines, TOWER_CHARGES);
        if (charges != null) {
            int current = toInt(charges.group(1));
            int max = toInt(charges.group(2));
            if (current < 0 || max < 0) return null;
            Matcher status = firstMatch(lines, TOWER_STATUS);
            boolean active = status != null && status.group(1).equalsIgnoreCase("ACTIVE");
            return new Tip(current + "/" + max, active ? TIP_GREEN : TIP_RED);
        }
        // Der Hitman: die Eier, die man abholen kann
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
