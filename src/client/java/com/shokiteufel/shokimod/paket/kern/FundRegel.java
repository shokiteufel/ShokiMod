package com.shokiteufel.shokimod.paket.kern;

/**
 * When is an addition a find? The only rule that feeds the profit tracker from the causes of the {@link Kern}.
 *
 * <p>Principle: An addition is a find if the server gave it and no step of your own (click, purchase, command, move, throw,
 * return) explains it. Then it counts, even if the source remains unknown. With a menu open it needs positive evidence
 * (mob death, pickup): there the response to your own click cannot be ruled out, a purchase or a collection must not be a find.
 */
public final class FundRegel {
    private FundRegel() {
    }

    /**
     * What a dungeon run hands out itself: the abilities of the chosen class ("MAGE_DUNGEON_ABILITY_1", "_3") and the dungeon potions
     * ("POTION_DUNGEON;5"). The server puts them into the inventory anew at the start and after a revival (without uuid, so it looks like a
     * new addition). That is never loot. Measured on Schiggy's dungeon run on 09.11. (Catacombs Floor V, one death with Revive Stone):
     * two abilities and two potions were listed as finds in the profit tracker.
     */
    static boolean verteiltDerDungeonSelbst(String id) {
        return id != null && (id.contains("_DUNGEON_ABILITY_") || id.startsWith("POTION_DUNGEON"));
    }

    public static boolean istFund(Kern.Zugang z) {
        // Armor on the body is never loot, no matter what the core assumes as the cause (after a mob death a resend would have been called "mob drop").
        // Also with a menu open: The slot is always that of the player inventory, and the container number then only names the window that is open
        // (Schiggy 09.11., 19:12: Magma Lord Chestplate/Leggings/Boots were listed as "mob drop" in the tracker, because the set change arrived with
        // window 12 open and a mob was just dying)
        if (Kern.AUSRUESTUNGS_PLAETZE.contains(z.platz())) {
            return false;
        }
        if (verteiltDerDungeonSelbst(z.id())) {
            return false;
        }
        return switch (z.ursache()) {
            case MOB_DROP, MEHRERE_TODE, AUFGESAMMELT -> true;
            // A pet item without any evidence is almost always the old one from a swap (no chat, no click); real pet item loot is reported by
            // Hypixel as a drop line, which the profit tracker adds from the chat (see FundBuch), or it comes from a mob death
            case UNBEKANNT -> z.container() == 0 && !PetItems.ist(z.id());
            case KAUF, KLICK_ANTWORT, UMZUG, RUECKKEHR, WURF, RESYNC, MEHRDEUTIG -> false;
        };
    }

    /** The area name of your own island, as the Area line of the tab list calls it. */
    static final String EIGENE_INSEL = "Private Island";

    /**
     * On your own island only what a mob gives counts. What you pick up there or receive without a recognizable source is your own property: a
     * mined Beacon V (74 million coins) ended up as a "RARE DROP" in the tracker and in the guild message (Schiggy 11.12.), and beacons drop
     * from no mob. The island has nothing to hand out: there is no boss and no loot there, only the mob that you fished up yourself.
     */
    public static boolean eigeneWare(Kern.Zugang z, String gebiet) {
        if (gebiet == null || !EIGENE_INSEL.equals(gebiet.trim())) {
            return false;
        }
        return z.ursache() == Kern.Ursache.AUFGESAMMELT || z.ursache() == Kern.Ursache.UNBEKANNT;
    }

    /** Like {@link #istFund(Kern.Zugang)}, but with the area: on your own island only a mob drop counts. */
    public static boolean istFund(Kern.Zugang z, String gebiet) {
        return istFund(z) && !eigeneWare(z, gebiet);
    }

    /** A short name for the log and the source in the profit tracker. */
    public static String quelle(Kern.Ursache u) {
        return switch (u) {
            case MOB_DROP -> "mob drop";
            case MEHRERE_TODE -> "mob drop (several kills)";
            case AUFGESAMMELT -> "picked up";
            case UNBEKANNT -> "server (source unknown)";
            default -> u.name().toLowerCase(java.util.Locale.ROOT);
        };
    }
}
