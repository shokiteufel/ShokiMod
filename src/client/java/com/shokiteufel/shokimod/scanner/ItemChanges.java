package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.RareLootParser;
import com.shokiteufel.shokimod.data.RareLootParser.Drop;
import com.shokiteufel.shokimod.paket.kern.FundRegel;
import com.shokiteufel.shokimod.paket.kern.Kern;
import com.shokiteufel.shokimod.paket.kern.KernProtokoll;
import com.shokiteufel.shokimod.paket.kern.PetItems;
import com.shokiteufel.shokimod.util.ItemNames;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.SafariSpecials;
import com.shokiteufel.shokimod.util.ScoreboardUtils;
import com.shokiteufel.shokimod.util.SkyBlockItems;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.item.ItemStack;

/**
 * What comes into the inventory, for the profit tracker: fed by the packet core, not by polling the inventory.
 *
 * <p>The {@link Kern} builds the inventory state from the server's packets and assigns every gain to a cause. {@link FundRegel} says
 * which gains are finds; they go to the listeners immediately ({@link #listen}). There are no waiting times here, no comparison per tick
 * and no time-window reconciliation.
 *
 * <p>Three sources exist only in chat, because the server sends no slot update for them (measured): what drops straight into a sack
 * ({@code [Sacks]} message with the breakdown in the hover text), the loot of a corpse (line by line) and caught shards.
 * The sack message is netted against the inventory: what left the inventory shortly before is not new there
 * ({@link Kern#abgangAbziehen}, the message itself names the window), and what the corpse loot has already booked is not counted twice.
 */
public final class ItemChanges {
    /** SkyBlock's menu item: a control, never loot. */
    private static final String MENU_ID = "SKYBLOCK_MENU";
    private static final Pattern COLOUR_CODE = Pattern.compile("§.");
    private static final Pattern CORPSE_START = Pattern.compile("^[A-Z]{3,12} CORPSE LOOT!?$");
    private static final long CORPSE_NANOS = 5_000_000_000L;
    private static final int CORPSE_MAX_LINES = 40;
    /** The loot of a corpse appears once more in the sack message up to thirty seconds later. */
    private static final long VORGEBUCHT_NANOS = 60_000_000_000L;
    private static final String SHARD_PREFIX = "SHARD_";
    /** Lines from other channels tell of other people's finds. */
    private static final String[] FOREIGN_PREFIXES = {"Party >", "Guild >", "Co-op >", "From ", "To "};
    private static final String CORPSE_LOOT = "corpse loot";
    private static final String DROP_ZEILE = "drop line";
    /** "You have successfully transferred your items from this stash to your sacks!": the stash empties its contents into the sacks. */
    private static final Pattern STASH_ZU_SAECKEN = Pattern.compile("^You have successfully transferred your items from .+ stash to your sacks!?$");
    /** All baits end in _BAIT (BLESSED, WHALE, CARROT, GLOWY_CHUM ...); Bait Ring and the bait sacks are not among them. */
    private static final String KOEDER_ENDUNG = "_BAIT";
    /**
     * A corpse key (from the Forge, bought, taken out of the sack) is not a find; it only counts if the corpse itself has it in its
     * loot. The Skeleton Key has been included since 2.3.8: before that it was not in the filter, and a gain in the shaft then cancelled
     * the deduction at the Vanguard corpse in the shaft's balance again (user 16.11.: Skeleton seemed not to be deducted, Umber and Tungsten were).
     */
    private static final java.util.Set<String> GESCHMIEDETE_SCHLUESSEL = java.util.Set.of("UMBER_KEY", "TUNGSTEN_KEY", "SKELETON_KEY");

    /**
     * Areas in which a gain into the inventory is never a find. In the Dark Auction things are bought at auction: the item ("You claimed ...!") is in
     * the inventory afterwards and showed up in the tracker as a find with its price of a hundred million and more (user 18.11.). Nothing drops there - no mob, no mining,
     * no fishing - that could be a find. The name is that of the Area line of the tab list (in the log: "Area 'Dark Auction'").
     */
    private static final java.util.Set<String> KEIN_FUND_GEBIET = java.util.Set.of("Dark Auction");

    /** Is this an area in which nothing counts as a find? */
    static boolean keinFundGebiet(String area) {
        return area != null && KEIN_FUND_GEBIET.contains(area.trim());
    }

    /** Does this gain not count because a corpse key is only a find when it comes from the loot of a corpse? */
    static boolean schluesselKeinFund(String id, String source) {
        return id != null && !CORPSE_LOOT.equals(source) && GESCHMIEDETE_SCHLUESSEL.contains(id);
    }

    private static final List<Consumer<Map<String, Integer>>> listeners = new ArrayList<>(2);
    /**
     * Merge drop lines and finds. Starting values: the largest measured server gaps (death to slot update and click to
     * slot update); the gap of the chat line itself is still unmeasured, the log will deliver it.
     */
    private static final FundBuch BUCH = new FundBuch(Kern.DROP_FENSTER_STANDARD, Kern.KLICK_FENSTER_STANDARD);
    private static final Map<String, Integer> colours = new HashMap<>();
    private static String lastSource = "inventory";

    private static final ContestRewards CONTEST = new ContestRewards();
    /** The dyes of this player: they have their own announcement instead of a "RARE DROP!" line */
    private static final DyeLines DYES = new DyeLines();
    private static boolean corpseAktiv;
    private static long corpseStart;
    private static int corpseZeilen;

    /** What another path has already booked (corpse line, craft, late entry): sack message and gain into the inventory do not count it again */
    private static final List<Vormerkung> vorgebucht = new ArrayList<>();
    /** Finds of the core that no corpse line has covered yet (inventory before chat, see {@link Vormerkung#gedeckt}) */
    private static final List<Vormerkung> inventarFunde = new ArrayList<>();
    /**
     * This is how far apart the chat line of the corpse loot and the slot update of its item may be for them to count as the same loot. Short,
     * so that an unrelated item of the same kind (mined, bought) does not hit a reservation.
     */
    private static final long LEICHE_INVENTAR_NANOS = 10_000_000_000L;
    private static Kern kern;
    /** The last craft line: the sack message shortly afterwards (result plus ingredients) belongs to crafting */
    private static final long CRAFT_NANOS = 20_000_000_000L;
    private static boolean craftGesehen;
    private static long craftNanos;

    /** A chat line that names an item with an amount ("You received 22x ... for killing ..."), and when it came (see {@link SackErgaenzung}) */
    private record Zeitanspruch(ZeilenFunde.Anspruch anspruch, long nanos) {
    }

    /** What other paths have booked shortly before (inventory, drop line, corpse loot ...): without the sack messages themselves */
    private record JungerFund(String id, int menge, long nanos) {
    }

    /**
     * The pieces the Compact enchantment has recently reported ("COMPACT! You found an Enchanted Coal!", one line one piece, see
     * {@link Verdichtung}): a real find. In the plus of a sack message they stand apart from what the Personal Compactor has compacted
     */
    private static final List<Verdichtung.Eintrag> compactLinien = new ArrayList<>();

    /** What the sack recently reported as taken out, and the matching of a return against it (see {@link SackRueckgabe}) */
    private static final SackRueckgabe RUECKGABE = new SackRueckgabe();

    private static final KoederKonto KOEDER = new KoederKonto();
    private static final List<Zeitanspruch> ansprueche = new ArrayList<>();
    private static final List<JungerFund> jungeFunde = new ArrayList<>();
    /** The drop lines added late from chat that are still waiting for the verdict of a sack message (see {@link DropWiderruf}) */
    private static final List<DropWiderruf.Offen> offeneZeilen = new ArrayList<>();
    /** Every gain the core saw (any cause): a drop that arrived in the inventory is listed here, even if it was not a find */
    private static final List<JungerFund> zugangGesehen = new ArrayList<>();
    /** Has there already been a sack message in this world? Only then can a sack destination that none named be ruled out */
    private static boolean sackMeldungGesehen;
    /** This is how long a line stays reserved for a later sack message; the message comes up to thirty seconds afterwards */
    private static final long ANSPRUCH_NANOS = 120_000_000_000L;
    /** The window of a sack message ("Last 30s") is accurate to a few seconds */
    private static final long FENSTER_SPIELRAUM_NANOS = 3_000_000_000L;
    /**
     * More leeway when the message is netted against gains into the inventory: the span of a "Last 30s" message starts with the first change
     * and only ends when it is sent, and in the log of 12.11. these were a good 31 s apart (four withdrawals from the sack, the first one fell out).
     * Drawing it too wide hardly does any harm: what an earlier message has already offset is no longer in the account.
     */
    private static final long ZUGANG_SPIELRAUM_NANOS = 8_000_000_000L;
    /** The cut-off rest of a sack message that no line accounts for: not an item, just an honest number in the box */
    public static final String UNGEKLAERT = "SHOKI_UNRESOLVED_SACK";
    private static final String SACK_REST = "sack remainder";

    private ItemChanges() {
    }

    /** Whoever wants to count along registers here. The map contains only gains. */
    public static void listen(Consumer<Map<String, Integer>> listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    /** The adapter hands over its core (for netting the sack messages). */
    public static void verbinden(Kern k) {
        kern = k;
    }

    /**
     * The ID under which a stack is counted, or {@code null} (empty, control, item of a ghost).
     * All paths use the same rule so that they mean the same item.
     */
    public static String countedId(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        String id = SkyBlockItems.idOf(stack);
        if (id == null || MENU_ID.equals(id) || GhostPhase.isGhostItem(id)) {
            return null;
        }
        return id;
    }

    /** Remembers the colour of an item's name (rarity), once per ID. */
    public static void beobachte(String id, ItemStack stack) {
        if (id != null && !colours.containsKey(id)) {
            int colour = SkyBlockItems.nameColour(stack);
            if (colour != 0) {
                colours.put(id, colour);
            }
        }
    }

    /** The observed name colour of an item, or 0. */
    public static int colourOf(String itemId) {
        Integer colour = colours.get(itemId);
        return colour == null ? 0 : colour;
    }

    /** Do the finds being passed on right now come from a sack message, which sums up the last half minute? */
    public static boolean fromSackMessage() {
        return "sacks".equals(lastSource) || SACK_REST.equals(lastSource);
    }

    /** Where the last find came from; appears in the log next to the first find of an item. */
    public static String lastSource() {
        return lastSource;
    }

    /**
     * A reward chest of a dungeon or of Kuudra was booked at the click on "Open Reward Chest". Its loot arrives a moment later on the usual paths too
     * (inventory, sack message, Essence in the tab list or the action bar) and must not count a second time (report 18.12.: everything from a Kuudra chest
     * stood twice in the tracker).
     */
    public static void chestBooked(Map<String, Integer> loot) {
        if (loot == null || !aktiv()) {
            return;
        }
        long jetzt = System.nanoTime();
        for (Map.Entry<String, Integer> e : loot.entrySet()) {
            if (e.getKey() == null || e.getValue() == null || e.getValue() <= 0) {
                continue;
            }
            if (e.getKey().startsWith("ESSENCE_")) {
                EssenceState.booked(e.getKey(), e.getValue());
            } else {
                // With a line object of its own: only then the inventory deducts from it as well, not just the sack message
                vorgebucht.add(new Vormerkung(e.getKey(), e.getValue(), jetzt, new Object()));
            }
        }
    }

    /** A find that does not come via the inventory (for example essence from the tab list or the action bar). */
    public static void report(Map<String, Integer> gains, String source) {
        if (gains == null || gains.isEmpty() || !aktiv()) {
            return;
        }
        dispatch(new LinkedHashMap<>(gains), source, -1L);
    }

    /**
     * When leaving SkyBlock: the core's state goes with the world, the count stays. A drop line whose slot update
     * was still being waited for can no longer get one in the new world: it is added late.
     */
    public static void reset() {
        for (FundBuch.Rettung r : BUCH.alleSchliessen(0L)) {
            rette(r, 0L, false);
        }
        verwerfen();
    }

    /**
     * Throws away everything temporarily remembered without booking anything: the core is switched off (nobody needs the finds any more) or restarted.
     * A drop line that was waiting for its slot update would otherwise be added late on the next start, long after it dropped.
     */
    public static void verwerfen() {
        BUCH.leeren();
        corpseAktiv = false;
        corpseZeilen = 0;
        CONTEST.clear();
        DYES.clear();
        vorgebucht.clear();
        inventarFunde.clear();
        craftGesehen = false;
        compactLinien.clear();
        ansprueche.clear();
        jungeFunde.clear();
        offeneZeilen.clear();
        zugangGesehen.clear();
        sackMeldungGesehen = false;
        koederGutschrift.clear();
        KOEDER.clear();
        RUECKGABE.leeren();
    }

    /**
     * Closes drop lines whose slot update has been waited for in vain long enough, and adds them late from chat. The adapter
     * calls this with every event of the core, so in step with the packets, not the clock.
     */
    public static void takt(long nr, long nanos) {
        if (!offeneZeilen.isEmpty()) {
            veraltetPruefen(nr, nanos);
        }
        if (BUCH.wartend() == 0) {
            return;
        }
        for (FundBuch.Rettung r : BUCH.takt(nr, nanos)) {
            rette(r, nanos, true);
        }
    }

    /** Has a late-added line exceeded its deadline without a sack message giving a verdict? Then the core's gain applies, otherwise it is gone */
    private static void veraltetPruefen(long nr, long nanos) {
        DropWiderruf.Urteil urteil = DropWiderruf.veraltet(offeneZeilen, nanos, sackMeldungGesehen,
                o -> DropWiderruf.nieImSack(o.ids()), ItemChanges::zugangSeit);
        if (urteil.bestaetigt().isEmpty() && urteil.widerrufen().isEmpty()) {
            return;
        }
        offeneZeilen.removeAll(urteil.bestaetigt());
        offeneZeilen.removeAll(urteil.widerrufen());
        for (DropWiderruf.Offen w : urteil.widerrufen()) {
            widerrufen(w, nr);
        }
    }

    private static boolean aktiv() {
        return FeatureGate.itemChanges() && GameState.Server.isSkyblock();
    }

    private static boolean debug() {
        return ModConfig.INSTANCE.logs.profitDiagnostics;
    }

    // ------------------------------------------------------------------ Inventory (packet core)

    /** A gain of the core. Whether it is a find is decided by {@link FundRegel}. */
    public static void zugang(Kern.Zugang z) {
        if (!aktiv()) {
            return;
        }
        // Every gain is remembered, not only the finds: it proves that an item reached the player (see DropWiderruf)
        long jetzt = System.nanoTime();
        zugangGesehen.removeIf(g -> jetzt - g.nanos > ANSPRUCH_NANOS);
        zugangGesehen.add(new JungerFund(z.id(), z.menge(), jetzt));
        String gebiet = GameState.Server.map;
        if (FundRegel.eigeneWare(z, gebiet) && FundRegel.istFund(z)) {
            // On your own island only a mob drop counts: a mined Beacon V showed up as a RARE DROP worth 74M in the tracker and in the guild
            ShokiMod.LOGGER.info("[Profit] {} x{} picked up on the {} ({}) - your own item, not counted", z.id(), z.menge(), gebiet,
                    z.ursache().name().toLowerCase(java.util.Locale.ROOT));
        } else if (FundRegel.istFund(z, gebiet)) {
            // Loot of a corpse that the chat has already booked and that fell straight into the inventory (chat before slot update): count only once
            int menge = Vormerkung.vomInventarAbziehen(vorgebucht, z.id(), z.menge(), jetzt, LEICHE_INVENTAR_NANOS);
            if (menge < z.menge()) {
                ShokiMod.LOGGER.info("[Profit] {} x{} came into the inventory, but a corpse loot line or a reward chest counted {} of it already - counted once",
                        z.id(), z.menge(), z.menge() - menge);
            }
            if (menge > 0) {
                // For the other order: a corpse line that only comes now finds this find and does not book it again
                inventarFunde.removeIf(f -> jetzt - f.nanos > LEICHE_INVENTAR_NANOS);
                inventarFunde.add(new Vormerkung(z.id(), menge, jetzt, null));
                Map<String, Integer> fund = new LinkedHashMap<>();
                fund.put(z.id(), menge);
                dispatch(fund, FundRegel.quelle(z.ursache()), z.nr());
            }
        } else if (PetItems.ist(z.id())) {
            // A pet item without loot: the old one from a swap (right-click on the pet with the new one); Hypixel writes nothing in chat about it
            ShokiMod.LOGGER.info("[Profit] pet item {} x{} not counted ({}: {})", z.id(), z.menge(),
                    z.ursache().name().toLowerCase(java.util.Locale.ROOT), z.beleg());
        } else if (z.container() != 0 && (z.ursache() == Kern.Ursache.UNBEKANNT || z.ursache() == Kern.Ursache.MEHRDEUTIG)) {
            ShokiMod.LOGGER.info("[Profit] {} x{} came into the open window ({}: {}) - not counted", z.id(), z.menge(),
                    z.ursache().name().toLowerCase(java.util.Locale.ROOT), z.beleg());
        }
    }

    // ------------------------------------------------------------------ Chat (only what no packet carries otherwise)

    /** A chat line from the packet stream. {@code nanos} is the clock of the capture, {@code nr} the packet number. */
    public static void chat(Component message, String plain, long nanos, long nr) {
        if (message == null || plain == null || !aktiv()) {
            return;
        }
        String clean = plain.trim();
        // An emptied stash pours its whole contents into the sacks: the sack message for it is not a find
        if (STASH_ZU_SAECKEN.matcher(clean).matches()) {
            BUCH.stashZeile(nanos);
            KernProtokoll.beleg("stash", nr, clean);
            return;
        }
        // "COMPACT! You found an Enchanted Coal!" is the Compact enchantment of the pickaxe: a real find, one piece per line (not the
        // Personal Compactor, which compacts inside the sacks and says nothing in chat). The line carries on like any "You found" line; here it is
        // only counted as well, so that the sack message shortly afterwards can separate its pieces from what the compactor has compacted
        String compactFund = Verdichtung.lesen(clean);
        if (compactFund != null) {
            merkeCompactFund(compactFund, nanos);
        }
        // Self-crafted items are never loot: the result usually goes into the sack, and the sack message shortly afterwards lists it as a gain.
        // Here it is reserved, the sack message deducts it (as with the loot of a corpse)
        CraftZeile.Gecraftet gecraftet = CraftZeile.lesen(clean);
        if (gecraftet != null) {
            gecraftet(gecraftet, nanos, nr);
            return;
        }
        // A claimed Bazaar buy order is bought goods, never loot: with sack pickup it drops straight into the sack, and the sack message
        // afterwards listed it as a gain (Cobnick 09.12.: 29,760 Ink Sac in the tracker and as a RARE DROP in the guild)
        BazaarZeile.Geholt geholt = BazaarZeile.lesen(clean);
        if (geholt != null) {
            bazaarGeholt(geholt, nanos, nr);
            return;
        }
        BazaarZeile.Geholt verkauft = BazaarZeile.verkauft(clean);
        if (verkauft != null) {
            for (String id : ItemNames.idsFor(verkauft.name())) {
                if (id.endsWith(KOEDER_ENDUNG)) KOEDER.sold(id, verkauft.menge(), nanos);
            }
            return;
        }
        // Bought bait is no find either; other instant buys never reached the tracker
        BazaarZeile.Geholt gekauft = BazaarZeile.gekauft(clean);
        if (gekauft != null) {
            if (ItemNames.idsFor(gekauft.name()).stream().anyMatch(id -> id.endsWith(KOEDER_ENDUNG))) bazaarGeholt(gekauft, nanos, nr);
            return;
        }
        // Claimed contest rewards were earned earlier, not found now: the sack message and the inventory must not count them
        ContestRewards.Reward reward = CONTEST.read(plain, nanos);
        if (reward != null) {
            contestReward(reward, nanos, nr);
            return;
        }
        // A reported drop has definitely dropped; the inventory proves it, or the line is added late
        dropZeile(clean, nanos, nr);
        if (corpseLoot(clean, nanos, nr)) {
            return;
        }
        if (SackZeilen.istSackMeldung(clean)) {
            sacks(message, clean, nanos, nr);
            return;
        }
        merkeAnspruch(clean, nanos);
        shards(message, clean, nr);
    }

    /**
     * "RARE DROP! ..." and the other drop lines: the server reports a find even if no slot update follows (loadout switch
     * in the same second, full inventory while being rearranged). Here the line is only reserved; whether it becomes a find is decided by {@link FundBuch}.
     */
    private static void dropZeile(String clean, long nanos, long nr) {
        if (com.shokiteufel.shokimod.handler.RareLootHandler.isChatLine(clean)) {
            return;
        }
        Drop dye = DYES.read(clean, net.minecraft.client.Minecraft.getInstance().getUser().getName(), nanos);
        Drop drop = dye != null ? dye : RareLootParser.parse(clean);
        // Always record pet lines: their exact form is the unknown, and without the line in the log it cannot be said why a pet was missing
        if (clean.toUpperCase(java.util.Locale.ROOT).contains("PET DROP")) {
            ShokiMod.LOGGER.info("[Profit] pet drop line: \"{}\" -> {}", clean, drop == null ? "not understood" : drop.itemIdCandidates());
        }
        if (drop == null || drop.amount() <= 0) {
            return;
        }
        List<String> ids = com.shokiteufel.shokimod.handler.RareLootHandler.candidatesFor(drop);
        if (ids.isEmpty()) {
            return;
        }
        // Essence is a currency (a single find is none), shards have their own source
        for (String id : ids) {
            if (id.startsWith("ESSENCE_") || id.startsWith(SHARD_PREFIX)) {
                return;
            }
        }
        // The prices are needed right away to choose the correct ID
        ItemValue.prefetch();
        int belegt = BUCH.dropZeile(ids, drop.amount(), nr, nanos);
        KernProtokoll.beleg(belegt >= drop.amount() ? "drop line confirmed (find came first)" : "drop line waiting", nr,
                ids.get(0) + " x" + drop.amount());
        if (debug()) {
            ShokiMod.LOGGER.info("[Profit] chat says {} x{} dropped - {}", ids.get(0), drop.amount(),
                    belegt >= drop.amount() ? "the inventory already counted it" : "waiting for the inventory");
        }
    }

    /** A drop line that the inventory did not confirm: count it from chat. */
    private static void rette(FundBuch.Rettung r, long nanos, boolean vormerken) {
        String echt = waehle(r.ids());
        KernProtokoll.beleg("drop line added late", r.zeilenNr(), echt + " x" + r.menge());
        ShokiMod.LOGGER.info("[Profit] the inventory never confirmed {} x{} - taking it from the chat line", echt, r.menge());
        if (vormerken) {
            // If the item still ends up in a sack after all, it is in the sack message there and is not counted again
            for (String id : r.ids()) {
                vorgebucht.add(new Vormerkung(id, r.menge(), nanos, null));
            }
            // The first sack message that covers this window judges whether the item reached its destination (Personal Deletor)
            if (!DyeLines.isDye(r.ids())) {
                offeneZeilen.add(new DropWiderruf.Offen(echt, new ArrayList<>(r.ids()), r.menge(), nanos));
            }
        }
        Map<String, Integer> nachtrag = new LinkedHashMap<>();
        nachtrag.put(echt, r.menge());
        dispatch(nachtrag, DROP_ZEILE, r.zeilenNr());
    }

    /**
     * The loot of a corpse: "UMBER CORPSE LOOT!", below it "REWARDS" and one line per item, ending with the divider. Most of it drops into
     * the sacks, whose message only comes up to thirty seconds later (or never, if you leave the shaft before). That is why
     * every line counts immediately, and the amount is pre-booked so that the sack message does not count it again.
     *
     * @return whether the line belonged to the loot of the corpse
     */
    private static boolean corpseLoot(String clean, long nanos, long nr) {
        if (CORPSE_START.matcher(clean).matches()) {
            corpseAktiv = true;
            corpseStart = nanos;
            corpseZeilen = 0;
            return true;
        }
        if (!corpseAktiv) {
            return false;
        }
        if (nanos - corpseStart > CORPSE_NANOS || RareLootParser.isBundleEnd(clean) || ++corpseZeilen > CORPSE_MAX_LINES) {
            corpseAktiv = false;
            return false;
        }
        for (String prefix : FOREIGN_PREFIXES) {
            if (clean.startsWith(prefix)) {
                return false;
            }
        }
        Drop drop = RareLootParser.parseBundleLine(clean);
        if (drop == null) {
            return true; // Heading or blank line: the loot continues
        }
        bucheLeiche(drop, nanos, nr);
        return true;
    }

    private static void bucheLeiche(Drop drop, long nanos, long nr) {
        int menge = drop.amount();
        String name = drop.displayName();
        // Powder is a currency: no price, no sack, never in the box
        if (menge <= 0 || name == null || name.isBlank() || name.endsWith(" Powder")) {
            return;
        }
        List<String> ids = com.shokiteufel.shokimod.handler.RareLootHandler.candidatesFor(drop);
        if (ids.isEmpty()) {
            ShokiMod.LOGGER.info("[Profit] corpse loot: no id for \"{}\" x{} - not counted", name, menge);
            return;
        }
        ItemValue.prefetch();
        String echt = waehle(ids);
        if (ItemNames.displayName(echt) == null && ItemValue.BAZAAR.get(echt) == null) {
            ShokiMod.LOGGER.info("[Profit] corpse loot: \"{}\" x{} is no known item ({}) - not counted", name, menge, echt);
            return;
        }
        // If the item has already arrived as a gain into the inventory (slot update before the chat line), the core has counted it: book only the rest
        int gedeckt = Vormerkung.gedeckt(inventarFunde, ids, menge, nanos, LEICHE_INVENTAR_NANOS);
        int zuBuchen = menge - gedeckt;
        if (gedeckt > 0) {
            ShokiMod.LOGGER.info("[Profit] corpse loot {} x{}: {} of it already came in through the inventory - counted once", echt, menge, gedeckt);
        }
        if (zuBuchen <= 0) {
            return;
        }
        // One line, one amount: all IDs share the reservation that the sack message and the gain into the inventory deduct from
        Object linie = new Object();
        for (String id : ids) {
            vorgebucht.add(new Vormerkung(id, zuBuchen, nanos, linie));
        }
        Map<String, Integer> fund = new LinkedHashMap<>();
        fund.put(echt, zuBuchen);
        dispatch(fund, CORPSE_LOOT, nr);
    }

    /** A craft line: the amount is reserved and deducted from the next sack message (valid until {@link #VORGEBUCHT_NANOS}) */
    private static void gecraftet(CraftZeile.Gecraftet g, long nanos, long nr) {
        List<String> ids = ItemNames.idsFor(g.name());
        if (ids.isEmpty()) {
            ShokiMod.LOGGER.info("[Profit] crafted \"{}\" x{}: no id known, nothing set aside", g.name(), g.menge());
            return;
        }
        for (String id : ids) {
            vorgebucht.add(new Vormerkung(id, g.menge(), nanos, null));
        }
        craftGesehen = true;
        craftNanos = nanos;
        KernProtokoll.beleg("craft", nr, "crafted: " + g.name() + " x" + g.menge());
        ShokiMod.LOGGER.info("[Profit] crafted {} x{} - set aside so the sack message does not count it as a find", ids.get(0), g.menge());
    }

    /**
     * A claim line of the Bazaar: the amount is reserved and deducted from the next sack message (valid until {@link #VORGEBUCHT_NANOS}).
     * If the item went into the inventory instead of the sack, that is a click in the open window and not a find for the core; the reservation then expires
     * unused.
     */
    private static void bazaarGeholt(BazaarZeile.Geholt g, long nanos, long nr) {
        List<String> ids = ItemNames.idsFor(g.name());
        if (ids.isEmpty()) {
            ShokiMod.LOGGER.info("[Profit] bazaar claim \"{}\" x{}: no id known, nothing set aside", g.name(), g.menge());
            return;
        }
        for (String id : ids) {
            vorgebucht.add(new Vormerkung(id, g.menge(), nanos, null));
        }
        KernProtokoll.beleg("bazaar-abholung", nr, g.name() + " x" + g.menge());
        ShokiMod.LOGGER.info("[Profit] bazaar claim {} x{} - set aside so the sack message does not count it as a find", ids.get(0), g.menge());
    }

    private static void contestReward(ContestRewards.Reward r, long nanos, long nr) {
        List<String> ids = ItemNames.idsFor(r.name());
        if (ids.isEmpty()) {
            return; // Experience, Bits and the like: never in a sack or the inventory
        }
        // One amount under all its IDs; with a common line object a piece that lands in the inventory (tickets) is deducted as well
        Object line = new Object();
        for (String id : ids) {
            vorgebucht.add(new Vormerkung(id, r.amount(), nanos, line));
        }
        KernProtokoll.beleg("contest reward", nr, r.name() + " x" + r.amount());
        ShokiMod.LOGGER.info("[Profit] contest reward {} x{} - claimed, not found: set aside", ids.get(0), r.amount());
    }

    /** Remembers a piece of the Compact enchantment: the name as IDs, and when it came. Old ones drop out - the sack message comes up to thirty seconds later */
    private static void merkeCompactFund(String name, long nanos) {
        List<String> ids = ItemNames.idsFor(name);
        if (ids.isEmpty()) {
            return;
        }
        compactLinien.removeIf(e -> nanos - e.nanos() > ANSPRUCH_NANOS);
        compactLinien.add(new Verdichtung.Eintrag(new ArrayList<>(ids), nanos));
    }

    /** Which of the possible IDs is the real one? The one for which there is a price. */
    private static String waehle(List<String> ids) {
        for (String id : ids) {
            if (ItemValue.BAZAAR.get(id) != null) {
                return id;
            }
        }
        for (String id : ids) {
            Double bin = ItemValue.LOWEST_BIN.get(id);
            if (bin != null && bin > 0) {
                return id;
            }
        }
        return ids.get(0);
    }

    /** Deduct what the corpse loot has already booked from a sack amount. */
    private static int vorgebuchtAbziehen(List<String> ids, int menge, long nanos) {
        return Vormerkung.fuerSack(vorgebucht, ids, menge, nanos, VORGEBUCHT_NANOS);
    }

    /**
     * The summary message of the sacks. What drops straight into a sack never arrives in the inventory. Netted against it is what left the
     * inventory shortly before (a fish that first came into the inventory and moved on from there, or a manual deposit) and what the
     * corpse loot has already booked.
     */
    private static void sacks(Component message, String clean, long nanos, long nr) {
        // For anyone who sees sack messages, everything that goes into a sack shows up in one of them (see DropWiderruf.veraltet)
        sackMeldungGesehen = true;
        LinkedHashSet<String> bloecke = new LinkedHashSet<>();
        sammleMauszeiger(message, bloecke);
        if (bloecke.isEmpty()) {
            return;
        }
        SackZeilen.Meldung m = SackZeilen.lesen(clean, new ArrayList<>(bloecke));
        long fenster = m.fensterSekunden() * 1_000_000_000L;
        // For the log (Profit diagnostics): what the message itself says, before any netting - so that it can be recalculated what the tracker
        // made of it (user 19.11.: "does it first go into the tracker as a chat line and then again as a sack message?")
        if (debug()) {
            ShokiMod.LOGGER.info("[Profit] sack message lists +[{}] -[{}]{} (last {} s)", sackListe(m.hinzu()), sackListe(m.entfernt()),
                    m.versteckt() > 0 ? ", " + m.versteckt() + " more items cut off" : "", m.fensterSekunden());
        }
        // What left the sack while crafting are ingredients, not used-up bait (Whale Bait is made from baits)
        boolean nachCraft = craftGesehen && nanos - craftNanos <= CRAFT_NANOS;
        if (!nachCraft) {
            koeder(m.entfernt(), fenster, nanos, nr);
        }
        // The batch from the stash runs through exactly this message: the stash line lies within the period it summarises
        if (BUCH.stashGehoert(nanos, fenster)) {
            KernProtokoll.beleg("stash-sacks", nr, "sack message belongs to the stash, not counted");
            ShokiMod.LOGGER.info("[Profit] sack message skipped, it belongs to the stash");
            return;
        }
        Map<String, Integer> netto = new LinkedHashMap<>();
        // The minus of the message, for the Personal Compactor: the raw material that left there has gone into the Enchanted pieces in the plus
        List<Verdichtung.Entnommen> entnommenWaren = new ArrayList<>();
        for (SackZeilen.Zeile aus : m.entfernt()) {
            entnommenWaren.add(new Verdichtung.Entnommen(aus.name(), aus.menge()));
        }
        int[] entnommenUebrig = new int[entnommenWaren.size()];
        for (int i = 0; i < entnommenUebrig.length; i++) {
            entnommenUebrig[i] = Math.max(0, entnommenWaren.get(i).menge());
        }
        // The raw material the compactor used up in this window: it is deducted from the tracker, the Enchanted piece stays as a find
        Map<String, Integer> rohwareAbzug = new LinkedHashMap<>();
        for (SackZeilen.Zeile zeile : m.hinzu()) {
            List<String> ids = ItemNames.idsFor(zeile.name());
            if (ids.isEmpty()) {
                continue;
            }
            // A shard of the Hunting Box is never a find, even if the sack message names it: caught shards count via their catch line
            // ("CHARM! ...", "You caught a ... Shard!"), everything else is depositing or withdrawing (Schiggy 09.11., 18:39: 36 Snoozling shards
            // from the Bazaar, 12 used up, 24 deposited, and the tracker showed them)
            if (huntingShard(zeile.name(), ids)) {
                KernProtokoll.beleg("sack shard ignored", nr, zeile.name() + " x" + zeile.menge() + " (" + ids.get(0) + ")");
                ShokiMod.LOGGER.info("[Profit] sack message names {} x{}: a Hunting Box shard, not a find - not counted", zeile.name(), zeile.menge());
                continue;
            }
            // Compacted by the Personal Compactor: if the raw material for it is in the minus of the message, the Enchanted piece was made from it - not counting the
            // pieces that the Compact enchantment reported as real finds in this window. The raw material already counted when it came in
            int compactFunde = Verdichtung.nimmFunde(compactLinien, ids, nanos - fenster - ZUGANG_SPIELRAUM_NANOS, nanos + FENSTER_SPIELRAUM_NANOS,
                    zeile.menge());
            int verdichtet = Verdichtung.aus(zeile.name(), zeile.menge(), compactFunde, entnommenWaren);
            // The Enchanted piece counts as a find (it is now in the sack, as the box shows); the raw material it was made from is deducted
            int menge = zeile.menge();
            if (verdichtet > 0) {
                java.util.List<Verdichtung.Entnommen> roh = Verdichtung.rohwareFuer(zeile.name(), verdichtet, entnommenUebrig, entnommenWaren);
                for (Verdichtung.Entnommen r : roh) {
                    List<String> rohIds = ItemNames.idsFor(r.name());
                    if (!rohIds.isEmpty()) {
                        rohwareAbzug.merge(rohIds.get(0), r.menge(), Integer::sum);
                    }
                }
                KernProtokoll.beleg("compactor", nr, ids.get(0) + " x" + verdichtet + " of " + zeile.menge() + " compacted, raw material " + roh
                        + " (" + compactFunde + " real finds of the enchantment)");
                ShokiMod.LOGGER.info("[Profit] {} x{} of {} were compacted in the sack ({} real Compact finds): counted, and the raw items {} taken off",
                        ids.get(0), verdichtet, zeile.menge(), compactFunde, roh);
            }
            int rest = vorgebuchtAbziehen(ids, menge, nanos);
            if (debug() && rest < menge) {
                ShokiMod.LOGGER.info("[Profit] {} x{} of the {} in the sack message were counted before (chat line, craft or corpse loot): {} left",
                        ids.get(0), menge - rest, menge, rest);
            }
            if (rest > 0 && kern != null) {
                // The window of the message is accurate to the second, its point in time scatters: an outflow from the start of the span is, by then,
                // already as old as the window or just older (putting back after the withdrawal message, Schiggy 09.11., 19:37)
                rest = kern.abgangAbziehen(ids.get(0), rest, fenster + SackRueckgabe.ABGANG_SPIELRAUM_NANOS);
            }
            // What the player took out of the inventory themselves with a menu open is deposited, even if the message came later than its window
            if (rest > 0 && kern != null) {
                int vorher = rest;
                rest = kern.eigeneAbgangAbziehen(ids.get(0), rest, EIGENE_EINLAGERUNG_NANOS);
                if (rest < vorher) {
                    KernProtokoll.beleg("manual sack deposit", nr, ids.get(0) + " x" + (vorher - rest) + " (own click in the menu, window of the message too tight)");
                }
            }
            // What was recently taken out of the sack and has now disappeared from the inventory again has been put back, not a find
            if (rest > 0 && kern != null) {
                int vorRueckgabe = rest;
                rest = RUECKGABE.verrechnen(kern, ids.get(0), rest, nanos);
                if (rest < vorRueckgabe) {
                    KernProtokoll.beleg("sack-rueckgabe", nr, ids.get(0) + " x" + (vorRueckgabe - rest) + " (recently taken out of the sack, outflow from the inventory)");
                    ShokiMod.LOGGER.info("[Profit] {} x{} went back into the sack after it was taken out - not counted", ids.get(0), vorRueckgabe - rest);
                }
            }
            if (rest > 0 && kern != null) {
                // For checking, in case something does slip through: what the account of own outflows held for this item
                String konto = kern.eigeneAbgaengeText(ids.get(0));
                KernProtokoll.beleg("sack-rest", nr, ids.get(0) + " x" + rest + " Fenster " + (fenster / 1_000_000_000L) + " s, own outflows: "
                        + (konto.isEmpty() ? "none" : konto));
            }
            // Bait that comes back into the sack is not a find: it was not used up (the chance for that, Schiggy 09.11.: "4 Whale Baits as
            // refund in the tracker"). It offsets the used-up ones - instead of standing as profit. Only the bait on the hook can come back: any
            // other one is a find (Golden Bait through the Seal pet)
            if (rest > 0 && ids.get(0).endsWith(KOEDER_ENDUNG)) {
                if (!koederZaehlen()) {
                    rest = 0;
                } else if (KOEDER.inUse(ids.get(0), nanos)) {
                    koederZurueck(ids.get(0), rest);
                    rest = 0;
                }
            }
            if (rest > 0) {
                netto.merge(ids.get(0), rest, Integer::sum);
            }
        }
        // What this message names as taken out is the basis for a later return (not for this message itself)
        for (SackZeilen.Zeile zeile : m.entfernt()) {
            List<String> entnommenIds = ItemNames.idsFor(zeile.name());
            if (!entnommenIds.isEmpty()) {
                RUECKGABE.entnommen(entnommenIds.get(0), zeile.menge(), nanos);
            }
        }
        // Late-added drop lines of this window: has the item reached its destination? Otherwise it was gone (Personal Deletor) and is taken back
        if (!offeneZeilen.isEmpty()) {
            java.util.Set<String> gelisteteIds = new java.util.HashSet<>();
            for (SackZeilen.Zeile zeile : m.hinzu()) {
                gelisteteIds.addAll(ItemNames.idsFor(zeile.name()));
            }
            DropWiderruf.Urteil urteil = DropWiderruf.urteilen(offeneZeilen, nanos - fenster - FENSTER_SPIELRAUM_NANOS, nanos, gelisteteIds,
                    ItemChanges::zugangSeit, m.versteckt() > 0);
            offeneZeilen.removeAll(urteil.bestaetigt());
            offeneZeilen.removeAll(urteil.widerrufen());
            for (DropWiderruf.Offen w : urteil.widerrufen()) {
                widerrufen(w, nr);
            }
        }
        // What the server cuts off ("+36 other items.") is supplemented by the chat lines of this window - as far as no other path has already booked it
        List<ZeilenFunde.Anspruch> imFenster = anspruecheImFenster(nanos, fenster);
        int ungeklaert = 0;
        if (m.versteckt() > 0) {
            List<String> gelistet = new ArrayList<>();
            for (SackZeilen.Zeile zeile : m.hinzu()) {
                gelistet.add(zeile.name());
            }
            SackErgaenzung.Ergebnis erg = SackErgaenzung.ergaenzen(m.versteckt(), gelistet, imFenster, ItemNames::idsFor,
                    jungeFundeImFenster(nanos, fenster));
            for (Map.Entry<String, Integer> e : erg.dazu().entrySet()) {
                netto.merge(e.getKey(), e.getValue(), Integer::sum);
            }
            ungeklaert = erg.ungeklaert();
            ShokiMod.LOGGER.info("[Profit] sack message cut {} items off: {} filled in from chat lines {}, {} unresolved",
                    m.versteckt(), m.versteckt() - ungeklaert, erg.dazu(), ungeklaert);
        }
        if (!netto.isEmpty() || ungeklaert > 0) {
            // The sack message summarises the last seconds ("Last 30s"): whoever starts fishing or mining only gets the first
            // message up to thirty seconds later. The profit tracker's clock adds this time to the start of its series
            fensterMillis = m.fensterSekunden() * 1000L;
            try {
                if (!netto.isEmpty()) {
                    dispatch(netto, "sacks", nr);
                }
                if (ungeklaert > 0) {
                    Map<String, Integer> offen = new LinkedHashMap<>();
                    offen.put(UNGEKLAERT, ungeklaert);
                    dispatch(offen, SACK_REST, -1L);
                }
            } finally {
                fensterMillis = 0L;
            }
        }
        // The raw material the compactor used up is deducted - after the finds of this message: what came in during the same half minute and
        // was compacted right away is first counted and then deducted
        if (!rohwareAbzug.isEmpty() && !keinFundGebiet(GameState.Server.map)) {
            com.shokiteufel.shokimod.handler.ProfitTracker.deduct(rohwareAbzug);
        }
    }

    /** "Fine Amethyst Gemstone x1, Coal x40" - the entries of a sack message for the log */
    private static String sackListe(List<SackZeilen.Zeile> zeilen) {
        StringBuilder sb = new StringBuilder();
        for (SackZeilen.Zeile z : zeilen) {
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(z.name()).append(" x").append(z.menge());
        }
        return sb.toString();
    }

    /** This is how long a manual deposit applies to the sack message that follows it */
    private static final long EIGENE_EINLAGERUNG_NANOS = 60_000_000_000L;

    /**
     * Does the sack message here name a shard of the Hunting Box? That is the case if the fusion list knows the name as a shard, or if the name ends in
     * " Shard" and there is no price for the ID (Prismarine Shard and Earth Shard are items with a price and stay).
     */
    private static boolean huntingShard(String name, List<String> ids) {
        if (name == null || ids == null || ids.isEmpty()) {
            return false;
        }
        String n = name.trim();
        boolean mitEndung = n.endsWith(" Shard");
        String stamm = mitEndung ? n.substring(0, n.length() - " Shard".length()) : n;
        boolean hatPreis = false;
        for (String id : ids) {
            if (ItemValue.BAZAAR.get(id) != null || ItemValue.LOWEST_BIN.get(id) != null) {
                hatPreis = true;
                break;
            }
        }
        if (hatPreis) {
            return false;
        }
        // Without a loaded price list it is unknown whether "Prismarine Shard" is an item: then only the fusion list decides
        if (mitEndung && ItemValue.BAZAAR.ready()) {
            return true;
        }
        return com.shokiteufel.shokimod.util.ShardProfitData.ready() && com.shokiteufel.shokimod.util.ShardProfitData.isShard(stamm);
    }

    /** Does the tracker count bait (consumption as minus, returns against it)? Not by default */
    private static boolean koederZaehlen() {
        return com.shokiteufel.shokimod.data.ModConfig.INSTANCE.profit.countBait;
    }

    /** Bait that came back into the sack: first offset the consumption already booked, the rest reduces the next consumption */
    private static final java.util.Map<String, Integer> koederGutschrift = new java.util.HashMap<>();

    private static void koederZurueck(String id, int menge) {
        if (!com.shokiteufel.shokimod.handler.ProfitTracker.enabled()) {
            return;
        }
        int schuld = Math.max(0, -com.shokiteufel.shokimod.handler.ProfitTracker.countOf(id));
        int ausgeglichen = Math.min(menge, schuld);
        if (ausgeglichen > 0) {
            com.shokiteufel.shokimod.handler.ProfitTracker.adjust(id, ausgeglichen);
        }
        if (menge - ausgeglichen > 0) {
            koederGutschrift.merge(id, menge - ausgeglichen, Integer::sum);
        }
        ShokiMod.LOGGER.info("[Profit] {} x{} came back into the sack (bait not used): {} off the bait used, {} kept for the next use", id, menge,
                ausgeglichen, menge - ausgeglichen);
    }

    /** Did the core see a gain of one of the items (any cause) shortly before or after the line? Then it does arrive at the player */
    private static boolean zugangSeit(DropWiderruf.Offen o) {
        long von = o.nanos() - 10_000_000_000L;
        for (JungerFund f : zugangGesehen) {
            if (f.nanos >= von && o.ids().contains(f.id)) {
                return true;
            }
        }
        return false;
    }

    /** A late-added drop line whose item arrived nowhere: remove it from the tracker */
    private static void widerrufen(DropWiderruf.Offen w, long nr) {
        vorgebucht.removeIf(g -> g.nanos == w.nanos() && w.ids().contains(g.id));
        if (com.shokiteufel.shokimod.handler.ProfitTracker.enabled()) {
            com.shokiteufel.shokimod.handler.ProfitTracker.adjust(w.gebuchtAls(), -w.menge());
        }
        KernProtokoll.beleg("drop line revoked", nr, w.gebuchtAls() + " x" + w.menge() + ": never in the inventory, in no sack");
        ShokiMod.LOGGER.info("[Profit] {} x{} was in a drop line but never reached the inventory or a sack (a deletor, or lost) - taken back",
                w.gebuchtAls(), w.menge());
    }

    /** Reserve a chat line that names an item with an amount for the next sack message */
    private static void merkeAnspruch(String clean, long nanos) {
        ansprueche.removeIf(a -> nanos - a.nanos > ANSPRUCH_NANOS);
        for (ZeilenFunde.Anspruch a : ZeilenFunde.lesen(clean, name -> !ItemNames.idsFor(name).isEmpty())) {
            ansprueche.add(new Zeitanspruch(a, nanos));
        }
    }

    /** The reserved lines that fall into the window of a sack message; they are thereby used up (older ones expire) */
    private static List<ZeilenFunde.Anspruch> anspruecheImFenster(long nanos, long fensterNanos) {
        List<ZeilenFunde.Anspruch> out = new ArrayList<>();
        long von = nanos - fensterNanos - FENSTER_SPIELRAUM_NANOS;
        java.util.Iterator<Zeitanspruch> it = ansprueche.iterator();
        while (it.hasNext()) {
            Zeitanspruch a = it.next();
            if (a.nanos >= von && a.nanos <= nanos) {
                out.add(a.anspruch);
                it.remove();
            } else if (a.nanos < von) {
                it.remove();
            }
        }
        return out;
    }

    /** What other paths have booked in the window of a sack message, per ID */
    private static Map<String, Integer> jungeFundeImFenster(long nanos, long fensterNanos) {
        Map<String, Integer> out = new LinkedHashMap<>();
        long von = nanos - fensterNanos - FENSTER_SPIELRAUM_NANOS;
        jungeFunde.removeIf(f -> f.nanos < nanos - ANSPRUCH_NANOS);
        for (JungerFund f : jungeFunde) {
            if (f.nanos >= von && f.nanos <= nanos) {
                out.merge(f.id, f.menge, Integer::sum);
            }
        }
        return out;
    }

    private static void merkeJungenFund(Map<String, Integer> gains, String source) {
        // Not the sack messages themselves: every message has its own window, its entries do not belong in that of the next one
        if ("sacks".equals(source) || SACK_REST.equals(source)) {
            return;
        }
        long jetzt = System.nanoTime();
        jungeFunde.removeIf(f -> jetzt - f.nanos > ANSPRUCH_NANOS);
        for (Map.Entry<String, Integer> e : gains.entrySet()) {
            jungeFunde.add(new JungerFund(e.getKey(), e.getValue(), jetzt));
        }
    }

    /** The span in milliseconds that the sack message whose finds are currently being distributed reaches back - otherwise 0. Only set during distribution */
    private static long fensterMillis;

    public static long fensterMillis() {
        return fensterMillis;
    }

    /**
     * The used-up bait from "Removed items". What disappears from a sack is mostly not a loss: it moves into the inventory, is
     * built into something or sold, and there is a separate step that explains it. Not so with bait: while fishing it is consumed directly from the
     * sack, and the sack message is the only sign of it. It was counted when it came in, it is deducted here,
     * minus what the core has explained as a gain into the inventory (click in the sack, command).
     */
    private static void koeder(List<SackZeilen.Zeile> entfernt, long fensterNanos, long nanos, long nr) {
        if (entfernt.isEmpty() || !com.shokiteufel.shokimod.handler.ProfitTracker.enabled() || !koederZaehlen()) {
            return;
        }
        for (SackZeilen.Zeile zeile : entfernt) {
            List<String> ids = ItemNames.idsFor(zeile.name());
            if (ids.isEmpty() || !ids.get(0).endsWith(KOEDER_ENDUNG)) {
                continue;
            }
            String id = ids.get(0);
            int verbraucht = kern != null ? kern.zugangAbziehen(id, zeile.menge(), zugangsFenster(fensterNanos)) : zeile.menge();
            int geholt = zeile.menge() - verbraucht;
            verbraucht = KOEDER.withoutSold(id, verbraucht, nanos);
            if (geholt > 0) {
                ShokiMod.LOGGER.info("[Profit] {} left the sack, {} of it came into the inventory - not consumed", id, geholt);
            }
            // A returned bait that has not yet offset a used-up one reduces the next consumption
            Integer gutschrift = koederGutschrift.get(id);
            if (gutschrift != null && gutschrift > 0 && verbraucht > 0) {
                KOEDER.used(id, nanos);
                int abzug = Math.min(gutschrift, verbraucht);
                verbraucht -= abzug;
                koederGutschrift.put(id, gutschrift - abzug);
            }
            if (verbraucht > 0) {
                KOEDER.used(id, nanos);
                com.shokiteufel.shokimod.handler.ProfitTracker.adjust(id, -verbraucht);
                KernProtokoll.beleg("bait used", nr, id + " -" + verbraucht + (geholt > 0 ? " (fetched " + geholt + ")" : ""));
                ShokiMod.LOGGER.info("[Profit] bait used from the sack: {} -{}", id, verbraucht);
            }
        }
    }

    /** The window against which a sack message nets the gains into the inventory: the stated one plus leeway */
    static long zugangsFenster(long fensterNanos) {
        return fensterNanos + ZUGANG_SPIELRAUM_NANOS;
    }

    /** Every breakdown once, without colour codes. */
    private static void sammleMauszeiger(Component component, LinkedHashSet<String> out) {
        HoverEvent hover = component.getStyle().getHoverEvent();
        if (hover instanceof HoverEvent.ShowText showText) {
            String block = showText.value().getString();
            if (!block.isBlank()) {
                out.add(COLOUR_CODE.matcher(block).replaceAll(""));
            }
        }
        for (Component sibling : component.getSiblings()) {
            sammleMauszeiger(sibling, out);
        }
    }

    /**
     * A caught shard always counts: the line is the only message about the catch (the shard goes into the box, not into the inventory).
     */
    private static void shards(Component message, String clean, long nr) {
        for (String prefix : FOREIGN_PREFIXES) {
            if (clean.startsWith(prefix)) {
                return;
            }
        }
        Drop drop = RareLootParser.parse(clean);
        if (drop == null) {
            return;
        }
        String shard = null;
        for (String candidate : drop.itemIdCandidates()) {
            if (candidate != null && candidate.startsWith(SHARD_PREFIX)) {
                // "Wither Spectre" is called SHARD_WITHER_SPECTER in the Bazaar
                shard = ItemValue.canonicalShard(candidate);
                break;
            }
        }
        if (shard == null) {
            return;
        }
        // The rarity is in the colour of the name: for shards the only opportunity to learn it at all
        if (!colours.containsKey(shard)) {
            String name = drop.displayName();
            if (name.endsWith(" Shard")) {
                name = name.substring(0, name.length() - " Shard".length());
            }
            int colour = SkyBlockItems.colourInLine(ScoreboardUtils.toLegacyString(message), name);
            if (colour != 0) {
                colours.put(shard, colour);
            }
        }
        Map<String, Integer> fund = new LinkedHashMap<>();
        fund.put(shard, Math.max(1, drop.amount()));
        dispatch(fund, "shard catch", nr);
    }

    /** Which Safari special items have already appeared in the log - one line per ID, not per find */
    private static final java.util.Set<String> safariGemeldet = new java.util.HashSet<>();

    /** Whether this item is a Safari special item (see {@link SafariSpecials}) and therefore does not go into the tracker */
    private static boolean safariSpezial(String id) {
        // The cut-off amount of a sack message deliberately has no price and is shown in the box without a value
        if (id == null || UNGEKLAERT.equals(id)) {
            return false;
        }
        boolean hatPreis = com.shokiteufel.shokimod.handler.ProfitTracker.unitPrice(id) > 0;
        if (hatPreis) {
            return false;
        }
        boolean preiseGeladen = ItemValue.BAZAAR.ready() && ItemValue.LOWEST_BIN.ready();
        boolean spezial = SafariSpecials.keinFund(id, com.shokiteufel.shokimod.handler.ProfitTracker.nameOf(id), GameState.Server.isSafari(),
                false, preiseGeladen);
        if (spezial && safariGemeldet.add(id)) {
            ShokiMod.LOGGER.info("[Profit] Safari special item {} has no price - not a find, not counted", id);
        }
        return spezial;
    }

    // ------------------------------------------------------------------ Output

    /**
     * Passes finds to the listeners.
     *
     * @param nr packet number of the trigger, or -1 (essence from tab list and action bar: no packet reference)
     */
    private static void dispatch(Map<String, Integer> gains, String source, long nr) {
        // Nothing drops in the Dark Auction, things are bought: what comes into the inventory there (the auctioned item, a stash gain) is not a find.
        // That applies to all listeners - tracker, alert and sharing -, which is why it is here and not in the tracker
        if (keinFundGebiet(GameState.Server.map)) {
            ShokiMod.LOGGER.info("[Profit] {} via {} in the {} - bought or picked up there, not a find, not counted", gains, source, GameState.Server.map);
            return;
        }
        // Bait only appears in the tracker if "Count bait as cost" is on (Schiggy 09.11.: "that sort of thing shouldn't be in the tracker"): neither return nor
        // craft nor find. The map belongs to the caller, and some are not modifiable: copy first
        if (!koederZaehlen() && gains.keySet().stream().anyMatch(id -> id.endsWith(KOEDER_ENDUNG))) {
            gains = new LinkedHashMap<>(gains);
            gains.keySet().removeIf(id -> id.endsWith(KOEDER_ENDUNG));
            if (gains.isEmpty()) {
                return;
            }
        }
        // A key from the Forge is not a find: built, collected and packed into the sacks, all of that looked like loot. It only costs when
        // it is used up on a corpse (CorpseKeyCost, in the minus), and is only added as profit when the corpse itself has it in its loot
        if (gains.keySet().stream().anyMatch(id -> schluesselKeinFund(id, source))) {
            // The map belongs to the caller, and some are not modifiable: copy first
            gains = new LinkedHashMap<>(gains);
            gains.keySet().removeIf(id -> schluesselKeinFund(id, source));
            ShokiMod.LOGGER.info("[Profit] Umber/Tungsten/Skeleton key via {} - not a find, not counted (only a corpse's own loot counts it)", source);
            if (gains.isEmpty()) {
                return;
            }
        }
        // Special items of the Safari (Critter Capsule, Gems, Shining Coin ...) have no price and appeared as lines with "?" in the tracker (user 11.11.):
        // not a find. If an item does have a price (including one entered yourself), it stays
        if (gains.keySet().stream().anyMatch(ItemChanges::safariSpezial)) {
            // The map belongs to the caller, and some are not modifiable: copy first
            gains = new LinkedHashMap<>(gains);
            gains.keySet().removeIf(ItemChanges::safariSpezial);
            if (gains.isEmpty()) {
                return;
            }
        }
        // What a drop line has already booked is not counted again; what a waiting line confirms counts with its exact ID
        if (nr >= 0 && !DROP_ZEILE.equals(source)) {
            Map<String, Integer> zaehlt = new LinkedHashMap<>();
            // The clock gives the find the time window of the FundBuch (Slayer: up to 900 packets per second, the packet window alone is already
            // closed there after 0.1 s). A sack find does not get it: it comes from a summary message ("Last 21s") and should not confirm an independent, later
            // drop line of the same item (Enchanted String from the compactor against a real RARE DROP of it)
            long fundNanos = ("sacks".equals(source) || SACK_REST.equals(source)) ? 0L : System.nanoTime();
            for (Map.Entry<String, Integer> e : gains.entrySet()) {
                int n = BUCH.fund(e.getKey(), e.getValue(), nr, fundNanos);
                if (n < e.getValue()) {
                    KernProtokoll.beleg("find after late entry", nr, e.getKey() + " x" + e.getValue() + ", of which already booked "
                            + (e.getValue() - n) + ", Fenster jetzt " + BUCH.fenster());
                }
                if (n > 0) {
                    zaehlt.put(e.getKey(), n);
                }
            }
            if (zaehlt.isEmpty()) {
                return;
            }
            gains = zaehlt;
        }
        lastSource = source;
        merkeJungenFund(gains, source);
        KernProtokoll.fund(gains, source);
        if (debug()) {
            ShokiMod.LOGGER.info("[Profit] +{} via {}", gains, source);
        }
        for (int i = 0; i < listeners.size(); i++) {
            listeners.get(i).accept(gains);
        }
    }
}
