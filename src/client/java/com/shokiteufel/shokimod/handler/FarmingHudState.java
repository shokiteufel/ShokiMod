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
 * The state behind the Farming HUD (Garden > Farming HUD, since 2.12.9): yaw and pitch, the hits on crop blocks (BPS and the total) and the speed.
 *
 * <p>The user's request (Dec 6): "please look how SH reads yaw, pitch + BPS and make a kind of Performance HUD for farming out of it (Garden -> Farming Hud)". Looked up in SkyHanni
 * ({@code GardenYawAndPitch}, {@code GardenCropSpeed}, {@code GardenBpsTracker}, {@code MovementSpeedDisplay}) and Skyblocker ({@code FarmingHud}, {@code FarmingHudWidget}; both read from
 * the clone):
 * <ul>
 *   <li><b>Yaw/Pitch:</b> both read the player itself, every frame or every tick; SkyHanni converts the yaw to -180 to 180 ({@link FarmingAngles#wrapYaw}), shows it only with a
 *       farming tool in hand and hides it after five seconds without movement.</li>
 *   <li><b>BPS:</b> SkyHanni counts the left-clicks on a crop plant (a hook in the game's click paths: a hit on a new block), not the blocks that the server
 *       removes; the same block in a row counts once, young plants (age 0) not at all. Skyblocker counts the block breaks the client itself makes. Here SkyHanni's way applies
 *       ({@link AttackBlockCallback}: it fires on every new block, also with a held hit), so that the cactus with the Cactus Knife, which the server clears, counts too.</li>
 *   <li><b>Speed:</b> SkyHanni's {@code MovementSpeedDisplay} (distance per tick times 20), here averaged over half a second ({@link PlayerSpeed}).</li>
 * </ul>
 *
 * <p>A feature of its own, not one of the 26.3 migration ({@link FeatureGate#farmingHud()}), off by default. Calculations only happen in the Garden.
 */
public final class FarmingHudState {

    /** For this long after the last hit the box still counts as "farming", even with a tool that the list does not know */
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

    // ------------------------------------------------------------------ pure (for checks)

    /**
     * Does this hit count? Only on a crop ({@link FarmingBlocks#counts}), and not on the same block as the last counted hit (SkyHanni: {@code lastLocation == position}).
     * {@code posKey} is {@code BlockPos.asLong()}. If it counts, it goes into the BPS window, into the total and into the time of the last hit.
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

    /** Forget everything: on entering and leaving the Garden, and in checks */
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

    /** Only for checks: pretend the player is standing in the Garden (otherwise the tick determines that) */
    static void enterGardenForTest() {
        wasInGarden = true;
    }

    static long blocks() {
        return blocks;
    }

    static double bps(long now) {
        return RATE.perSecond(now);
    }

    // ------------------------------------------------------------------ called by the game

    /** Is the player in the Garden? (area from the tab list: "Garden" or "The Garden") */
    public static boolean inGarden() {
        return ShoppingListText.isGarden(GameState.Server.map);
    }

    /**
     * Should the box be drawn now (without the HUD editor)? In the Garden - and, as long as "Only with a farming tool" is on, only with a farming tool in hand or shortly after
     * the last hit (that way it also shows with a tool that the list does not know yet).
     */
    public static boolean activeNow(long now) {
        if (!inGarden()) return false;
        if (!cfg().onlyWithTool) return true;
        return holding || (lastBreakAt > 0 && now - lastBreakAt < RECENT_BREAK_MILLIS);
    }

    /** The values, now */
    public static FarmingHudLines.Values values(long now) {
        return new FarmingHudLines.Values(yaw, pitch, RATE.perSecond(now), blocks, SPEED.blocksPerSecond());
    }

    /** The example in the HUD editor */
    public static FarmingHudLines.Values sample() {
        return new FarmingHudLines.Values(-45.0f, 2.5f, 11.3, 1234L, 5.6);
    }

    /** The clock of the last tick: the box is rebuilt with every tick (the angles follow the mouse), not at a quarter-second rate */
    public static long tickTime() {
        return ticks;
    }

    private static void tick(Minecraft client) {
        // First keep counting, even outside the Garden: the buffered box (SafariHud) only rebuilds when this number changes - in the HUD editor outside the Garden it otherwise never would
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
        // First the cheap part: outside the Garden (or without the box) no block is looked at
        if (!wasInGarden || !FeatureGate.farmingHud()) return;
        BlockState state = level.getBlockState(pos);
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        if (!FarmingBlocks.isCrop(path)) return;
        countBreak(path, ageOf(state), pos.asLong(), System.currentTimeMillis());
    }

    /** The age of a block (wheat, carrots, cocoa ...), or -1 if it has none (melon, mushrooms, wild rose ...) */
    private static int ageOf(BlockState state) {
        Property<?> property = state.getBlock().getStateDefinition().getProperty("age");
        return property instanceof IntegerProperty age ? state.getValue(age) : -1;
    }
}
