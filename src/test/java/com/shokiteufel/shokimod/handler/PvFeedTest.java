package com.shokiteufel.shokimod.handler;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The profile a viewer hands over, in the shape of Hypixel's API; the account and the numbers are made up */
class PvFeedTest {

    private static final UUID SELF = UUID.fromString("11111111-2222-3333-4444-555555555555");

    private static JsonObject profile() {
        return JsonParser.parseString("""
                {"profile_id": "aaaaaaaabbbbccccddddeeeeeeeeeeee", "selected": true, "members": {
                  "99999999888877776666555555555555": {"inventory": {"sacks_counts": {"BONE": 7}}},
                  "11111111222233334444555555555555": {
                    "inventory": {"sacks_counts": {"ROTTEN_FLESH": 1234, "BONE": 0, "ROUGH_RUBY_GEM": 12800}},
                    "attributes": {"stacks": {"NATURE_ELEMENTAL": 12, "veil": 0, "lunar_moth": 3}},
                    "skill_tree": {"nodes": {
                      "mining": {"mining_speed": 50, "toggle_mining_speed": true, "mining_fortune": 20, "toggle_mining_fortune": false, "pickaxe_toss": 1},
                      "foraging": {"sweep": 9}}},
                    "player_data": {"perks": {"drake_piper": 1, "catacombs_looting": 5}}
                  }}}
                """).getAsJsonObject();
    }

    @Test
    void onlyTheOwnMemberIsRead() {
        JsonObject member = PvFeed.memberOf(profile(), SELF);
        assertEquals(Map.of("ROTTEN_FLESH", 1234L, "ROUGH_RUBY_GEM", 12800L), PvFeed.sacks(member));
        assertNull(PvFeed.memberOf(profile(), UUID.fromString("00000000-0000-0000-0000-000000000000")));
    }

    @Test
    void theSacksComeWithTheProfileId() {
        PvSacks.Scan scan = PvFeed.scan(profile(), SELF);
        assertEquals("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee", scan.profileKey());
        assertTrue(scan.own());
        assertEquals(1234L, scan.counts().get("ROTTEN_FLESH"));
        assertNull(PvFeed.scan(profile(), UUID.fromString("00000000-0000-0000-0000-000000000000")));
    }

    @Test
    void aMemberWithoutSharedInventoryHasNoSacks() {
        assertTrue(PvFeed.sacks(new JsonObject()).isEmpty());
        assertNull(PvFeed.attributes(new JsonObject()));
        assertNull(PvFeed.tree(new JsonObject(), "mining"));
        assertTrue(PvFeed.perks(new JsonObject()).isEmpty());
    }

    @Test
    void attributesInLowerCaseWithoutTheEmptyOnes() {
        assertEquals(Map.of("nature_elemental", 12, "lunar_moth", 3), PvFeed.attributes(PvFeed.memberOf(profile(), SELF)));
    }

    @Test
    void aPerkSwitchedOffHasLevelZero() {
        JsonObject member = PvFeed.memberOf(profile(), SELF);
        assertEquals(Map.of("mining_speed", 50, "mining_fortune", 0, "pickaxe_toss", 1), PvFeed.tree(member, "mining"));
        assertEquals(Map.of("sweep", 9), PvFeed.tree(member, "foraging"));
    }

    @Test
    void essencePerks() {
        assertEquals(Map.of("drake_piper", 1, "catacombs_looting", 5), PvFeed.perks(PvFeed.memberOf(profile(), SELF)));
    }

    private static CompoundTag item(String name) {
        CompoundTag display = new CompoundTag();
        display.putString("Name", name);
        CompoundTag tag = new CompoundTag();
        tag.put("display", display);
        CompoundTag item = new CompoundTag();
        item.put("tag", tag);
        return item;
    }

    @Test
    void theNamesOfAnInventoryWithoutColoursAndEmptySlots() {
        ListTag items = new ListTag();
        items.add(item("§6Hegemony Artifact"));
        items.add(new CompoundTag());
        items.add(item("§5Bait Ring"));
        CompoundTag inventory = new CompoundTag();
        inventory.put("i", items);
        assertEquals(List.of("Hegemony Artifact", "Bait Ring"), PvFeed.namesIn(inventory));
    }
}
