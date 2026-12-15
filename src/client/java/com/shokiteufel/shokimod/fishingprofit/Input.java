package com.shokiteufel.shokimod.fishingprofit;

import java.util.List;

/** Every value of the calculation the player can look at and change. Most of them read themselves from the game; {@link Inputs} decides which value counts */
public enum Input {

    HOOKS(Section.STATS, "Hooks per hour", "1000", "From the Sea Creature Tracker after 5 minutes of fishing. A double hook counts once."),
    DOUBLE_HOOK(Section.STATS, "Double Hook Chance %", "0", "From /stats."),
    MAGIC_FIND(Section.STATS, "Magic Find (base)", "100", "From /stats, without the shards that counted there: those, Bestiary and Bobbin' Time are added for each creature."),
    TRACKING(Section.STATS, "Tracking (base)", "0", "From /stats, without the tracker shards: those are added for each creature."),
    HUNTING_FORTUNE(Section.STATS, "Hunting Fortune", "0", "From /stats."),
    CHARM(Section.STATS, "Charm Chance %", "0", "From /stats. Chance for a shard from creatures that are not Elusive."),

    HOOK(Section.GEAR, "Rod hook", Calc.NONE, Calc.HOOKS, "From the rod in /stats."),
    BAIT(Section.GEAR, "Bait", Calc.NONE, Calc.BAITS, "From the last hotbar slot while you hold your rod."),
    PET(Section.GEAR, "Pet (level 100)", Calc.NONE, Calc.PETS, "The pet you have out. Pets that change nothing here count as None."),
    BOBBIN(Section.GEAR, "Bobbin' Time per bobber", "0", "From the armor in /stats: 0.6, 0.8 or 1 for each piece with level III, IV or V."),
    BOBBERS(Section.GEAR, "Bobbers close by", "5", "Yours included, 5 at most. The game does not show this."),
    SQUID_HAT(Section.GEAR, "Squid Hat", "From the helmet in /stats. Squid and Inkling bite twice as often."),
    SHARK_SCALE(Section.GEAR, "Shark Scale Armor (4 pieces)", "From the armor in /stats. +20% Shark chance."),

    CASTER(Section.BAIT, "Caster level", "0", "From the rod in /stats. 5% per level to keep the bait."),
    STINGY_SINKER(Section.BAIT, "Stingy Sinker", "From the rod in /stats. 10% to keep the bait."),
    PUFFERFISH_MASK(Section.BAIT, "Pufferfish Mask", "From the helmet in /stats. 1% to keep the bait."),
    BAIT_ACCESSORY(Section.BAIT, "Bait accessory", Calc.NONE, Calc.BAIT_ACCESSORIES, "From the Accessory Bag, once you have opened all its pages. 2.5, 5 or 10% to keep the bait."),
    BAIT_COST(Section.BAIT, "Subtract the bait's price", true, "Bait is bought on the Bazaar."),

    HOTSPOT_TONIC(Section.PERKS, "Hotspot Tonic", "From /effects. +10% hotspot creature chance."),
    OWN_BUCKET(Section.PERKS, "Own Chumcap Bucket", "Placed by you: brings the Agarimoo. The game does not show this."),
    BUCKETS(Section.PERKS, "Chumcap Buckets close by", "0", "Yours included, 4 at most. One Chum each per creature. The game does not show this."),
    DRAKE_PIPER(Section.PERKS, "Drake Piper", "Perk from Doug: +10% Reindrake. The menus read here do not name it."),
    SPOOKY_SAVANT(Section.PERKS, "Spooky Savant", "Perk from Doug: +5% Spooky chance. From /sblevel, Event Tasks, once it is maxed."),
    SHARK_SONAR(Section.PERKS, "Shark Sonar", "Perk from Doug: +5% Shark chance. From /sblevel, Event Tasks, once it is maxed."),
    ELUSIVE_HUNTER(Section.PERKS, "Elusive Hunter level", "0", "Carnival perk, 2 at most: +2.5 Tracking per level on Elusive creatures. From /sblevel, Event Tasks; /stats does not show it."),

    MATES(Section.PARTY, "Others sharing loot", "0", "0 to 5. They count with your own stats and gear, because nobody else's can be read."),
    LOOT_SHARE(Section.PARTY, "Loot share %", "20", "What you get from the drops of others. Shards come in full."),
    SHARE_FROM(Section.PARTY, "Shared from rarity", "COMMON", GameData.RARITIES, "Creatures of a lower rarity are not shared."),

    SELL(Section.PRICES, "Sell by", PriceList.SELL_ORDER, PriceList.MODES, "How you sell what you catch."),
    TAX(Section.PRICES, "Bazaar tax %", "1.25", "1.25 without, 1.1 and 1 with the community shop upgrades."),
    MF_ON_DYES(Section.PRICES, "Magic Find raises dyes", "Whether Magic Find counts for dye drops."),

    SPOOKY(Section.HIDDEN, "Spooky Festival", ""),
    SHARK(Section.HIDDEN, "Fishing Festival", ""),
    HOTSPOT(Section.HIDDEN, "Hotspot", ""),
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
