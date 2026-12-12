package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.ParticlesCategory.HideMode;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.function.Function;

/**
 * Hides the particles of individual items - if desired only one's own, if desired those of all players.
 *
 * What has been measured (particle recorder, file shokimod-particles.log) is:
 * - Divan armor: dust in orange (1,0.6,0) and white (1,1,1), permanently and without right-click, within 0.3 to 1.3 blocks
 *   around the body - when running up to about 3, because the server's position lags behind;
 * - Flaming Flay: dust in yellow (1,1,0) and red (1,0,0), only after the right-click, as a beam;
 * - Spades (measured with the Deific Spade): after the right-click the trail to the burrow of three types:
 *   enchant (count 10, speed -2), firework (count 1, speed 0) and dripping_lava (count 2, speed -0.5).
 *
 * How far beam and trail reach is not stated in the first measurements: there the recorder only counted particles
 * up to eight blocks away, and the beams reach about fourteen blocks, the trail up to the burrow. The distances
 * of the rules are therefore generous (Flay 48, spades 256 blocks): type, count, speed, the long-distance flag and the
 * window after one's own right-click already narrow it down enough.
 * - Wither blades (measured with the Hyperion): after the right-click (Wither Impact) an explosion at one's own position
 *   (explosion, count 8, speed 8) and a ring of witch (count 1, speed 0) at a distance of 0.9 to 2.3 blocks.
 * All these packets are "long" (the server has set the long-distance flag) and have no offset apart from the color.
 * For dust: count 0, speed 1, size 1 - one particle per packet.
 *
 * White is the most general color and also comes from other sources. Therefore dust in white is only hidden if
 * a Divan wearer stands nearby. This is an approximation, not a proof: in a crowd a white particle of another
 * source next to a Divan wearer may disappear along with it.
 *
 * A further item is added by giving it a rule in {@link #RULES} here and a switch in the setting -
 * the types, distances and identifiers come from a measurement with the recorder.
 *
 * Decisions are made only in the main thread: the packet first arrives in the network thread and is then put onto the main
 * thread, and only there may the world be read.
 */
public final class ParticleHider {

    /** For this long after a right-click the trail or the beam counts as one's own */
    private static final long USE_WINDOW_MILLIS = 3_500L;
    /** How far a color channel (0 to 255) may deviate - rounding along the way, no different color scheme */
    private static final int COLOUR_TOLERANCE = 3;
    private static final double SPEED_TOLERANCE = 0.011;
    /** This many errors within one second, then hiding rests briefly instead of producing an error with every packet */
    private static final int FAILURES_BEFORE_PAUSE = 20;
    private static final long FAILURE_WINDOW_MILLIS = 1_000L;
    private static final long PAUSE_MILLIS = 10_000L;
    /** This many errors are written into the log with their full stack trace, after that only the pauses */
    private static final int FAILURES_LOGGED_IN_FULL = 3;

    /**
     * What a particle looks like: type, count, speed and - for dust - the color as 0xRRGGBB (otherwise -1).
     * Count and speed are those of the packets, not those of the particles in the game.
     */
    private record Look(String type, int count, double speed, int rgb) {

        static Look dust(int rgb) {
            return new Look("dust", 0, 1.0, rgb);
        }

        static Look of(String type, int count, double speed) {
            return new Look(type, count, speed, -1);
        }
    }

    /** Who carries the particles: a piece of armor with this identifier (beginning) or an item in hand / on right-click */
    private enum Source { WORN, HELD }

    /**
     * An item with its particles.
     *
     * @param name   how it appears in the count
     * @param mode   which switch belongs to it
     * @param source whether the item is worn or held in hand
     * @param ids    the SkyBlock identifiers: for armor the beginning, for items the whole identifier
     * @param radius how close to the wearer a particle has to be, in blocks
     * @param looks  the types of particles that belong to the item
     */
    private static final class Rule {
        final String name;
        final Function<ModConfig.ParticlesCategory, HideMode> mode;
        final Source source;
        final List<String> ids;
        final double radius;
        final List<Look> looks;
        int hidden = 0;
        /** How many packets of this rule were pushed through because of "Show always" */
        int forced = 0;

        Rule(String name, Function<ModConfig.ParticlesCategory, HideMode> mode, Source source, List<String> ids,
             double radius, List<Look> looks) {
            this.name = name;
            this.mode = mode;
            this.source = source;
            this.ids = ids;
            this.radius = radius;
            this.looks = looks;
        }
    }

    private static final List<Rule> RULES = List.of(
            new Rule("Flay", c -> c.flayMode, Source.HELD, List.of("FLAMING_FLAY"), 48.0,
                    List.of(Look.dust(0xFFFF00), Look.dust(0xFF0000))),
            new Rule("Divan", c -> c.divanMode, Source.WORN, List.of("DIVAN_"), 4.0,
                    List.of(Look.dust(0xFF9900), Look.dust(0xFFFFFF))),
            new Rule("Spade", c -> c.spadeMode, Source.HELD,
                    List.of("ANCESTRAL_SPADE", "ARCHAIC_SPADE", "DEIFIC_SPADE"), 256.0,
                    List.of(Look.of("enchant", 10, -2.0), Look.of("firework", 1, 0.0), Look.of("dripping_lava", 2, -0.5))),
            // Wither Impact of the blades Hyperion, Astraea, Scylla and Valkyrie. Measured with the Hyperion; the other three share
            // the ability and are assumed to be the same. The measurement (radius 8) showed nothing farther than 2.3 blocks away
            new Rule("Hyperion", c -> c.hyperionMode, Source.HELD,
                    List.of("HYPERION", "ASTRAEA", "SCYLLA", "VALKYRIE"), 16.0,
                    List.of(Look.of("explosion", 8, 8.0), Look.of("witch", 1, 0.0))));

    /** The four armor slots - created once instead of a new array for every "is he wearing it?" question */
    private static final EquipmentSlot[] ARMOUR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    /**
     * The name per particle type ("dust", "enchant"), as the rules write it.
     *
     * It used to be rebuilt for every packet: the identifier from the registry as text, then "minecraft:" taken out. The type is
     * a fixed object of the game and its name does not change - so once per type. Only in the main thread (decide makes the decision there).
     */
    private static final IdentityHashMap<ParticleType<?>, String> TYPE_NAMES = new IdentityHashMap<>();

    static String typeName(ParticleType<?> type) {
        String name = TYPE_NAMES.get(type);
        if (name == null) {
            name = String.valueOf(BuiltInRegistries.PARTICLE_TYPE.getKey(type)).replace("minecraft:", "");
            TYPE_NAMES.put(type, name);
        }
        return name;
    }

    /** Errors in the current one-second window, which starts with the first error */
    private static int failures = 0;
    private static long windowStart = 0L;
    private static int failuresTotal = 0;
    private static long pausedUntil = 0L;
    private static boolean failureTold = false;

    private ParticleHider() {
    }

    /** How many particles of the rule with this name have been hidden since startup - for the recorder and the check */
    public static int hidden(String rule) {
        for (Rule r : RULES) if (r.name.equals(rule)) return r.hidden;
        return 0;
    }

    public static int hiddenFlay() {
        return hidden("Flay");
    }

    public static int hiddenDivan() {
        return hidden("Divan");
    }

    public static int hiddenSpade() {
        return hidden("Spade");
    }

    public static int hiddenHyperion() {
        return hidden("Hyperion");
    }

    public static int forced(String rule) {
        for (Rule r : RULES) if (r.name.equals(rule)) return r.forced;
        return 0;
    }

    /** "Divan 40" - what was pushed through because of "Show always"; empty if nothing yet */
    public static String forcedSummary() {
        StringBuilder out = new StringBuilder();
        for (Rule r : RULES) {
            if (r.forced == 0) continue;
            if (out.length() > 0) out.append(", ");
            out.append(r.name).append(' ').append(r.forced);
        }
        return out.toString();
    }

    /** "Flay 3, Divan 0, Spade 12" - or empty if nothing has been hidden yet */
    public static String hiddenSummary() {
        StringBuilder out = new StringBuilder();
        boolean any = false;
        for (Rule r : RULES) {
            if (out.length() > 0) out.append(", ");
            out.append(r.name).append(' ').append(r.hidden);
            if (r.hidden > 0) any = true;
        }
        return any ? out.toString() : "";
    }

    /** What should happen to a packet */
    public enum Action {
        /** Nothing: the packet goes its way */
        NONE,
        /** Discard: the item is set to "Hide own" or "Hide all" and the packet belongs to it */
        HIDE,
        /** Show despite everything: the item is set to "Show always" - even if Sodium Extra switches off the type */
        FORCE
    }

    /** Discard? (Only the decision "discard"; "Show always" is a no here) */
    public static boolean shouldHide(ClientboundLevelParticlesPacket packet) {
        return decide(packet) == Action.HIDE;
    }

    /**
     * What should happen to this packet. From the mixin on {@code handleParticleEvent} - runs for every particle packet,
     * so the cheap checks first.
     *
     * "Show always" applies to the item as a whole, not only to one's own: whoever wants to see the sparks of the Divan armor
     * also wants to see those of others. Assignment works as with "Hide all" - a foreign particle of the same type that fits
     * no wearer stays untouched.
     */
    public static Action decide(ClientboundLevelParticlesPacket packet) {
        // Fire Veil Overlay (IQ tab): while one's own ring is drawn, the game's flames are removed
        if (isFireVeilFlame(packet)) return Action.HIDE;
        // Slayer > Spawn particles: hide the particles with which a boss appears, or always show them despite Sodium Extra
        Action spawn = SlayerSpawnParticles.decide(packet);
        if (spawn != Action.NONE) return spawn;
        ModConfig.ParticlesCategory cfg = ModConfig.INSTANCE.particles;
        if (!anyOn(cfg)) return Action.NONE;

        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null || !client.isSameThread()) return Action.NONE;
        // A mark from the previous packet must not remain
        ParticleForce.disarm();
        // After a series of errors hiding rests for a few seconds - the player's setting stays as it is
        if (pausedUntil != 0L) {
            if (System.currentTimeMillis() < pausedUntil) return Action.NONE;
            pausedUntil = 0L;
        }
        // A switch for the visuals must never make the game itself crash
        try {
            if (!ParticlePacketView.overrideLimiter(packet)) return Action.NONE;
            // What the packet looks like: type, count, speed and - for dust - the color. Here as individual values, not as
            // a new Look object per packet; a type that no rule knows (dust only in size 1) passes through untouched
            ParticleOptions options = ParticlePacketView.particle(packet);
            String type = typeName(options.getType());
            int rgb = -1;
            if (options instanceof DustParticleOptions dust) {
                if (Math.abs(dust.getScale() - 1.0f) > 0.01f) return Action.NONE;
                rgb = dustRgb(dust.getColor().x(), dust.getColor().y(), dust.getColor().z());
            }
            int count = ParticlePacketView.count(packet);
            double speed = ParticlePacketView.maxSpeed(packet);
            for (Rule rule : RULES) {
                HideMode mode = rule.mode.apply(cfg);
                if (mode == null || mode == HideMode.SHOW) continue;
                if (!matches(rule, type, count, speed, rgb)) continue;
                if (mode == HideMode.ALWAYS) {
                    if (belongs(client, packet, rule, HideMode.ALL)) {
                        rule.forced++;
                        return Action.FORCE;
                    }
                } else if (belongs(client, packet, rule, mode)) {
                    rule.hidden++;
                    return Action.HIDE;
                }
            }
            return Action.NONE;
        } catch (RuntimeException | LinkageError e) {
            failed(e);
            return Action.NONE;
        }
    }

    /**
     * An error while checking a packet: this one packet passes through untouched.
     *
     * Until 2.1.15 this set all four switches to "Show" and saved that too - the player suddenly saw their choice gone
     * (reported: after a warp it said "Show" there again). Now the switches stay as the player set them; a series
     * of errors (twenty within one second) only disables hiding for a few seconds. The error is in the log, and once per startup also in chat,
     * so that it can be reported without a log file.
     */
    private static void failed(Throwable e) {
        long now = System.currentTimeMillis();
        if (now - windowStart > FAILURE_WINDOW_MILLIS) {
            windowStart = now;
            failures = 0;
        }
        failuresTotal++;
        if (failuresTotal <= FAILURES_LOGGED_IN_FULL) {
            ShokiMod.LOGGER.warn("[Particles] checking a particle packet failed ({} so far) - this packet is left alone, your settings stay", failuresTotal, e);
        }
        if (++failures >= FAILURES_BEFORE_PAUSE) {
            failures = 0;
            pausedUntil = now + PAUSE_MILLIS;
            ShokiMod.LOGGER.warn("[Particles] {} failures within a second - hiding rests for {} s, your settings stay", FAILURES_BEFORE_PAUSE, PAUSE_MILLIS / 1000L);
        }
        if (failureTold) return;
        failureTold = true;
        Minecraft client = Minecraft.getInstance();
        Component line = Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal("Particle hiding hit an error (" + e.getClass().getSimpleName()
                        + ") and left one particle alone. Your settings are unchanged. Details: latest.log, line \"[Particles] checking a particle packet failed\".")
                        .withStyle(ChatFormatting.GRAY));
        client.execute(() -> {
            if (client.player != null) client.player.sendSystemMessage(line);
        });
    }

    /**
     * Is this a flame that the Fire Veil Overlay should displace? First the cheap time comparison: outside the nine seconds
     * after a throw the packet costs nothing further. As in IQ it applies to every flame that arrives in this time - also to those
     * of other players.
     */
    private static boolean isFireVeilFlame(ClientboundLevelParticlesPacket packet) {
        if (!FireVeil.hidesDefaultFlames(System.currentTimeMillis())) return false;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || !client.isSameThread()) return false;
        try {
            return ParticlePacketView.particle(packet).getType() == net.minecraft.core.particles.ParticleTypes.FLAME;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    private static boolean anyOn(ModConfig.ParticlesCategory cfg) {
        for (Rule rule : RULES) {
            HideMode mode = rule.mode.apply(cfg);
            if (mode != null && mode != HideMode.SHOW) return true;
        }
        return false;
    }

    /** The color of a dust particle as 0xRRGGBB, from the three components between 0 and 1 */
    static int dustRgb(float red, float green, float blue) {
        int r = Math.round(red * 255f);
        int g = Math.round(green * 255f);
        int b = Math.round(blue * 255f);
        return (r << 16) | (g << 8) | b;
    }

    /** Does a particle of this appearance (type, count, speed, color or -1) belong to the rule? */
    private static boolean matches(Rule rule, String type, int count, double speed, int rgb) {
        for (Look wanted : rule.looks) {
            if (!wanted.type().equals(type) || wanted.count() != count) continue;
            if (Math.abs(wanted.speed() - speed) > SPEED_TOLERANCE) continue;
            if (wanted.rgb() >= 0 && !sameColour(wanted.rgb(), rgb)) continue;
            return true;
        }
        return false;
    }

    /** For the check: the name of the first rule to which a particle of this appearance belongs - or null */
    static String ruleFor(String type, int count, double speed, int rgb) {
        for (Rule rule : RULES) if (matches(rule, type, count, speed, rgb)) return rule.name;
        return null;
    }

    private static boolean sameColour(int wanted, int rgb) {
        if (rgb < 0) return false;
        return Math.abs(((rgb >> 16) & 0xFF) - ((wanted >> 16) & 0xFF)) <= COLOUR_TOLERANCE
                && Math.abs(((rgb >> 8) & 0xFF) - ((wanted >> 8) & 0xFF)) <= COLOUR_TOLERANCE
                && Math.abs((rgb & 0xFF) - (wanted & 0xFF)) <= COLOUR_TOLERANCE;
    }

    private static boolean within(Player player, ClientboundLevelParticlesPacket packet, double radius) {
        return player.distanceToSqr(ParticlePacketView.x(packet), ParticlePacketView.y(packet),
                ParticlePacketView.z(packet)) <= radius * radius;
    }

    /**
     * Does the particle belong to me (switch "own") or to any player around me (switch "all")?
     *
     * Worn armor: I am wearing it, and the particle is close. Held item: I have just used it - or, with
     * "all", any player is holding it in hand, and the particle is close to them.
     */
    private static boolean belongs(Minecraft client, ClientboundLevelParticlesPacket packet, Rule rule, HideMode mode) {
        Player me = client.player;
        if (rule.source == Source.WORN) {
            if (within(me, packet, rule.radius) && wears(me, rule.ids)) return true;
            if (mode != HideMode.ALL) return false;
            for (Player player : client.level.players()) {
                if (player != me && within(player, packet, rule.radius) && wears(player, rule.ids)) return true;
            }
            return false;
        }
        boolean justUsed = rule.ids.contains(ParticleTracer.lastUseItem())
                && System.currentTimeMillis() - ParticleTracer.lastUseAt() <= USE_WINDOW_MILLIS;
        if (justUsed && within(me, packet, rule.radius)) return true;
        if (mode != HideMode.ALL) return false;
        for (Player player : client.level.players()) {
            if (within(player, packet, rule.radius) && rule.ids.contains(idOf(player.getMainHandItem()))) return true;
        }
        return false;
    }

    /** Is the player wearing at least one piece whose identifier starts like this? */
    private static boolean wears(Player player, List<String> prefixes) {
        for (EquipmentSlot slot : ARMOUR) {
            String id = idOf(player.getItemBySlot(slot));
            if (id == null) continue;
            for (String prefix : prefixes) if (id.startsWith(prefix)) return true;
        }
        return false;
    }

    private static String idOf(ItemStack stack) {
        return SkyBlockItems.idOf(stack);
    }
}
