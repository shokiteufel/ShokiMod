package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.render.ShinyAlert;
import com.shokiteufel.shokimod.scanner.EssenceState;
import com.shokiteufel.shokimod.scanner.ItemChanges;
import com.shokiteufel.shokimod.scanner.MiningState;
import com.shokiteufel.shokimod.scanner.NestTracker;
import com.shokiteufel.shokimod.session.SessionManager;
import com.shokiteufel.shokimod.util.ScoreboardUtils;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.network.chat.Component;

/** Server switching and incoming chat messages. */
public class NetworkHandler {

    /**
     * "[Sacks] +269 items. (Last 5s.)" - the summary line that Hypixel sends every few
     * seconds.
     *
     * Amount and time span are never fixed, and sometimes there are two halves:
     * "+10,144 items, -812,640 items. (Last 10s.)". The pattern allows both, but stays
     * strict enough that other lines with the same header remain - "Moved
     * 9 Enchanted Bone from your Sacks to your inventory.", for instance, should still be seen.
     */
    private static final java.util.regex.Pattern SACK_SUMMARY = java.util.regex.Pattern.compile(
            "^\\[Sacks\\]\\s*[+-][\\d,.]+ items?(?:,\\s*[+-][\\d,.]+ items?)*\\.?(?:\\s*\\(Last [^)]*\\))?\\.?$");

    /** Color codes of a chat line. Precompiled, because every message passes through here */
    private static final java.util.regex.Pattern COLOUR_CODE = java.util.regex.Pattern.compile("§[0-9a-fk-or]");

    public static void init() {
        // Chat (part 1): the look at the players nearby (Hide Far Deaths)
        com.shokiteufel.shokimod.chat.ChatFilters.register();

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            GameState.resetAll();
            // Reported finds apply only to the world in which they were seen
            ShinyAlert.reset();
            FloorDropHandler.reset();
            NestTracker.reset();
            SessionManager.onWorldChange();
            RareLootHandler.reset();
            com.shokiteufel.shokimod.scanner.ItemChanges.reset();
            // The first essence count in the new profile is the starting point, not a find
            com.shokiteufel.shokimod.scanner.EssenceState.reset();
            // Mining > Nucleus runs > Jungle Skip: the temple of the next lobby lies somewhere else
            JungleSkip.reset();
            FerocityCake.reset();
            PestReminder.reset();
            VisitorReminder.reset();
            HotspotTracker.reset();
            // The pet stays across the world change (in the dungeon the tab list shows none); a different profile announces itself via "Profile ID"
            com.shokiteufel.shokimod.scanner.PetState.worldJoined();
            com.shokiteufel.shokimod.scanner.PerformanceState.reset();
            // On entering a mineshaft Hypixel resets the cooldown of the ability: that is not readiness
            com.shokiteufel.shokimod.scanner.MiningState.worldJoined();
            // Every mineshaft is a world of its own: the message saying which one you are in comes once in each new one
            com.shokiteufel.shokimod.scanner.MineshaftState.worldJoined();
            // Chat (part 1): what a chat filter remembers across several lines (open blocks, stash state) applies only to this world
            com.shokiteufel.shokimod.chat.ChatFilters.worldChanged();
            // Dojo: the arena and the test apply only to this world
            DojoState.reset();
        });

        // The action bar: all readers AND the change (Skill progress > Hide in action bar) are in MODIFY_GAME. There the ORIGINAL is read, only after that is it
        // changed; ALLOW_GAME just lets it through. So it makes no difference which runs first, ALLOW_GAME or MODIFY_GAME: every reader sees the bar exactly once,
        // and as Hypixel sent it (a reader in ALLOW_GAME would, depending on the order, see it already without the gain)
        ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> overlay ? onActionBar(message)
                // Guild / Party > Party: the line of a guild join request opens the profile
                : com.shokiteufel.shokimod.chat.GuildRequestClick.apply(message));

        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
            // The action bar is not a chat line, no rules apply there: its readers are in onActionBar (MODIFY_GAME)
            if (overlay) return true;

            String msg = message.getString();

            String unformattedMsg = COLOUR_CODE.matcher(msg).replaceAll("");

            // Dojo: Master Tao's lines say whether one is in the arena and which test is running - only with a helper on; otherwise the state stays empty
            if (com.shokiteufel.shokimod.data.FeatureGate.dojo()) DojoState.onChatMessage(unformattedMsg);
            else DojoState.reset();
            // The run transcript only reads along and changes nothing about the line
            SessionManager.onChatMessage(msg);
            // The Dungeon log remembers what is important for the run (doors, boss, deaths, score) - only during a run
            com.shokiteufel.shokimod.util.DungeonLog.chat(unformattedMsg);
            // The Leap Menu: the message after a leap (party chat, hide players) and the state of door, blood room and core
            com.shokiteufel.shokimod.sprung.SprungMenue.chat(unformattedMsg);
            // Rare finds likewise: rate and report them, the line stays
            // A pet states its rarity only as a color, therefore the alert gets it as a word. The line rewritten by "Pet Drop Rarity" is
            // the same find and is not counted again
            if (!(com.shokiteufel.shokimod.chat.ChatFilters.isSending() && unformattedMsg.contains("PET DROP!"))) {
                RareLootHandler.onChatMessage(com.shokiteufel.shokimod.chat.ChatFilters.plainWithPetRarity(message, unformattedMsg));
            }
            // The Crystal Hollows: a line that proves a location (an NPC speaks, a crystal is reported) sets it to one's own position
            com.shokiteufel.shokimod.handler.CrystalMap.onChatMessage(unformattedMsg);
            // A pet at max level belongs in the box - it never drops into the inventory
            com.shokiteufel.shokimod.handler.ProfitTracker.onChatMessage(msg, unformattedMsg);
            // Someone else's shiny call: only listen, change nothing
            ShinyAlert.onChatMessage(unformattedMsg);
            // The cake alert remembers when which cake was eaten
            CakeReminder.onChatMessage(unformattedMsg);
            // Ubik's Cube: the line with the remaining time when one comes back too early
            UbikReminder.onChatMessage(unformattedMsg);
            RareCatchAlert.onChatMessage(unformattedMsg);
            // One's own cocoon: title and party chat, as configured
            com.shokiteufel.shokimod.handler.SeaCreatureCocoon.onChatMessage(unformattedMsg);
            // Inventory > Bazaar: remember buys and sales; the mod replaces the cancel line of a buy order with its own
            boolean bazaarCancelled = com.shokiteufel.shokimod.handler.BazaarHelpers.onChatMessage(unformattedMsg);
            // Misc: a sale to an NPC goes into the total of the day
            com.shokiteufel.shokimod.handler.NpcDayLimit.onChatMessage(unformattedMsg);
            // One's own slayer boss was cocooned: title and sound
            com.shokiteufel.shokimod.handler.SlayerCocoon.onChatMessage(unformattedMsg);
            // The counter for catches, double hooks and cocoons reads the same line
            com.shokiteufel.shokimod.handler.SeaCreatureTracker.onChatMessage(unformattedMsg);
            com.shokiteufel.shokimod.handler.MineshaftProfit.onChatMessage(unformattedMsg);
            com.shokiteufel.shokimod.handler.EffectsTracker.onChatMessage(unformattedMsg);
            // "Your Plasmaflux Power Orb despawned." - the message when a deployable expires
            com.shokiteufel.shokimod.handler.DeployableReminder.onChatMessage(unformattedMsg);
            // Switching via Autopet is the only message about the active pet
            // that comes without an open menu
            // (with the component: the hover text of the line names the pet item)
            com.shokiteufel.shokimod.scanner.PetState.onChatMessage(message, unformattedMsg);

            // The Sky Mall buff is announced only once a day - this line is
            // the only opportunity to catch it
            MiningState.onChatMessage(unformattedMsg);
            // A corpse location from the party is worth a marker - it comes from
            // someone who is standing in front of it
            com.shokiteufel.shokimod.scanner.CorpseFinder.onChatMessage(unformattedMsg);
            // A plus in guild chat after the Vanguard call gets an invite button
            com.shokiteufel.shokimod.handler.VanguardGuildCall.onChatMessage(unformattedMsg);
            // Party invites: remember the pending one (accept key) and offer a word in guild chat for inviting
            PartyInvites.onChatMessage(message, unformattedMsg);
            HideyhoSure.onChatMessage(message, unformattedMsg);
            // Safari Essence goes into the Profit Tracker from the reward summary at the end of a round
            ItemChanges.report(EssenceState.safariSummary(COLOUR_CODE.matcher(unformattedMsg).replaceAll(""), System.currentTimeMillis()),
                    "safari summary");
            // "!sprofit" in the party chat: the Session of the Profit Tracker goes into the party chat
            com.shokiteufel.shokimod.handler.ProfitPartyCommand.onChatMessage(unformattedMsg);
            // Fishing > Treasure: " GOOD CATCH! You caught ..." goes into the treasure tracker - only with the switch, only reads along
            com.shokiteufel.shokimod.handler.TreasureTracker.onChatMessage(message, unformattedMsg);
            // What it costs to start a slayer boss goes into the balance
            com.shokiteufel.shokimod.handler.SlayerSpawnCost.onChatMessage(unformattedMsg);
            // How long the boss took: start of the quest, spawn and death of the boss
            com.shokiteufel.shokimod.handler.SlayerKillTime.onChatMessage(unformattedMsg);
            // A key costs when the corpse pours out its loot
            com.shokiteufel.shokimod.handler.CorpseKeyCost.onChatMessage(unformattedMsg);
            // Mining > Corpse tracker: the block of an opened corpse (loot minus key) - only with the switch, only reads along
            com.shokiteufel.shokimod.handler.CorpseTracker.onChatMessage(unformattedMsg);
            // "Your Divan's Drill has 50% fuel remaining!" gets a line for refueling
            com.shokiteufel.shokimod.handler.DrillRefuel.onChatMessage(unformattedMsg);
            // Mining > Nucleus runs > Run time: the heading of the loot bundle ends a run and starts the next
            NucleusRunTime.onChatMessage(unformattedMsg);
            // Misc > Hotbar cooldowns: "This ability is on cooldown for 3s." sets a missing counter right
            HotbarCooldown.onChatMessage(unformattedMsg);
            com.shokiteufel.shokimod.handler.RagnarockCast.onChatMessage(unformattedMsg);
            // Garden > Pest Timer: "GROSS! A Pest has appeared in Plot - 4!" starts the cooldown - only with the switch, only reads along
            com.shokiteufel.shokimod.handler.PestTimer.onChatMessage(unformattedMsg);
            // Chat (part 3): Sound Responses, Current Chat Display and the lists for Tab Complete read the line - each with its own switch, before hiding
            com.shokiteufel.shokimod.chat.ChatLineReaders.onChatMessage(message, unformattedMsg);
            // The Profit Tracker reads its chat sources (sacks, corpses, shards) from the packet stream (KernAnschluss), not here

            // A "false" hides the original line
            boolean zeigen = ChatRuleHandler.handleMessage(message, msg, unformattedMsg);
            // Hypixel's lines about the deployables can be hidden - the alert has already seen them
            if (zeigen && com.shokiteufel.shokimod.handler.DeployableReminder.hides(unformattedMsg)) zeigen = false;
            // Fishing > Frozen Blaze: in the full set a lootshare line comes with every kill of the party - it has been read (hunting counter, Rare Loot), now it may go
            if (zeigen && com.shokiteufel.shokimod.handler.FrozenBlaze.hidesLootshare(unformattedMsg)) zeigen = false;
            // Fishing > Frozen Blaze: the lines of the NPC "Tribe Member" too, if desired
            if (zeigen && com.shokiteufel.shokimod.handler.FrozenBlaze.hidesTribeMember(unformattedMsg)) zeigen = false;
            // Fishing > Frozen Blaze: trade requests and their "expired" too, if desired
            if (zeigen && com.shokiteufel.shokimod.handler.FrozenBlaze.hidesTradeRequests(unformattedMsg)) zeigen = false;
            // Party: the response to one's own silent /party list has been read (ChatLineReaders above) and may go
            if (zeigen && PartySync.hides(unformattedMsg)) zeigen = false;
            // Misc > Prevent early commands: Hypixel's "You may only use this command after Ns on the server!" has been read (the command waits and goes out again) and may go
            if (zeigen && com.shokiteufel.shokimod.handler.EarlyCommands.hides(unformattedMsg)) zeigen = false;
            // Garden > Visitor chat: the speech lines of the visitors gone, the block after "OFFER ACCEPTED" as one short line - after all readers
            if (zeigen && com.shokiteufel.shokimod.handler.VisitorChat.onChatMessage(message, unformattedMsg)) zeigen = false;
            // Inventory > Bazaar: Hypixel's cancel line gives way to the line with the click
            if (zeigen && bazaarCancelled) zeigen = false;
            // Chat (part 1): hide or replace with a compact line - last, so that every handler above has already seen the line
            // Chat (part 2): in addition the component of the line - whoever rewrites it (shorten coins, pet rarity ...) builds the new one from its parts
            if (zeigen && com.shokiteufel.shokimod.chat.ChatFilters.hides(unformattedMsg, message)) zeigen = false;

            // The summary line of the sacks last - first everyone has to have read it.
            //
            // It is down here at the bottom and not at the top: the inventory never sees what drops
            // into a sack, and this line is the only message about it. Whoever
            // intercepted it earlier would have a box that no longer counts anything
            if (zeigen && com.shokiteufel.shokimod.data.ModConfig.INSTANCE.profit.hideSackLine
                    && SACK_SUMMARY.matcher(unformattedMsg.trim()).matches()) {
                return false;
            }
            return zeigen;
        });
    }

    /**
     * The action bar: first all readers read the ORIGINAL (each once), then "Hide in action bar" cuts out the skill gain if desired.
     * Returns the line that is displayed: with the switch off (or if there is nothing to remove) the same component, otherwise a new one.
     *
     * While mining, the essence gain is shown there ("+3 Fossil Essence") and nowhere else. Whoever does not have the tab list widget on is only counted here.
     * The line comes in every tick, therefore first the cheap look for the word and only then the work.
     */
    static Component onActionBar(Component message) {
        String msg = message.getString();

        // The skill XP counter reads the gain "+3,909.8 Fishing (...)": only with a plus, and only if it is on
        if (FeatureGate.skillXp() && msg.indexOf('+') >= 0 && GameState.Server.isSkyblock()) {
            com.shokiteufel.shokimod.handler.SkillXpTracker.onActionBar(COLOUR_CODE.matcher(msg).replaceAll(""));
        }
        // Skill progress: level and progress from the same line; only with a plus, and only if it is on.
        // skillShown: the gain has gone into the box - only then may it be removed from the bar below
        boolean skillShown = false;
        if (FeatureGate.skillProgress() && msg.indexOf('+') >= 0 && GameState.Server.isSkyblock()) {
            skillShown = com.shokiteufel.shokimod.handler.SkillProgress.onActionBar(COLOUR_CODE.matcher(msg).replaceAll(""));
        }
        // Chat (part 2): SkyBlock XP in Chat - first the switch, then a look for the word, only then is the bar read
        if (FeatureGate.skyblockXpInChat() && msg.indexOf("SkyBlock XP") >= 0 && GameState.Server.isSkyblock()) {
            com.shokiteufel.shokimod.chat.SkyblockXpInChat.onActionBar(message);
        }
        // In the dungeon it says "0/6 Secrets" there: how many of the room have already been found (Funny Map: "3/9" instead of just "9")
        if (msg.indexOf("Secrets") >= 0 && FeatureGate.funnyMap() && GameState.Server.isSkyblock()) {
            com.shokiteufel.shokimod.dungeonkarte.FunnyKarte.onActionBar(COLOUR_CODE.matcher(msg).replaceAll(""));
        }
        // Misc > Hotbar cooldowns: the name of the ability from "-24 Mana (Name)". The bar without it is reported too (empty): by it the reader notices
        // that the same line is no longer there
        if (FeatureGate.hotbarCooldown()) {
            HotbarCooldown.onActionBar(msg.indexOf("Mana (") >= 0 ? COLOUR_CODE.matcher(msg).replaceAll("") : "");
        }
        // Misc > Ragnarock cast timer: the countdown stands only in the action bar
        if (FeatureGate.ragnarockCast() && (msg.indexOf("CAST") >= 0 || msg.indexOf("CANCELLED") >= 0)) {
            com.shokiteufel.shokimod.handler.RagnarockCast.onActionBar(COLOUR_CODE.matcher(msg).replaceAll(""));
        }
        if (FeatureGate.itemChanges() && GameState.Server.isSkyblock()) {
            // The line without essence is reported too: by it the counter
            // notices that the segment is gone, and lets the same amount
            // count again later
            ItemChanges.report(EssenceState.processActionBar(msg.contains("Essence")
                    ? COLOUR_CODE.matcher(msg).replaceAll("")
                    : ""), "essence bar");
        }

        // Last, after all readers: Skill progress > Hide in action bar
        if (!skillShown || !FeatureGate.hideSkillGain()) return message;
        String legacy = ScoreboardUtils.toLegacyString(message);
        String stripped = SkillProgress.stripSkillGain(legacy);
        // Nothing to remove: the same component, nothing newly built
        return stripped.equals(legacy) ? message : Component.literal(stripped);
    }
}
