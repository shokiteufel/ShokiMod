package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.chat.Chat2Support.Place;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.ChatTabCategory;
import com.shokiteufel.shokimod.data.ModConfig.CompactDoubleHookPosition;
import com.shokiteufel.shokimod.data.ModConfig.FishingCategory;
import com.shokiteufel.shokimod.util.SeaCreatures;

import net.minecraft.network.chat.Component;

import org.junit.jupiter.api.Test;

import java.util.function.Consumer;

import static com.shokiteufel.shokimod.chat.Chat2Support.component;
import static com.shokiteufel.shokimod.chat.Chat2Support.normal;
import static com.shokiteufel.shokimod.chat.Chat2Support.plain;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Fishing > Shorten Fishing Message and Compact Double Hook (after SkyHanni, {@code SeaCreatureManager}): the line "It's a Double Hook!" and the catch line
 * of the sea creature, with the time window of 100 milliseconds, left and right, "Shorten" alone, both, and both off.
 */
class SeaCreatureLinesTest {

    private static final String DOUBLE_HOOK = "§aIt's a Double Hook! Woot woot!";
    private static final String SQUID = "§fA Squid appeared.";

    private static FishingCategory fishing(Consumer<FishingCategory> on) {
        FishingCategory f = new FishingCategory();
        on.accept(f);
        return f;
    }

    /** A sequence of lines through the chat machine, with its own clock */
    private static final class Way {
        final ChatFilterEngine engine = new ChatFilterEngine();
        final ChatTabCategory chat = new ChatTabCategory();
        final FishingCategory fishing;
        final Place place = new Place("Hub");
        long now = 100_000L;

        Way(FishingCategory fishing) {
            this.fishing = fishing;
        }

        /** A line (with colour codes), this many milliseconds after the previous one */
        ChatVerdict line(String legacy, long afterMillis) {
            now += afterMillis;
            return engine.decide(plain(legacy), component(legacy), chat, fishing, place, now);
        }
    }

    private static String shown(ChatVerdict v) {
        assertEquals(ChatVerdict.Kind.REPLACE, v.kind(), "the line is replaced");
        assertEquals(1, v.lines().size());
        return v.lines().get(0).legacyText();
    }

    // ---- the line "It's a Double Hook!" ----

    @Test
    void theDoubleHookLineIsHiddenWithCompactDoubleHook() {
        for (String line : new String[] {DOUBLE_HOOK, "§aIt's a Double Hook!", "It's a Double Hook! Woot woot!", "It's a Double Hook!"}) {
            Way way = new Way(fishing(f -> f.compactDoubleHook = true));
            assertEquals(ChatVerdict.Kind.HIDE, way.line(line, 20).kind(), "hidden: " + line);
        }
    }

    @Test
    void theDoubleHookLineStaysWithoutTheSwitchAndNothingIsRemembered() {
        // Shorten alone: the line stays, and the catch line gets no addition
        Way way = new Way(fishing(f -> f.shortenFishingMessage = true));
        assertEquals(ChatVerdict.Kind.SHOW, way.line(DOUBLE_HOOK, 20).kind());
        assertEquals(normal("§9You caught a §fSquid§9!"), shown(way.line(SQUID, 10)));
        // Everything off: nothing applies
        Way off = new Way(new FishingCategory());
        assertEquals(ChatVerdict.Kind.SHOW, off.line(DOUBLE_HOOK, 20).kind());
        assertEquals(ChatVerdict.Kind.SHOW, off.line(SQUID, 10).kind());
    }

    @Test
    void otherLinesWithTheSameWordsAreNotTheDoubleHookLine() {
        Way way = new Way(fishing(f -> f.compactDoubleHook = true));
        assertEquals(ChatVerdict.Kind.SHOW, way.line("§7Someone: It's a Double Hook!", 20).kind(), "a sentence in a player's chat");
        assertEquals(ChatVerdict.Kind.SHOW, way.line("It's a Double Hook! Woot woot! Really!", 20).kind(), "with an addition it is not the line");
        assertEquals(ChatVerdict.Kind.SHOW, way.line(SQUID, 10).kind(), "nothing remembered: the catch line stays");
    }

    // ---- the catch line with the time window ----

    @Test
    void theCatchLineGetsDoubleHookInFrontWithLeft() {
        Way way = new Way(fishing(f -> f.compactDoubleHook = true));
        way.line(DOUBLE_HOOK, 20);
        assertEquals(normal("§e§lDOUBLE HOOK! §fA Squid appeared."), shown(way.line(SQUID, 30)));
    }

    @Test
    void theCatchLineGetsDoubleHookBehindWithRight() {
        Way way = new Way(fishing(f -> {
            f.compactDoubleHook = true;
            f.compactDoubleHookPosition = CompactDoubleHookPosition.RIGHT;
        }));
        way.line(DOUBLE_HOOK, 20);
        ChatVerdict v = way.line(SQUID, 30);
        assertEquals(normal("§fA Squid appeared.§r §e§lDOUBLE HOOK!"), shown(v));
        StyledText styled = StyledText.of(v.lines().get(0).component());
        assertEquals("A Squid appeared. DOUBLE HOOK!", styled.plain());
        assertTrue(styled.styleAt(styled.plain().indexOf("DOUBLE")).isBold(), "the addition is bold");
    }

    @Test
    void aMissingPositionCountsAsLeft() {
        Way way = new Way(fishing(f -> {
            f.compactDoubleHook = true;
            f.compactDoubleHookPosition = null;
        }));
        way.line(DOUBLE_HOOK, 20);
        assertEquals(normal("§e§lDOUBLE HOOK! §fA Squid appeared."), shown(way.line(SQUID, 30)));
    }

    @Test
    void theWindowIsAHundredMillisecondsLong() {
        Way exactly = new Way(fishing(f -> f.compactDoubleHook = true));
        exactly.line(DOUBLE_HOOK, 20);
        assertEquals(normal("§e§lDOUBLE HOOK! §fA Squid appeared."), shown(exactly.line(SQUID, 100)), "exactly 100 ms: still included");

        Way late = new Way(fishing(f -> f.compactDoubleHook = true));
        late.line(DOUBLE_HOOK, 20);
        assertEquals(ChatVerdict.Kind.SHOW, late.line(SQUID, 101).kind(), "101 ms: too late, the line stays as it is");
    }

    @Test
    void shortenAloneReplacesTheCatchLine() {
        Way way = new Way(fishing(f -> f.shortenFishingMessage = true));
        assertEquals(normal("§9You caught a §fSquid§9!"), shown(way.line(SQUID, 20)));
    }

    @Test
    void shortenAndDoubleHookTogetherLeftAndRight() {
        Way left = new Way(fishing(f -> {
            f.shortenFishingMessage = true;
            f.compactDoubleHook = true;
        }));
        assertEquals(ChatVerdict.Kind.HIDE, left.line(DOUBLE_HOOK, 20).kind());
        assertEquals(normal("§e§lDOUBLE HOOK! §9You caught a §fSquid§9!"), shown(left.line(SQUID, 20)));

        Way right = new Way(fishing(f -> {
            f.shortenFishingMessage = true;
            f.compactDoubleHook = true;
            f.compactDoubleHookPosition = CompactDoubleHookPosition.RIGHT;
        }));
        right.line(DOUBLE_HOOK, 20);
        assertEquals(normal("§9You caught a §fSquid§9!§r §e§lDOUBLE HOOK!"), shown(right.line(SQUID, 20)));
    }

    @Test
    void theNameKeepsTheColourOfTheCreatureAndTheArticleFollowsTheLetter() {
        Way way = new Way(fishing(f -> f.shortenFishingMessage = true));
        assertEquals(normal("§9You caught an §aInkling§9!"), shown(way.line("§eYou get an inkling that you've caught... an Inkling!", 20)));
        assertEquals(normal("§9You caught a §6Yeti§9!"), shown(way.line("§fWhat is this creature!?", 20)));
        assertEquals(normal("§9You caught §6The Loch Emperor§9!"), shown(way.line("The Loch Emperor arises from the depths.", 20)),
                "a name with The in front gets no article");
    }

    @Test
    void theTwoHubCreaturesAreShortened() {
        Way way = new Way(fishing(f -> f.shortenFishingMessage = true));
        assertEquals(normal("§9You caught an §5Outpost Protector§9!"), shown(way.line("§eYou have awoken the Outpost Protector, prepare for a battle!", 20)));
        assertEquals(normal("§9You caught a §6Hub Guardian§9!"), shown(way.line("§aYou've discovered a Hub Guardian of the sea.", 20)));
    }

    @Test
    void theTwoHubCreaturesOnlyLiveOnTheHub() {
        for (String name : new String[]{"Outpost Protector", "Hub Guardian"}) {
            assertTrue(SeaCreatures.availableIn(name, "Hub"), name);
            assertFalse(SeaCreatures.availableIn(name, "Crimson Isle"), name);
        }
    }

    @Test
    void theArticleIsAOrAn() {
        assertEquals("a ", SeaCreatureLines.articleOf("Squid"));
        assertEquals("an ", SeaCreatureLines.articleOf("Inkling"));
        assertEquals("an ", SeaCreatureLines.articleOf("Agarimoo"));
        assertEquals("an ", SeaCreatureLines.articleOf("Oasis Rabbit"));
        assertEquals("an ", SeaCreatureLines.articleOf("Ent"));
        assertEquals("a ", SeaCreatureLines.articleOf("Yeti"));
        assertEquals("a ", SeaCreatureLines.articleOf("gorF"));
        assertEquals("an ", SeaCreatureLines.articleOf("Abyssal Miner"));
        assertEquals("", SeaCreatureLines.articleOf("The Loch Emperor"));
        assertEquals("", SeaCreatureLines.articleOf(""));
        assertEquals("", SeaCreatureLines.articleOf(null));
    }

    @Test
    void everyCreatureColourIsOneOfTheSixteenColours() {
        for (SeaCreatures.Creature c : SeaCreatures.all()) {
            String code = SeaCreatureLines.legacyCodeOf(c.colour());
            assertNotNull(code, c.name() + " has a colour that is not a colour code: " + Integer.toHexString(c.colour()));
            assertEquals(2, code.length());
        }
        assertNull(SeaCreatureLines.legacyCodeOf(0x123456));
        assertEquals("§6", SeaCreatureLines.legacyCodeOf(0xFFAA00));
    }

    // ---- the memory ----

    @Test
    void theTimeIsForgottenAfterACatchLineButNotAfterAnotherLine() {
        Way way = new Way(fishing(f -> f.compactDoubleHook = true));
        way.line(DOUBLE_HOOK, 20);
        // A line in between that is not a catch (for example that of an auto pet rule): the point in time stays
        assertEquals(ChatVerdict.Kind.SHOW, way.line("§aAutopet equipped your §7[Lvl 100] Squid§a! §c§lVIEW RULE", 10).kind());
        assertEquals(normal("§e§lDOUBLE HOOK! §fA Squid appeared."), shown(way.line(SQUID, 10)));
        // After that it is forgotten: the next catch comes without the addition
        assertEquals(ChatVerdict.Kind.SHOW, way.line(SQUID, 10).kind(), "without your own Double Hook line no addition");
    }

    @Test
    void aNewWorldForgetsTheDoubleHook() {
        Way way = new Way(fishing(f -> f.compactDoubleHook = true));
        way.line(DOUBLE_HOOK, 20);
        way.engine.worldChanged(way.chat);
        assertEquals(ChatVerdict.Kind.SHOW, way.line(SQUID, 10).kind());
    }

    @Test
    void theCocoonLineAndPartyLinesAreNoCatchLine() {
        Way way = new Way(fishing(f -> {
            f.shortenFishingMessage = true;
            f.compactDoubleHook = true;
        }));
        way.line(DOUBLE_HOOK, 20);
        assertEquals(ChatVerdict.Kind.SHOW, way.line("§aCAUGHT! You cocooned a Yeti!", 10).kind());
        assertEquals(ChatVerdict.Kind.SHOW, way.line("§9Party §8> §b[MVP+] Someone§f: A Squid appeared.", 10).kind());
        assertEquals(ChatVerdict.Kind.SHOW, way.line("Hello there", 10).kind());
        // The point in time is still there
        assertEquals(normal("§e§lDOUBLE HOOK! §9You caught a §fSquid§9!"), shown(way.line(SQUID, 10)));
    }

    // ---- the place and the old paths ----

    @Test
    void outsideSkyBlockNothingHappens() {
        Way way = new Way(fishing(f -> {
            f.shortenFishingMessage = true;
            f.compactDoubleHook = true;
        }));
        way.place.skyblock = false;
        assertEquals(ChatVerdict.Kind.SHOW, way.line(DOUBLE_HOOK, 20).kind());
        assertEquals(ChatVerdict.Kind.SHOW, way.line(SQUID, 10).kind());
    }

    @Test
    void theOldCallWithoutFishingSettingsLeavesTheLinesAlone() {
        ChatFilterEngine engine = new ChatFilterEngine();
        ChatTabCategory chat = new ChatTabCategory();
        Place place = new Place("Hub");
        assertEquals(ChatVerdict.Kind.SHOW, engine.decide(plain(DOUBLE_HOOK), component(DOUBLE_HOOK), chat, place, 1000L).kind());
        assertEquals(ChatVerdict.Kind.SHOW, engine.decide(plain(SQUID), component(SQUID), chat, place, 1010L).kind());
        assertEquals(ChatVerdict.Kind.SHOW, engine.decide(plain(SQUID), null, chat, place, 1020L).kind());
    }

    @Test
    void theChatSwitchesStillWorkNextToTheFishingLines() {
        Way way = new Way(fishing(f -> f.compactDoubleHook = true));
        way.chat.shortenCoinAmounts = true;
        ChatVerdict v = way.line("§aYou earned §650,000 coins§a!", 20);
        assertEquals(normal("§aYou earned §650k coins§a!"), shown(v));
        way.chat.filterTypes.empty = true;
        assertEquals(ChatVerdict.Kind.HIDE, way.line("", 20).kind());
    }

    @Test
    void withoutAComponentTheLineHasNoStyleButStillWorks() {
        Way way = new Way(fishing(f -> f.shortenFishingMessage = true));
        ChatVerdict v = way.engine.decide("A Squid appeared.", null, way.chat, way.fishing, way.place, 5000L);
        assertEquals(normal("§9You caught a §fSquid§9!"), shown(v));
    }

    // ---- the way into the game (ChatFilters.hides) ----

    private static void with(Consumer<ModConfig> change, Runnable then) {
        ModConfig saved = ModConfig.INSTANCE;
        String savedType = GameState.Server.gametype;
        try {
            ModConfig.INSTANCE = new ModConfig();
            GameState.Server.gametype = com.shokiteufel.shokimod.data.ModConstants.GAME_TYPE_SKYBLOCK;
            change.accept(ModConfig.INSTANCE);
            then.run();
        } finally {
            ModConfig.INSTANCE = saved;
            GameState.Server.gametype = savedType;
        }
    }

    /**
     * Only the line that gets hidden (HIDE writes nothing into the chat): a replaced line would write through the game, which does not exist here - the verdicts for that
     * are checked by the tests above.
     */
    @Test
    void theWayIntoTheGameHidesTheDoubleHookLineOnlyWithTheSwitchInSkyBlock() {
        Component line = Component.literal("It's a Double Hook! Woot woot!");
        with(c -> {
        }, () -> assertFalse(ChatFilters.hides("It's a Double Hook! Woot woot!", line), "everything off: the line stays"));
        with(c -> c.fishing.shortenFishingMessage = true, () -> assertFalse(ChatFilters.hides("It's a Double Hook! Woot woot!", line), "Shorten alone does not hide it"));
        with(c -> c.fishing.compactDoubleHook = true, () -> {
            ChatFilters.worldChanged();
            assertTrue(ChatFilters.hides("It's a Double Hook! Woot woot!", line));
            ChatFilters.worldChanged();
        });
        with(c -> c.fishing.compactDoubleHook = true, () -> {
            GameState.Server.gametype = "Unknown";
            assertFalse(ChatFilters.hides("It's a Double Hook! Woot woot!", line), "outside of SkyBlock it stays");
        });
    }
}
