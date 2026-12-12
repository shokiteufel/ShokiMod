package com.shokiteufel.shokimod.verkehr;

import java.util.UUID;

/**
 * What the classification knows about the own player. Learned during the connection:
 * the own entity ID from the login packet, the own UUID from the player list (via the name).
 * The values are written on the network thread and read elsewhere, hence volatile.
 */
public final class Kontext {
    private volatile int eigeneId = -1;
    private volatile UUID eigeneUuid;
    private volatile String eigenerName;
    private volatile UUID kontoUuid;

    public int eigeneId() {
        return eigeneId;
    }

    public void setEigeneId(int id) {
        this.eigeneId = id;
    }

    /** Own UUID as the server lists it in the player list (on offline servers different from the account). */
    public UUID eigeneUuid() {
        return eigeneUuid;
    }

    public void setEigeneUuid(UUID uuid) {
        this.eigeneUuid = uuid;
    }

    public String eigenerName() {
        return eigenerName;
    }

    /** UUID of the logged-in account, fallback value as long as the player list has not named the own UUID. */
    public UUID kontoUuid() {
        return kontoUuid;
    }

    public void setKonto(String name, UUID uuid) {
        this.eigenerName = name;
        this.kontoUuid = uuid;
    }

    /** The UUID by which own entries are recognised: first the one from the player list, otherwise that of the account. */
    public UUID wirksameUuid() {
        UUID aus = eigeneUuid;
        return aus != null ? aus : kontoUuid;
    }

    public void zuruecksetzen() {
        eigeneId = -1;
        eigeneUuid = null;
    }
}
