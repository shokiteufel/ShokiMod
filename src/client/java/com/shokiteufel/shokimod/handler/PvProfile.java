package com.shokiteufel.shokimod.handler;

import com.mojang.datafixers.util.Either;
import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.fishingprofit.FishingProfit;
import com.shokiteufel.shokimod.fishingprofit.Profile;
import com.shokiteufel.shokimod.scanner.CalcExport;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Future;

/**
 * The Bestiary for {@code /shoki fishingprofit} out of the mod SkyBlockPv ({@code /pv}): one window instead of nine menu pages.
 *
 * <p>As in {@link PvSacks} there is no reference to its classes, only reflection on public methods, and only while one of its windows is open (checked in the jar of 1.10.1 with javap):
 * {@code BasePvScreen.getProfile()}, there {@code getBestiaryData()} with the kills per mob and {@code getEssenceUpgrades()}, and {@code BestiaryCodecs.getData()} with the table of families.
 * If a name no longer matches, nothing happens but one entry in the log, and the game's own menu is still there. Only the player's own, selected profile is read.
 */
public final class PvProfile {

    private static final String PACKAGE = "me.owdding.skyblockpv.", TABLE = PACKAGE + "data.repo.BestiaryCodecs";
    private static final int SCAN_TICKS = 10;

    private static int ticks;
    private static boolean warned;

    private PvProfile() {
    }

    public static boolean installed() {
        return FabricLoader.getInstance().isModLoaded(PvSacks.MOD_ID);
    }

    public static boolean isWindow(Screen screen) {
        return screen != null && screen.getClass().getName().startsWith(PACKAGE);
    }

    public static void tick(Minecraft client) {
        Screen screen = client.gui.screen();
        if (client.player == null || !isWindow(screen) || !FishingProfit.inUse()) {
            ticks = 0;
            return;
        }
        if (ticks++ % SCAN_TICKS != 0) return;
        try {
            CalcExport.Viewer found = read(screen, client.player.getUUID(), Class.forName(TABLE, true, screen.getClass().getClassLoader()));
            if (found != null) CalcExport.take(client, found);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            if (warned) return;
            warned = true;
            ShokiMod.LOGGER.warn("[ShokiMod] Could not read the Bestiary of the /pv window: {}", e.toString());
        }
    }

    // ------------------------------------------------------------------ reading

    /** @param table the class that holds the families; @return null as long as the profile is still loading, or if it is not the player's own selected one */
    static CalcExport.Viewer read(Object window, UUID self, Class<?> table) throws ReflectiveOperationException {
        Method getter;
        try {
            getter = window.getClass().getMethod("getProfile");
        } catch (NoSuchMethodException e) {
            // Another window of that mod, its settings for example
            return null;
        }
        getter.setAccessible(true);
        Object profile = getter.invoke(window);
        if (profile == null || Boolean.TRUE.equals(call(profile, "isEmpty")) || !self.equals(call(profile, "getUserId")) || !Boolean.TRUE.equals(call(profile, "getSelected"))) return null;
        // Asking for a part that is not there yet would make the game wait for it
        if (call(profile, "getDataFuture") instanceof Future<?> loading && !loading.isDone()) return null;

        Map<String, Long> kills = new HashMap<>();
        for (Object mob : (Collection<?>) call(profile, "getBestiaryData")) kills.merge((String) call(mob, "getMobId"), ((Number) call(mob, "getKills")).longValue(), Long::sum);
        Object data = call(table.getField("INSTANCE").get(null), "getData");
        if (kills.isEmpty() || data == null) return null;

        CalcExport.Viewer out = new CalcExport.Viewer();
        out.time = System.currentTimeMillis();
        Map<?, ?> brackets = (Map<?, ?>) call(data, "getBrackets");
        for (Object family : families((Map<?, ?>) call(data, "getCategories"))) {
            // Critters have brackets of their own, and none of them is fished
            Object kind = call(family, "getBracketType");
            if (kind != null && !kind.toString().isEmpty() || !(brackets.get(call(family, "getBracket")) instanceof List<?> steps)) continue;
            long sum = 0;
            for (Object mob : (Collection<?>) call(family, "getMobs")) sum += kills.getOrDefault(String.valueOf(mob), 0L);
            String name = Profile.key(((String) call(family, "getName")).replaceAll("§.", ""));
            out.bestiary.merge(name, tier(sum, ((Number) call(family, "getCap")).longValue(), steps), Math::max);
        }
        for (Map.Entry<?, ?> upgrade : ((Map<?, ?>) call(profile, "getEssenceUpgrades")).entrySet()) {
            if (upgrade.getValue() instanceof Number level) out.upgrades.put(String.valueOf(upgrade.getKey()), level.intValue());
        }
        return out.bestiary.isEmpty() ? null : out;
    }

    /** The categories hold their families themselves or in groups below ("Fishing": "Lava", "Winter" ...) */
    private static List<Object> families(Map<?, ?> categories) throws ReflectiveOperationException {
        List<Object> out = new ArrayList<>();
        for (Object each : categories.values()) {
            Either<?, ?> category = (Either<?, ?>) each;
            if (category.left().isPresent()) out.addAll((Collection<?>) call(category.left().get(), "getMobs"));
            if (category.right().isEmpty()) continue;
            for (Object group : ((Map<?, ?>) call(category.right().get(), "getSubcategories")).values()) out.addAll((Collection<?>) call(group, "getMobs"));
        }
        return out;
    }

    /** How many steps the kills have reached; beyond the cap nothing counts any more */
    static int tier(long kills, long cap, List<?> steps) {
        int tier = 0;
        for (Object step : steps) {
            if (Math.min(kills, cap) >= ((Number) step).longValue()) tier++;
        }
        return tier;
    }

    private static Object call(Object target, String name) throws ReflectiveOperationException {
        Method method = target.getClass().getMethod(name);
        method.setAccessible(true);
        return method.invoke(target);
    }
}
