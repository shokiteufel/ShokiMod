package com.shokiteufel.shokimod.fishingprofit;

import java.util.List;

/** Every value of the calculation the player can look at and change. Most of them read themselves from the game; {@link Inputs} decides which value counts */
public enum Input {

    HOOKS(Section.STATS, "Hooks per hour", "1000", "From the Sea Creature Tracker after 5 minutes of fishing. A double hook counts once."),
    DOUBLE_HOOK(Section.STATS, "Double Hook Chance %", "0", "From /stats, without what an Ammonite adds in the Crystal Hollows: that is added by itself."),
    SEA_CREATURE_CHANCE(Section.STATS, "Sea Creature Chance %", "100", "From /stats. Hooks per hour are sea creatures already, so this only tells how many of them another Beacon effect would cost: above 100% it makes no difference."),
    MAGIC_FIND(Section.STATS, "Magic Find (base)", "100", "From /stats, without the shards that counted there: those, Bestiary and Bobbin' Time are added for each creature."),
    TRACKING(Section.STATS, "Tracking (base)", "0", "From /stats, without the tracker shards: those are added for each creature."),
    HUNTING_FORTUNE(Section.STATS, "Hunting Fortune", "0", "From /stats."),
    CHARM(Section.STATS, "Charm Chance %", "0", "From /stats. Chance for a shard from creatures that are not Elusive."),
    TREASURE_CHANCE(Section.STATS, "Treasure Chance %", "0", "Only counts for treasure fishing: before Bobbin' Time, and without what the Bayou, the bait and the pet add. Read /stats with your treasure rod in hand, then click Fishing Stats, Treasure Chance and Flat Bonuses for the exact value."),
    TREASURE_PERCENT(Section.STATS, "Bobbin' Time on Treasure Chance %", "0", "1% for each piece of armor with level V and each bobber close by: 4% alone, 20% with 5 bobbers. From Your Stats Breakdown, as it was when you looked; otherwise from Players with you."),

    HOOK(Section.GEAR, "Rod hook", Calc.NONE, Calc.HOOKS, "From the rod in /stats."),
    BAIT(Section.GEAR, "Bait", Calc.NONE, Calc.BAITS, "From the last hotbar slot while you hold your rod."),
    PET(Section.GEAR, "Pet (level 100)", Calc.NONE, Calc.PETS, "The pet you have out. Pets that change nothing here count as None."),
    BOBBIN_LEVEL(Section.GEAR, "Bobbin' Time", Inputs.AS_WORN, List.of(Inputs.AS_WORN, "None", "III", "IV", "V"),
            "As worn: from the armor in /stats. A level counts on all 4 pieces: +2.4, +3.2 or +4 Magic Find and Tracking for each bobber close by, yours and one per player with you, 5 at most."),
    BEACON(Section.GEAR, "Beacon effect", Inputs.AS_IN_STATS, List.of(Inputs.AS_IN_STATS, "None", "Sea Creature Chance", "Magic Find", "Tracking"),
            "Another effect than the one that was on when you read /stats. Open the Flat Bonuses of Magic Find and Tracking once (Stats page, Sources), then one that is already in your stats is taken out first. Below you see what each effect brings; the best gear on the Profit page names the best one."),
    BEACON_LEVEL(Section.GEAR, "Beacon level", "V Scorched", Inputs.BEACON_LEVELS, "V Scorched: level V with a Scorched Power Crystal. Only counts if you picked an effect."),
    SQUID_HAT(Section.GEAR, "Squid Hat", "From the helmet in /stats. Squid and Inkling bite twice as often."),
    SHARK_SCALE(Section.GEAR, "Shark Scale Armor (4 pieces)", "From the armor in /stats. +20% Shark chance."),

    BLESSING(Section.GEAR, "Blessing level", "0", "From the rod in /stats, 6 at most. Great and outstanding treasures come 2% more often per level; only counts for treasure fishing."),

    CASTER(Section.BAIT, "Caster level", "0", "From the rod in /stats. 5% per level to keep the bait."),
    STINGY_SINKER(Section.BAIT, "Stingy Sinker", "From the rod in /stats. 10% to keep the bait."),
    PUFFERFISH_MASK(Section.BAIT, "Pufferfish Mask", "From the helmet in /stats. 1% to keep the bait."),
    BAIT_ACCESSORY(Section.BAIT, "Bait accessory", Calc.NONE, Calc.BAIT_ACCESSORIES, "From the Accessory Bag, once you have opened all its pages. 2.5, 5 or 10% to keep the bait."),
    BAIT_COST(Section.BAIT, "Subtract the bait's price", true, "Bait is bought on the Bazaar."),

    HOTSPOT_TONIC(Section.PERKS, "Hotspot Tonic", "From /effects. +10% hotspot creature chance."),
    BAYOU_WEATHER(Section.PERKS, "Weather in the Bayou", Calc.NONE, Calc.WEATHER, "Only counts for treasure fishing in the Backwater Bayou. Smog: +1 Treasure Chance. Acid Rain: +2.5, and 20% of the junk comes twice."),
    CHUMCAP(Section.PERKS, "Chumcap Buckets", "You and every player with you placed one, 4 count at most. Each gives +4 Fishing Speed (Builder) and 1 Chum per creature, your own brings the Agarimoo."),
    DRAKE_PIPER(Section.PERKS, "Drake Piper", "Ice Essence Shop: +10% Reindrake in Jerry's Workshop. From /sblevel, Essence Shop Tasks, Ice Essence Shop."),
    SPOOKY_SAVANT(Section.PERKS, "Spooky Savant level", "0", "Perk from Doug, 5 at most: +1% Spooky chance per level. From /sblevel, Event Tasks."),
    SHARK_SONAR(Section.PERKS, "Shark Sonar level", "0", "Perk from Doug, 5 at most: +1% Shark chance per level. From /sblevel, Event Tasks."),
    SHARK_AFFINITY(Section.PERKS, "Elasmobranchii Affinity level", "0", "Perk from Doug, 2 at most: 50% per level for one more Shark Fin during the Fishing Festival. From /sblevel, Event Tasks."),
    ELUSIVE_HUNTER(Section.PERKS, "Elusive Hunter level", "0", "Carnival perk, 2 at most: +2.5 Tracking per level on Elusive creatures. From /sblevel, Event Tasks; /stats does not show it."),

    MATES(Section.PARTY, "Players with you", "0", "0 to 5. They share their loot, and each brings a bobber for Bobbin' Time and, if switched on, a Chumcap Bucket. They count with your own stats and gear, because nobody else's can be read."),
    LOOT_SHARE(Section.PARTY, "Loot share %", "20", "What you get from the drops of others. Shards come in full."),
    SHARE_FROM(Section.PARTY, "Shared from rarity", "COMMON", GameData.RARITIES, "Creatures of a lower rarity are not shared."),

    SELL(Section.PRICES, "Sell by", PriceList.SELL_ORDER, PriceList.MODES, "How you sell what you catch."),
    TAX(Section.PRICES, "Bazaar tax %", "1.25", "1.25 without, 1.1 and 1 with the community shop upgrades."),
    MF_ON_DYES(Section.PRICES, "Magic Find raises dyes", "Whether Magic Find counts for dye drops."),

    /** Read from the game: Bobbin' Time of the worn armor for one bobber, and what the Beacon already gives in /stats */
    BOBBIN(Section.HIDDEN, "Bobbin' Time per bobber", "0", ""),
    BEACON_MF(Section.HIDDEN, "Beacon Magic Find in /stats", "0", ""),
    BEACON_TRACKING(Section.HIDDEN, "Beacon Tracking in /stats", "0", ""),

    BEACON_SCC(Section.HIDDEN, "Beacon Sea Creature Chance in /stats", "0", ""),

    SPOOKY(Section.HIDDEN, "Spooky Festival", ""),
    SHARK(Section.HIDDEN, "Fishing Festival", ""),
    HOTSPOT(Section.HIDDEN, "Hotspot", ""),
    TREASURE(Section.HIDDEN, "Treasure fishing", ""),
    /** Read from the game: Bayou Treasure and the Junk accessory */
    BAYOU_TREASURE(Section.HIDDEN, "Treasure Chance in the Backwater Bayou", "0", ""),
    FOR_DYES(Section.HIDDEN, "Best gear for dyes", "");

    public enum Section {
        STATS("Your stats"), GEAR("Gear"), BAIT("Keeping the bait"), PERKS("Perks and effects"), PARTY("Party"), PRICES("Selling"),
        /** Set on the profit page itself */
        HIDDEN("");

        public final String title;

        Section(String title) {
            this.title = title;
        }
    }

    public enum Kind { NUMBER, SWITCH, CHOICE }

    public final Section section;
    public final String label;
    public final Kind kind;
    public final String standard;
    public final List<String> options;
    /** Where the value comes from and what it does */
    public final String help;

    Input(Section section, String label, String standard, String help) {
        this(section, label, Kind.NUMBER, standard, List.of(), help);
    }

    Input(Section section, String label, String standard, List<String> options, String help) {
        this(section, label, Kind.CHOICE, standard, options, help);
    }

    Input(Section section, String label, String help) {
        this(section, label, false, help);
    }

    Input(Section section, String label, boolean standard, String help) {
        this(section, label, Kind.SWITCH, String.valueOf(standard), List.of("false", "true"), help);
    }

    Input(Section section, String label, Kind kind, String standard, List<String> options, String help) {
        this.section = section;
        this.label = label;
        this.kind = kind;
        this.standard = standard;
        this.options = options;
        this.help = help;
    }
}
