package com.shokiteufel.shokimod.chat;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Chat (part 3) > Tab Complete: what the mod suggests for the chat input, the way the mixin asks it - without the game. What cannot be checked here (that the
 * mixin takes effect in a running Minecraft, Hypixel's real command list) is in the report; the mixin itself is checked for its form by {@code CommandDispatcherMixinTest}
 * and for its effect by the development client.
 */
class TabCompleteCommandsTest {

    private ModConfig saved;

    @BeforeEach
    void setUp() {
        saved = ModConfig.INSTANCE;
        ModConfig.INSTANCE = new ModConfig();
        GameState.Server.gametype = "SKYBLOCK";
        PartyRoster.INSTANCE.clear();
    }

    @AfterEach
    void tearDown() {
        ModConfig.INSTANCE = saved;
        GameState.resetAll();
        PartyRoster.INSTANCE.clear();
    }

    private static Suggestions complete(String input) {
        return TabCompleteCommands.complete(input, input.length());
    }

    private static List<String> texts(Suggestions s) {
        List<String> out = new ArrayList<>();
        if (s == null) return out;
        for (Suggestion suggestion : s.getList()) out.add(suggestion.getText());
        return out;
    }

    // ---- the suggestions

    @Test
    void callElCompletesToElizabethTheExampleOfTheUser() {
        ModConfig.INSTANCE.chatTab.tabComplete.call = true;
        Suggestions s = complete("/call el");
        // Since 2.5.10 the list knows all contacts: "el" matches Elizabeth and Elle
        assertEquals(List.of("elizabeth", "elle"), texts(s));
        assertEquals(6, s.getRange().getStart(), "the suggestion replaces 'el', not '/call el'");
        assertEquals(8, s.getRange().getEnd());
        assertEquals(List.of("elizabeth"), texts(complete("/call eli")), "with one more letter only Elizabeth");
    }

    @Test
    void callWithNothingTypedOffersEveryContact() {
        ModConfig.INSTANCE.chatTab.tabComplete.call = true;
        assertEquals(AbiphoneContacts.NAMES.size(), complete("/call ").getList().size());
    }

    @Test
    void callFindsANameWithSpacesAsAWholeAndReplacesTheWholeText() {
        ModConfig.INSTANCE.chatTab.tabComplete.call = true;
        Suggestions s = complete("/call clerk s");
        assertEquals(List.of("clerk seraphine"), texts(s));
        assertEquals(6, s.getRange().getStart(), "from the end of '/call ': the whole text 'clerk s' is replaced");
        assertEquals(13, s.getRange().getEnd());
        assertEquals(List.of("alixer"), texts(complete("/call alix")), "a name that up to 2.6.7 only SkyHanni knew");
    }

    @Test
    void visitWithOnlyTheVipSwitchOnOffersTheVipNames() {
        ModConfig.INSTANCE.chatTab.tabComplete.vipVisits = true;
        Suggestions s = complete("/visit p");
        // Brigadier sorts the suggestions (case does not matter); names loaded later can be added, hence only "contains"
        assertTrue(texts(s).containsAll(List.of("prtlhub", "PortalHub")), texts(s).toString());
        assertFalse(texts(s).contains("Minikloon"), "does not start with p");
        assertEquals(7, s.getRange().getStart());
        assertTrue(TabCompleteCommands.active("visit"));
        assertFalse(TabCompleteCommands.active("p"), "VIP Visits only switches on /visit");
    }

    @Test
    void anotherWordOfTheSameCommandSuggestsNothing() {
        ModConfig.INSTANCE.chatTab.tabComplete.call = true;
        assertNull(complete("/call elizabeth "), "nothing to say: the server's list applies");
    }

    @Test
    void aLaterWordOfAPlayerCommandReplacesOnlyThatWord() {
        ModConfig.INSTANCE.chatTab.tabComplete.party = true;
        PartyRoster.INSTANCE.onLine("You'll be partying with: Plum, Carl", "Me");
        Suggestions s = complete("/p kick Pl");
        assertEquals(List.of("Plum"), texts(s));
        assertEquals(8, s.getRange().getStart(), "from the third word on: '/p kick ' is eight characters");
        assertEquals(10, s.getRange().getEnd());
    }

    @Test
    void theCommandWordMayBeTypedInAnyCase() {
        ModConfig.INSTANCE.chatTab.tabComplete.call = true;
        assertEquals(List.of("elizabeth"), texts(complete("/CALL eli")));
    }

    @Test
    void onlyWhatStandsBeforeTheCursorCounts() {
        ModConfig.INSTANCE.chatTab.tabComplete.call = true;
        // Cursor after "/call eli" in "/call elizabeth": the rest behind it is not read
        Suggestions s = TabCompleteCommands.complete("/call elizabeth", 9);
        assertEquals(List.of("elizabeth"), texts(s));
        assertEquals(6, s.getRange().getStart());
        assertEquals(9, s.getRange().getEnd());
    }

    // ---- when the mod says nothing (then the server's list applies)

    @Test
    void withTheSwitchOffNothingIsSuggested() {
        assertNull(complete("/call el"));
        assertNull(complete("/warp "));
        assertNull(complete("/p "));
        // Another switch does not switch this command on
        ModConfig.INSTANCE.chatTab.tabComplete.warps = true;
        assertNull(complete("/call el"));
    }

    @Test
    void outsideSkyBlockNothingIsSuggested() {
        ModConfig.INSTANCE.chatTab.tabComplete.call = true;
        GameState.Server.gametype = "Unknown";
        assertNull(complete("/call el"));
        assertFalse(TabCompleteCommands.active("call"));
        GameState.Server.gametype = "SKYBLOCK";
        assertNotNullAndActive();
    }

    private static void assertNotNullAndActive() {
        assertTrue(TabCompleteCommands.active("call"));
        assertFalse(texts(complete("/call el")).isEmpty());
    }

    @Test
    void theCommandWordItselfAndPlainChatAreLeftToTheGame() {
        ModConfig.INSTANCE.chatTab.tabComplete.call = true;
        assertNull(complete("/ca"), "no space yet: the command word is left to the game");
        assertNull(complete("/call"), "not that either");
        assertNull(complete("call el"), "without a slash it is not a command");
        assertNull(complete("hello world"));
        assertNull(complete(""));
        assertNull(TabCompleteCommands.complete(null, 3));
        assertNull(TabCompleteCommands.complete("/call el", 0), "cursor at the very front");
    }

    @Test
    void whenTheModHasNoCandidateTheServersListStays() {
        ModConfig.INSTANCE.chatTab.tabComplete.call = true;
        assertNull(complete("/call zzzzzz"), "no contact starts like this: do not take away the server's list with an empty one");
    }

    @Test
    void anUnknownCommandIsNoneOfOurs() {
        ModConfig.INSTANCE.chatTab.tabComplete.call = true;
        assertNull(complete("/give el"));
    }

    @Test
    void theSwitchesCarryOverFromTheSettings() {
        ModConfig.TabCompleteCategory c = ModConfig.INSTANCE.chatTab.tabComplete;
        c.warps = true;
        c.onlyBestFriends = true;
        c.stashCommand = true;
        TabCompleteRules.Switches s = TabCompleteCommands.switches();
        assertTrue(s.warps());
        assertTrue(s.onlyBestFriends());
        assertTrue(s.stashCommand());
        assertFalse(s.call());
        assertFalse(s.party());
        assertFalse(TabCompleteCommands.active("call"));
        assertTrue(TabCompleteCommands.active("warp"));
        assertTrue(TabCompleteCommands.active("viewstash"));
    }

    @Test
    void theItemSearchSwitchCarriesOverAndTurnsOnAhsAndBzOnly() {
        assertFalse(TabCompleteCommands.active("ahs"), "off by default");
        assertFalse(TabCompleteCommands.active("bz"));
        ModConfig.INSTANCE.chatTab.tabComplete.searchItems = true;
        assertTrue(TabCompleteCommands.switches().searchItems());
        assertTrue(TabCompleteCommands.active("ahs"));
        assertTrue(TabCompleteCommands.active("bz"));
        assertFalse(TabCompleteCommands.active("ah"), "/ah (the players) stays off");
        assertFalse(TabCompleteCommands.active("call"));
    }

    @Test
    void withThe263SwitchOffTheItemSearchRestsToo() {
        ModConfig.INSTANCE.chatTab.tabComplete.searchItems = true;
        assertTrue(TabCompleteCommands.active("ahs"));
        ModConfig.INSTANCE.update263.enabled = false;
        assertFalse(TabCompleteCommands.switches().searchItems());
        assertFalse(TabCompleteCommands.active("ahs"));
        assertFalse(TabCompleteCommands.active("bz"));
        assertNull(complete("/ahs glo"), "the server's list applies unchanged");
        assertTrue(ModConfig.INSTANCE.chatTab.tabComplete.searchItems, "the switch itself stays as it was");
    }

    @Test
    void withThe263SwitchOffNoSwitchCountsAndNothingIsSuggested() {
        ModConfig.TabCompleteCategory c = ModConfig.INSTANCE.chatTab.tabComplete;
        c.call = true;
        c.warps = true;
        c.party = true;
        assertTrue(TabCompleteCommands.active("call"));
        assertFalse(texts(complete("/call el")).isEmpty());

        ModConfig.INSTANCE.update263.enabled = false;
        TabCompleteRules.Switches s = TabCompleteCommands.switches();
        assertFalse(s.call());
        assertFalse(s.warps());
        assertFalse(s.party());
        assertFalse(TabCompleteCommands.active("call"));
        assertFalse(TabCompleteCommands.active("warp"));
        assertNull(complete("/call el"), "and suggests nothing");
        assertTrue(c.call && c.warps && c.party, "the switches themselves stay as they were");

        ModConfig.INSTANCE.update263.enabled = true;
        assertTrue(TabCompleteCommands.active("call"), "on again: right back");
    }

    // ---- together with Brigadier, the way the mixin hooks it in

    /** Like the chat input: skip the slash, parse. The text in the parse keeps the slash */
    private static ParseResults<Object> parseLikeTheChat(CommandDispatcher<Object> d, String typed) {
        StringReader reader = new StringReader(typed);
        if (reader.canRead() && reader.peek() == '/') reader.skip();
        return d.parse(reader, null);
    }

    /** Like Hypixel's list (assumed): each command a word with a rest argument whose suggestion the server provides */
    private static CommandDispatcher<Object> serverLike() {
        CommandDispatcher<Object> d = new CommandDispatcher<>();
        for (String name : TabCompleteRules.COMMANDS) {
            d.register(com.mojang.brigadier.builder.LiteralArgumentBuilder.<Object>literal(name)
                    .then(com.mojang.brigadier.builder.RequiredArgumentBuilder.<Object, String>argument("args", StringArgumentType.greedyString())
                            .suggests((c, b) -> b.suggest("from-the-server").buildFuture())));
        }
        return d;
    }

    /** What the mixin does: first ask the mod, otherwise Brigadier */
    private static List<String> asTheMixinDoes(CommandDispatcher<Object> d, String typed) throws Exception {
        ParseResults<Object> parse = parseLikeTheChat(d, typed);
        Suggestions own = TabCompleteCommands.complete(parse.getReader().getString(), typed.length());
        return texts(own != null ? own : d.getCompletionSuggestions(parse, typed.length()).get());
    }

    @Test
    void theParsedTextKeepsTheSlashWhichIsWhatTheMixinReads() {
        ParseResults<Object> parse = parseLikeTheChat(serverLike(), "/call el");
        assertEquals("/call el", parse.getReader().getString());
    }

    @Test
    void aCommandTheServerAlreadyKnowsStillGetsTheModsList() throws Exception {
        // That was the bug up to 2.6.5: a command the server already knew displaced the mod's
        CommandDispatcher<Object> d = serverLike();
        ModConfig.INSTANCE.chatTab.tabComplete.call = true;
        assertEquals(List.of("elizabeth", "elle"), asTheMixinDoes(d, "/call el"));
    }

    @Test
    void withTheSwitchOffTheServersListShowsUnchanged() throws Exception {
        CommandDispatcher<Object> d = serverLike();
        assertEquals(List.of("from-the-server"), asTheMixinDoes(d, "/call el"));
    }

    @Test
    void whenTheModHasNothingToSayTheServersListShowsUnchanged() throws Exception {
        CommandDispatcher<Object> d = serverLike();
        ModConfig.INSTANCE.chatTab.tabComplete.call = true;
        assertEquals(List.of("from-the-server"), asTheMixinDoes(d, "/call zzzzzz"));
    }

    @Test
    void everyCommandOfTheFunctionAnswersWhenItsSwitchIsOn() {
        ModConfig.TabCompleteCategory c = ModConfig.INSTANCE.chatTab.tabComplete;
        c.call = true;
        c.warps = true;
        c.gfsSack = true;
        c.viewRecipe = true;
        c.showItem = true;
        c.stashCommand = true;
        c.vipVisits = true;
        c.party = true;
        c.guild = true;
        c.friends = true;
        c.islandPlayers = true;
        c.searchItems = true;
        PartyRoster.INSTANCE.onLine("You'll be partying with: Plum", "Me");
        for (String name : TabCompleteRules.COMMANDS) {
            // No command may fail with an error, even when its sources are empty
            TabCompleteCommands.complete("/" + name + " ", name.length() + 2);
            assertTrue(TabCompleteCommands.active(name), name);
        }
    }
}
