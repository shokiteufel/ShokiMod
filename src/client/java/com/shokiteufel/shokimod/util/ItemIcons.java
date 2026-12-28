package com.shokiteufel.shokimod.util;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import com.shokiteufel.shokimod.ShokiMod;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ResolvableProfile;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * An image for a SkyBlock ID - the way Hypixel shows it.
 *
 * Hypixel builds its items from a few vanilla bases: Plasma is paper, Sorrow
 * a ghast tear, a Hyperion an iron sword. The custom look comes from the
 * server resource pack, and the item carries the item_model component, which points to a
 * model in it: hypixel_skyblock:item/uncategorized/plasma. Without this
 * component the client draws the vanilla base - that is, paper.
 *
 * This class reads the models from the pack the client has currently loaded,
 * and attaches the component. What the pack does not know gets, for heads, the
 * skin texture from Hypixel's item list, otherwise the vanilla material - and if even
 * that is missing, a placeholder image.
 */
public final class ItemIcons {

    private static final String PACK_NAMESPACE = "hypixel_skyblock";
    private static final String PACK_ITEM_ROOT = "items/item";
    /** How long the model list that was read stays valid; the pack only arrives after joining */
    private static final long INDEX_TTL_MILLIS = 2 * 60 * 1000L;

    private static final Map<String, ItemStack> cache = new ConcurrentHashMap<>();
    private static Map<String, Identifier> modelIndex = new HashMap<>();
    private static long indexBuiltAt = 0L;

    /** Old material names that do not turn into today's item simply by lowercasing */
    private static final Map<String, String> LEGACY = Map.ofEntries(
            Map.entry("SKULL_ITEM", "player_head"),
            Map.entry("INK_SACK", "ink_sac"),
            Map.entry("RAW_FISH", "cod"),
            Map.entry("EMPTY_MAP", "map"),
            Map.entry("WOOD_SWORD", "wooden_sword"),
            Map.entry("WOOD_AXE", "wooden_axe"),
            Map.entry("WOOD_PICKAXE", "wooden_pickaxe"),
            Map.entry("WOOD_HOE", "wooden_hoe"),
            Map.entry("WOOD_SPADE", "wooden_shovel"),
            Map.entry("GOLD_SWORD", "golden_sword"),
            Map.entry("GOLD_AXE", "golden_axe"),
            Map.entry("GOLD_PICKAXE", "golden_pickaxe"),
            Map.entry("GOLD_HOE", "golden_hoe"),
            Map.entry("GOLD_SPADE", "golden_shovel"),
            Map.entry("GOLD_HELMET", "golden_helmet"),
            Map.entry("GOLD_CHESTPLATE", "golden_chestplate"),
            Map.entry("GOLD_LEGGINGS", "golden_leggings"),
            Map.entry("GOLD_BOOTS", "golden_boots"),
            Map.entry("IRON_SPADE", "iron_shovel"),
            Map.entry("DIAMOND_SPADE", "diamond_shovel"),
            Map.entry("STONE_SPADE", "stone_shovel"),
            Map.entry("LEASH", "lead"),
            Map.entry("FIREBALL", "fire_charge"),
            Map.entry("EYE_OF_ENDER", "ender_eye"),
            Map.entry("EXP_BOTTLE", "experience_bottle"),
            Map.entry("SULPHUR", "gunpowder"),
            Map.entry("SNOW_BALL", "snowball"),
            Map.entry("BOOK_AND_QUILL", "writable_book"),
            Map.entry("NETHER_STALK", "nether_wart"),
            Map.entry("SPECKLED_MELON", "glistering_melon_slice"),
            Map.entry("GRILLED_PORK", "cooked_porkchop"),
            Map.entry("PORK", "porkchop"),
            Map.entry("RAW_BEEF", "beef"),
            Map.entry("RAW_CHICKEN", "chicken"),
            Map.entry("CARROT_ITEM", "carrot"),
            Map.entry("POTATO_ITEM", "potato"),
            Map.entry("SEEDS", "wheat_seeds"),
            Map.entry("MELON", "melon_slice"),
            Map.entry("CLAY_BALL", "clay_ball"),
            Map.entry("WATCH", "clock"),
            Map.entry("SKULL", "skeleton_skull"),
            Map.entry("LOG", "oak_log"),
            Map.entry("WOOD", "oak_planks"),
            Map.entry("SAPLING", "oak_sapling"),
            Map.entry("ENCHANTED_BOOK", "enchanted_book"),
            Map.entry("PRISMARINE_SHARD", "prismarine_shard"));

    private ItemIcons() {
    }

    /** An image for the ID - always one, a placeholder if need be */
    public static ItemStack stackFor(String itemId) {
        if (itemId == null || itemId.isBlank()) return new ItemStack(Items.NETHER_STAR);
        itemId = inventoryId(itemId);

        ItemStack cached = cache.get(itemId);
        if (cached != null) return cached.copy();

        ItemStack built = build(itemId);
        // Only remember it once the source was there - otherwise the placeholder would stay forever
        if (settledFor(itemId)) cache.put(itemId, built.copy());
        return built;
    }

    /**
     * Whether the image for this ID is final - or still a placeholder that can be replaced by a better one (the head of a
     * pet comes from the network and is not there yet at the first find).
     */
    public static boolean isSettled(String itemId) {
        return itemId == null || itemId.isBlank() || settledFor(inventoryId(itemId));
    }

    private static boolean settledFor(String itemId) {
        return DyeHeads.texture(itemId) != null || (itemId.startsWith("SHARD_")
                ? ShardIcons.texture(itemId) != null
                : PetHeads.isPet(itemId)
                ? PetHeads.settled(itemId)
                : !modelIndex.isEmpty() && ItemNames.FEED.ready());
    }

    /**
     * The ID under which the item lies in the inventory.
     *
     * The rare loot alert passes on the ID under which it found the price - for a pet, the auction ID
     * (LVL_1_COMMON_BABY_YETI). For the image, the pet is BABY_YETI;0.
     */
    private static String inventoryId(String itemId) {
        String pet = SkyBlockItems.petIdOfAuctionKey(itemId);
        return pet == null ? itemId : pet;
    }

    private static ItemStack build(String itemId) {
        // A pet as a find: a new pet that has nothing to do with the pet menu. Its image is the head from the NEU repo, the way
        // the pet looks without a skin - not the image of a player's pet of the same name (which may wear a skin). Until the
        // texture is there, the placeholder image remains
        if (PetHeads.isPet(itemId)) {
            String texture = PetHeads.texture(itemId);
            if (texture == null) return fallback(itemId);
            ItemStack head = new ItemStack(Items.PLAYER_HEAD);
            applySkin(head, texture);
            return head;
        }
        String dye = DyeHeads.texture(itemId);
        if (dye != null) {
            ItemStack head = new ItemStack(Items.PLAYER_HEAD);
            applySkin(head, dye);
            return head;
        }
        // Hunting shards are heads with the face of the mob; the texture comes from the NEU repo
        if (itemId.startsWith("SHARD_")) {
            String texture = ShardIcons.texture(itemId);
            if (texture == null) return fallback(itemId);
            ItemStack head = new ItemStack(Items.PLAYER_HEAD);
            applySkin(head, texture);
            return head;
        }

        ItemNames.Info info = ItemNames.info(itemId);
        Identifier model = modelFor(itemId, info);

        Item item = info == null ? null : itemFor(info.material());
        // The pack needs some kind of base; paper is Hypixel's most common one
        if (item == null && model != null) item = Items.PAPER;
        if (item == null) return fallback(itemId);

        ItemStack stack = new ItemStack(item);
        if (model != null) {
            // The server look: the same reference that the real item carries
            stack.set(DataComponents.ITEM_MODEL, model);
        } else if (item == Items.PLAYER_HEAD && info != null && info.skin() != null && !info.skin().isBlank()) {
            applySkin(stack, info.skin());
        }

        Integer colour = info == null ? null : parseColour(info.color());
        if (colour != null && item != Items.PLAYER_HEAD) {
            try {
                stack.set(DataComponents.DYED_COLOR, new DyedItemColor(colour));
            } catch (RuntimeException ignored) {
                // Not every item can be dyed; then it stays undyed
            }
        }
        return stack;
    }

    /**
     * The model for an ID: first the reference that Hypixel names itself, otherwise guessed.
     *
     * Hypixel's item list carries the item_model field for every item - exactly the reference that
     * the real item carries. Going by the file name in the pack is only the fallback and
     * goes wrong as soon as it differs: ENCHANTED_RUBY_VEILSHROOM points to
     * .../resources/ruby_veilshroom, so without the "enchanted_". Until now the
     * paper base then remained, and the banner showed a sheet of paper instead of the mushroom.
     *
     * The named reference is only used if the pack actually carries it - otherwise
     * the client draws a missing model, which looks worse than the base.
     */
    private static Identifier modelFor(String itemId, ItemNames.Info info) {
        String named = info == null ? null : info.itemModel();
        if (named != null && !named.isBlank()) {
            Identifier parsed = Identifier.tryParse(named.trim());
            if (parsed != null && packKnows(parsed)) return parsed;
        }
        return packModel(itemId);
    }

    /** Does the client know this model? Vanilla always, everything else only from the pack. */
    private static boolean packKnows(Identifier model) {
        // Some of the references point to vanilla (minecraft:bamboo) - those are always there
        if ("minecraft".equals(model.getNamespace())) return true;
        refreshIndex();
        if (modelIndex.isEmpty()) return false;
        String path = model.getPath();
        String name = path.substring(path.lastIndexOf('/') + 1);
        return modelIndex.containsKey(name);
    }

    /**
     * The model from the server pack for an ID, or null.
     *
     * The pack puts a definition per item under items/item/<kategorie>/<name>.json;
     * the name is the ID in lowercase. The category cannot be
     * guessed, so the list is read from the loaded pack - anew every few
     * minutes, because the pack is only there after joining Hypixel.
     */
    private static Identifier packModel(String itemId) {
        refreshIndex();
        String name = itemId.toLowerCase(Locale.ROOT);
        Identifier model = modelIndex.get(name);
        // Some items only have a picture per rarity (safari_belt_epic): then the best one there is
        for (int i = 0; model == null && i < RARITY_MODELS.size(); i++) model = modelIndex.get(name + RARITY_MODELS.get(i));
        return model;
    }

    private static final java.util.List<String> RARITY_MODELS = java.util.List.of("_mythic", "_legendary", "_epic", "_rare", "_uncommon", "_common");

    private static synchronized void refreshIndex() {
        long now = System.currentTimeMillis();
        if (now - indexBuiltAt < INDEX_TTL_MILLIS && !modelIndex.isEmpty()) return;
        indexBuiltAt = now;

        Map<String, Identifier> fresh = new HashMap<>();
        try {
            Map<Identifier, ?> found = Minecraft.getInstance().getResourceManager().listResources(PACK_ITEM_ROOT,
                    id -> PACK_NAMESPACE.equals(id.getNamespace()) && id.getPath().endsWith(".json"));
            for (Identifier file : found.keySet()) {
                // items/item/uncategorized/plasma.json -> item/uncategorized/plasma
                String path = file.getPath();
                String modelPath = path.substring("items/".length(), path.length() - ".json".length());
                String name = modelPath.substring(modelPath.lastIndexOf('/') + 1);
                fresh.putIfAbsent(name, Identifier.fromNamespaceAndPath(PACK_NAMESPACE, modelPath));
            }
        } catch (RuntimeException e) {
            ShokiMod.LOGGER.warn("[ShokiMod] Could not read item models from the server pack: {}", e.toString());
        }

        if (!fresh.isEmpty() || modelIndex.isEmpty()) {
            if (fresh.size() != modelIndex.size()) {
                ShokiMod.LOGGER.info("[ShokiMod] {} item models known from the server pack", fresh.size());
                // A new pack means new images: the old stacks no longer apply
                cache.clear();
            }
            modelIndex = fresh;
        }
    }

    private static Item itemFor(String material) {
        if (material == null || material.isBlank()) return null;
        String path = LEGACY.getOrDefault(material, material.toLowerCase(Locale.ROOT));
        try {
            Identifier id = Identifier.parse("minecraft:" + path);
            Item item = BuiltInRegistries.ITEM.getValue(id);
            return item == null || item == Items.AIR ? null : item;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The texture of a head, the way Hypixel delivers it: as a Base64 profile property */
    private static void applySkin(ItemStack stack, String skin) {
        try {
            PropertyMap properties = new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", skin)));
            GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(skin.getBytes()), "shokimod", properties);
            stack.set(DataComponents.PROFILE, ResolvableProfile.createResolved(profile));
        } catch (RuntimeException e) {
            // Then just a head without a face
        }
    }

    /** "255,0,0" as in the item list */
    private static Integer parseColour(String text) {
        if (text == null || text.isBlank()) return null;
        String[] parts = text.split(",");
        if (parts.length != 3) return null;
        try {
            int r = Integer.parseInt(parts[0].trim());
            int g = Integer.parseInt(parts[1].trim());
            int b = Integer.parseInt(parts[2].trim());
            return (r & 0xFF) << 16 | (g & 0xFF) << 8 | (b & 0xFF);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static ItemStack fallback(String itemId) {
        if (itemId.startsWith("SHARD_")) return new ItemStack(Items.PRISMARINE_SHARD);
        if (itemId.startsWith("ENCHANTMENT_")) return new ItemStack(Items.ENCHANTED_BOOK);
        return new ItemStack(Items.NETHER_STAR);
    }
}
