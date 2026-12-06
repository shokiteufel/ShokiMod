package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.render.EntityHighlightManager;
import com.shokiteufel.shokimod.render.WorldTextRenderer;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Dojo > Force helper (Idee und Regeln von Skyblocker, ForceTestHelper): Im Test of Force verschwindet jeder Zombie nach gut zehn Sekunden, ein Treffer setzt
 * die Zeit zurueck, und Zombies mit einem Minus im Namen kosten Punkte. Der Helfer schreibt die Restzeit in Sekunden ueber jeden Zombie (gruen, ab einer Sekunde
 * gelb, bei null rot) und umrandet die Minus-Zombies rot.
 *
 * Die Zeit je Zombie wird beim ersten Sehen gestartet und bei einem Schlag des Spielers erneuert (Fabric: AttackEntityCallback). Gemerkt werden nur die Nummern
 * der Zombies, nicht die Zombies selbst - sonst hielte die Liste nach dem Test noch die ganze Welt fest.
 */
public final class DojoForce {

    /** Wie lange ein Zombie lebt, bevor er verschwindet, und wie lange nach einem Treffer wieder (Skyblocker: 10100 ms) */
    static final long LIFETIME_MS = 10_100L;
    /** Der Umriss der Minus-Zombies (rot) */
    private static final int NEGATIVE_RGB = 0xFF0000;
    /** Die Farben der Zeit (ARGB): gruen, gelb, rot wie die Chatfarben */
    private static final int GREEN = 0xFF55FF55;
    private static final int YELLOW = 0xFFFFFF55;
    private static final int RED = 0xFFFF5555;
    /** Die Zeit beginnt nur fuer einen Zombie, der beim ersten Sehen so nah ist (Bloecke waagrecht, senkrecht) - wie bei Skyblocker */
    private static final double SPAWN_NEAR_SQR = 50.0 * 50.0;
    private static final double SPAWN_NEAR_Y = 5.0;

    /** Das Ende der Zeit (Millisekunden der Uhr) je Nummer eines Zombies */
    private static final Map<Integer, Long> expiresAt = new HashMap<>();
    private static int generation = -1;

    private static final int LOG_MAX = 12;
    private static int logged = 0;
    private static String lastLog = "";

    private DojoForce() {
    }

    // ------------------------------------------------------------------ rein

    /** Kostet dieser Zombie Punkte? Sein Name hat ein Minus (Skyblocker); Farbcodes zaehlen nicht */
    static boolean isNegative(String name) {
        return DojoNames.plain(name).indexOf('-') >= 0;
    }

    /** Wie viele Sekunden noch bis zum Ende; nie unter null */
    static float secondsLeft(long expires, long now) {
        return Math.max((expires - now) / 1000f, 0f);
    }

    /** Der Text zur Zeit: eine Stelle nach dem Komma, immer mit Punkt */
    static String text(float seconds) {
        return String.format(Locale.ROOT, "%.1f", seconds);
    }

    /** Die Farbe zur Zeit: ueber einer Sekunde gruen, darunter bis null gelb, bei null rot */
    static int colour(float seconds) {
        if (seconds > 1f) return GREEN;
        if (seconds > 0f) return YELLOW;
        return RED;
    }

    /** Beginnt die Zeit eines Zombies: nur wenn er noch keine hat. Gibt zurueck, ob sie neu begonnen hat */
    static boolean track(int id, long now) {
        return expiresAt.putIfAbsent(id, now + LIFETIME_MS) == null;
    }

    /** Ein Schlag setzt die Zeit zurueck - nur bei einem Zombie, dessen Zeit schon laeuft. Gibt zurueck, ob sie zurueckgesetzt wurde */
    static boolean hit(int id, long now) {
        if (!expiresAt.containsKey(id)) return false;
        expiresAt.put(id, now + LIFETIME_MS);
        return true;
    }

    /** Das Ende der Zeit eines Zombies, oder null, wenn er keine hat (fuer den Test) */
    static Long expiresAtOf(int id) {
        return expiresAt.get(id);
    }

    static void clear() {
        expiresAt.clear();
    }

    /** Ein neuer Test (oder ein Ende) macht alle Nummern ungueltig: Die Spiel-Nummern werden wiederverwendet. Gibt zurueck, ob geleert wurde */
    static boolean syncGeneration(int current) {
        if (current == generation) return false;
        generation = current;
        expiresAt.clear();
        return true;
    }

    // ------------------------------------------------------------------ Spiel

    /** Laeuft der Helfer gerade: eingeschaltet, in der Arena und im Test of Force? */
    public static boolean active() {
        return FeatureGate.dojoForce() && DojoState.inArena() && DojoState.challenge() == DojoState.Challenge.FORCE;
    }

    /** Ein Schlag des Spielers auf ein Wesen: bei einem Zombie des Tests beginnt seine Zeit von vorn. Einmal beim Start der Mod angemeldet */
    public static void register() {
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (entity instanceof Zombie && active()) hit(entity.getId(), System.currentTimeMillis());
            return InteractionResult.PASS;
        });
    }

    /** Die Zeiten fuehren und die Minus-Zombies umranden. Aus dem Tick der Mob-Markierung gerufen, einmal je Tick */
    public static void mark(Minecraft client) {
        if (client == null || client.level == null || client.player == null || !active()) return;
        syncGeneration(DojoState.generation());

        long now = System.currentTimeMillis();
        DojoNames.Scene scene = DojoNames.scan(client);
        Set<Integer> present = new HashSet<>();
        int negative = 0;
        int named = 0;
        for (Zombie zombie : scene.zombies()) {
            int id = zombie.getId();
            present.add(id);
            if (!expiresAt.containsKey(id) && nearEnough(client, zombie)) track(id, now);
            String name = DojoNames.nameAbove(zombie, scene.stands());
            if (!name.isEmpty()) named++;
            if (isNegative(name)) {
                EntityHighlightManager.markGlow(zombie, NEGATIVE_RGB);
                negative++;
            }
        }
        // Wer nicht mehr da ist, hat auch keine Zeit mehr
        expiresAt.keySet().retainAll(present);
        log(scene.zombies().size(), named, negative, scene);
    }

    private static boolean nearEnough(Minecraft client, Entity zombie) {
        double dx = zombie.getX() - client.player.getX();
        double dz = zombie.getZ() - client.player.getZ();
        return dx * dx + dz * dz < SPAWN_NEAR_SQR && Math.abs(zombie.getY() - client.player.getY()) < SPAWN_NEAR_Y;
    }

    /** Die Zeit ueber jeden Zombie schreiben. Aus dem Bild gerufen (WorldTextRenderMixin), damit sie nicht ruckelt */
    public static void emitLabels(Minecraft client, float partialTicks) {
        if (client == null || client.level == null || expiresAt.isEmpty() || !active()) return;
        long now = System.currentTimeMillis();
        for (Map.Entry<Integer, Long> entry : expiresAt.entrySet()) {
            Entity zombie = client.level.getEntity(entry.getKey());
            if (zombie == null || zombie.isRemoved()) continue;
            float seconds = secondsLeft(entry.getValue(), now);
            Vec3 pos = zombie.getEyePosition(partialTicks);
            WorldTextRenderer.renderGizmoLabelAt(text(seconds), pos, colour(seconds));
        }
    }

    /** Das Protokoll: wenn sich der Stand aendert, hoechstens zwolfmal; ohne Namen stehen ein paar aus der Naehe dabei, damit ein anderes Format sichtbar wird */
    private static void log(int zombies, int named, int negative, DojoNames.Scene scene) {
        if (logged >= LOG_MAX) return;
        String key = zombies + "/" + named + "/" + negative + "/" + expiresAt.size();
        if (key.equals(lastLog)) return;
        lastLog = key;
        logged++;
        String sample = named == 0 ? DojoNames.sample(scene.stands()) : "";
        ShokiMod.LOGGER.info("[Dojo] Force: {} zombies, {} timers, {} with a name, {} negative (outlined){}", zombies, expiresAt.size(), named, negative, sample);
    }
}
