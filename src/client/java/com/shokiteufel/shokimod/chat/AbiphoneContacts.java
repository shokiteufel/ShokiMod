package com.shokiteufel.shokimod.chat;

import java.util.List;

/**
 * The names with which {@code /call} calls the contacts of the Abiphone ("/call elizabeth", "/call alch", "/call clerk seraphine").
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code AbiphoneFeatures}, tab completion of {@code /call}). SkyHanni reads the names from the data of
 * NotEnoughUpdates ({@code constants/abiphone.json}, the {@code callNames} for each contact, otherwise its name in lower case); the mod does not fetch them,
 * there is a fixed list here.
 *
 * <p>Two sources, together <b>154 names</b>, in lower case and alphabetical (as of 28 November 2026):
 * <ul>
 * <li>the table of contacts in the community wiki (hypixelskyblock.minecraft.wiki, page "Abiphones", subpage "ContactsTable", as of 27 November 2026 - the
 * official Hypixel wiki has not existed since July 2026): all 85 contacts with every call name the wiki lists ("/call alc", "/call alch",
 * "/call alchemist"), including those with spaces ("feast baker scott", "professor wind");</li>
 * <li>the call names of NotEnoughUpdates, as far as the wiki does not list them: {@code alixer} (only on Bingo profiles), {@code bingo}, {@code thaumaturgist} and the
 * names with spaces {@code clerk seraphine}, {@code mad redstone engineer}, {@code spider tamer}, {@code wool weaver}. This way it contains everything SkyHanni
 * suggests (up to 2.6.7 these eight were missing).</li>
 * </ul>
 *
 * <p>Names with spaces are found as a whole: for {@code /call}, {@code TabCompleteRules} compares the entire text after the command, not only the last
 * word ("/call clerk s" gives "clerk seraphine"). SkyHanni only compares the last word and found nothing there.
 *
 * <p><b>The list is a snapshot, not a mirror of the game:</b> If a contact is added (most recently twenty-four at once in March 2026), it is missing here until its name
 * is in {@link #NAMES}; whoever misses it types it out - {@code /call} itself knows every one.
 */
public final class AbiphoneContacts {

    /** The call names of all contacts, in lower case, alphabetical, without duplicates */
    public static final List<String> NAMES = List.of(
            "agatha", "ahone", "alc", "alch", "alchemist", "alda", "alex", "alixer", "anita", "aranya", "archie", "arrow", "arrow_forger", "bartender", "bingo",
            "blacksmith", "brynmor", "build", "builder", "bulvar", "captain", "carrolyn", "cat", "clerk", "clerk seraphine", "clerk_seraphine", "community_shop",
            "crag", "dalir", "dean", "drill", "drill_fuel_mechanic", "duncan", "dungeon", "dusk", "einary", "elizabeth", "elle", "engineer", "fairy", "fan",
            "fann", "fear", "fearmongerer", "feast baker scott", "feast chef ted", "forge", "forge_foreman", "fred", "frozen", "frozen_alex", "fusion",
            "fusionmachine", "gatekeeper", "gem", "gemma", "gemstone", "geo", "george", "hoppity", "igrupan", "jacob", "jake", "janitor", "jax", "joe", "joel",
            "jot", "jotraeline", "junker_joel", "kat", "kaus", "kiara", "kuudra", "kuudra_gatekeeper", "kysha", "lumber", "lumber_merchant", "lumbermerchant",
            "mad", "mad redstone engineer", "mad_redstone_engineer", "maddox", "malik", "marigold", "max", "maxwell", "miria", "mismyla", "moby", "mort", "nyx",
            "odger", "ophelia", "oringo", "pablo", "pesthunter", "pesthunter_phillip", "pet_collector", "pet_sitter", "pet_trainer", "philip", "phillip",
            "plumber", "plumberjoe", "professor wind", "professor wynd", "queen", "queen_mismyla", "queenmismyla", "queennyx", "redstone", "roddy", "rollim",
            "rosemary", "rusty", "scott", "seraphine", "shady_bartender", "shaggy", "shifty", "sirih", "sirius", "slayer", "spider", "spider tamer",
            "spider_tamer", "spooky", "st_jerry", "stjerry", "suus", "talbot", "tamer", "taylor", "ted", "terry", "thaumaturgist", "tia", "tiathefairy",
            "tomioka", "tony", "trevor", "trinity", "tyzzo", "vincent", "vulcan", "walter", "weaver", "wind", "wool", "wool weaver", "woolweaver", "wynd", "zog");

    private AbiphoneContacts() {
    }
}
