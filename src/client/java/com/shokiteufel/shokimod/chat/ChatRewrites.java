package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.data.ModConfig.ChatTabCategory;
import com.shokiteufel.shokimod.data.ModConfig.FishingCategory;
import com.shokiteufel.shokimod.data.ModConfig.PlayerMessagesCategory;
import com.shokiteufel.shokimod.data.ModConfig.RareDropMessagesCategory;

import java.util.ArrayList;
import java.util.List;

/**
 * Chat (part 2): the functions that rewrite a chat line instead of only hiding it - shortened (potion, Bestiary, Enchanting, Jacob), supplemented (Dark Auction,
 * pet rarity, book name) or with a changed number (Shorten Coin Amounts, Show Actual Powder Gained). Everything remembered for this across several lines lives in
 * this object; {@link ChatFilterEngine} holds one of them.
 *
 * Two stages, as in SkyHanni (event "Allow", then "Modify"):
 * <ol>
 * <li>{@link #compact}: swallows lines and writes a short one (potion, Bestiary, Enchanting, Jacob). Comes before the simple hide switches of part 1.</li>
 * <li>{@link #modify}: rewrites a line that nobody has hidden (pet rarity, Dark Auction, Powder, coins) - a line passes through the steps
 * one after another, each gets the result of the previous one.</li>
 * </ol>
 * A step that only has something to write later (Enchanting waits for the last reward, Jacob for the end of the block, the book for the inventory)
 * delivers it via {@link #poll}; the chat's tick calls it.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code features/chat}). The order of the stages and the rule per step come from there (see the class of the step).
 * The implementation is our own work: Java, a decision as a pure value instead of an event, everything against the plain text of the line.
 */
final class ChatRewrites {

    private final CompactBestiary bestiary = new CompactBestiary();
    private final CompactExperimentRewards experiments = new CompactExperimentRewards();
    private final CompactJacobClaim jacob = new CompactJacobClaim();
    private final DarkAuctionItems darkAuction = new DarkAuctionItems();
    private final RareDropMessages rareDrop = new RareDropMessages();
    private final SeaCreatureLines seaLines = new SeaCreatureLines();

    /** New world: what was remembered across several lines no longer applies */
    void reset() {
        bestiary.reset();
        experiments.reset();
        jacob.reset();
        darkAuction.reset();
        rareDrop.reset();
        seaLines.reset();
    }

    /** Is something still waiting that only the tick will write? */
    boolean pending() {
        return experiments.pending() || jacob.pending() || rareDrop.pending();
    }

    /** First stage: swallow lines and write short ones. null means none of these steps is responsible */
    ChatVerdict compact(Incoming in, ChatTabCategory t, ChatPlace p, long now) {
        if (!t.anyCompact() || !p.skyblock()) return null;
        ChatVerdict v;
        if (t.compactPotion != null && t.compactPotion.enabled) {
            v = CompactPotionMessages.line(in, t);
            if (v != null) return v;
        }
        if (t.compactBestiary) {
            v = bestiary.line(in, now);
            if (v != null) return v;
        }
        if (t.compactExperiments) {
            v = experiments.line(in, p.experimentTableRecent(now), now);
            if (v != null) return v;
        }
        if (t.compactJacobClaim && ChatPlace.isGarden(p.area())) {
            v = jacob.line(in, now);
            if (v != null) return v;
        }
        return null;
    }

    /**
     * First stage for Fishing > Compact Double Hook: hide the line "It's a Double Hook!" and remember the time. Null means not responsible.
     * The settings are those of Fishing, not those of Chat.
     */
    ChatVerdict compactFishing(Incoming in, FishingCategory f, ChatPlace p, long now) {
        if (f == null || !f.compactDoubleHook || !p.skyblock()) return null;
        return seaLines.doubleHookLine(in, f, now);
    }

    /** Second stage without the settings of Fishing (the Chat tests and every call from before Fishing > Shorten Fishing Message) */
    ChatVerdict modify(Incoming in, ChatTabCategory t, ChatPlace p, long now) {
        return modify(in, t, null, p, now);
    }

    /**
     * Second stage: rewrite a line that has survived up to here. Returns SHOW, REPLACE (the new line) or HIDE (the line is held back).
     *
     * @param f the settings of Fishing (Shorten Fishing Message, Compact Double Hook); null means the catch lines stay as they are
     */
    ChatVerdict modify(Incoming in, ChatTabCategory t, FishingCategory f, ChatPlace p, long now) {
        return modify(in, t, f, false, p, now);
    }

    /**
     * Like above, plus Inventory > Pets > Pet Drop Rarity (comes from there, does not belong to Chat).
     *
     * @param petRarity whether the rarity should be written into the pet messages
     */
    ChatVerdict modify(Incoming in, ChatTabCategory t, FishingCategory f, boolean petRarity, ChatPlace p, long now) {
        boolean fishing = f != null && f.anyChatLine();
        if ((!t.anyRewrite() && !fishing && !petRarity) || !p.skyblock()) return ChatVerdict.SHOW;
        String plain = in.plain;
        RareDropMessagesCategory rd = t.rareDrop;
        boolean rare = rd != null && plain.startsWith("RARE DROP!");
        if (rare && rd.enchantedBookMissingMessage) rareDrop.noteRareDrop(plain, now);
        if (rare && rd.enchantedBook) {
            ChatVerdict held = rareDrop.book(in, p, now);
            if (held != null) return held;
        }

        StyledText cur = null;

        // Chat (part 4): a player's line is reassembled (Player Messages); any other line is at most touched by the rank hider
        PlayerMessagesCategory pm = t.playerMessages;
        boolean formatting = pm != null && pm.enable;
        boolean translating = t.translator != null && t.translator.translateOnClick;
        boolean hidingRanks = pm != null && pm.playerRankHider;
        PlayerChatParser.Parsed player = null;
        // The rank hider alone also has to know whether it is a player line: it only changes their rank with "Enable Chat Formatting"
        if ((formatting || translating || hidingRanks) && PlayerChatParser.mayBePlayerChat(plain)) {
            player = PlayerChatParser.parse(in.styled(), p.ownName(), p.privateIsland());
        }
        if (player != null) {
            if (formatting) cur = or(cur, PlayerChatFormatter.format(in.styled(), player, pm, p));
        } else if (hidingRanks) {
            cur = or(cur, PlayerChatFormatter.hideRanks(in.styled()));
        }

        if (petRarity && RareDropMessages.mayBePet(plain)) {
            cur = or(cur, RareDropMessages.petRarity(cur != null ? cur : in.styled()));
        }
        if (t.darkAuctionItemDisplay && plain.startsWith("[NPC] Sirius:") && ChatPlace.isDarkAuction(p.area())) {
            cur = or(cur, darkAuction.line(cur != null ? cur : in.styled()));
        }
        if (t.showEffectivePowder && plain.startsWith("    Gemstone Powder") && ChatPlace.isCrystalHollows(p.area())) {
            cur = or(cur, ActualPowder.rewrite(cur != null ? cur : in.styled(), p.powderContext()));
        }
        if (t.shortenCoinAmounts && ShortenCoins.mayApply(cur != null ? cur.plain() : plain)) {
            cur = or(cur, ShortenCoins.rewrite(cur != null ? cur : in.styled()));
        }
        // Fishing: shorten the catch line of a sea creature and/or add "DOUBLE HOOK!"
        if (fishing) {
            cur = or(cur, seaLines.catchLine(cur != null ? cur : in.styled(), f, now));
        }
        // Chat (part 4): finally the click of the translation, on the line as it looks now (a line with its own click stays as it is)
        if (translating && player != null && player.translatable() && !player.message().plain().isBlank()) {
            StyledText base = cur != null ? cur : in.styled();
            if (base.firstClick() == null) {
                StyledText wrapped = TranslateOnClick.wrap(base, TranslateLines.remember(player.message().plain()));
                if (wrapped != null) cur = wrapped;
            }
        }
        // Chat Tabs: the tabs only see the new line. Whether a player wrote it is only known by whoever still has the server's line in front of them - that is, here
        if (cur != null) {
            ChatLineKind kind = player != null ? ChatLineClassifier.kindOf(player, p.ownName()) : ChatLineClassifier.classifyPlain(plain.trim());
            ChatLineMemory.remember(cur.plain(), kind);
        }
        return cur == null ? ChatVerdict.SHOW : ChatVerdict.replace(ChatVerdict.Line.ofComponent(cur.toComponent()));
    }

    private static StyledText or(StyledText before, StyledText result) {
        return result != null ? result : before;
    }

    /** From the tick: what has become due in the meantime? SHOW means: nothing */
    ChatVerdict poll(ChatTabCategory t, ChatPlace p, long now) {
        List<ChatVerdict.Line> out = null;
        if (t.compactExperiments) out = add(out, experiments.poll(now));
        if (t.compactJacobClaim) out = add(out, jacob.poll(now));
        if (t.rareDrop != null && (t.rareDrop.enchantedBook || t.rareDrop.enchantedBookMissingMessage)) out = add(out, rareDrop.poll(t, p, now));
        return out == null ? ChatVerdict.SHOW : new ChatVerdict(ChatVerdict.Kind.REPLACE, out);
    }

    private static List<ChatVerdict.Line> add(List<ChatVerdict.Line> out, ChatVerdict v) {
        if (v == null || v.kind() != ChatVerdict.Kind.REPLACE) return out;
        List<ChatVerdict.Line> list = out == null ? new ArrayList<>() : out;
        list.addAll(v.lines());
        return list;
    }
}
