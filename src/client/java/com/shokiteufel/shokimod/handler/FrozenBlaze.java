package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;

/**
 * Traegt der Spieler das ganze Frozen-Blaze-Set? Davon haengen die Funktionen im Reiter Fishing > Frozen Blaze ab.
 *
 * Herkunft: Feesh (Apache-2.0, MoonTheSadFisher), {@code utils/PlayerUtils.kt} ({@code isInFrozenBlaze}). Uebernommen ist die Regel: Alle vier
 * Ruestungsplaetze tragen ein Stueck der Frozen Blaze - erkannt an der Kennung {@code FROZEN_BLAZE_HELMET/CHESTPLATE/LEGGINGS/BOOTS}, ersatzweise
 * am Namen - und das alle fuenf Ticks, nicht bei jeder Abfrage. Nachgebaut in Java; anders ist nur, dass das Ergebnis ausserhalb der Funktion
 * nirgends gebraucht wird: Ist keine der Funktionen an, liest der Tick gar nichts.
 */
public final class FrozenBlaze {

    private static final int CHECK_TICKS = 5;
    private static final String[] PIECE_IDS = {
            "FROZEN_BLAZE_HELMET", "FROZEN_BLAZE_CHESTPLATE", "FROZEN_BLAZE_LEGGINGS", "FROZEN_BLAZE_BOOTS"};
    private static final String[] PIECE_NAMES = {
            "frozen blaze helmet", "frozen blaze chestplate", "frozen blaze leggings", "frozen blaze boots"};
    private static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private static boolean wearing = false;
    private static int ticks = 0;

    private FrozenBlaze() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(FrozenBlaze::tick);
    }

    private static void tick(Minecraft client) {
        if (!FeatureGate.frozenBlaze()) {
            wearing = false;
            seen = false;
            return;
        }
        boolean wasWearing = wearing;
        if (++ticks >= CHECK_TICKS) {
            ticks = 0;
            wearing = client.player != null && fullSet(client.player);
        }
        // Die Aura-Uhr laeuft auch, wenn nur die Lautstaerke sie braucht (Frozen Blaze > Quiet other sounds)
        if (ModConfig.INSTANCE.fishing.frozenBlaze.auraTimer || FeatureGate.auraSounds()) {
            Player player = client.player;
            if (player == null) {
                seen = false;
            } else {
                observe(wearing, wasWearing, player.getYRot(), player.getXRot(), player.getX(), player.getY(), player.getZ(), nowMillis());
            }
        }
    }

    // ------------------------------------------------------------------ Aura-Zeitgeber

    /**
     * So lange wirkt die Frozen Blazing Aura nach der letzten Bewegung: dreissig Sekunden. Danach ist sie aus, bis man sich wieder bewegt.
     *
     * Herkunft: Riccio Fishing Utils (GPL-3.0, Ricciow/RiccioFishingUtils-Modern, "Frozen Blaze aura timer", Version 1.20.2). Von dort stammt die
     * Regel: Die Aura braucht beides - eine Bewegung der Blickrichtung (Maus) UND eine des Koerpers -, jeweils innerhalb der dreissig Sekunden;
     * die Restzeit ist die kuerzere der beiden. Wird nur der Blick bewegt, laeuft die Koerper-Uhr ab, und umgekehrt. Beim Anlegen des Sets
     * beginnen beide Uhren von vorn. Wie genau Hypixel das prueft, ist hier nicht nachgesehen. Die Umsetzung ist eigene Arbeit (Java, eine
     * Beobachtung je Tick, nachrechenbar ohne Spiel), und der Wortlaut der Anzeige ist ein eigener.
     */
    static final long AURA_MILLIS = 30_000L;

    /** Wann sich zuletzt der Blick, wann zuletzt der Koerper bewegt hat (Uhr: {@link #nowMillis()}) */
    private static long lookedAt = 0L;
    private static long movedAt = 0L;
    /** Gibt es schon eine Stellung vom letzten Tick, mit der verglichen werden kann? */
    private static boolean seen = false;
    private static float lastYaw;
    private static float lastPitch;
    private static double lastX;
    private static double lastY;
    private static double lastZ;

    /** Eine gleichmaessige Uhr, die auch bei einer Umstellung der Systemzeit nicht springt */
    private static long nowMillis() {
        return System.nanoTime() / 1_000_000L;
    }

    /**
     * Der Stand dieses Ticks. Blick und Koerper werden getrennt verglichen: Aendert sich die Blickrichtung, ist die Blick-Uhr neu; aendert sich der Ort, die
     * Koerper-Uhr. Das erste Mal nach einem Neustart der Beobachtung (kein Spieler, Funktion war aus) wird nur die Stellung gemerkt.
     */
    static void observe(boolean wearingNow, boolean wasWearing, float yaw, float pitch, double x, double y, double z, long now) {
        // Frisch angelegt: beide Uhren beginnen mit voller Zeit
        if (wearingNow && !wasWearing) {
            lookedAt = now;
            movedAt = now;
        }
        if (seen) {
            if (yaw != lastYaw || pitch != lastPitch) lookedAt = now;
            if (x != lastX || y != lastY || z != lastZ) movedAt = now;
        }
        lastYaw = yaw;
        lastPitch = pitch;
        lastX = x;
        lastY = y;
        lastZ = z;
        seen = true;
    }

    /** Wie lange die Aura noch wirkt: dreissig Sekunden abzueglich der laengeren der beiden Ruhezeiten, nie unter null und nie ueber dreissig */
    static long auraLeftMillis(long now, long lookedAt, long movedAt) {
        long idle = Math.max(now - lookedAt, now - movedAt);
        return Math.min(AURA_MILLIS, Math.max(0L, AURA_MILLIS - idle));
    }

    /** Ganze Sekunden fuer die Anzeige, aufgerundet: 0 heisst, die Aura ist aus */
    static int auraSeconds(long leftMillis) {
        return (int) ((Math.max(0L, leftMillis) + 999L) / 1000L);
    }

    /** Die Sekunden, die die Aura jetzt noch wirkt (0 = aus) */
    public static int auraSecondsLeft() {
        return auraSeconds(auraLeftMillis(nowMillis(), lookedAt, movedAt));
    }

    /** Wirkt die Blazing Aura gerade? Nur mit dem ganzen Set und solange noch Zeit auf der Uhr ist. Rein - das Set und die Restzeit kommen herein */
    static boolean auraActive(boolean wearingSet, long leftMillis) {
        return wearingSet && leftMillis > 0L;
    }

    /** Wirkt die Blazing Aura gerade (Set an, Zeit auf der Uhr)? Fuer die Lautstaerke beim Angeln */
    public static boolean auraActive() {
        return auraActive(wearing, auraLeftMillis(nowMillis(), lookedAt, movedAt));
    }

    /** Nur fuer Tests: Beobachtung und Uhren zuruecksetzen */
    static void auraReset() {
        seen = false;
        lookedAt = 0L;
        movedAt = 0L;
    }

    /** Nur fuer Tests: die beiden Uhren, wie {@link #auraLeftMillis} sie braucht */
    static long lookedAtForTests() {
        return lookedAt;
    }

    static long movedAtForTests() {
        return movedAt;
    }

    /** Traegt der Spieler gerade das ganze Set? Nur zuverlaessig, solange eine der Funktionen an ist - sonst bleibt es falsch */
    public static boolean isWearing() {
        return wearing;
    }

    /** Sollen fremde Spieler gerade ausgeblendet werden? */
    public static boolean hidesPlayers() {
        return wearing && ModConfig.INSTANCE.fishing.frozenBlaze.hidePlayers;
    }

    /**
     * Die Schadenszahl, die ueber einem getroffenen Mob schwebt: ein Ruestungsstaender mit einem Namen, der nur aus einer Zahl besteht, davor und danach hoechstens ein
     * Stern oder ein paar Zeichen (Schwert, Pluszeichen, Herz, Pferd, Komet, ...). Beispiele: "86761", "1234567" mit Sternen links und rechts.
     *
     * Herkunft: SkyHanni (LGPL-2.1), {@code DamageIndicatorManager.isDamageSplash} - dort steht dieselbe Beobachtung als Muster
     * ({@code damagePattern}); hier selbst hingeschrieben, mit denselben Zeichen, weil es die Form ist, in der Hypixel die Namen schickt. Die Kommas
     * der Tausender fallen vorher weg, und eine Zahl, die aelter als 300 Ticks ist, ist keine Schadenszahl mehr (die schweben nur kurz).
     */
    private static final java.util.regex.Pattern DAMAGE = java.util.regex.Pattern.compile(
            "[✧✯]?\\d+[⚔+✧❤♞☄✷ﬗ✯]*");
    private static final int DAMAGE_MAX_AGE_TICKS = 300;

    /**
     * Soll dieser Ruestungsstaender nicht gezeichnet werden, weil er eine Schadenszahl traegt? Vom Einsprung in {@code EntityRenderer.shouldRender}
     * fuer jede Figur in jedem Bild gerufen - erst die billigen Schalter, dann der Name.
     */
    public static boolean hidesDamage(ArmorStand stand) {
        if (!wearing || !ModConfig.INSTANCE.fishing.frozenBlaze.hideDamage) return false;
        if (stand.tickCount > DAMAGE_MAX_AGE_TICKS || !stand.hasCustomName()) return false;
        Component name = stand.getCustomName();
        if (name == null) return false;
        String text = name.getString();
        if (text.isEmpty()) return false;
        return DAMAGE.matcher(text.replaceAll("§.", "").replace(",", "")).matches();
    }

    /**
     * "LOOT SHARE You received 2 Titanoboa Shards for assisting CuzImCrzz!" - die Zeile, die jeder Kill der Party in der Naehe bringt.
     *
     * Herkunft: Feesh, {@code features/chat/HideLootshareMessages.kt}: Dort steht dieselbe Zeile als Muster
     * ({@code LOOTSHARE_ASSIST_PATTERN}), und nur die Zeilen "for assisting" werden ausgeblendet. Hier zusaetzlich die Schreibweise, die
     * Hypixel heute verwendet (ein Ausrufezeichen hinter "LOOT SHARE", ein Zaehler in Klammern am Ende) - dieselbe, die auch der
     * Rare-Loot-Leser und der Jagd-Zaehler kennen. Die Zeilen "from ... catching ..." bleiben.
     */
    private static final java.util.regex.Pattern LOOTSHARE_ASSIST = java.util.regex.Pattern.compile(
            "^LOOT SHARE!? +You received .+ for assisting [A-Za-z0-9_]{1,16}!?(?: *[(][0-9]+[)])?$");

    /**
     * Soll diese Chatzeile ausgeblendet werden? Der Aufruf kommt fuer jede Zeile - erst die billigen Schalter, dann der Text.
     * Die Zeile ist ohne Farbcodes zu uebergeben.
     */
    public static boolean hidesLootshare(String unformatted) {
        if (!wearing || !ModConfig.INSTANCE.fishing.frozenBlaze.hideLootshare) return false;
        return unformatted != null && LOOTSHARE_ASSIST.matcher(unformatted.trim()).matches();
    }

    /** Der Anfang jeder Zeile des NPC "Tribe Member": "[NPC] Tribe Member: ..." - klein geschrieben, verglichen wird ohne Beachtung der Schreibweise */
    private static final String TRIBE_MEMBER = "[npc] tribe member:";

    /**
     * Soll diese Chatzeile ausgeblendet werden, weil der NPC "Tribe Member" spricht? Der Aufruf kommt fuer jede Zeile - erst die billigen
     * Schalter, dann der Text. Die Zeile ist ohne Farbcodes zu uebergeben. Gemeint ist die Zeile, die auch eine Chat-Regel mit dem Filter
     * "[NPC] Tribe Member:" trifft; gesucht wird aber nur am Zeilenanfang, damit ein Spieler, der den Satz im Chat anfuehrt, nicht verschwindet.
     */
    public static boolean hidesTribeMember(String unformatted) {
        if (!wearing || !ModConfig.INSTANCE.fishing.frozenBlaze.hideTribeMember) return false;
        return isTribeMemberLine(unformatted);
    }

    /**
     * "The Agarimoo's fumes are damaging you!" - mit oder ohne den Zaehler einer Chat-Mod am Ende ("(134)"). Wunsch des Users (4.12., Bild der Zeile zwischen Angelmeldungen): "die Nachricht auch
     * mit hiden, einfach bei dem Punkt von Tribe Member Chat Msg Hide mit rein". Der Apostroph darf der gerade oder der typografische sein.
     */
    private static final java.util.regex.Pattern AGARIMOO_FUMES = java.util.regex.Pattern.compile(
            "^The Agarimoo['\u2019]s fumes are damaging you!(?: *[(][0-9]+[)])?$", java.util.regex.Pattern.CASE_INSENSITIVE);

    /**
     * Rein: Gehoert diese Zeile (ohne Farbcodes) zu "Hide Tribe Member"? Eine Zeile des NPC "Tribe Member" (am Anfang der Zeile, ohne Beachtung der Schreibweise) oder die Zeile "The Agarimoo's
     * fumes are damaging you!" (die ganze Zeile).
     */
    static boolean isTribeMemberLine(String unformatted) {
        if (unformatted == null) return false;
        String line = unformatted.trim();
        return line.toLowerCase(Locale.ROOT).startsWith(TRIBE_MEMBER) || AGARIMOO_FUMES.matcher(line).matches();
    }

    /**
     * "Apodosis has sent you a trade request. Click here to accept!" - der Name wechselt, davor kann ein Rang stehen ("[VIP] Apodosis ..."); am Ende kann der Zaehler einer Chat-Mod stehen
     * "(70)". Wunsch des Users (4.12., zwei Bilder: die Anfrage und "The /trade request from [VIP] Apodosis expired!"): Im Set kommen beim Angeln solche Anfragen dazwischen.
     */
    private static final java.util.regex.Pattern TRADE_REQUEST = java.util.regex.Pattern.compile(
            "^(?:\\[[^\\]]+\\] )?[A-Za-z0-9_]{1,16} has sent you a trade request\\. Click here to accept!(?: *[(][0-9]+[)])?$");
    /** "The /trade request from [VIP] Apodosis expired!" - mit oder ohne Rang, mit oder ohne Zaehler */
    private static final java.util.regex.Pattern TRADE_EXPIRED = java.util.regex.Pattern.compile(
            "^The /trade request from (?:\\[[^\\]]+\\] )?[A-Za-z0-9_]{1,16} expired!(?: *[(][0-9]+[)])?$");

    /** Rein: Ist das eine der beiden Zeilen zu einer Handelsanfrage (die Anfrage selbst, oder dass sie abgelaufen ist)? Die Zeile ohne Farbcodes */
    static boolean isTradeRequestLine(String unformatted) {
        if (unformatted == null) return false;
        String line = unformatted.trim();
        return TRADE_REQUEST.matcher(line).matches() || TRADE_EXPIRED.matcher(line).matches();
    }

    /**
     * Soll diese Chatzeile ausgeblendet werden, weil sie eine Handelsanfrage meldet? Der Aufruf kommt fuer jede Zeile - erst die billigen Schalter, dann der Text. Die Zeile ist ohne
     * Farbcodes zu uebergeben. Nur diese zwei Zeilen: die Anfrage und "expired"; ein eigener Handel, eine Zusage oder ein Spieler, der den Satz im Chat anfuehrt, bleibt (verglichen wird die
     * ganze Zeile).
     */
    public static boolean hidesTradeRequests(String unformatted) {
        if (!wearing || !ModConfig.INSTANCE.fishing.frozenBlaze.hideTradeRequests) return false;
        return isTradeRequestLine(unformatted);
    }

    static boolean fullSet(Player player) {
        for (EquipmentSlot slot : SLOTS) {
            if (!isPiece(player.getItemBySlot(slot))) return false;
        }
        return true;
    }

    /** Ein Stueck der Frozen Blaze? Kennung zuerst, sonst der Name - wie bei Feesh, fuer jeden Platz eines der vier Stuecke */
    public static boolean isPiece(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        String id = SkyBlockItems.idOf(stack);
        if (id != null) {
            for (String piece : PIECE_IDS) {
                if (piece.equals(id)) return true;
            }
        }
        String name = stack.getHoverName().getString().replaceAll("§.", "").toLowerCase(Locale.ROOT);
        for (String piece : PIECE_NAMES) {
            if (name.contains(piece)) return true;
        }
        return false;
    }
}
