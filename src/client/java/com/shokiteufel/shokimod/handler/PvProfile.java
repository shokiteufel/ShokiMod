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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Future;

/**
 * What the mod SkyBlockPv ({@code /pv}) knows for {@code /shoki fishingprofit}: Bestiary, attributes, Accessory Bag, both skill trees and the essence shop perks. One window instead of
 * some thirty menu pages.
 *
 * <p>As in {@link PvSacks} there is no reference to its classes, only reflection on public methods, and only while one of its windows is open (checked in the jar of 1.10.1 with javap):
 * {@code BasePvScreen.getProfile()}, there {@code getBestiaryData()} with the kills per mob, {@code getAttributeData()}, {@code getInventory()}, {@code getSkillTrees()} and
 * {@code getEssenceUpgrades()}, and {@code BestiaryCodecs.getData()} with the table of families.
 * Every part is read on its own: if a name no longer matches, that part is missing with one entry in the log, and the game's own menu is still there. Only the player's own, selected
 * profile is read.
 */
public final class PvProfile {

    private static final String PACKAGE = "me.owdding.skyblockpv.", TABLE = PACKAGE + "data.repo.BestiaryCodecs";
    private static final int SCAN_TICKS = 10;

    private static int ticks;
    private static final Set<String> WARNED = new HashSet<>();

    private PvProfile() {
    }

    /** Is a mod there whose {@code /pv} can be read: SkyBlockPv (its window, by reflection) or BetterPV (it hands the profile over, see {@link PvFeed}) */
    public static boolean installed() {
        return FabricLoader.getInstance().isModLoaded(PvSacks.MOD_ID) || PvFeed.installed();
    }

    /** A window of either profile viewer */
    public static boolean isWindow(Screen screen) {
        return isSkyBlockPv(screen) || PvFeed.isWindow(screen);
    }

    /** A window of SkyBlockPv: only those are read by reflection */
    static boolean isSkyBlockPv(Screen screen) {
        return screen != null && screen.getClass().getName().startsWith(PACKAGE);
    }

    /** The profile of {@link PvFeed} that was taken last (its time of arrival) */
    private static long feedSeen;
    /** The profile of {@link PvFeed} whose Essence shards were taken last */
    private static long bonusSeen;
    /** The SkyBlockPv window whose Essence shards were taken already, while the calculator is not in use */
    private static java.lang.ref.WeakReference<Screen> bonusWindow = new java.lang.ref.WeakReference<>(null);

    /** A profile handed over by a viewer: taken once the calculator is in use, however long ago it arrived */
    private static void takeFeed(Minecraft client) {
        PvFeed.Received got = PvFeed.latest();
        if (got == null || client.player == null) return;
        // The Essence shards are wanted whether or not the calculator is in use
        if (got.at() != bonusSeen) {
            bonusSeen = got.at();
            CalcExport.Viewer early = PvFeed.viewer(got, client.player.getUUID());
            if (early != null) EssenceBonus.shardsSeen(early.attributes);
            PvFeed.kuudraPets(got, client.player.getUUID());
        }
        if (got.at() == feedSeen || !FishingProfit.inUse()) return;
        feedSeen = got.at();
        CalcExport.Viewer found = PvFeed.viewer(got, client.player.getUUID());
        if (found != null) CalcExport.take(client, found);
    }

    public static void tick(Minecraft client) {
        takeFeed(client);
        Screen screen = client.gui.screen();
        boolean calc = FishingProfit.inUse();
        if (client.player == null || !isSkyBlockPv(screen) || !calc && bonusWindow.get() == screen) {
            ticks = 0;
            return;
        }
        if (ticks++ % SCAN_TICKS != 0) return;
        try {
            CalcExport.Viewer found = read(screen, client.player.getUUID(), Class.forName(TABLE, true, screen.getClass().getClassLoader()));
            if (found != null) {
                EssenceBonus.shardsSeen(found.attributes);
                // Without the calculator one look per window is enough
                if (found.attributes != null) bonusWindow = new java.lang.ref.WeakReference<>(screen);
                if (calc) CalcExport.take(client, found);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            warn("profile", e);
        }
    }

    private static void warn(String part, Throwable e) {
        if (WARNED.add(part)) ShokiMod.LOGGER.warn("[ShokiMod] Could not read the {} of the /pv window: {}", part, e.toString());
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

        CalcExport.Viewer out = new CalcExport.Viewer();
        out.time = System.currentTimeMillis();
        part("Bestiary", () -> bestiary(profile, table, out));
        part("attributes", () -> attributes(profile, out));
        part("Accessory Bag", () -> accessories(profile, out));
        part("skill trees", () -> trees(profile, out));
        part("essence perks", () -> {
            for (Map.Entry<?, ?> upgrade : ((Map<?, ?>) call(profile, "getEssenceUpgrades")).entrySet()) {
                if (upgrade.getValue() instanceof Number level) out.upgrades.put(String.valueOf(upgrade.getKey()), level.intValue());
            }
        });
        return out.parts().isEmpty() ? null : out;
    }

    private interface Reading {
        void run() throws ReflectiveOperationException;
    }

    private static void part(String name, Reading reading) {
        try {
            reading.run();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            warn(name, e);
        }
    }

    /** How many shards were syphoned into each attribute; the list also has shards that are only owned */
    private static void attributes(Object profile, CalcExport.Viewer out) throws ReflectiveOperationException {
        Map<String, Integer> found = new LinkedHashMap<>();
        for (Object attribute : (Collection<?>) call(call(profile, "getAttributeData"), "getData")) {
            int syphoned = ((Number) call(attribute, "getSyphoned")).intValue();
            if (syphoned > 0) found.put(((String) call(attribute, "getId")).toLowerCase(Locale.ROOT), syphoned);
        }
        if (!found.isEmpty()) out.attributes = found;
    }

    /** Empty when the player does not share the inventory with Hypixel's interface: then nothing is known */
    private static void accessories(Object profile, CalcExport.Viewer out) throws ReflectiveOperationException {
        Object inventory = call(profile, "getInventory");
        if (inventory == null || !(call(inventory, "getTalismans") instanceof Collection<?> pages)) return;
        List<String> found = new ArrayList<>();
        for (Object page : pages) {
            for (Object each : (Collection<?>) page) {
                if (!Boolean.TRUE.equals(call(each, "isEmpty"))) found.add(((String) call(call(each, "getHoverName"), "getString")).replaceAll("§.", "").trim());
            }
        }
        if (!found.isEmpty()) out.accessories = found;
    }

    /** The trees in use right now; a perk that is switched off has level 0 */
    private static void trees(Object profile, CalcExport.Viewer out) throws ReflectiveOperationException {
        Object trees = call(profile, "getSkillTrees");
        if (trees == null) return;
        out.mountain = perks(call(trees, "getSelectedMining"));
        out.forest = perks(call(trees, "getSelectedForaging"));
    }

    private static Map<String, Integer> perks(Object tree) throws ReflectiveOperationException {
        if (tree == null) return null;
        Map<String, Integer> found = new LinkedHashMap<>();
        for (Map.Entry<?, ?> perk : ((Map<?, ?>) call(tree, "getNodes")).entrySet()) {
            if (perk.getValue() instanceof Number level) found.put(String.valueOf(perk.getKey()), level.intValue());
        }
        for (Object off : (Collection<?>) call(tree, "getDisabled")) found.replace(String.valueOf(off), 0);
        return found.isEmpty() ? null : found;
    }

    private static void bestiary(Object profile, Class<?> table, CalcExport.Viewer out) throws ReflectiveOperationException {
        Map<String, Long> kills = new HashMap<>();
        for (Object mob : (Collection<?>) call(profile, "getBestiaryData")) kills.merge((String) call(mob, "getMobId"), ((Number) call(mob, "getKills")).longValue(), Long::sum);
        Object data = call(table.getField("INSTANCE").get(null), "getData");
        if (kills.isEmpty() || data == null) return;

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
