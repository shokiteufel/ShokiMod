package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.SkyBlockItems;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Which particles come from which item?
 *
 * Hypixel sends every effect as a particle packet, and the packets do not reveal their origin: the packet of the Flaming
 * Flay, of an armor with Powder Coating and of a potion can look the same. Whoever wants to build a switch "hide particles of this
 * item" therefore has to know what distinguishes the sources - and that cannot be
 * guessed, only measured.
 *
 * The recorder groups the packets near you by their kind (type, color, count, speed, offset) and
 * writes a table into the log every two seconds: how often, at what distance, whether they came in the three seconds after
 * a right-click, and with it the item in hand and the armor worn. Whoever wears the armor without the item
 * and then uses the item without the armor sees from the two tables what separates the sources.
 *
 * The tables go into a file of their own, {@code logs/shokimod-particles.log} next to latest.log: whoever passes it on
 * sends only this one file and not the whole game log. The last table is written even if no
 * particle arrives after it.
 *
 * It is switched on in the settings in the "Particles" tab; the switch is not saved.
 */
public final class ParticleTracer {

    private static final long REPORT_MILLIS = 2_000L;
    private static final int REPORT_ROWS = 14;
    /** For this long after a right-click a particle counts as "came after it" */
    private static final long USE_WINDOW_MILLIS = 3_000L;
    /** A round does not remember more different kinds than this - a storm of particles should not fill up memory */
    private static final int MAX_ROWS = 500;
    private static final double DEFAULT_RADIUS = 16.0;
    private static final String LOG_NAME = "shokimod-particles.log";
    /** If the file is this big, it moves to shokimod-particles.old.log - a measurement is never that long */
    private static final long MAX_LOG_BYTES = 8L * 1024 * 1024;
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final class Row {
        int packets;
        int afterUse;
        double nearest = Double.MAX_VALUE;
        double farthest = 0.0;
        String held = "-";
        String where = "";
    }

    private static final Map<String, Row> rows = new LinkedHashMap<>();
    private static long lastReport = 0L;
    private static long lastUseAt = 0L;
    private static String lastUseItem = "-";
    /** Does this measurement already have its header line in the file? */
    private static boolean sessionOpen = false;
    private static boolean fileWarned = false;

    private ParticleTracer() {
    }

    /** On startup: remember right-clicks, so that each particle shows how long ago the last one was */
    public static void register() {
        // Only the main hand: after a right-click the server often also asks the empty off hand, and its "use"
        // would otherwise overwrite what was last used
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (hand == InteractionHand.MAIN_HAND) noteUse(player.getItemInHand(hand));
            return InteractionResult.PASS;
        });
        UseBlockCallback.EVENT.register((player, level, hand, hitResult) -> {
            if (hand == InteractionHand.MAIN_HAND) noteUse(player.getItemInHand(hand));
            return InteractionResult.PASS;
        });
        ClientTickEvents.END_CLIENT_TICK.register(ParticleTracer::tick);
    }

    /**
     * Every tick: a measurement that has ended is finalized, and the table that is still pending goes into the file.
     *
     * Without this a table would only be written if another particle arrives after it: if an effect stops, its
     * last table would stay in memory forever, and that is exactly the one one wanted to read.
     */
    private static void tick(Minecraft client) {
        // A "Show always" mark applies to at most one packet - should it ever remain, it ends here at the latest
        ParticleForce.disarm();
        ModConfig.LogsCategory cfg = ModConfig.INSTANCE.logs;
        if (!cfg.particleTracer) {
            if (sessionOpen) closeSession(client);
            return;
        }
        if (rows.isEmpty() || client.player == null) return;
        try {
            long now = System.currentTimeMillis();
            if (now - lastReport >= REPORT_MILLIS) {
                lastReport = now;
                report(client.player, now, false);
            }
        } catch (RuntimeException | LinkageError e) {
            cfg.particleTracer = false;
            ShokiMod.LOGGER.warn("[Particles] switched itself off after an error", e);
        }
    }

    /** The file next to latest.log */
    private static Path logFile() {
        return FabricLoader.getInstance().getGameDir().resolve("logs").resolve(LOG_NAME);
    }

    /** On the first entry of a measurement: header line into the file and the path once into chat */
    private static void ensureSession(Minecraft client) {
        if (sessionOpen) return;
        sessionOpen = true;
        String mod = FabricLoader.getInstance().getModContainer("shokimod")
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
        write("==== particle tracer on " + LocalDateTime.now().format(STAMP) + " - ShokiMod " + mod);
        tell(client, Component.literal("[ShokiMod] Particle log: " + logFile().toAbsolutePath()).withStyle(ChatFormatting.DARK_AQUA));
    }

    /** The measurement is off: whatever is still pending goes into the file, then the closing line */
    private static void closeSession(Minecraft client) {
        sessionOpen = false;
        try {
            if (!rows.isEmpty() && client.player != null) report(client.player, System.currentTimeMillis(), false);
        } catch (RuntimeException | LinkageError e) {
            ShokiMod.LOGGER.warn("[Particles] last table could not be written", e);
        }
        rows.clear();
        write("==== particle tracer off");
    }

    /**
     * A line with time of day at the end of the file.
     *
     * If the file is not writable, the line goes into the ordinary log - a measurement should not be lost
     * just because a folder is locked.
     */
    private static void write(String line) {
        try {
            Path file = logFile();
            Files.createDirectories(file.getParent());
            if (Files.exists(file) && Files.size(file) > MAX_LOG_BYTES) {
                Files.move(file, file.resolveSibling("shokimod-particles.old.log"), StandardCopyOption.REPLACE_EXISTING);
            }
            Files.writeString(file, LocalDateTime.now().format(CLOCK) + " " + line + System.lineSeparator(),
                    StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException | RuntimeException e) {
            ShokiMod.LOGGER.info("[Particles] {}", line);
            if (!fileWarned) {
                fileWarned = true;
                ShokiMod.LOGGER.warn("[Particles] cannot write {} - writing to the normal log instead", LOG_NAME, e);
            }
        }
    }

    /** A right-click with this item in hand */
    public static void noteUse(ItemStack stack) {
        lastUseAt = System.currentTimeMillis();
        lastUseItem = idOf(stack);
        DeployableCountdown.noteUse(lastUseItem);
        if (!ModConfig.INSTANCE.logs.particleTracer) return;
        ensureSession(Minecraft.getInstance());
        write("you used " + lastUseItem);
    }

    /** When the last right-click was (milliseconds) - the "Hide own" switch asks for it */
    public static long lastUseAt() {
        return lastUseAt;
    }

    /** With which item (SkyBlock identifier) the last right-click was, "-" if with none */
    public static String lastUseItem() {
        return lastUseItem;
    }

    /** From the mixin on {@code handleParticleEvent} - runs for every particle packet, so the cheap checks first */
    public static void onPacket(ClientboundLevelParticlesPacket packet) {
        ModConfig.LogsCategory cfg = ModConfig.INSTANCE.logs;
        if (!cfg.particleTracer) return;
        Minecraft client = Minecraft.getInstance();
        // The packet first arrives in the network thread and is then put onto the main thread: it is counted the second time
        if (client.player == null || !client.isSameThread()) return;
        // A debugging tool must never make the game itself crash
        try {
            trace(client, cfg, packet);
        } catch (RuntimeException | LinkageError e) {
            cfg.particleTracer = false;
            ShokiMod.LOGGER.warn("[Particles] switched itself off after an error", e);
            write("switched itself off after an error: " + e);
        }
    }

    private static void trace(Minecraft client, ModConfig.LogsCategory cfg, ClientboundLevelParticlesPacket packet) {
        Player player = client.player;
        double dx = ParticlePacketView.x(packet) - player.getX();
        double dy = ParticlePacketView.y(packet) - player.getY();
        double dz = ParticlePacketView.z(packet) - player.getZ();
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance > radius(cfg)) return;

        ensureSession(client);
        long now = System.currentTimeMillis();
        String key = signature(packet);
        Row row = rows.get(key);
        if (row == null) {
            if (rows.size() >= MAX_ROWS) return;
            row = new Row();
            row.held = idOf(player.getMainHandItem());
            row.where = String.format(Locale.ROOT, "(%+.1f,%+.1f,%+.1f)", dx, dy, dz);
            rows.put(key, row);
        }
        row.packets++;
        if (now - lastUseAt <= USE_WINDOW_MILLIS) row.afterUse++;
        row.nearest = Math.min(row.nearest, distance);
        row.farthest = Math.max(row.farthest, distance);

        if (now - lastReport >= REPORT_MILLIS) {
            lastReport = now;
            report(player, now, false);
        }
    }

    /** The kind of a packet in one line: the same appearance yields the same line */
    private static String signature(ClientboundLevelParticlesPacket packet) {
        ParticleOptions options = ParticlePacketView.particle(packet);
        String type = String.valueOf(BuiltInRegistries.PARTICLE_TYPE.getKey(options.getType())).replace("minecraft:", "");
        StringBuilder out = new StringBuilder(type);
        if (options instanceof DustParticleOptions dust) {
            out.append(String.format(Locale.ROOT, " rgb=(%.2f,%.2f,%.2f) scale=%.1f",
                    dust.getColor().x(), dust.getColor().y(), dust.getColor().z(), dust.getScale()));
        } else if (options instanceof DustColorTransitionOptions fade) {
            out.append(String.format(Locale.ROOT, " rgb=(%.2f,%.2f,%.2f)->(%.2f,%.2f,%.2f) scale=%.1f",
                    fade.getFromColor().x(), fade.getFromColor().y(), fade.getFromColor().z(),
                    fade.getToColor().x(), fade.getToColor().y(), fade.getToColor().z(), fade.getScale()));
        } else if (options instanceof ColorParticleOption color) {
            out.append(String.format(Locale.ROOT, " rgba=(%.2f,%.2f,%.2f,%.2f)",
                    color.getRed(), color.getGreen(), color.getBlue(), color.getAlpha()));
        }
        out.append(String.format(Locale.ROOT, " count=%d speed=%.3f off=(%.3f,%.3f,%.3f)",
                ParticlePacketView.count(packet), ParticlePacketView.maxSpeed(packet), ParticlePacketView.xDist(packet),
                ParticlePacketView.yDist(packet), ParticlePacketView.zDist(packet)));
        if (ParticlePacketView.overrideLimiter(packet)) out.append(" long");
        return out.toString();
    }

    /** The table since the last time into the log, the most frequent kind first - and then count from the start again */
    private static void report(Player player, long now, boolean toChat) {
        if (rows.isEmpty()) return;
        List<Map.Entry<String, Row>> sorted = new ArrayList<>(rows.entrySet());
        rows.clear();
        sorted.sort((a, b) -> Integer.compare(b.getValue().packets, a.getValue().packets));

        String lastUse = lastUseAt == 0L ? "never" : String.format(Locale.ROOT, "%s %.1fs ago", lastUseItem, (now - lastUseAt) / 1000.0);
        String header = "held=" + idOf(player.getMainHandItem()) + " worn=" + worn(player) + " lastUse=" + lastUse;
        write("---- " + header);
        String objects = objects(player);
        if (!objects.isEmpty()) write("objects near you: " + objects);
        String hidden = ParticleHider.hiddenSummary();
        if (!hidden.isEmpty()) write("hidden by your settings so far: " + hidden);
        String forced = ParticleHider.forcedSummary();
        if (!forced.isEmpty()) write("shown anyway (Show always) so far: " + forced + " (made by this mod: " + ParticleForce.created() + ")");
        Minecraft client = Minecraft.getInstance();
        if (toChat) tell(client, Component.literal("[ShokiMod] Particles near you, most often first:").withStyle(ChatFormatting.DARK_AQUA));
        int shown = 0;
        for (Map.Entry<String, Row> entry : sorted) {
            if (shown >= REPORT_ROWS) break;
            Row row = entry.getValue();
            String line = String.format(Locale.ROOT, "%dx %s dist=%.1f-%.1f afterUse=%d/%d firstAt=%s held=%s",
                    row.packets, entry.getKey(), row.nearest, row.farthest, row.afterUse, row.packets, row.where, row.held);
            write(line);
            if (toChat && shown < 6) tell(client, Component.literal(" " + line).withStyle(ChatFormatting.GRAY));
            shown++;
        }
        if (sorted.size() > shown) write("... and " + (sorted.size() - shown) + " more kinds");
    }

    /** Item models of the objects around you, with how often each one occurs */
    private static String objects(Player player) {
        Map<String, Integer> found = new LinkedHashMap<>();
        double reach = radius(ModConfig.INSTANCE.logs);
        for (net.minecraft.world.entity.Entity entity : player.level().getEntities(player, player.getBoundingBox().inflate(reach))) {
            String model = HideCosmetics.modelOf(entity);
            if (model != null) found.merge(entity.getClass().getSimpleName() + " " + model, 1, Integer::sum);
        }
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, Integer> e : found.entrySet()) {
            if (!out.isEmpty()) out.append("; ");
            out.append(e.getValue()).append("x ").append(e.getKey());
        }
        return out.toString();
    }

    /** The "Show" button: the table now, also into chat */
    public static void summary() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;
        if (rows.isEmpty()) {
            tell(client, Component.literal("[ShokiMod] No particles traced yet - is the tracer on?").withStyle(ChatFormatting.YELLOW));
            return;
        }
        lastReport = System.currentTimeMillis();
        report(client.player, lastReport, true);
    }

    private static String worn(Player player) {
        return "head=" + idOf(player.getItemBySlot(EquipmentSlot.HEAD))
                + ",chest=" + idOf(player.getItemBySlot(EquipmentSlot.CHEST))
                + ",legs=" + idOf(player.getItemBySlot(EquipmentSlot.LEGS))
                + ",feet=" + idOf(player.getItemBySlot(EquipmentSlot.FEET));
    }

    private static String idOf(ItemStack stack) {
        String id = SkyBlockItems.idOf(stack);
        return id == null ? "-" : id;
    }

    private static double radius(ModConfig.LogsCategory cfg) {
        try {
            return Math.max(1.0, Math.min(64.0, Double.parseDouble(cfg.particleRadius.trim())));
        } catch (RuntimeException e) {
            return DEFAULT_RADIUS;
        }
    }

    private static void tell(Minecraft client, Component line) {
        client.execute(() -> {
            if (client.player != null) client.player.sendSystemMessage(line);
        });
    }
}
