package com.shokiteufel.shokimod.scanner;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * What the sack message does not list. Hypixel lists at most about fifteen entries on its hover, the rest it only names as a
 * number ("+36 other items."). Measured on Schiggy's recording of 09.11. (13:15 to 14:46): 26 of 108 messages were truncated, in
 * total 1.9 percent of the goods, in the fishing phase up to 28 percent of a message.
 *
 * <p>The lines in chat ({@link ZeilenFunde}) often name exactly these goods - with the pest traps every single kill. Here the claims
 * of the lines are set against the truncated amount. Nothing is booked twice, because
 * <ul>
 *   <li>a claim on an item that the breakdown names never counts (the breakdown is exact);</li>
 *   <li>from every claim is deducted what another path has already booked in the same window (inventory, drop line, corpse loot);</li>
 *   <li>altogether at most the truncated amount is added;</li>
 *   <li>a name that is not in the item list books nothing.</li>
 * </ul>
 * What then remains of the truncated amount is truly unknown and is reported as such instead of disappearing.
 */
public final class SackErgaenzung {
    private SackErgaenzung() {
    }

    /**
     * @param dazu      ID -> amount that is booked in addition to the listed entries
     * @param ungeklaert this many units of the truncated amount are not backed by any line
     */
    public record Ergebnis(Map<String, Integer> dazu, int ungeklaert) {
    }

    /**
     * @param versteckt     the amount of the "other items" of the message
     * @param gelistet      the names that the breakdown names
     * @param ansprueche    the claims of the chat lines in the message's window (oldest first)
     * @param ids           name -> IDs of the item list, empty if unknown
     * @param schonGebucht  ID -> amount that other paths have already booked in the same window; is consumed in the process
     */
    public static Ergebnis ergaenzen(int versteckt, Collection<String> gelistet, List<ZeilenFunde.Anspruch> ansprueche,
                                     Function<String, List<String>> ids, Map<String, Integer> schonGebucht) {
        Map<String, Integer> dazu = new LinkedHashMap<>();
        if (versteckt <= 0) {
            return new Ergebnis(dazu, 0);
        }
        Set<String> gelisteteIds = new LinkedHashSet<>();
        for (String name : gelistet) {
            gelisteteIds.addAll(ids.apply(name));
        }
        int rest = versteckt;
        for (ZeilenFunde.Anspruch a : ansprueche) {
            if (rest <= 0) {
                break;
            }
            List<String> kennungen = ids.apply(a.name());
            if (kennungen.isEmpty() || sichtbar(kennungen, gelisteteIds)) {
                continue;
            }
            int offen = a.menge();
            // What another path has already booked is this very claim: deduct that first
            for (String id : kennungen) {
                Integer schon = schonGebucht.get(id);
                if (schon != null && schon > 0 && offen > 0) {
                    int genommen = Math.min(schon, offen);
                    schonGebucht.put(id, schon - genommen);
                    offen -= genommen;
                }
            }
            int mehr = Math.min(offen, rest);
            if (mehr > 0) {
                dazu.merge(kennungen.get(0), mehr, Integer::sum);
                rest -= mehr;
            }
        }
        return new Ergebnis(dazu, rest);
    }

    private static boolean sichtbar(List<String> kennungen, Set<String> gelisteteIds) {
        for (String id : kennungen) {
            if (gelisteteIds.contains(id)) {
                return true;
            }
        }
        return false;
    }
}
