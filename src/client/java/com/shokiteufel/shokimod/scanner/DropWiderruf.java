package com.shokiteufel.shokimod.scanner;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * A drop line that the inventory did not confirm and that was therefore counted from chat ({@code FundBuch.Rettung}) gets a
 * second check: did the goods reach their destination? A "RARE DROP!" names what dropped, not what arrived at the player. The Personal
 * Deletor destroys listed goods at the moment of pickup (Schiggy, 09.11.: "Rampart Helmet" and "Rampart Leggings" were in chat and
 * in the tracker, but were never in the inventory).
 *
 * <p>The goods arrive either in the inventory (then the core saw an addition of these goods) or directly in a sack (then the next
 * sack message names them, from Vinyl to Enchanted Cactus). The first sack message that covers the line's window decides:
 * <ul>
 *   <li>The list names the goods, or the core saw an addition: confirmed.</li>
 *   <li>The message has a truncated remainder ("+N other items"): undecided, the line stays counted (when in doubt, in favor of the find).</li>
 *   <li>Otherwise: revoked - the goods did not arrive anywhere.</li>
 * </ul>
 * Without a sack message (the player has switched them off) nothing is ever revoked: then there is no verdict.
 */
public final class DropWiderruf {
    /**
     * This long an added line may wait for goods that never go into a sack (armor, weapon, pet): they arrive in the inventory
     * or not at all, no verdict from a sack message is needed (Schiggy, 09.11. 18:15: the Rampart pieces stayed in the tracker until the next
     * sack message, although the Deletor had already destroyed them).
     */
    public static final long GERAET_FRIST_NANOS = 6_000_000_000L;
    /**
     * This long a line for goods that can also go into a sack waits for its sack message (it comes up to thirty seconds
     * later). After that: whoever sees sack messages and none named the goods never received them.
     */
    public static final long SACK_FRIST_NANOS = 60_000_000_000L;

    /** IDs that are never in a sack: armor pieces, weapons and tools, pets ("BABY_YETI;0") */
    private static final java.util.regex.Pattern NIE_IM_SACK = java.util.regex.Pattern.compile(
            ".*_(HELMET|CHESTPLATE|LEGGINGS|BOOTS)|.*_(SWORD|BOW|ROD|PICKAXE|DRILL|AXE|SCYTHE|DAGGER|STAFF|WAND)|.*;\\d");

    private DropWiderruf() {
    }

    /** Are all IDs the name can have things that never go into a sack? */
    public static boolean nieImSack(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return false;
        }
        for (String id : ids) {
            if (!NIE_IM_SACK.matcher(id).matches()) {
                return false;
            }
        }
        return true;
    }

    /**
     * The verdict after the deadline has passed without a sack message having covered the line. Goods that never go into a sack wait
     * {@link #GERAET_FRIST_NANOS}, all others {@link #SACK_FRIST_NANOS} - and only if the player sees sack messages (otherwise there is never
     * a verdict). If the core saw an addition of the goods, they arrived; otherwise they were gone.
     */
    public static Urteil veraltet(List<Offen> offene, long jetzt, boolean sackMeldungGesehen, Predicate<Offen> geraet,
                                  Predicate<Offen> zugangGesehen) {
        List<Offen> bestaetigt = new ArrayList<>();
        List<Offen> widerrufen = new ArrayList<>();
        for (Offen o : offene) {
            long alter = jetzt - o.nanos();
            boolean frist = geraet.test(o) ? alter >= GERAET_FRIST_NANOS : (sackMeldungGesehen && alter >= SACK_FRIST_NANOS);
            if (!frist) {
                continue;
            }
            if (zugangGesehen.test(o)) {
                bestaetigt.add(o);
            } else {
                widerrufen.add(o);
            }
        }
        return new Urteil(bestaetigt, widerrufen);
    }

    /**
     * @param gebuchtAls the ID under which the line was counted
     * @param ids        all IDs the name can have (the sack message knows the goods under one of them)
     * @param nanos      when the line was added
     */
    public record Offen(String gebuchtAls, List<String> ids, int menge, long nanos) {
    }

    /** The verdict: confirmed and revoked ones are removed from the book, the rest waits for a later message */
    public record Urteil(List<Offen> bestaetigt, List<Offen> widerrufen) {
    }

    /**
     * @param offene        the added lines whose verdict is still pending
     * @param von           start of the sack message's window (with leeway), in nanoseconds
     * @param bis           end (the message itself)
     * @param gelisteteIds  the IDs of all goods that the message's list names
     * @param zugangGesehen whether the core saw an addition of the same goods for this line (any cause, any window)
     * @param abgeschnitten whether the message has a truncated remainder
     */
    public static Urteil urteilen(List<Offen> offene, long von, long bis, Set<String> gelisteteIds, Predicate<Offen> zugangGesehen,
                                  boolean abgeschnitten) {
        List<Offen> bestaetigt = new ArrayList<>();
        List<Offen> widerrufen = new ArrayList<>();
        for (Offen o : offene) {
            // Later than the message: a later window decides. Earlier than its window: no verdict possible anymore, it stays counted
            if (o.nanos() > bis) {
                continue;
            }
            if (o.nanos() < von) {
                bestaetigt.add(o);
                continue;
            }
            boolean genannt = false;
            for (String id : o.ids()) {
                if (gelisteteIds.contains(id)) {
                    genannt = true;
                    break;
                }
            }
            // Goods that never go into a sack are not hidden in the truncated remainder either: only their addition in the inventory counts
            boolean imSackMoeglich = !nieImSack(o.ids());
            if (zugangGesehen.test(o) || (imSackMoeglich && (genannt || abgeschnitten))) {
                bestaetigt.add(o);
            } else {
                widerrufen.add(o);
            }
        }
        return new Urteil(bestaetigt, widerrufen);
    }
}
