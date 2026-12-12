package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.SeaHpCategory;
import com.shokiteufel.shokimod.data.ModConfig.SeaHpSort;
import com.shokiteufel.shokimod.util.AlertVolume;
import com.shokiteufel.shokimod.util.CustomSoundPlayer;
import com.shokiteufel.shokimod.util.SeaCreatures;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.sniffer.Sniffer;
import net.minecraft.world.entity.decoration.ArmorStand;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The HP of nearby sea creatures, as a list on the screen.
 *
 * <p>Rebuilt from Feesh by MoonTheSadFisher (Apache 2.0, Sleepy-Panda/Feesh), namely from
 * version 1.13.0 - the one installed here. What is read are the name tags Hypixel puts above
 * each creature: "[Lv600] symbols Name 69M/100M heart". Whoever stands within a radius of 30 blocks (the
 * Reindrake always counts) is part of the loot share and goes into the list - provided it is in the selection
 * ({@code /shoki seacreatures}, HP column).
 *
 * <p>Three differences from Feesh, all intentional: the symbols left of the name and the heart after the
 * health points are missing, the order is selectable, and the names are in the colour of their rarity
 * (can be switched off - then the colours of the name tag as there). Everything else is as there: the colours of the
 * health points, the star for the shuriken, the red indicator "[Immune 4s]".
 *
 * <p>Immune: some creatures take hardly any damage in the first five seconds. Feesh infers this from
 * the entity being young and only just having been seen - so "not accurate to the second".
 */
public final class SeaCreatureHp {

    /** This is how far the loot share reaches - whoever stands farther away gets nothing */
    static final double RANGE = 30.0;
    /** Check every five ticks, as in Feesh */
    private static final int SCAN_TICKS = 5;
    private static final int CLEANUP_TICKS = 30 * 20;
    /** This long a creature once seen stays in memory */
    private static final long SEEN_MILLIS = 6 * 60 * 1000L;
    private static final int IMMUNITY_TICKS = 20 * 5;
    private static final long IMMUNITY_MILLIS = 5000L;

    /** Who takes hardly any damage in the first few seconds - the list from Feesh */
    private static final Set<String> IMMUNE = Set.of(
            "Fiery Scuttler", "Thunder", "Vanquisher", "Yeti", "Alligator", "Blue Ringed Octopus",
            "Wiki Tiki", "Titanoboa", "Abyssal Miner", "The Loch Emperor", "Nessie", "Water Hydra",
            "Phantom Fisher", "Grim Reaper", "Great White Shark", "Frog Prince", "Silkbreeze",
            "Giant Isopod");

    /**
     * Who is in the list without your own choice: Feesh's default (1.13.0), twenty-eight of them.
     * Everything not in it is off by default.
     */
    private static final Set<String> DEFAULT_ON = Set.of(
            "Abyssal Miner", "Alligator", "Blue Ringed Octopus", "Bloated Mithril Grubber", "Carrot King",
            "Fiery Scuttler", "Frog Prince", "Giant Isopod", "Great White Shark", "Grim Reaper",
            "Jawbus Follower", "Lord Jawbus", "Nessie", "Nutcracker", "Phantom Fisher", "Plhlegblast",
            "Puddle Jumper", "Ragnarok", "Reindrake", "Silkbreeze", "The Loch Emperor", "Thunder",
            "Titanoboa", "Vanquisher", "Water Hydra", "Wiki Tiki", "Wiki Tiki Laser Totem", "Yeti");

    private static final Pattern FORMAT = Pattern.compile("§.");
    /** "Lv600] " - the actual name starts after the level; the colour codes in between are allowed */
    private static final Pattern AFTER_LEVEL = Pattern.compile("\\](?:§.)* ");
    private static final Pattern HEALTH = Pattern.compile("([0-9.,]+[kKmMbB]?)/([0-9.,]+[kKmMbB]?)\\s*❤");
    private static final Pattern NON_NAME = Pattern.compile("[^a-zA-Z\\s'-]");
    private static final Pattern HAS_LETTER = Pattern.compile("[A-Za-z0-9]");
    private static final Pattern HEART_WITH_CODES = Pattern.compile("(?:§.)*❤");
    /** A colour code or the reset - formats such as bold (§l) are not and stay */
    private static final Pattern COLOUR_OR_RESET = Pattern.compile("(?i)§[0-9a-fr]");

    /**
     * What a name tag yields.
     *
     * @param line     the line as the name tag draws it (name and rest together)
     * @param nameText only the name, with the colour codes of the tag
     * @param tail     everything after the name, with the state of the colour codes before it - so it keeps its colours even if it
     *                 was in one piece with the name in the tag and only inherited the colour from the name
     */
    record Parsed(int id, String name, String line, double hp, double maxHp, String nameText, String tail) {
    }

    /** What is in the list - including what is needed for sorting */
    public record Mob(int id, String name, String line, double hp, double maxHp, boolean immune,
                      int immuneSeconds, double distance, String nameText, String tail) {

        /** The finished line, with the red Immune indicator after it */
        public String display() {
            String base = coloured();
            if (!immune) return base;
            String timer = immuneSeconds > 0 ? " §f" + immuneSeconds + "s" : "";
            return base + " §c§l[Immune" + timer + "§c§l]";
        }

        /**
         * The name in the colour of its rarity - if the setting is on and the creature has one. Otherwise the line
         * as the name tag draws it.
         */
        private String coloured() {
            if (!cfg().rarityColours) return line;
            String code = rarityCode(name);
            return code == null ? line : paint(nameText, code) + tail;
        }
    }

    private static volatile List<Mob> shown = List.of();
    private static final Map<Integer, Long> seen = new HashMap<>();
    private static int ticks = 0;
    private static int cleanupTicks = 0;

    private SeaCreatureHp() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(SeaCreatureHp::tick);
    }

    private static SeaHpCategory cfg() {
        return ModConfig.INSTANCE.fishing.hp;
    }

    /** The lines as the list shows them - at most "Lines" of them */
    public static List<Mob> rows() {
        return shown;
    }

    public static boolean hasRows() {
        return !shown.isEmpty();
    }

    // ---- The selection ----

    /** Is this creature in the list? Without your own choice Feesh's default applies */
    public static boolean wants(SeaCreatures.Creature creature) {
        if (creature == null) return false;
        return cfg().picks.getOrDefault(creature.name(), DEFAULT_ON.contains(creature.name()));
    }

    public static void toggle(SeaCreatures.Creature creature) {
        if (creature == null) return;
        cfg().picks.put(creature.name(), !wants(creature));
        ModConfig.INSTANCE.saveNow();
    }

    /** How many of all of them (with the four that only occur here) are in the list */
    public static int pickedCount() {
        int n = 0;
        for (SeaCreatures.Creature c : SeaCreatures.withHpOnly()) {
            if (wants(c)) n++;
        }
        return n;
    }

    // ---- Tick ----

    private static void tick(Minecraft client) {
        if (!FeatureGate.seaHp()) {
            if (!shown.isEmpty()) shown = List.of();
            if (!seen.isEmpty()) seen.clear();
            return;
        }
        if (++cleanupTicks >= CLEANUP_TICKS) {
            cleanupTicks = 0;
            long now = System.currentTimeMillis();
            seen.values().removeIf(at -> now - at > SEEN_MILLIS);
        }
        if (++ticks < SCAN_TICKS) return;
        ticks = 0;

        if (client.level == null || client.player == null || !GameState.Server.isSkyblock()) {
            if (!shown.isEmpty()) shown = List.of();
            return;
        }
        try {
            scan(client);
        } catch (RuntimeException e) {
            // A name tag we do not know should not cripple the list
            ShokiMod.LOGGER.warn("[SeaHp] scan failed: {}", e.toString());
        }
    }

    private static void scan(Minecraft client) {
        Set<String> wanted = new HashSet<>();
        String map = GameState.Server.map;
        for (SeaCreatures.Creature c : SeaCreatures.withHpOnly()) {
            if (wants(c) && SeaCreatures.availableIn(c.name(), map)) wanted.add(c.name());
        }

        List<Parsed> found = new ArrayList<>();
        List<Double> distances = new ArrayList<>();
        // If nothing is being looked for here (no kind with HP in this area), the loop never finds anything: merely skipping it gives the same result
        for (Entity entity : wanted.isEmpty() ? List.<Entity>of() : client.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand stand) || stand.getCustomName() == null) continue;
            // Cheap first: a creature's name tag contains "Lv" - everything else drops out here
            String raw = stand.getCustomName().getString();
            if (!raw.contains("Lv")) continue;
            double distance = client.player.distanceTo(stand);
            // The Reindrake flies out of name tag range and comes back: it always counts
            if (distance > RANGE && !raw.contains("Reindrake")) continue;

            String formatted = legacy(stand.getCustomName());
            String plain = plainOf(formatted);
            if (wanted.isEmpty() || !mentions(plain, wanted)) continue;

            Parsed parsed = parse(stand.getId(), formatted, plain);
            if (parsed == null || !wanted.contains(parsed.name())) continue;
            found.add(parsed);
            distances.add(distance);
        }
        remember(found);

        List<Mob> mobs = new ArrayList<>(found.size());
        long now = System.currentTimeMillis();
        for (int i = 0; i < found.size(); i++) {
            mobs.add(withImmunity(client, found.get(i), distances.get(i), now));
        }
        mobs.sort(order(cfg().sort));

        int limit = Math.max(1, Math.min(20, cfg().maxRows));
        List<Mob> next = mobs.size() > limit ? new ArrayList<>(mobs.subList(0, limit)) : mobs;
        if (joined(shown, next)) sound();
        shown = List.copyOf(next);
    }

    private static boolean mentions(String plain, Set<String> names) {
        for (String name : names) {
            if (plain.contains(name)) return true;
        }
        return false;
    }

    /** Whoever shows up for the first time is noted - the Immune indicator depends on it */
    private static void remember(List<Parsed> found) {
        long now = System.currentTimeMillis();
        for (Parsed p : found) {
            int mobId = p.id() - 1;
            Long at = seen.get(mobId);
            if (at == null || now - at > SEEN_MILLIS) seen.put(mobId, now);
        }
    }

    private static Mob withImmunity(Minecraft client, Parsed p, double distance, long now) {
        boolean immune = false;
        int seconds = 0;

        if (IMMUNE.contains(p.name())) {
            Entity mob = client.level.getEntity(p.id() - 1);
            int age = mob == null ? 0 : mob.tickCount;
            long first = seen.getOrDefault(p.id() - 1, 0L);
            immune = age <= IMMUNITY_TICKS && now - first <= IMMUNITY_MILLIS;
            seconds = immune ? Math.max(1, (int) Math.ceil((IMMUNITY_TICKS - age) / 20.0)) : 0;
        }
        // Nessie flees at half health and is invulnerable while doing so - without a time, it has none
        if ("Nessie".equals(p.name()) && nessieRunsAway(client, p)) {
            immune = true;
            seconds = 0;
        }
        return new Mob(p.id(), p.name(), p.line(), p.hp(), p.maxHp(), immune, seconds, distance, p.nameText(), p.tail());
    }

    private static boolean nessieRunsAway(Minecraft client, Parsed p) {
        Entity mob = client.level.getEntity(p.id() - 1);
        if (!(mob instanceof Sniffer sniffer)) return false;
        return sniffer.getScale() != 2.0f && p.hp() == p.maxHp() * 0.5;
    }

    /**
     * Should a sound play? Yes, when the list gets longer - not when only the Reindrake is added:
     * it keeps flying out of name tag range and coming back.
     */
    static boolean joined(List<Mob> before, List<Mob> after) {
        if (after.size() <= before.size()) return false;
        Set<String> known = new HashSet<>();
        for (Mob m : before) known.add(m.name());
        for (Mob m : after) {
            if (!known.contains(m.name()) && !"Reindrake".equals(m.name())) return true;
        }
        return false;
    }

    // ---- Order ----

    static Comparator<Mob> order(SeaHpSort sort) {
        Comparator<Mob> byHp = Comparator.comparingDouble(Mob::hp);
        if (sort == SeaHpSort.HIGHEST_RARITY) {
            return Comparator.comparingInt((Mob m) -> -SeaCreatures.rarityRank(m.name())).thenComparing(byHp);
        }
        return byHp;
    }

    // ---- Reading the name tag ----

    /**
     * The name tag as text with colour codes.
     *
     * A reset precedes every segment: the segments of a component inherit nothing from each other,
     * but a text with codes does - without the reset the bold of one segment would stick
     * in the next.
     */
    static String legacy(Component text) {
        StringBuilder sb = new StringBuilder();
        text.visit((Style style, String part) -> {
            sb.append("§r");
            TextColor color = style.getColor();
            if (color != null) {
                int rgb = color.getValue();
                // 26.2: ChatFormatting.isColor()/getColor()/getChar() are gone; the mapping colour -> code
                // comes from TextColor.fromLegacyFormat(), and toString() of a ChatFormatting is "§c"
                for (ChatFormatting f : ChatFormatting.values()) {
                    TextColor legacy = TextColor.fromLegacyFormat(f);
                    if (legacy != null && legacy.getValue() == rgb) {
                        sb.append(f);
                        break;
                    }
                }
            }
            if (style.isObfuscated()) sb.append("§k");
            if (style.isBold()) sb.append("§l");
            if (style.isStrikethrough()) sb.append("§m");
            if (style.isUnderlined()) sb.append("§n");
            if (style.isItalic()) sb.append("§o");
            sb.append(part);
            return Optional.empty();
        }, Style.EMPTY);
        return sb.toString();
    }

    private static String plainOf(String formatted) {
        return FORMAT.matcher(formatted).replaceAll("");
    }

    /**
     * Read a name tag - or null if it is not that of a creature.
     *
     * Built after Feesh 1.13.0: it must contain "[Lv" and a heart (only the Puddle Jumper has none).
     * The name is what comes before the health points, without symbols and without "Corrupted".
     *
     * @param formatted the tag with colour codes
     * @param plain     the same without
     */
    static Parsed parse(int id, String formatted, String plain) {
        if (plain == null || plain.isEmpty() || !plain.contains("[Lv") || !plain.contains("]")) return null;
        if (!plain.contains("❤") && !plain.contains("Puddle Jumper")) return null;

        String cleaned = formatted
                .replace("§e﴾ ", "")
                .replace(" §e﴿", "")
                .replace("§5§ka", "")
                .trim();
        String[] parts = AFTER_LEVEL.split(cleaned, 2);
        if (parts.length < 2) return null;
        String shortName = parts[1].replace("Corrupted ", "");

        String[] tokens = shortName.split(" ");
        int hpAt = -1;
        for (int i = 0; i < tokens.length; i++) {
            if (plainOf(tokens[i]).contains("/")) {
                hpAt = i;
                break;
            }
        }
        int nameEnd = hpAt >= 0 ? hpAt : tokens.length;

        // The symbols left of the name: a word without a letter before it
        List<String> nameTokens = new ArrayList<>();
        for (int i = 0; i < nameEnd; i++) {
            if (!plainOf(tokens[i]).isBlank()) nameTokens.add(tokens[i]);
        }
        if (!nameTokens.isEmpty() && !HAS_LETTER.matcher(plainOf(nameTokens.get(0))).find()) nameTokens.remove(0);
        if (nameTokens.isEmpty()) return null;

        String base = NON_NAME.matcher(plainOf(String.join(" ", nameTokens))).replaceAll("").trim();
        if (base.isEmpty()) return null;

        double hp = 0.0;
        double maxHp = 0.0;
        Matcher m = HEALTH.matcher(plainOf(shortName));
        if (m.find()) {
            hp = number(m.group(1));
            maxHp = number(m.group(2));
        }

        String nameText = String.join(" ", nameTokens);
        StringBuilder tail = new StringBuilder();
        if (hpAt >= 0) {
            // Without the heart: "§a69M§f/§a100M" instead of "§a69M§f/§a100M§c❤"
            String lives = HEART_WITH_CODES.matcher(tokens[hpAt]).replaceAll("");
            // Before each segment goes what applied at its position: if it was in the same segment as the name in the tag, it inherited its
            // colour - and that is replaced when the name is coloured
            if (!plainOf(lives).isBlank()) tail.append(' ').append(stateBefore(tokens, hpAt)).append(lives);
            // The shuriken's star stays; whatever else comes after the heart does not
            for (int i = hpAt + 1; i < tokens.length; i++) {
                if (plainOf(tokens[i]).contains("✯")) tail.append(' ').append(stateBefore(tokens, i)).append(tokens[i]);
            }
        }
        return new Parsed(id, base, nameText + tail, hp, maxHp, nameText, tail.toString());
    }

    /**
     * The colour codes that apply after this text: the last colour code and the formats after it.
     *
     * The game calculates it the same way when drawing: a reset clears everything, a colour code clears the formats before it.
     */
    static String stateAfter(String text) {
        String colour = "";
        StringBuilder formats = new StringBuilder();
        for (int i = 0; i + 1 < text.length(); i++) {
            if (text.charAt(i) != '§') continue;
            char code = Character.toLowerCase(text.charAt(++i));
            if (code == 'r') {
                colour = "";
                formats.setLength(0);
            } else if ((code >= '0' && code <= '9') || (code >= 'a' && code <= 'f')) {
                colour = "§" + code;
                formats.setLength(0);
            } else if ("klmno".indexOf(code) >= 0) {
                formats.append('§').append(code);
            }
        }
        return "§r" + colour + formats;
    }

    /** The colour codes that apply before the word with this number */
    private static String stateBefore(String[] tokens, int index) {
        return stateAfter(String.join(" ", java.util.Arrays.copyOfRange(tokens, 0, index)));
    }

    /**
     * The colour code of this creature's rarity, or null.
     *
     * The colour is in the table (SeaCreatures) and there it is Hypixel's rarity colour: common white, uncommon green, rare
     * blue, epic purple, legendary gold, mythic pink. Whoever is not in the table - the four that are only seen and whose rarity is only
     * assumed - has none and keeps the colours of its name tag.
     */
    static String rarityCode(String name) {
        SeaCreatures.Creature creature = SeaCreatures.byName(name);
        if (creature == null) return null;
        // 26.2: ChatFormatting.isColor()/getColor()/getChar() are gone - as in legacy() via TextColor.fromLegacyFormat,
        // and toString() of a ChatFormatting is "§c"
        for (ChatFormatting f : ChatFormatting.values()) {
            TextColor legacy = TextColor.fromLegacyFormat(f);
            if (legacy != null && legacy.getValue() == creature.colour()) return f.toString();
        }
        return null;
    }

    /**
     * Put the name into this colour: every colour code in the text becomes this one, and after every reset it applies again. Formats such as bold
     * stay. It is also placed at the front once more, in case the text carries no code at all.
     */
    static String paint(String text, String code) {
        return code + COLOUR_OR_RESET.matcher(text).replaceAll(match ->
                java.util.regex.Matcher.quoteReplacement(match.group().equalsIgnoreCase("§r") ? "§r" + code : code));
    }

    /** "69M", "6.3M", "521.8k", "75,000" -> number */
    static double number(String text) {
        String t = text.replace(",", "").trim();
        if (t.isEmpty()) return 0.0;
        double factor = 1.0;
        char last = Character.toLowerCase(t.charAt(t.length() - 1));
        if (last == 'k') factor = 1_000.0;
        else if (last == 'm') factor = 1_000_000.0;
        else if (last == 'b') factor = 1_000_000_000.0;
        if (factor != 1.0) t = t.substring(0, t.length() - 1);
        try {
            // Rounded to whole health points: 521.8 * 1000 is not exactly 521800 in floating point
            return Math.round(Double.parseDouble(t) * factor);
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    // ---- Sound ----

    private static void sound() {
        SeaHpCategory c = cfg();
        if (!c.sound) return;
        play();
    }

    /** The sound, whether it is on or not - the button in the settings */
    public static void play() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        String file = cfg().soundFile;
        if (file != null && !file.isBlank() && GardenReminder.soundExists(file.trim())) {
            CustomSoundPlayer.play(file.trim(), AlertVolume.factor(), SeaCreatureHp.class);
            return;
        }
        // As in Feesh when nothing is chosen: the experience orb sound
        com.shokiteufel.shokimod.util.ModSound.play(client.player, SoundEvents.EXPERIENCE_ORB_PICKUP, AlertVolume.factor(), 1.0f);
    }

    /** Two example lines for the HUD editor when nothing is nearby */
    public static List<String> sample() {
        return List.of(
                "§c§lJawbus Follower §a3M§f/§a3M",
                "§d§lLord Jawbus §a1M§f/§a2M");
    }

    /** For the trial: set the list directly */
    static void setShownForTest(List<Mob> mobs) {
        shown = List.copyOf(mobs);
    }
}
