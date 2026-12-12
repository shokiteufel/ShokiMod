package com.shokiteufel.shokimod.verkehr;

import java.util.Arrays;
import java.util.UUID;

/** Result of classifying a packet: relation, basis and the subjects found. */
public record Einordnung(Beziehung beziehung, Basis basis, int[] ids, UUID[] uuids) {
    @Override
    public String toString() {
        return beziehung + "/" + basis + Arrays.toString(ids) + Arrays.toString(uuids);
    }
}
