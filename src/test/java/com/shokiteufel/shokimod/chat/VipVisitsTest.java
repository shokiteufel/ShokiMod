package com.shokiteufel.shokimod.chat;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Chat > Tab Complete > VIP Visits: the names behind {@code /visit}, from the bundled list and the network. */
class VipVisitsTest {

    @Test
    void theBundledNamesAreSkyHannisSix() {
        assertEquals(List.of("prtlhub", "PortalHub", "cake_hub", "Hubportal", "MelonKingDe", "Minikloon"), VipVisits.BUNDLED);
    }

    @Test
    void theDownloadYieldsTheNames() {
        Map<String, Boolean> names = VipVisits.parse(JsonParser.parseString("{\"vipVisits\":[\"prtlhub\",\"NewOne\",\"  Spaced  \",\"\",null,5]}").getAsJsonObject());
        assertEquals(Set.of("prtlhub", "NewOne", "Spaced", "5"), names.keySet());
    }

    @Test
    void anUnexpectedAnswerYieldsNothing() {
        assertTrue(VipVisits.parse(JsonParser.parseString("{}").getAsJsonObject()).isEmpty());
        assertTrue(VipVisits.parse(JsonParser.parseString("{\"vipVisits\":\"x\"}").getAsJsonObject()).isEmpty());
    }

    @Test
    void theLiveListHasTheBundledNamesEvenWhenTheDownloadSideCannotRun() {
        // No Fabric runs in the test: the cache cannot be read. The bundled names apply anyway, right on the first call, in their order
        List<String> names = VipVisits.names();
        assertTrue(names.size() >= VipVisits.BUNDLED.size(), names.toString());
        assertEquals(VipVisits.BUNDLED, names.subList(0, VipVisits.BUNDLED.size()));
        assertEquals(names.size(), Set.copyOf(names).size(), "no duplicates");
    }
}
