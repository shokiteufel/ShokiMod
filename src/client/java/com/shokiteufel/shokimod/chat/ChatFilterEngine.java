package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.data.ModConfig.ChatFilterTypesCategory;
import com.shokiteufel.shokimod.data.ModConfig.ChatTabCategory;
import com.shokiteufel.shokimod.data.ModConfig.FishingCategory;

import net.minecraft.network.chat.Component;

import java.util.regex.Pattern;

/**
 * The decision about what happens to a chat line: line (without color codes), settings, place and clock in, a {@link ChatVerdict} out.
 * Without Minecraft - everything the filter remembers across several lines (the blocks of the chests and runs, the stash, the Watchdog message, who was
 * nearby) lives in this object; {@link ChatFilters} holds one of them for the game, the tests a new one per case.
 *
 * The order: first the multi-line blocks, then the filters with their own memory (Watchdog, stash, Powder Mining, Crystal Nucleus - each one
 * has to see every line), then the simple switches of "Chat Filter Types" in SkyHanni's order, then the switches of "Chat" (dungeon,
 * deaths, Arachne, sacks). Each group first asks its switch - one field access -, then the place, and only then the line.
 *
 * Chat (part 2): before and after that run the functions that rewrite a line ({@link ChatRewrites}): first those that shorten lines (potion, Bestiary,
 * Enchanting, Jacob - after the filters with memory, before the simple switches), then those that change a line that was not hidden (pet rarity, Dark
 * Auction, Powder, coins). What becomes due later is delivered by {@link #poll}.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code ChatFilter}): there every chat line runs through a sequence of switches and lists, and the first
 * group that matches hides the line. The implementation is our own work: Java, a decision as a pure value (hide, replace, leave) instead
 * of an event, and an exchangeable place.
 */
public final class ChatFilterEngine {

    /** "[Sacks] +269 items. (Last 5s.)" - the summary line of the sacks, also with two halves ("+10 items, -5 items") */
    private static final Pattern SACK_SUMMARY = Pattern.compile(
            "^\\[Sacks]\\s*[+-][\\d,.]+ items?(?:,\\s*[+-][\\d,.]+ items?)*\\.?(?:\\s*\\(Last [^)]*\\))?\\.?$");

    /** Venom Shot always matches, even in Arachne's Sanctuary */
    private static final Pattern ARACHNE_VENOM = Pattern.compile(
            "Arachne(?:'s (?:Keeper|Brood))? used Venom Shot on you hitting you for [\\d.,]+ damage and infecting you with venom\\.");
    private static final ChatRule[] ARACHNE_ANNOUNCE = {
            ChatRule.regex("placed an Arachne's Calling!", "☄ .* placed an Arachne's Calling!.*"),
            ChatRule.regex("placed an Arachne Crystal!", "☄ .* placed an Arachne Crystal! Something is awakening!"),
            ChatRule.regex("[BOSS] Arachne: ", "\\[BOSS] Arachne: (?:The Era of Spiders begins now\\.|Ahhhh\\.\\.\\.A Calling\\.\\.\\.)"),
            ChatRule.exact(" ".repeat(30) + "ARACHNE DOWN!"),
    };

    private final CrystalNucleusFilter nucleus = new CrystalNucleusFilter();
    private final WrapperBlocks blocks = new WrapperBlocks(nucleus);
    private final StashFilter stash = new StashFilter();
    private final WatchdogFilter watchdog = new WatchdogFilter();
    private final FarDeathMessages deaths = new FarDeathMessages();
    private final ChatRewrites rewrites = new ChatRewrites();

    /** New world: what was remembered across several lines no longer applies. {@code c} may be null (then everything is forgotten) */
    public void worldChanged(ChatTabCategory c) {
        blocks.reset();
        nucleus.reset();
        watchdog.reset();
        deaths.reset();
        rewrites.reset();
        // With "Once Per World" the last reported stash state no longer applies either
        stash.worldChanged(c == null || c.filterTypes == null || c.filterTypes.stashOncePerWorld);
    }

    /** A player is standing nearby (for Hide Far Deaths); called by the tick */
    public void playerSeen(String name, long now) {
        deaths.seen(name, now);
    }

    /** Throw away old entries of the players seen */
    public void prunePlayers(long now) {
        deaths.prune(now);
    }

    /** Is something still waiting that only {@link #poll} will write? */
    public boolean hasPending() {
        return rewrites.pending();
    }

    /**
     * What has become due in the meantime (Chat part 2)? Called by the chat's tick; SHOW means: nothing, REPLACE: write these lines.
     *
     * @param t   the settings of the Chat tab
     * @param p   where you are and what is in the inventory
     * @param now the clock in milliseconds
     */
    public ChatVerdict poll(ChatTabCategory t, ChatPlace p, long now) {
        if (t == null || p == null) return ChatVerdict.SHOW;
        return rewrites.poll(t, p, now);
    }

    /** Like {@link #decide(String, Component, ChatTabCategory, ChatPlace, long)}, without the component of the line: whatever needs style gets none */
    public ChatVerdict decide(String plain, ChatTabCategory t, ChatPlace p, long now) {
        return decide(plain, null, t, p, now);
    }

    /**
     * What happens to this line?
     *
     * @param plain   the line without color codes
     * @param message the line as a component (with colors, click and hover) - or null, then there are no styles (see {@link Incoming})
     * @param t       the settings of the Chat tab
     * @param p       where you are
     * @param now     the clock in milliseconds
     */
    public ChatVerdict decide(String plain, Component message, ChatTabCategory t, ChatPlace p, long now) {
        return decide(plain, message, t, null, p, now);
    }

    /**
     * Like {@link #decide(String, Component, ChatTabCategory, ChatPlace, long)}, plus the settings of Fishing: Shorten Fishing Message and Compact Double Hook
     * rewrite the catch lines of the sea creatures (first stage: hide the line "It's a Double Hook!", second: change the catch line). They do not belong
     * to Chat and therefore come as a separate value; null means Fishing does not intervene.
     *
     * @param fishing the settings of the Fishing tab, or null
     */
    public ChatVerdict decide(String plain, Component message, ChatTabCategory t, FishingCategory fishing, ChatPlace p, long now) {
        return decide(plain, message, t, fishing, false, p, now);
    }

    /**
     * Like {@link #decide(String, Component, ChatTabCategory, FishingCategory, ChatPlace, long)}, plus Inventory > Pets > Pet Drop Rarity: that also rewrites a
     * chat line (the rarity into the message about a pet), but does not belong to Chat and therefore comes as a separate value.
     *
     * @param petRarity whether Pet Drop Rarity is on
     */
    public ChatVerdict decide(String plain, Component message, ChatTabCategory t, FishingCategory fishing, boolean petRarity, ChatPlace p, long now) {
        if (plain == null || t == null || t.filterTypes == null) return ChatVerdict.SHOW;
        ChatFilterTypesCategory f = t.filterTypes;

        // 1. The blocks between two long lines
        ChatVerdict v = blocks.handle(plain, t, p, now);
        if (v != null) return v;

        // 2. Filters with their own memory. They come before the simple switches so that each one sees every line: if "Empty" had already removed the empty line
        // at the end of the Watchdog message, the Watchdog filter would never know that the message is over
        if (f.watchdog) {
            v = watchdog.line(plain, now);
            if (v != null) return v;
        }
        if (f.stashEnabled && p.skyblock()) {
            v = stash.line(plain, f);
            if (v != null) return v;
        }
        if (f.powderEnabled && p.skyblock() && ChatPlace.isMining(p.area()) && PowderMiningFilter.hidesSingle(plain, f)) return ChatVerdict.HIDE;
        if (f.nucleusEnabled && p.skyblock() && ChatPlace.isCrystalHollows(p.area())) {
            v = nucleus.single(plain, f, now);
            if (v != null) return v;
        }

        // 2b. Chat (part 2), first stage: shorten lines. The line is only built if one of these switches is on
        boolean rewriting = t.anyRewrite();
        // Fishing > Shorten Fishing Message / Compact Double Hook: their own switches, same path
        boolean seaLines = fishing != null && fishing.anyChatLine();
        Incoming in = rewriting || seaLines || petRarity ? new Incoming(plain, message) : null;
        if (rewriting) {
            v = rewrites.compact(in, t, p, now);
            if (v != null) return v;
        }
        if (seaLines) {
            v = rewrites.compactFishing(in, fishing, p, now);
            if (v != null) return v;
        }

        // 3. The simple switches of Chat Filter Types
        if (hidesGeneral(plain, f, t, p)) return ChatVerdict.HIDE;

        // 4. The switches of Chat
        if (hidesChat(plain, t, p, now)) return ChatVerdict.HIDE;

        // 5. Chat (part 2), second stage: rewrite a line that has survived up to here
        return rewriting || seaLines || petRarity ? rewrites.modify(in, t, fishing, petRarity, p, now) : ChatVerdict.SHOW;
    }

    /** The simple switches: one group of lines per switch (order as in SkyHanni) */
    private static boolean hidesGeneral(String s, ChatFilterTypesCategory f, ChatTabCategory t, ChatPlace p) {
        if (f.hypixelLobbies && ChatRule.any(GeneralChatRules.LOBBY, s)) return true;
        if (f.empty && s.isBlank()) return true;
        if (f.warping && ChatRule.any(GeneralChatRules.WARPING, s)) return true;
        if (f.welcome && ChatRule.any(GeneralChatRules.WELCOME, s)) return true;
        if (f.guildEventExp && ChatRule.any(GeneralChatRules.GUILD_EVENT_EXP, s)) return true;
        if (f.friendJoinLeft && ChatRule.any(GeneralChatRules.FRIEND_JOIN_LEFT, s)) return true;
        if (f.killCombo && ChatRule.any(GeneralChatRules.KILL_COMBO, s)) return true;
        if (f.profileJoin && ChatRule.any(GeneralChatRules.PROFILE_JOIN, s)) return true;
        if (f.parkour && ChatRule.any(GeneralChatRules.PARKOUR, s)) return true;
        if (f.teleportPads && ChatRule.any(GeneralChatRules.TELEPORT_PADS, s)) return true;
        if (f.masterChef && ChatRule.any(GeneralChatRules.MASTER_CHEF, s)) return true;
        if (f.alphaAchievements && p.alphaNetwork() && ChatRule.any(GeneralChatRules.ALPHA_ACHIEVEMENTS, s)) return true;
        if (f.others && ChatRule.any(GeneralChatRules.OTHERS, s)) return true;
        if (f.winterGift && ChatRule.any(GeneralChatRules.WINTER_GIFT, s)) return true;
        if (f.eventLevelUp && ChatRule.any(GeneralChatRules.EVENT_LEVEL_UP, s)) return true;
        if (f.fireSale && ChatRule.any(GeneralChatRules.FIRE_SALE, s)) return true;
        if (f.rewardBundles && ChatRule.any(GeneralChatRules.REWARD_BUNDLES, s)) return true;
        if (f.factoryUpgrade && ChatRule.any(GeneralChatRules.FACTORY_UPGRADE, s)) return true;
        if (f.hoppityEggs && ChatRule.any(GeneralChatRules.HOPPITY_EGGS, s)) return true;
        if (f.hoppityBegun && ChatRule.any(GeneralChatRules.HOPPITY_BEGUN, s)) return true;
        if (f.sacrifice && ChatRule.any(GeneralChatRules.SACRIFICE, s)) return true;
        if (f.diana && ChatRule.any(GeneralChatRules.DIANA, s)) return true;
        // "outside of ..." only applies where the area has been read: an unknown one is not "outside"
        if (t.hideAnita && p.skyblock() && ChatPlace.known(p.area()) && !ChatPlace.isGarden(p.area()) && ChatRule.any(GeneralChatRules.ANITA, s)) return true;
        if (t.hideSkyMall && p.skyblock() && ChatPlace.known(p.area()) && !ChatPlace.isMining(p.area()) && ChatRule.any(GeneralChatRules.SKY_MALL, s)) return true;
        if (t.hideForagingBuff && p.skyblock() && ChatPlace.known(p.area()) && !ChatPlace.isForaging(p.area())
                && ChatRule.any(GeneralChatRules.LOTTERY, s)) return true;
        if (f.unmineableTrees && p.skyblock() && ChatPlace.isForagingCustomTrees(p.area()) && ChatRule.any(GeneralChatRules.UNMINEABLE_TREES, s)) return true;
        if (f.huntingRedundantComments && p.skyblock() && ChatPlace.isMoonglade(p.area()) && ChatRule.any(GeneralChatRules.HUNTING_REDUNDANT, s)) return true;
        if (f.huntingSwoopAxe && ChatRule.any(GeneralChatRules.SWOOP_AXE, s)) return true;
        if (f.gardenNoPest && p.skyblock() && ChatPlace.isGarden(p.area()) && ChatRule.any(GeneralChatRules.GARDEN_NO_PEST, s)) return true;
        return f.legacyItemsWarning && ChatRule.any(GeneralChatRules.LEGACY_ITEMS, s);
    }

    /** The switches of Chat: dungeon, deaths, Arachne, sacks */
    private boolean hidesChat(String s, ChatTabCategory t, ChatPlace p, long now) {
        if (t.hideArachne && p.skyblock() && ChatPlace.isSpiderDen(p.area()) && hidesArachne(s, p)) return true;

        if (t.anyDungeonFilter() || t.dungeonBossMessages) {
            if (p.dungeon() && hidesDungeon(s, t)) return true;
        }

        if (t.hideFarDeaths && p.skyblock() && !p.dungeon() && !ChatPlace.isKuudra(p.area()) && deaths.hides(s, now)) return true;

        if (t.hideSacksChange && s.startsWith("[Sacks]") && SACK_SUMMARY.matcher(s.trim()).matches()) {
            return !t.onlyHideSacksChangeOnGarden || (p.skyblock() && ChatPlace.isGarden(p.area()));
        }
        return false;
    }

    /** Arachne: Venom Shot always, the rest only outside the Sanctuary */
    private static boolean hidesArachne(String s, ChatPlace p) {
        if (s.contains("Venom Shot") && ARACHNE_VENOM.matcher(s).matches()) return true;
        return ChatRule.any(ARACHNE_ANNOUNCE, s) && !p.sanctuary();
    }

    /** The Dungeon Filters (one switch per kind) and the speeches of the bosses */
    private static boolean hidesDungeon(String s, ChatTabCategory t) {
        if (t.dungeonPrepare && ChatRule.any(DungeonChatRules.PREPARE, s)) return true;
        if (t.dungeonStart && ChatRule.any(DungeonChatRules.START, s)) return true;
        if (t.dungeonAmbience && ChatRule.any(DungeonChatRules.AMBIENCE, s)) return true;
        if (t.dungeonPickup && ChatRule.any(DungeonChatRules.PICKUP, s)) return true;
        if (t.dungeonReminder && ChatRule.any(DungeonChatRules.REMINDER, s)) return true;
        if (t.dungeonBuff && ChatRule.any(DungeonChatRules.BUFF, s)) return true;
        if (t.dungeonNotPossible && ChatRule.any(DungeonChatRules.NOT_POSSIBLE, s)) return true;
        if (t.dungeonDamage && ChatRule.any(DungeonChatRules.DAMAGE, s)) return true;
        if (t.dungeonAbility && ChatRule.any(DungeonChatRules.ABILITY, s)) return true;
        if (t.dungeonPuzzle && ChatRule.any(DungeonChatRules.PUZZLE, s)) return true;
        if (t.dungeonEnd && ChatRule.any(DungeonChatRules.END, s)) return true;
        return t.dungeonBossMessages && DungeonChatRules.isBossMessage(s);
    }
}
