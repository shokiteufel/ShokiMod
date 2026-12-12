package com.shokiteufel.shokimod.paket.kern;

import java.util.Objects;

/**
 * Goods at a slot, as the core knows them (no Minecraft types).
 *
 * @param id      SkyBlock id ({@code custom_data.id}); {@code null} for control elements and everything that never counts
 * @param vanilla vanilla item ({@code minecraft:rotten_flesh}); {@code null} means empty
 * @param name    display name without color codes, {@code null} if unknown
 * @param menge   number of items
 * @param uuid    {@code custom_data.uuid} of non-stackable items, otherwise {@code null}
 * @param unklar  The identity (id, uuid, name) is unknown because the stack only comes from the prediction of an own click
 *                (vanilla item and amount, nothing else). The next full stack at the slot replaces it without a gain.
 */
public record Stapel(String id, String vanilla, String name, int menge, String uuid, boolean unklar) {

    public static final Stapel LEER = new Stapel(null, null, null, 0, null, false);

    public Stapel(String id, String vanilla, String name, int menge, String uuid) {
        this(id, vanilla, name, menge, uuid, false);
    }

    /** No item at the slot. */
    public boolean leer() {
        return menge <= 0 || vanilla == null;
    }

    /** Goods that the profit tracker knows (SkyBlock id present). */
    public boolean zaehlt() {
        return !leer() && id != null;
    }

    /** The same goods (id, vanilla item, uuid), the amount does not matter. */
    public boolean gleicheWare(Stapel o) {
        return Objects.equals(vanilla, o.vanilla) && Objects.equals(id, o.id) && Objects.equals(uuid, o.uuid);
    }

    public Stapel mitMenge(int neueMenge) {
        return neueMenge <= 0 ? LEER : new Stapel(id, vanilla, name, neueMenge, uuid, unklar);
    }

    /** The same stack, but as a control element (never counts). */
    public Stapel ohneKennung() {
        return leer() ? LEER : new Stapel(null, vanilla, name, menge, null, false);
    }
}
