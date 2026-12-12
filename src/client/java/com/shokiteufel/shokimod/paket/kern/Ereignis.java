package com.shokiteufel.shokimod.paket.kern;

import java.util.List;
import java.util.Map;

/**
 * The neutral events from which the {@link Kern} builds its state. The adapter ({@code KernAnschluss}) translates Minecraft packets
 * into these; recordings and tests feed the core with the same events. Each event carries the running packet number of the bus.
 */
public sealed interface Ereignis {

    long nr();

    /** Short form of a stack in the prediction of one's own click: only vanilla item and amount. */
    record Kurz(String vanilla, int menge) {
        public static final Kurz LEER = new Kurz(null, 0);

        public boolean leer() {
            return vanilla == null || menge <= 0;
        }
    }

    /** A new menu has opened (the server opened it). */
    record MenueAuf(long nr, int container, String titel) implements Ereignis {
    }

    /** The menu is closed (server or own key). */
    record MenueZu(long nr, int container) implements Ereignis {
    }

    /** A single slot was set (container 0 = player inventory, otherwise the open menu). */
    record Platz(long nr, int container, int platz, Stapel stapel) implements Ereignis {
    }

    /** The complete contents of a container. */
    record Inhalt(long nr, int container, List<Stapel> stapel) implements Ereignis {
    }

    /**
     * An own click.
     *
     * @param art       {@code PICKUP}, {@code QUICK_MOVE}, {@code THROW} ... (name of the input type)
     * @param geaendert the slots the client itself predicted, with their new contents
     * @param cursor    the predicted cursor after the click
     */
    record Klick(long nr, int container, int platz, String art, Map<Integer, Kurz> geaendert, Kurz cursor) implements Ereignis {
    }

    /** An own command ({@code /gfs}, {@code /pickupstash} ...): can fetch items from the server, like a click. */
    record Befehl(long nr) implements Ereignis {
    }

    /** A mob has died (not a player, armor stand or item). */
    record MobTod(long nr, int entity) implements Ereignis {
    }

    /** An item entity has appeared. */
    record ItemEntity(long nr, int entity) implements Ereignis {
    }

    /** Your own player has picked up an item entity. */
    record Aufsammeln(long nr, int itemEntity) implements Ereignis {
    }

    /** A chat line (plain text, without the action bar). */
    record Chat(long nr, String klartext) implements Ereignis {
    }

    /** New world: the state starts from scratch (login, world change). */
    record Welt(long nr) implements Ereignis {
    }
}
