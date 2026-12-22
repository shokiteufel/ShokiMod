package com.shokiteufel.shokimod.handler;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.fishingprofit.Profile;
import com.shokiteufel.shokimod.scanner.CalcExport;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The player's own profile as a profile viewer hands it to other mods (since 2.16.32): the entry point {@code skyblockapi:imc/pv-profile}.
 *
 * <p>The user's request (19.12.): "I have a new mod 'Better Skyblock PV' in the mod folder; see to it that its /pv works for everything it was used for before". BetterPV
 * ({@code dev.vy.betterpv}, checked in the jar of 1.3.1 with javap) has no window with {@code getProfile()} like SkyBlockPv, so the reflection of {@link PvSacks} and {@link PvProfile}
 * finds nothing there. It offers something better instead: whenever its window has loaded the selected profile of the own account, {@code PvProfileImcPublisher} calls every
 * {@code Consumer<JsonObject>} that a mod names under the entry point above and hands over that profile as Hypixel's API delivers it ({@code profile_id}, {@code members}).
 * This class is that consumer (named in {@code fabric.mod.json}); nothing of BetterPV is referenced.
 *
 * <p>What is read from Hypixel's own fields of the member: the sacks ({@code inventory.sacks_counts}), the attributes ({@code attributes.stacks}), both skill trees
 * ({@code skill_tree.nodes.mining/foraging}, a perk with {@code toggle_<perk>: false} counts as level 0), the essence perks ({@code player_data.perks}) and the Accessory Bag
 * ({@code inventory.bag_contents.talisman_bag.data}, the item list in gzip and Base64). The Bestiary needs the table of families, which the API does not have: for it BetterPV's own
 * {@code BestiarySnapshot.fromMember} is called by reflection - if that name no longer matches, only the Bestiary is missing, with one entry in the log.
 *
 * <p>The call may come from any thread: it only notes the profile. {@link PvSacks} and {@link PvProfile} pick it up in their tick.
 */
public final class PvFeed implements Consumer<JsonObject> {

    static final String MOD_ID = "betterpv";
    private static final String PACKAGE = "dev.vy.betterpv.", BESTIARY = PACKAGE + "client.data.BestiarySnapshot";

    /** A profile as it arrived, and when */
    public record Received(JsonObject profile, long at) {
    }

    private static volatile Received latest;
    private static final Set<String> WARNED = new HashSet<>();

    @Override
    public void accept(JsonObject profile) {
        if (profile == null) return;
        latest = new Received(profile, System.currentTimeMillis());
        if (WARNED.add("first")) ShokiMod.LOGGER.info("[ShokiMod] a profile viewer handed over your profile: sacks and /shoki fishingprofit read it");
    }

    /** The profile that arrived last, or null */
    static Received latest() {
        return latest;
    }

    public static boolean installed() {
        try {
            return FabricLoader.getInstance().isModLoaded(MOD_ID);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Is this a window of BetterPV? By the class name, without loading a class */
    public static boolean isWindow(Screen screen) {
        return screen != null && screen.getClass().getName().startsWith(PACKAGE);
    }

    private static void warn(String part, Throwable e) {
        if (WARNED.add(part)) ShokiMod.LOGGER.warn("[ShokiMod] Could not read the {} of the profile handed over by /pv: {}", part, e.toString());
    }

    // ------------------------------------------------------------------ pure reading

    private static JsonObject object(JsonObject from, String... path) {
        JsonObject at = from;
        for (String key : path) {
            if (at == null) return null;
            JsonElement next = at.get(key);
            at = next != null && next.isJsonObject() ? next.getAsJsonObject() : null;
        }
        return at;
    }

    /** Pure: the member of this account in the profile; Hypixel writes the account's ID without dashes */
    static JsonObject memberOf(JsonObject profile, UUID self) {
        if (profile == null || self == null) return null;
        JsonObject members = object(profile, "members");
        if (members == null) return null;
        JsonObject plain = object(members, self.toString().replace("-", ""));
        return plain != null ? plain : object(members, self.toString());
    }

    /** Pure: the profile's ID in lower case and with dashes, or null */
    static String profileKey(JsonObject profile) {
        JsonElement id = profile == null ? null : profile.get("profile_id");
        return id != null && id.isJsonPrimitive() ? PvSacks.uuidIn(id.getAsString()) : null;
    }

    /** Pure: the whole numbers above zero of an object ("ROTTEN_FLESH": 1234); null if it is not there */
    private static Map<String, Long> counts(JsonObject from) {
        if (from == null) return null;
        Map<String, Long> out = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e : from.entrySet()) {
            JsonElement value = e.getValue();
            if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber() && value.getAsLong() > 0) out.put(e.getKey(), value.getAsLong());
        }
        return out;
    }

    /** Pure: item ID to amount over all sacks; empty if the player does not share the inventory */
    static Map<String, Long> sacks(JsonObject member) {
        Map<String, Long> found = counts(object(member, "inventory", "sacks_counts"));
        return found == null ? Map.of() : found;
    }

    /** Pure: the sacks as {@link PvSacks} passes them on; the profile is the own one, a viewer only hands over that */
    static PvSacks.Scan scan(JsonObject profile, UUID self) {
        JsonObject member = memberOf(profile, self);
        return member == null ? null : new PvSacks.Scan(profileKey(profile), true, sacks(member));
    }

    /** Pure: attribute to the number of shards syphoned into it, IDs in lower case; null if there are none */
    static Map<String, Integer> attributes(JsonObject member) {
        Map<String, Long> stacks = counts(object(member, "attributes", "stacks"));
        if (stacks == null || stacks.isEmpty()) return null;
        Map<String, Integer> out = new LinkedHashMap<>();
        stacks.forEach((id, amount) -> out.put(id.toLowerCase(Locale.ROOT), (int) Math.min(Integer.MAX_VALUE, amount)));
        return out;
    }

    /** Pure: the perks of one skill tree ("mining", "foraging") with their levels; one that is switched off ({@code toggle_<perk>: false}) has level 0. Null if the tree is not there */
    static Map<String, Integer> tree(JsonObject member, String name) {
        JsonObject nodes = object(member, "skill_tree", "nodes", name);
        if (nodes == null) return null;
        Map<String, Integer> out = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e : nodes.entrySet()) {
            JsonElement value = e.getValue();
            if (e.getKey().startsWith("toggle_") || value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) continue;
            out.put(e.getKey(), value.getAsInt());
        }
        for (Map.Entry<String, JsonElement> e : nodes.entrySet()) {
            JsonElement value = e.getValue();
            if (!e.getKey().startsWith("toggle_") || value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean() || value.getAsBoolean()) continue;
            out.replace(e.getKey().substring("toggle_".length()), 0);
        }
        return out.isEmpty() ? null : out;
    }

    /** Pure: the essence shop perks with their levels */
    static Map<String, Integer> perks(JsonObject member) {
        Map<String, Integer> out = new LinkedHashMap<>();
        Map<String, Long> found = counts(object(member, "player_data", "perks"));
        if (found != null) found.forEach((id, level) -> out.put(id, (int) Math.min(Integer.MAX_VALUE, level)));
        return out;
    }

    /** Pure: the names of the items in a list as Hypixel stores an inventory ({@code i: [{tag: {display: {Name: "§6Hegemony Artifact"}}}]}), without colour codes; empty slots are skipped */
    static List<String> namesIn(CompoundTag inventory) {
        List<String> out = new ArrayList<>();
        ListTag items = inventory.getListOrEmpty("i");
        for (int i = 0; i < items.size(); i++) {
            String name = items.getCompoundOrEmpty(i).getCompoundOrEmpty("tag").getCompoundOrEmpty("display").getStringOr("Name", "");
            name = name.replaceAll("§.", "").trim();
            if (!name.isEmpty()) out.add(name);
        }
        return out;
    }

    /** The names in the Accessory Bag; null if the player does not share the inventory */
    static List<String> accessories(JsonObject member) throws IOException {
        JsonObject bag = object(member, "inventory", "bag_contents", "talisman_bag");
        JsonElement data = bag == null ? null : bag.get("data");
        if (data == null || !data.isJsonPrimitive()) return null;
        byte[] packed = Base64.getDecoder().decode(data.getAsString().replaceAll("\\s", ""));
        List<String> found = namesIn(NbtIo.readCompressed(new ByteArrayInputStream(packed), NbtAccounter.unlimitedHeap()));
        return found.isEmpty() ? null : found;
    }

    // ------------------------------------------------------------------ the Bestiary, from the viewer's own table

    private static Object call(Object target, String name) throws ReflectiveOperationException {
        Method method = target.getClass().getMethod(name);
        method.setAccessible(true);
        return method.invoke(target);
    }

    /** The tier of every family that is not counted in brackets of its own (critters), by the name ShokiMod uses for it */
    private static void bestiary(JsonObject member, CalcExport.Viewer out) throws ReflectiveOperationException {
        Object snapshot = Class.forName(BESTIARY).getMethod("fromMember", JsonObject.class).invoke(null, member);
        for (Object category : (Collection<?>) call(snapshot, "categories")) {
            for (Object progress : (Collection<?>) call(category, "families")) {
                Object family = call(progress, "family");
                Object kind = call(family, "bracketType");
                if (kind != null && !kind.toString().isEmpty()) continue;
                String name = Profile.key(String.valueOf(call(family, "name")).replaceAll("§.", ""));
                out.bestiary.merge(name, ((Number) call(progress, "tier")).intValue(), Math::max);
            }
        }
    }

    private interface Reading {
        void run() throws Exception;
    }

    private static void part(String name, Reading reading) {
        try {
            reading.run();
        } catch (Exception | LinkageError e) {
            warn(name, e);
        }
    }

    /** The Kuudra pets of the profile: their Essence bonus is passive, so owning one counts */
    static void kuudraPets(Received got, UUID self) {
        JsonObject data = object(memberOf(got.profile(), self), "pets_data");
        if (data == null || !(data.get("pets") instanceof com.google.gson.JsonArray pets)) return;
        for (JsonElement each : pets) {
            if (!(each instanceof JsonObject pet) || !pet.has("type") || !pet.has("tier") || !pet.has("exp")) continue;
            if ("KUUDRA".equals(pet.get("type").getAsString())) EssenceBonus.petOwned(pet.get("tier").getAsString(), pet.get("exp").getAsDouble());
        }
    }

    /** What {@code /shoki fishingprofit} takes from the profile, or null if this account is not in it */
    static CalcExport.Viewer viewer(Received got, UUID self) {
        JsonObject member = memberOf(got.profile(), self);
        if (member == null) return null;
        CalcExport.Viewer out = new CalcExport.Viewer();
        out.time = got.at();
        if (installed()) part("Bestiary", () -> bestiary(member, out));
        part("attributes", () -> out.attributes = attributes(member));
        part("Accessory Bag", () -> out.accessories = accessories(member));
        part("skill trees", () -> {
            out.mountain = tree(member, "mining");
            out.forest = tree(member, "foraging");
        });
        part("essence perks", () -> out.upgrades.putAll(perks(member)));
        return out.parts().isEmpty() ? null : out;
    }
}
