package com.shokiteufel.shokimod.chat;

import static com.shokiteufel.shokimod.chat.ChatRule.exact;
import static com.shokiteufel.shokimod.chat.ChatRule.regex;

/**
 * The lines of the eleven kinds of "Dungeon Filters" and of the "Dungeon Boss Messages" - against the plain text of the line.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code DungeonChatFilter}, {@code DungeonBossMessages}). The rules come from there: which lines in the Dungeon
 * belong to which kind, and that "Preparation" and "Class Buffs / Mort Dialogue" already apply in the queue before the run, the others only during the
 * run. The implementation is our own work: Java, patterns for the line without colour codes, with a pre-filter. Where SkyHanni's pattern was fixed by the colour
 * ("(.*) (.*) (.*) -> (.*)" for the class buffs), there is a more fixed beginning here ("[Berserk] ..."); for Oruo's question the pattern is somewhat
 * wider (the spacing around the letter of the answer is not confirmed).
 */
final class DungeonChatRules {

    private DungeonChatRules() {
    }

    /** Preparation */
    static final ChatRule[] PREPARE = {
            regex("has started the dungeon countdown.", "(.*) has started the dungeon countdown. The dungeon will begin in 1 minute."),
            exact("[NPC] Mort: Talk to me to change your class and ready up."),
            regex(" is now ready!", "(.*) is now ready!"),
            regex("Dungeon starts in ", "Dungeon starts in (.*) seconds."),
            exact("Your active Potion Effects have been paused and stored. They will be restored when you leave Dungeons! You are not allowed to use existing Potion Effects while in Dungeons."),
            exact("Dungeon starts in 1 second."),
            exact("You can no longer consume or splash any potions during the remainder of this Dungeon run!"),
    };

    /** Class Buffs / Mort Dialogue */
    static final ChatRule[] START = {
            regex(" -> ", "\\[\\w+] .+ -> .+"),
            exact("[NPC] Mort: Here, I found this map when I first entered the dungeon."),
            exact("[NPC] Mort: You should find it useful if you get lost."),
            exact("[NPC] Mort: Good luck."),
            exact("[NPC] Mort: Talk to me to change your class and ready up."),
    };

    /** Ambience */
    static final ChatRule[] AMBIENCE = {
            exact("A shiver runs down your spine..."),
    };

    /** Pickup */
    static final ChatRule[] PICKUP = {
            regex(" has obtained Superboom TNT", "(.*) has obtained Superboom TNT!"),
            regex(" has obtained Superboom TNT x2", "(.*) has obtained Superboom TNT x2!"),
            regex("Hunk of Blue Ice", "RARE DROP! Hunk of Blue Ice \\((.*)%? Magic Find!\\)"),
            regex(" has obtained Revive Stone", "(.*) has obtained Revive Stone!"),
            regex(" found a Wither Essence!", "(.*) found a Wither Essence! Everyone gains an extra essence!"),
            regex(" the Fairy: ", "(.*) the Fairy: You killed me! Take this Revive Stone so that my death is not in vain!"),
            regex(" the Fairy: ", "(.*) the Fairy: You killed me! I'll revive you so that my death is not in vain!"),
            regex(" the Fairy: ", "(.*) the Fairy: You killed me! I'll revive your friend (.*) so that my death is not in vain!"),
            regex(" the Fairy: ", "(.*) the Fairy: Have a great life!"),
            regex(" Orb from ", "(.*) You picked up a (.*) Orb from (.*) healing you for (.*) and granting you (.*)% (.*) for 10 seconds."),
            regex(" has obtained Premium Flesh", "(.*) has obtained Premium Flesh!"),
            regex("Beating Heart", "RARE DROP! Beating Heart (.*)"),
            regex(" has obtained Beating Heart", "(.*) has obtained Beating Heart!"),
            exact("You found a Wither Essence! Everyone gains an extra essence!"),
    };

    /** Reminder */
    static final ChatRule[] REMINDER = {
            exact("RIGHT CLICK on a WITHER door to open it. This key can only be used to open 1 door!"),
            exact("RIGHT CLICK on the BLOOD DOOR to open it. This key can only be used to open 1 door!"),
    };

    /** Blessings */
    static final ChatRule[] BUFF = {
            regex("DUNGEON BUFF!", "DUNGEON BUFF! (.*) found a Blessing of (.*)!(.*)"),
            regex("DUNGEON BUFF!", "DUNGEON BUFF! You found a Blessing of (.*)!(.*)"),
            regex("DUNGEON BUFF!", "DUNGEON BUFF! A Blessing of (.*) was found! (.*)"),
            regex(" was picked up!", "A Blessing of (.*) was picked up!"),
            regex(" has obtained Blessing of ", "(.*) has obtained Blessing of (.*)!"),
            regex("Strength.", " {5}Granted you (.*) & (.*)x ❁ Strength."),
            regex("Crit Damage.", " {5}Also granted you (.*) & (.*)x ☠ Crit Damage."),
            regex(" Defense and ", " {5}(Grants|Granted) you (.*) Defense and (.*) Damage."),
            regex("Health Regen.", " {5}Granted you (.*)x HP and (.*)x ❣ Health Regen."),
            regex(" Intelligence and ", " {5}(Grants|Granted) you (.*) Intelligence and (.*)? Speed."),
            regex(" Strength.", " {5}Granted you (.*) HP, (.*) Defense, (.*) Intelligence, and (.*) Strength."),
            exact("BUFF! You have gained Healing V!"),
    };

    /** Not possible */
    static final ChatRule[] NOT_POSSIBLE = {
            exact("You cannot hit the silverfish while it's moving!"),
            exact("You cannot move the silverfish in that direction!"),
            exact("There are blocks in the way!"),
            exact("This chest has already been searched!"),
            exact("This lever has already been used."),
            exact("You cannot do that in this room!"),
            exact("You do not have the key for this door!"),
            exact("You have already opened this dungeon chest!"),
            exact("You cannot use abilities in this room!"),
            exact("A mystical force in this room prevents you from using that ability!"),
    };

    /** Damage */
    static final ChatRule[] DAMAGE = {
            regex(" on you!", "(.*) used (.*) on you!"),
            regex(" struck you for ", "The (.*) struck you for (.*) damage!"),
            regex(" hit you for ", "The (.*) hit you for (.*) damage!"),
            regex(" struck you for ", "(.*) struck you for (.*) damage."),
            regex(" hit you for ", "(.*) hit you for (.*) damage."),
            regex(" hit you for ", "(.*) hit you for (.*) true damage."),
            regex(" exploded, hitting you for ", "(.*) exploded, hitting you for (.*) damage."),
            regex(" hit you with ", "(.*) hit you with (.*) for (.*) damage!"),
            regex(" struck you for ", "(.*) struck you for (.*) damage!"),
            regex(" struck you for ", "(.*) struck you for (.*)!"),
            regex("Magma burnt you for ", "The Mage's Magma burnt you for (.*) true damage."),
            regex("Your ", "Your (.*) hit (.*) (enemy|enemies) for (.*) damage."),
            exact("Mute silenced you!"),
    };

    /** Abilities */
    static final ChatRule[] ABILITY = {
            regex("Guided Sheep hit ", "Your Guided Sheep hit (.*) enemy for (.*) damage."),
            regex("BUFF! You were splashed by ", "BUFF! You were splashed by (.*) with Healing VIII!"),
            regex("You were healed for ", "You were healed for (.*) health by (.*)!"),
            regex("HP worth of absorption", "You gained (.*) HP worth of absorption for 3s from (.*)!"),
            regex(" picked up your ", "(.*) picked up your (.*) Orb!"),
            regex("This ability is on cooldown for ", "This ability is on cooldown for (.*)s."),
            regex(" healed you for ", "(.*) healed you for (.*) health!"),
            regex("Your bone plating reduced", "Your bone plating reduced the damage you took by (.*)!"),
            regex(" formed a tether with you!", "(.*) formed a tether with you!"),
            regex("Your tether with ", "Your tether with (.*) healed you for (.*) health."),
            regex("Your Implosion hit ", "Your Implosion hit (.*) enemy for (.*) damage."),
            regex("Your Spirit Pet healed ", "Your Spirit Pet healed (.*) for (.*) health!"),
            regex("Your Spirit Pet hit ", "Your Spirit Pet hit (.*) enemy for (.*) damage."),
            regex("You need at least ", "You need at least (.*) mana to activate this!"),
            regex("Healing Bow", "You were healed for (.*) health by (.*)'s Healing Bow and gained \\+(.*) Strength for 10 seconds."),
            regex(" granted you ", "(.*) granted you (.*) strength for 20 seconds!"),
            regex("Your fairy healed yourself", "Your fairy healed yourself for (.*) health!"),
            regex("Your fairy healed ", "Your fairy healed (.*) for (.*) health!"),
            regex(" fairy healed you for ", "(.*) fairy healed you for (.*) health!"),
            exact("Guided Sheep is now available!"),
            exact("Creeper Veil Activated!"),
            exact("Creeper Veil De-activated!"),
            exact("Rapid Fire is ready to use! Press DROP to activate it!"),
            exact("Castle of Stone is ready to use! Press DROP to activate it!"),
            exact("Ragnarok is ready to use! Press DROP to activate it!"),
            exact("Thunderstorm is ready to use! Press DROP to activate it!"),
    };

    /** Puzzle / Quiz */
    static final ChatRule[] PUZZLE = {
            regex("PUZZLE SOLVED!", "PUZZLE SOLVED! (.*) wasn't fooled by (.*)! Good job!"),
            regex("PUZZLE SOLVED!", "PUZZLE SOLVED! (.*) tied Tic Tac Toe! Good job!"),
            regex("Oruo the Omniscient", "\\[STATUE] Oruo the Omniscient: (.*) thinks the answer is(.*)! Lock in your party's answer in my Chamber!"),
            exact("[STATUE] Oruo the Omniscient: Though I sit stationary in this prison that is The Catacombs, my knowledge knows no bounds."),
            exact("[STATUE] Oruo the Omniscient: Prove your knowledge by answering 3 questions and I shall reward you in ways that transcend time!"),
            exact("[STATUE] Oruo the Omniscient: Answer incorrectly, and your moment of ineptitude will live on for generations."),
            exact("[STATUE] Oruo the Omniscient: 2 questions left... Then you will have proven your worth to me!"),
            exact("[STATUE] Oruo the Omniscient: One more question!"),
            exact("[STATUE] Oruo the Omniscient: I bestow upon you all the power of a hundred years!"),
            exact("[STATUE] Oruo the Omniscient: You've already proven enough to me! No need to press more of my buttons!"),
            exact("[STATUE] Oruo the Omniscient: I've had enough of you and your party fiddling with my buttons. Scram!"),
            exact("[STATUE] Oruo the Omniscient: Enough! My buttons are not to be pressed with such lack of grace!"),
    };

    /** End (End of run spam) */
    static final ChatRule[] END = {
            regex(" unlocked ", "(.*) unlocked (.*) Essence x(.*)!"),
            regex(" Essence x", " {4}(.*) Essence x(.*)"),
            regex(" Experience (Team Bonus)", ".* Experience \\(Team Bonus\\)"),
    };

    // ---- Dungeon Boss Messages ----

    /** Lines of the bosses that are not hidden: the door to the next room */
    static final String BOSS_EXCLUDED = "[BOSS] The Watcher: You have proven yourself. You may pass.";

    /** Lines without the beginning "[BOSS] " that belong to them (the dragons in Master Mode 7) */
    static final ChatRule[] BOSS_EXACT = {
            exact("The Crystal withers your soul as you hold it in your hands!"),
            exact("It doesn't seem like that is supposed to go there."),
    };

    /** Who is speaking: if one of these appears in a line that starts with "[BOSS] ", the line belongs to them */
    static final String[] BOSS_SPEAKERS = {
            " The Watcher: ", " Bonzo: ", " Scarf:", "Professor", " Livid: ", " Enderman: ", " Thorn: ", " Sadan: ", " Maxor: ", " Storm: ",
            " Goldor: ", " Necron: ", " Wither King:",
    };

    /** Is the line the speech of a dungeon boss? */
    static boolean isBossMessage(String line) {
        if (line.equals(BOSS_EXCLUDED)) return false;
        if (ChatRule.any(BOSS_EXACT, line)) return true;
        if (!line.startsWith("[BOSS] ")) return false;
        for (int i = 0; i < BOSS_SPEAKERS.length; i++) {
            if (line.contains(BOSS_SPEAKERS[i])) return true;
        }
        return false;
    }
}
