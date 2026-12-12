package com.shokiteufel.shokimod.util;

import com.google.common.collect.ImmutableMultimap;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.ModConfig;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The images of the pets, remembered beyond the end of the game.
 *
 * The image of a pet is only in its menu. Whoever has opened it once should
 * not have to open it again just so that the box on the screen has an
 * image again - so it is kept here and rebuilt at the next launch.
 *
 * What is stored is not the item itself but what it consists of: the material
 * and, for heads, the skin texture. That is little, survives a version change of the
 * game and needs no registry - a completely frozen item would be
 * neither.
 */
public final class PetIcons {

    private static final String FILE = "pet-icons.json";
    private static final Gson GSON = new Gson();

    /**
     * Pet name in uppercase -> what turns it into an image, and what was last
     * known about it.
     *
     * The overflow level is only in the tab list. Whoever has hidden it or
     * is currently in a menu would otherwise see a gap where there was just a number -
     * so the last known state is kept.
     */
    private record Recipe(String item, String texture, int overflowLevel, double overflowXp,
                          boolean fromActive) {

        Recipe(String item, String texture) {
            this(item, texture, 0, 0d, false);
        }

        Recipe withOverflow(int level, double xp) {
            return new Recipe(item, texture, level, xp, fromActive);
        }

        Recipe asActive(boolean aktiv) {
            return new Recipe(item, texture, overflowLevel, overflowXp, aktiv);
        }

        /** Only the image - for comparing whether something about the image has changed */
        boolean sameImage(Recipe other) {
            return other != null && item.equals(other.item()) && texture.equals(other.texture());
        }
    }

    /** The last level-up line that the mod itself wrote into the chat - it runs through the same events as the server's */
    private static volatile String lastAnnounced = "";

    /** Is this the line the mod wrote itself, and not one from Hypixel? For the log */
    public static boolean isOwnAnnouncement(String plainLine) {
        return plainLine != null && plainLine.equals(lastAnnounced);
    }

    private static final Map<String, Recipe> recipes = new ConcurrentHashMap<>();
    private static final Map<String, ItemStack> built = new ConcurrentHashMap<>();
    private static volatile boolean loaded = false;
    private static volatile boolean dirty = false;

    private PetIcons() {
    }

    /**
     * The remembered image for this pet, or an empty item.
     *
     * It is first searched under the key of the pet (name, skin, item - see PetIdentity), then without the item: the
     * item does not change the image. A pet with a skin takes the image of the pet without a skin only as a substitute, as long as the menu has never shown it.
     */
    public static ItemStack iconFor(String petKey) {
        if (petKey == null || petKey.isBlank()) return ItemStack.EMPTY;
        load();
        for (String key : PetIdentity.iconKeys(petKey)) {
            ItemStack fertig = built.get(key);
            if (fertig != null) return fertig;

            Recipe recipe = recipes.get(key);
            if (recipe == null) continue;
            ItemStack stack = build(recipe);
            if (!stack.isEmpty()) {
                built.put(key, stack);
                return stack;
            }
        }
        // A pet with a skin that the menu has never shown (a favorite up to 1.19.8, a page that was never
        // opened): as a substitute, the image of the pet without a skin. An image of the right pet with a possibly wrong skin is better
        // than a box without an image - and as soon as the menu has shown the pet, its own applies
        String plain = PetIdentity.nameOf(petKey);
        if (PetIdentity.skinOf(petKey) && !plain.isEmpty()) {
            ItemStack fertig = built.get(plain);
            if (fertig != null) return fertig;
            Recipe recipe = recipes.get(plain);
            if (recipe != null) {
                ItemStack stack = build(recipe);
                if (!stack.isEmpty()) {
                    built.put(plain, stack);
                    return stack;
                }
            }
        }
        return ItemStack.EMPTY;
    }

    /** The remembered keys - so that the assignment knows which pets already exist */
    public static java.util.List<String> knownKeys() {
        load();
        return new java.util.ArrayList<>(recipes.keySet());
    }

    /**
     * Keep an image seen in the menu.
     *
     * Writing only happens if something has really changed - the look into the
     * menu happens twice per second, and touching the disk every time would be
     * a waste.
     */
    public static void remember(String petName, ItemStack stack) {
        remember(petName, stack, false);
    }

    /**
     * Keep an image - and know whether it comes from the equipped pet.
     *
     * Two pets can carry the same name and still look different: whoever
     * has an Ammonite with a skin and a second one without has both listed as
     * "Ammonite". Because the name is the only key, otherwise the last one in the
     * menu wins - and that is rarely the equipped one. So the equipped one has priority and
     * is no longer overwritten by one of the same name from the list.
     */
    public static void remember(String petName, ItemStack stack, boolean active) {
        if (petName == null || petName.isBlank() || stack == null || stack.isEmpty()) return;
        load();
        String key = key(petName);
        rememberBase(key, stack);
        Recipe vorher = recipes.get(key);
        // An image from the list takes a back seat to that of the equipped pet
        if (!active && vorher != null && vorher.fromActive()) return;

        Recipe recipe = new Recipe(itemId(stack), texture(stack)).asActive(active);
        if (recipe.sameImage(vorher) && vorher != null && vorher.fromActive() == active) return;
        // What was known about the overflow is kept
        if (vorher != null) recipe = recipe.withOverflow(vorher.overflowLevel(), vorher.overflowXp());

        recipes.put(key, recipe);
        built.put(key, stack.copy());
        dirty = true;
        save();
    }

    /**
     * Record the image of the pet under name and skin without item, if it is still missing there - so that another pet
     * of this kind without its own entry also has an image. An existing image stays, the overflow there too.
     */
    private static void rememberBase(String key, ItemStack stack) {
        String base = PetIdentity.baseKey(PetIdentity.nameOf(key), PetIdentity.skinOf(key));
        if (base.equals(key)) return;
        Recipe vorher = recipes.get(base);
        if (vorher != null && !vorher.item().isBlank()) return;
        Recipe recipe = new Recipe(itemId(stack), texture(stack));
        if (vorher != null) recipe = recipe.withOverflow(vorher.overflowLevel(), vorher.overflowXp());
        recipes.put(base, recipe);
        built.put(base, stack.copy());
        dirty = true;
    }

    /**
     * Record the last known overflow of this pet.
     *
     * Only applies to numbers greater than zero: a zero would not be information but the
     * lack of it - and would destroy the remembered number.
     *
     * @param petKey   the key of the pet (name, skin, item) - not the bare name: otherwise two Golden Dragons shared
     *                 one number, and switching between them counted as a level-up
     * @param petName  the name for the message in the chat
     * @param combined level plus overflow - the same number that is shown in the box.
     *                 Null means: unknown, then the message states the overflow
     */
    public static void rememberOverflow(String petKey, String petName, int level, double xp, int combined) {
        if (petKey == null || petKey.isBlank() || level <= 0) return;
        load();
        String key = key(petKey);
        Recipe vorher = recipes.get(key);
        Recipe recipe = (vorher == null ? new Recipe("", "") : vorher).withOverflow(level, xp);
        if (recipe.equals(vorher)) return;

        // Has the level gone up? Only what is really added gets reported.
        //
        // The condition "one was already known before" is the core: at the first
        // look at a pet nothing is there yet, and without it the mod reported
        // "Golden Dragon has reached level 332" every time you logged in - for
        // something that has been so for weeks
        //
        // And only a step that can be one: one to three levels. Anything above that is a different number - a
        // different pet that was taken for the same one here, or a state from earlier. The experience costs
        // 1,886,700 per level; dozens of levels do not add up between two looks into the tab list
        boolean sprung = vorher != null && vorher.overflowLevel() > 0 && level > vorher.overflowLevel();
        boolean gestiegen = sprung && PetIdentity.plausibleLevelUp(vorher.overflowLevel(), level);
        if (sprung && !gestiegen) {
            PetLog.line("LEVEL", "no message for " + key + ": overflow " + vorher.overflowLevel() + " -> " + level
                    + " is no single step, taken over silently");
        } else if (gestiegen) {
            PetLog.line("LEVEL", key + ": overflow " + vorher.overflowLevel() + " -> " + level + ", total " + combined
                    + (combined > 0 ? ", message" : ", no message (total unknown)"));
        }

        recipes.put(key, recipe);
        dirty = true;
        save();

        // Only reported with a known total level. If it is missing, the line would contain
        // the bare overflow - a different number than in the box, and when reading you
        // first have to figure out what is meant
        if (gestiegen && combined > 0) {
            announceOverflow(petName == null || petName.isBlank() ? PetIdentity.nameOf(key) : petName, combined);
        }
    }

    /**
     * The line in your own chat - it goes to nobody else.
     *
     * It is written via the player itself, not via the server: a
     * system message that only arrives here.
     */
    private static void announceOverflow(String petName, int level) {
        if (!ModConfig.INSTANCE.inventory.pets.petHud.announceOverflow) return;
        lastAnnounced = "Your " + petName + " leveled up to level " + level + "!";
        net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getInstance();
        if (client == null) return;   // without a running game there is nobody to notify
        client.execute(() -> {
            if (client.player == null) return;
            // Exactly like Hypixel's own message, which some dragon skins show:
            // "Your Jade Dragon leveled up to level 569!" - green, the name in the
            // color of its rarity, the level blue. Whoever sees both lines should
            // not read two different languages
            client.player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "§aYour " + rarityColour() + petName + " §aleveled up to level §9"
                            + level + "§a!"));
        });
    }

    /**
     * The color in which Hypixel writes a pet name.
     *
     * The rarity of the active pet is read - only the one whose level has just
     * gone up is reported anyway. Unknown means gold, the color of the
     * legendaries, where the overflow occurs most often.
     */
    private static String rarityColour() {
        String r = com.shokiteufel.shokimod.scanner.PetState.rarity();
        return switch (r == null ? "" : r.toUpperCase(java.util.Locale.ROOT)) {
            case "COMMON" -> "§f";
            case "UNCOMMON" -> "§a";
            case "RARE" -> "§9";
            case "EPIC" -> "§5";
            case "MYTHIC" -> "§d";
            case "DIVINE" -> "§b";
            case "SPECIAL" -> "§c";
            default -> "§6";
        };
    }

    /** The last known overflow level, or 0 */
    public static int overflowLevelFor(String petKey) {
        if (petKey == null || petKey.isBlank()) return 0;
        load();
        Recipe recipe = recipes.get(key(petKey));
        return recipe == null ? 0 : recipe.overflowLevel();
    }

    /** The last known overflow experience, or 0 */
    public static double overflowXpFor(String petKey) {
        if (petKey == null || petKey.isBlank()) return 0d;
        load();
        Recipe recipe = recipes.get(key(petKey));
        return recipe == null ? 0d : recipe.overflowXp();
    }

    /** How many entries are remembered - for the diagnostic report */
    public static int size() {
        load();
        return recipes.size();
    }

    /**
     * How many of them really carry an image.
     *
     * Not every entry is one: rememberOverflow also creates one when
     * only the overflow level is known. So until now "59 remembered" did not mean
     * "59 images" - the diagnostics should no longer allow exactly this confusion.
     */
    public static int withImage() {
        load();
        int n = 0;
        for (Recipe r : recipes.values()) if (!r.item().isBlank()) n++;
        return n;
    }

    /** What is remembered about this one pet, in plain text - for the diagnostics */
    public static String describe(String petName) {
        if (petName == null || petName.isBlank()) return "no pet name";
        load();
        String key = key(petName);
        Recipe recipe = recipes.get(key);
        if (recipe == null) {
            return "\"" + key + "\" not in the file at all (image searched under "
                    + PetIdentity.iconKeys(key) + ")";
        }
        if (recipe.item().isBlank()) {
            return "\"" + key + "\" has no image, only overflow "
                    + recipe.overflowLevel();
        }
        String kopf = recipe.texture().isBlank() ? "no skin texture"
                : "skin texture " + recipe.texture().length() + " chars";
        return "\"" + key + "\" = " + recipe.item() + ", " + kopf
                + (recipe.fromActive() ? ", from the worn pet" : ", from the menu")
                + ", builds to " + (build(recipe).isEmpty() ? "NOTHING" : "an item");
    }

    /** A bare name is written in uppercase, a key with skin and item keeps its item - see PetIdentity */
    private static String key(String petName) {
        return PetIdentity.canon(petName);
    }

    private static String itemId(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    /** The skin texture of a head, or empty for everything else */
    private static String texture(ItemStack stack) {
        ResolvableProfile profile = stack.get(DataComponents.PROFILE);
        if (profile == null) return "";
        GameProfile gp = profile.partialProfile();
        if (gp == null) return "";
        for (Property property : gp.properties().get("textures")) {
            return property.value();
        }
        return "";
    }

    private static ItemStack build(Recipe recipe) {
        // An entry without material is not an image but a placeholder:
        // rememberOverflow creates one when the overflow level is known
        // before the image. Without this barrier it would go into the registry
        // as an ID - with an uncertain outcome
        if (recipe.item().isBlank()) return ItemStack.EMPTY;
        Item item = BuiltInRegistries.ITEM.getOptional(Identifier.tryParse(recipe.item()))
                .orElse(null);
        if (item == null) return ItemStack.EMPTY;
        ItemStack stack = new ItemStack(item);
        if (!recipe.texture().isBlank()) {
            try {
                PropertyMap properties = new PropertyMap(ImmutableMultimap.of(
                        "textures", new Property("textures", recipe.texture())));
                GameProfile profile = new GameProfile(
                        UUID.nameUUIDFromBytes(recipe.texture().getBytes(StandardCharsets.UTF_8)),
                        "shokimod", properties);
                stack.set(DataComponents.PROFILE, ResolvableProfile.createResolved(profile));
            } catch (RuntimeException e) {
                // Then just a head without a face
            }
        }
        return stack;
    }

    private static Path path() {
        return net.fabricmc.loader.api.FabricLoader.getInstance()
                .getConfigDir().resolve("shokimod").resolve(FILE);
    }

    private static synchronized void load() {
        if (loaded) return;
        loaded = true;
        try {
            Path file = path();
            if (!Files.isRegularFile(file)) return;
            JsonObject root = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), JsonObject.class);
            if (root == null) return;
            for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
                if (!entry.getValue().isJsonObject()) continue;
                JsonObject o = entry.getValue().getAsJsonObject();
                String item = o.has("item") ? o.get("item").getAsString() : "";
                if (item.isBlank() && !o.has("overflow")) continue;
                String texture = o.has("texture") ? o.get("texture").getAsString() : "";
                int over = o.has("overflow") ? o.get("overflow").getAsInt() : 0;
                double overXp = o.has("overflowXp") ? o.get("overflowXp").getAsDouble() : 0d;
                boolean aktiv = o.has("active") && o.get("active").getAsBoolean();
                recipes.put(entry.getKey(), new Recipe(item, texture, over, overXp, aktiv));
            }
        } catch (IOException | RuntimeException e) {
            ShokiMod.LOGGER.warn("[ShokiMod] Could not read remembered pet icons: {}", e.toString());
        }
    }

    private static synchronized void save() {
        if (!dirty) return;
        dirty = false;
        try {
            JsonObject root = new JsonObject();
            for (Map.Entry<String, Recipe> entry : recipes.entrySet()) {
                JsonObject o = new JsonObject();
                o.addProperty("item", entry.getValue().item());
                if (!entry.getValue().texture().isBlank()) {
                    o.addProperty("texture", entry.getValue().texture());
                }
                if (entry.getValue().fromActive()) o.addProperty("active", true);
                if (entry.getValue().overflowLevel() > 0) {
                    o.addProperty("overflow", entry.getValue().overflowLevel());
                    o.addProperty("overflowXp", entry.getValue().overflowXp());
                }
                root.add(entry.getKey(), o);
            }
            Path file = path();
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            ShokiMod.LOGGER.warn("[ShokiMod] Could not save pet icons: {}", e.toString());
        }
    }
}
