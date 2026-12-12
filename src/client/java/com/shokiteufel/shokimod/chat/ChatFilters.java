package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.DungeonLauf;
import com.shokiteufel.shokimod.scanner.MiningState;
import com.shokiteufel.shokimod.scanner.PetState;
import com.shokiteufel.shokimod.scanner.TabListScanner;
import com.shokiteufel.shokimod.util.ScoreboardUtils;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The Chat tab (part 1) in the game: the server's chat line passes through {@link ChatFilterEngine} here; it is hidden by
 * {@link #hides} returning true, replaced by writing the short line into the chat beforehand.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, Chat > Chat Filter Types, Dungeon Filters, Dungeon Boss Messages, Hide Far Deaths, Arachne Hider, Sack Change
 * Hider, Anita's Accessories, Sky Mall Messages, Hide Foraging Buff Messages). The rules come from there (see the classes
 * {@link GeneralChatRules}, {@link DungeonChatRules}, {@link PowderMiningFilter}, {@link CrystalNucleusFilter}, {@link StashFilter},
 * {@link WatchdogFilter}, {@link FarDeathMessages}). The implementation is our own work: Java, the entry point is the existing chat path
 * ({@code NetworkHandler}, after all handlers), the place comes from the area line of the tab list and the dungeon state.
 *
 * <p>This path runs for EVERY chat line: if no switch of the tab is on, it costs one field access per switch and nothing else - neither a
 * string nor a pattern. Replacing only happens via lines that the mod writes into the chat itself ({@code sendSystemMessage}); they do not run
 * back through this path, and a safeguard against loops is in front of it anyway.
 *
 * <p>Chat (part 2): the line now also comes in as a component (with colors, click and hover): whoever rewrites a line builds the new one from the parts of the
 * old one. What the functions need to know from the game (Experimentation Table open, enchanted books in the inventory, drill in the hand) is only read by {@link LivePlace}
 * when asked for; the tick calls {@code poll} so that what is only settled later gets written too.
 */
public final class ChatFilters {

    /** The players within 25 blocks (square) - for Hide Far Deaths */
    private static final double NEAR_RADIUS_SQR = 25.0 * 25.0;
    private static final int LOOK_EVERY_TICKS = 20;

    private static final ChatFilterEngine ENGINE = new ChatFilterEngine();
    private static final ChatPlace LIVE = new LivePlace();

    /** The title of a window of the Experimentation Table: the table itself or one of its three games (Superpairs, Chronomatron, Ultrasequencer) */
    private static final Pattern EXPERIMENT_TABLE = Pattern.compile(
            "(?:Superpairs|Chronomatron|Ultrasequencer) (?:\\(.+\\)|➜ Stakes|Rewards)|Experimentation Table");
    private static final long EXPERIMENT_WINDOW_MILLIS = 3000L;
    private static final Pattern COLOUR_CODE = Pattern.compile("§.");

    private static boolean sending = false;
    private static int ticks = 0;
    /** When the Experimentation Table was last open (milliseconds), or 0 */
    private static long experimentSeenAt = 0L;

    private ChatFilters() {
    }

    /** Is a line of the mod currently being written into the chat? Whoever evaluates Hypixel's lines has then already seen the original */
    public static boolean isSending() {
        return sending;
    }

    /** {@link RareDropMessages#plainWithPetRarity} for readers outside this package */
    public static String plainWithPetRarity(Component message, String plain) {
        return RareDropMessages.plainWithPetRarity(message, plain);
    }

    /** The look at the players nearby, once a second - only if Hide Far Deaths is on */
    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(ChatFilters::tick);
    }

    /** A new world: what the filter remembered across several lines no longer applies */
    public static void worldChanged() {
        ENGINE.worldChanged(ModConfig.INSTANCE.chatTab);
        experimentSeenAt = 0L;
        SkyblockXpInChat.reset();
    }

    /**
     * Should the line not be shown? If a short one takes its place, this call writes it into the chat.
     *
     * @param plain the line without color codes
     */
    public static boolean hides(String plain) {
        return hides(plain, null);
    }

    /**
     * Like {@link #hides(String)}, with the line as a component: whoever rewrites a line (shortening coins, adding the name of a pet ...) needs its styles.
     *
     * @param plain   the line without color codes
     * @param message the server's line as a component; null works (then the lines that get rewritten have no style)
     */
    public static boolean hides(String plain, Component message) {
        if (sending) return false;
        // Cheap first: if nothing is on, this is the end
        if (!FeatureGate.chatFilters()) return false;
        // Fishing > Shorten Fishing Message / Compact Double Hook are passed along as their own settings (they do not belong to Chat)
        // Inventory > Pets > Pet Drop Rarity is likewise passed along as its own value (it does not belong to Chat)
        ChatVerdict verdict = ENGINE.decide(plain, message, ModConfig.INSTANCE.chatTab, ModConfig.INSTANCE.fishing, FeatureGate.petRarity(), LIVE, System.currentTimeMillis());
        if (verdict.kind() == ChatVerdict.Kind.SHOW) return false;
        if (verdict.kind() == ChatVerdict.Kind.REPLACE) sendAll(verdict);
        return true;
    }

    private static void sendAll(ChatVerdict verdict) {
        sending = true;
        try {
            for (ChatVerdict.Line line : verdict.lines()) send(line);
        } finally {
            sending = false;
        }
    }

    /** Write a line of the mod into the chat without it coming back through the chat path (for example SkyBlock XP in Chat) */
    public static void say(Component text) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        boolean was = sending;
        sending = true;
        try {
            client.player.sendSystemMessage(text);
        } finally {
            sending = was;
        }
    }

    private static void send(ChatVerdict.Line line) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        if (line.component() != null) {
            client.player.sendSystemMessage(line.component());
            return;
        }
        MutableComponent text = Component.literal(line.text());
        if (line.command() != null) {
            text = text.withStyle(style -> {
                net.minecraft.network.chat.Style s = style.withClickEvent(new ClickEvent.RunCommand(line.command()));
                if (line.hover() != null) s = s.withHoverEvent(new HoverEvent.ShowText(Component.literal(line.hover())));
                return s;
            });
        }
        client.player.sendSystemMessage(text);
    }

    private static void tick(Minecraft client) {
        // Chat (part 2): write what is settled later and watch the Experimentation Table - only if one of the functions depending on it is on
        if (FeatureGate.chatTick()) rewriteTick(client);
        if (!FeatureGate.farDeaths()) return;
        if (++ticks < LOOK_EVERY_TICKS) return;
        ticks = 0;
        if (client == null || client.level == null || client.player == null) return;
        if (!LIVE.skyblock() || LIVE.dungeon() || ChatPlace.isKuudra(LIVE.area())) return;
        long now = System.currentTimeMillis();
        for (AbstractClientPlayer other : client.level.players()) {
            if (other == client.player) continue;
            if (other.distanceToSqr(client.player) <= NEAR_RADIUS_SQR) ENGINE.playerSeen(other.getName().getString(), now);
        }
        ENGINE.prunePlayers(now);
    }

    /** The tick for the rewriting functions: remember the table, then write what is due */
    private static void rewriteTick(Minecraft client) {
        if (client == null || client.player == null) return;
        ModConfig.ChatTabCategory c = ModConfig.INSTANCE.chatTab;
        long now = System.currentTimeMillis();
        if (c.compactExperiments && client.gui.screen() instanceof AbstractContainerScreen<?> screen) {
            String title = COLOUR_CODE.matcher(screen.getTitle().getString()).replaceAll("").trim();
            if (EXPERIMENT_TABLE.matcher(title).matches()) experimentSeenAt = now;
        }
        if (!ENGINE.hasPending() && !c.rareDrop.enchantedBookMissingMessage) return;
        ChatVerdict due = ENGINE.poll(c, LIVE, now);
        if (due.kind() == ChatVerdict.Kind.REPLACE) sendAll(due);
    }

    /** The real place: the area line of the tab list, the dungeon state, the sidebar and the server's address - each only when asked for */
    private static final class LivePlace implements ChatPlace {

        @Override
        public boolean skyblock() {
            return GameState.Server.isSkyblock();
        }

        @Override
        public String area() {
            return GameState.Server.map;
        }

        @Override
        public boolean dungeon() {
            return DungeonLauf.imDungeon() || ChatPlace.isCatacombs(GameState.Server.map);
        }

        @Override
        public boolean sanctuary() {
            Minecraft client = Minecraft.getInstance();
            if (client == null || client.level == null) return false;
            List<String> lines = ScoreboardUtils.getSidebarLines(client);
            for (int i = 0; i < lines.size(); i++) {
                if (ScoreboardUtils.stripColor(lines.get(i)).contains("Arachne's Sanctuary")) return true;
            }
            return false;
        }

        @Override
        public boolean alphaNetwork() {
            Minecraft client = Minecraft.getInstance();
            ServerData server = client == null ? null : client.getCurrentServer();
            return server != null && server.ip != null && server.ip.toLowerCase(Locale.ROOT).contains("alpha.hypixel.net");
        }

        /** Your own name from the game's session */
        @Override
        public String ownName() {
            Minecraft client = Minecraft.getInstance();
            return client == null || client.getUser() == null ? "" : client.getUser().getName();
        }

        /** Ironman and faction from the lines of the tab list that {@code TabListScanner} has already read */
        @Override
        public Map<String, TabPlayers.Extra> tabPlayers() {
            return TabPlayers.read(TabListScanner.lastLines(), ChatPlace.isCrimsonIsle(area()));
        }

        @Override
        public boolean experimentTableRecent(long now) {
            return experimentSeenAt > 0L && now - experimentSeenAt <= EXPERIMENT_WINDOW_MILLIS;
        }

        @Override
        public boolean menuOpen() {
            Minecraft client = Minecraft.getInstance();
            return client != null && client.gui.screen() != null;
        }

        /** The enchanted books in the inventory: the name from the first line of the description, with color codes, and how many of them there are */
        @Override
        public Map<String, Integer> enchantedBooks() {
            Minecraft client = Minecraft.getInstance();
            if (client == null || client.player == null) return Map.of();
            Inventory inventory = client.player.getInventory();
            Map<String, Integer> out = null;
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                ItemStack stack = inventory.getItem(i);
                if (stack.isEmpty() || !stack.is(Items.ENCHANTED_BOOK)) continue;
                String name = bookName(stack);
                if (name == null) continue;
                if (out == null) out = new HashMap<>();
                out.merge(name, stack.getCount(), Integer::sum);
            }
            return out == null ? Map.of() : out;
        }

        private static String bookName(ItemStack stack) {
            ItemLore lore = stack.get(DataComponents.LORE);
            if (lore == null) return null;
            for (Component line : lore.lines()) {
                String text = COLOUR_CODE.matcher(line.getString()).replaceAll("").trim();
                if (text.isEmpty() || text.contains("Combinable in Anvil")) continue;
                return StyledText.of(line).legacy().strip();
            }
            return null;
        }

        /** What multiplies Gemstone Powder, as far as the mod knows it: Sky Mall, the Scatha pet and the drill in the hand */
        @Override
        public PowderContext powderContext() {
            boolean skyMall = "+15% Powder".equals(MiningState.skyMall());
            int scatha = PetState.known() && "Scatha".equalsIgnoreCase(PetState.name()) && "LEGENDARY".equalsIgnoreCase(PetState.rarity())
                    ? PetState.level() : -1;
            Minecraft client = Minecraft.getInstance();
            String heldName = "";
            List<String> heldLore = List.of();
            if (client != null && client.player != null) {
                ItemStack held = client.player.getMainHandItem();
                if (!held.isEmpty()) {
                    heldLore = SkyBlockItems.loreOf(held);
                    heldName = StyledText.of(held.getHoverName()).legacy().strip();
                }
            }
            return new PowderContext(skyMall, scatha, heldName, heldLore);
        }
    }
}
