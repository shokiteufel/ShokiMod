package com.shokiteufel.shokimod.data;

import java.util.List;

/**
 * When an area is in a selection - the rule behind "Areas" in the HUD editor (per box) and behind "Map"
 * in the Effects window (per effect). One rule for both, so that they do not drift apart.
 */
public final class AreaFilter {

    private AreaFilter() {
    }

    /**
     * Does the selection say yes to this area?
     *
     * @return {@code null} if nothing is selected (empty or missing list) - then the default applies;
     *         otherwise whether the area is in the list. Upper and lower case do not matter. If the
     *         area is still unknown, "no" applies when there is a selection
     */
    public static Boolean allows(List<String> chosen, String area) {
        if (chosen == null || chosen.isEmpty()) return null;
        if (area == null || area.isBlank()) return false;
        for (String entry : chosen) {
            if (entry != null && entry.equalsIgnoreCase(area)) return true;
        }
        return false;
    }
}
