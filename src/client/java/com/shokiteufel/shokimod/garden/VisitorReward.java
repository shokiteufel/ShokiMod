package com.shokiteufel.shokimod.garden;

import com.shokiteufel.shokimod.data.ModConfig;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The visitor rewards in the Garden that "Visitor Reward Warning" warns about.
 *
 * Source of the idea: SkyHanni (LGPL-2.1, {@code VisitorReward.kt}). The list of rewards (names and IDs of the
 * items a visitor can give) and the preselection come from there: Overgrown Grass, Green Bandana, Dedication IV, Music Rune, Space Helmet,
 * Cultivating I, Replenish I, Copper Dye, Farming Exp Boost and Wild Strawberry Dye. The implementation is our own work: Java; SkyHanni
 * keeps a draggable list, here every reward has its own switch in the settings ({@link #chosen}). A reward is recognised
 * by its name in the description of the "Accept Offer" button (without colour codes, case does not matter), not by an
 * ID - the mod knows the items of the window only as text.
 */
public enum VisitorReward {
    FLOWERING_BOUQUET(false, "Flowering Bouquet"),
    OVERGROWN_GRASS(true, "Overgrown Grass"),
    GREEN_BANDANA(true, "Green Bandana"),
    DEDICATION(true, "Dedication IV"),
    MUSIC_RUNE(true, "Music Rune", "Music Rune I"),
    SPACE_HELMET(true, "Space Helmet"),
    CULTIVATING(true, "Cultivating I"),
    REPLENISH(true, "Replenish I"),
    DELICATE(false, "Delicate V"),
    COPPER_DYE(true, "Copper Dye"),
    JUNGLE_KEY(false, "Jungle Key"),
    FRUIT_BOWL(false, "Fruit Bowl"),
    HARVEST_HARBINGER(false, "Harvest Harbinger V", "Harvest Harbinger V Potion"),
    HYPERCHARGE_CHIP(false, "Hypercharge Chip"),
    QUICKDRAW_CHIP(false, "Quickdraw Chip"),
    FARMING_EXP_BOOST_EPIC(true, "Farming Exp Boost"),
    UNFULFILLED_JERRYSEED(false, "Unfulfilled Jerryseed"),
    VOTER_BADGE(false, "Voter's Badge"),
    VOTER_BADGE_VIP(false, "VIP Voter's Badge"),
    VOTER_BADGE_ELITE(false, "Elite Voter's Badge"),
    VOTER_BADGE_SUPREME(false, "Supreme Voter's Badge"),
    DYE_WILD_STRAWBERRY(true, "Wild Strawberry Dye"),
    VELVET_TOP_HAT(false, "Velvet Top Hat"),
    CASHMERE_JACKET(false, "Cashmere Jacket"),
    SATIN_TROUSERS(false, "Satin Trousers"),
    OXFORD_SHOES(false, "Oxford Shoes"),
    CARNIVAL_TICKET(false, "Carnival Ticket"),
    VISITORS_GRATITUDE(false, "Visitors' Gratitude"),
    FARMING_CONTEST_DISPLAY(false, "Farming Contest Display"),
    ASTRONAUT_PERSONALITY(false, "Astronaut Minion Skin"),
    FAST_FOOD_BARN_SKIN(false, "Fast Food Barn Skin"),
    JELLY_GREENHOUSE_SKIN(false, "Jelly Garden Greenhouse Skin");

    private final boolean byDefault;
    private final String displayName;
    private final List<String> names;

    VisitorReward(boolean byDefault, String displayName, String... aliases) {
        this.byDefault = byDefault;
        this.displayName = displayName;
        List<String> all = new ArrayList<>();
        all.add(normalize(displayName));
        for (String alias : aliases) all.add(normalize(alias));
        this.names = List.copyOf(all);
    }

    /** The name without colour codes, just as it appears in the game ("Dedication IV") */
    public String displayName() {
        return displayName;
    }

    /** Is the reward in the preselection of the settings (SkyHanni's default list)? */
    public boolean byDefault() {
        return byDefault;
    }

    /** Has the player chosen the reward in the settings? */
    public boolean chosen(ModConfig.GardenRewardWarningCategory c) {
        return switch (this) {
            case FLOWERING_BOUQUET -> c.rewardFloweringBouquet;
            case OVERGROWN_GRASS -> c.rewardOvergrownGrass;
            case GREEN_BANDANA -> c.rewardGreenBandana;
            case DEDICATION -> c.rewardDedication;
            case MUSIC_RUNE -> c.rewardMusicRune;
            case SPACE_HELMET -> c.rewardSpaceHelmet;
            case CULTIVATING -> c.rewardCultivating;
            case REPLENISH -> c.rewardReplenish;
            case DELICATE -> c.rewardDelicate;
            case COPPER_DYE -> c.rewardCopperDye;
            case JUNGLE_KEY -> c.rewardJungleKey;
            case FRUIT_BOWL -> c.rewardFruitBowl;
            case HARVEST_HARBINGER -> c.rewardHarvestHarbinger;
            case HYPERCHARGE_CHIP -> c.rewardHyperchargeChip;
            case QUICKDRAW_CHIP -> c.rewardQuickdrawChip;
            case FARMING_EXP_BOOST_EPIC -> c.rewardFarmingExpBoostEpic;
            case UNFULFILLED_JERRYSEED -> c.rewardUnfulfilledJerryseed;
            case VOTER_BADGE -> c.rewardVoterBadge;
            case VOTER_BADGE_VIP -> c.rewardVoterBadgeVip;
            case VOTER_BADGE_ELITE -> c.rewardVoterBadgeElite;
            case VOTER_BADGE_SUPREME -> c.rewardVoterBadgeSupreme;
            case DYE_WILD_STRAWBERRY -> c.rewardDyeWildStrawberry;
            case VELVET_TOP_HAT -> c.rewardVelvetTopHat;
            case CASHMERE_JACKET -> c.rewardCashmereJacket;
            case SATIN_TROUSERS -> c.rewardSatinTrousers;
            case OXFORD_SHOES -> c.rewardOxfordShoes;
            case CARNIVAL_TICKET -> c.rewardCarnivalTicket;
            case VISITORS_GRATITUDE -> c.rewardVisitorsGratitude;
            case FARMING_CONTEST_DISPLAY -> c.rewardFarmingContestDisplay;
            case ASTRONAUT_PERSONALITY -> c.rewardAstronautPersonality;
            case FAST_FOOD_BARN_SKIN -> c.rewardFastFoodBarnSkin;
            case JELLY_GREENHOUSE_SKIN -> c.rewardJellyGreenhouseSkin;
        };
    }

    @Override
    public String toString() {
        return displayName;
    }

    /** A name the way it is compared: without colour codes and a heart (or another symbol) at the end, lower-cased, with straight apostrophes */
    static String normalize(String name) {
        if (name == null) return "";
        // A heart at the end (in any spelling, see VisitorOffer.stripMarker) is not part of the name
        String text = VisitorOffer.stripMarker(name.replaceAll("§.", "").trim());
        return text.replace('\u2019', '\'').toLowerCase(Locale.ROOT);
    }

    private static final Map<String, VisitorReward> BY_NAME = new HashMap<>();

    static {
        for (VisitorReward reward : values()) {
            for (String name : reward.names) BY_NAME.put(name, reward);
        }
    }

    /** The reward for a name from the description ("Dedication IV"), or null if it is none of the known ones */
    public static VisitorReward byName(String name) {
        return BY_NAME.get(normalize(name));
    }
}
