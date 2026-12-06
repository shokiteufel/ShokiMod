package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.garden.BlockRate;
import com.shokiteufel.shokimod.garden.FarmingAngles;
import com.shokiteufel.shokimod.garden.FarmingBlocks;
import com.shokiteufel.shokimod.garden.FarmingHudLines;
import com.shokiteufel.shokimod.garden.PlayerSpeed;
import com.shokiteufel.shokimod.garden.ShoppingListText;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * Der Stand hinter dem Farming HUD (Garden > Farming HUD, seit 2.12.9): Yaw und Pitch, die Schlaege auf Erntebloecke (BPS und die Summe) und das Tempo.
 *
 * <p>Wunsch des Users (6.12.): "guck bitte wie SH Yaw, Pitch + BPS ausliest und bring eine art vom Performance HUD fuer Farming raus (Garden -> Farming Hud)". Nachgesehen bei SkyHanni
 * ({@code GardenYawAndPitch}, {@code GardenCropSpeed}, {@code GardenBpsTracker}, {@code MovementSpeedDisplay}) und Skyblocker ({@code FarmingHud}, {@code FarmingHudWidget}; beide am Klon
 * gelesen):
 * <ul>
 *   <li><b>Yaw/Pitch:</b> beide lesen den Spieler selbst, jedes Bild bzw. jeden Tick; SkyHanni rechnet den Yaw auf -180 bis 180 um ({@link FarmingAngles#wrapYaw}), zeigt ihn nur mit einem
 *       Farming-Werkzeug in der Hand und blendet ihn nach fuenf Sekunden ohne Bewegung aus.</li>
 *   <li><b>BPS:</b> SkyHanni zaehlt die Linksklicks auf einen Erntestock (ein Haken in den Klick-Wegen des Spiels: ein Schlag auf einen neuen Block), nicht die Bloecke, die der Server
 *       entfernt; derselbe Block hintereinander zaehlt einmal, junge Pflanzen (Alter 0) gar nicht. Skyblocker zaehlt die Abbrueche, die der Client selbst macht. Hier gilt SkyHannis Weg
 *       ({@link AttackBlockCallback}: er feuert bei jedem neuen Block, auch beim gehaltenen Schlag), damit auch der Kaktus mit dem Cactus Knife zaehlt, den der Server abraeumt.</li>
 *   <li><b>Tempo:</b> SkyHannis {@code MovementSpeedDisplay} (Weg je Tick mal 20), hier gemittelt ueber eine halbe Sekunde ({@link PlayerSpeed}).</li>
 * </ul>
 *
 * <p>Eigene Funktion, keine der 26.3-Umstellung ({@link FeatureGate#farmingHud()}), von Haus aus aus. Gerechnet wird nur im Garden.
 */
public final class FarmingHudState {

    /** So lange nach dem letzten Schlag gilt der Kasten noch als "beim Farmen", auch mit einem Werkzeug, das die Liste nicht kennt */
    private static final long RECENT_BREAK_MILLIS = 5000L;

    private static final BlockRate RATE = new BlockRate();
    private static final PlayerSpeed SPEED = new PlayerSpeed();

    private static boolean hasLast = false;
    private static long lastKey = 0L;
    private static long blocks = 0L;
    private static long lastBreakAt = 0L;
    private static boolean holding = false;
    private static boolean wasInGarden = false;
    private static long ticks = 0L;
    private static float yaw = 0f;
    private static float pitch = 0f;

    private FarmingHudState() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(FarmingHudState::tick);
        AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> {
            onAttack(level, pos);
            return InteractionResult.PASS;
        });
    }

    private static ModConfig.GardenFarmingHudCategory cfg() {
        return ModConfig.INSTANCE.garden.farmingHud;
    }

    // ------------------------------------------------------------------ rein (fuer Pruefungen)

    /**
     * Zaehlt dieser Schlag? Nur auf ein Erntestueck ({@link FarmingBlocks#counts}), und nicht auf denselben Block wie der letzte gezaehlte Schlag (SkyHanni: {@code lastLocation == position}).
     * {@code posKey} ist {@code BlockPos.asLong()}. Zaehlt er, geht er ins Fenster der BPS, in die Summe und in die Zeit des letzten Schlags.
     */
    static boolean countBreak(String blockPath, int age, long posKey, long now) {
        if (!FarmingBlocks.counts(blockPath, age)) return false;
        if (hasLast && lastKey == posKey) return false;
        hasLast = true;
        lastKey = posKey;
        RATE.record(now);
        blocks++;
        lastBreakAt = now;
        return true;
    }

    /** Alles vergessen: beim Betreten und beim Verlassen des Gartens, und in Pruefungen */
    static void reset() {
        RATE.clear();
        RATE.window(BlockRate.DEFAULT_WINDOW_MILLIS);
        SPEED.clear();
        hasLast = false;
        lastKey = 0L;
        blocks = 0L;
        lastBreakAt = 0L;
        holding = false;
        wasInGarden = false;
    }

    /** Nur fuer Pruefungen: so tun, als stuende der Spieler im Garten (das stellt sonst der Tick fest) */
    static void enterGardenForTest() {
        wasInGarden = true;
    }

    static long blocks() {
        return blocks;
    }

    static double bps(long now) {
        return RATE.perSecond(now);
    }

    // ------------------------------------------------------------------ vom Spiel gerufen

    /** Steht der Spieler im Garden? (Gebiet aus der Tab-Liste: "Garden" oder "The Garden") */
    public static boolean inGarden() {
        return ShoppingListText.isGarden(GameState.Server.map);
    }

    /**
     * Soll der Kasten jetzt gezeichnet werden (ohne den HUD-Editor)? Im Garden - und, solange "Only with a farming tool" an ist, nur mit einem Farming-Werkzeug in der Hand oder kurz nach
     * dem letzten Schlag (so zeigt er sich auch mit einem Werkzeug, das die Liste noch nicht kennt).
     */
    public static boolean activeNow(long now) {
        if (!inGarden()) return false;
        if (!cfg().onlyWithTool) return true;
        return holding || (lastBreakAt > 0 && now - lastBreakAt < RECENT_BREAK_MILLIS);
    }

    /** Die Werte, jetzt */
    public static FarmingHudLines.Values values(long now) {
        return new FarmingHudLines.Values(yaw, pitch, RATE.perSecond(now), blocks, SPEED.blocksPerSecond());
    }

    /** Das Beispiel im HUD-Editor */
    public static FarmingHudLines.Values sample() {
        return new FarmingHudLines.Values(-45.0f, 2.5f, 11.3, 1234L, 5.6);
    }

    /** Die Uhr des letzten Ticks: der Kasten wird mit jedem Tick neu gebaut (die Winkel laufen mit der Maus), nicht im Viertelsekundentakt */
    public static long tickTime() {
        return ticks;
    }

    private static void tick(Minecraft client) {
        // Zuerst weiterzaehlen, auch ausserhalb des Gartens: Der gepufferte Kasten (SafariHud) baut sich nur neu, wenn sich diese Zahl aendert - im HUD-Editor ausserhalb des Gartens sonst nie
        ticks++;
        if (!FeatureGate.farmingHud() || client.player == null || !GameState.Server.isSkyblock() || !inGarden()) {
            if (wasInGarden) reset();
            return;
        }
        if (!wasInGarden) {
            reset();
            wasInGarden = true;
        }
        ModConfig.GardenFarmingHudCategory c = cfg();
        RATE.window(c.bpsSeconds * 1000L);
        var player = client.player;
        yaw = FarmingAngles.wrapYaw(player.getYRot());
        pitch = player.getXRot();
        holding = FarmingBlocks.isFarmingTool(SkyBlockItems.idOf(player.getMainHandItem()));
        if (c.showSpeed) SPEED.sample(player.getX(), player.getZ());
        else SPEED.clear();
    }

    private static void onAttack(Level level, BlockPos pos) {
        // Erst der billige Teil: ausserhalb des Gartens (oder ohne den Kasten) wird kein Block angesehen
        if (!wasInGarden || !FeatureGate.farmingHud()) return;
        BlockState state = level.getBlockState(pos);
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        if (!FarmingBlocks.isCrop(path)) return;
        countBreak(path, ageOf(state), pos.asLong(), System.currentTimeMillis());
    }

    /** Das Alter eines Blocks (Weizen, Karotten, Kakao ...), oder -1, wenn er keines hat (Melone, Pilze, Wildrose ...) */
    private static int ageOf(BlockState state) {
        Property<?> property = state.getBlock().getStateDefinition().getProperty("age");
        return property instanceof IntegerProperty age ? state.getValue(age) : -1;
    }
}
