package com.shokiteufel.shokimod.fishingprofit;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SourcesTest {

    private static Sources.Source source(String name) {
        return Sources.all().stream().filter(s -> s.name.equals(name)).findFirst().orElseThrow();
    }

    @Test
    void everySourceHasAnIdOfItsOwnAndAnEffect() {
        Set<String> ids = new HashSet<>();
        for (Sources.Source source : Sources.all()) {
            assertTrue(ids.add(source.id), source.id);
            assertTrue(source.effects.length > 0, source.id);
        }
    }

    @Test
    void everyAttributeIsOneTheMenusAreReadFor() {
        Set<String> known = new HashSet<>();
        for (String[] pair : Profile.SHARDS) known.add(pair[0]);
        for (Sources.Source source : Sources.all()) assertTrue(source.attribute.isEmpty() || known.contains(source.attribute), source.attribute);
    }

    @Test
    void onlyOneBaitAtATime() {
        Sources.Build build = new Sources.Build();
        Sources sources = new Sources(build, new Profile());
        sources.set(source("Fish Bait"), 1);
        sources.set(source("Whale Bait"), 1);
        assertEquals(0, sources.level(source("Fish Bait")));
        assertEquals(1, sources.level(source("Whale Bait")));
    }

    @Test
    void fishingSpeedStopsAtTheLimitOfThePlace() {
        Sources.Build build = new Sources.Build();
        build.place = "Hub";
        build.gear.put("rod", "Rod of the Sea");
        Sources sources = new Sources(build, new Profile());
        sources.set(source("Glowing Mush Mixin"), 1);
        for (Sources.Source source : Sources.all()) {
            if (source.one.isEmpty()) sources.set(source, source.max);
        }
        Sources.Total total = sources.sum(null);
        assertTrue(total.raw[Stat.FS] > 100);
        assertEquals(100, total.value[Stat.FS]);
    }

    @Test
    void echoesMakeTrackersStronger() {
        Sources.Build build = new Sources.Build();
        Sources sources = new Sources(build, new Profile());
        Sources.Source dodo = source("Tracking");
        assertEquals(6.5, sources.value(dodo, dodo.effects[0], 10, null), 1e-9);
        sources.set(source("Echo of Echoes"), 0);
        assertEquals(6, sources.value(dodo, dodo.effects[0], 10, null), 1e-9);
        sources.set(source("Echo of Tracking"), 0);
        assertEquals(5, sources.value(dodo, dodo.effects[0], 10, null), 1e-9);
    }

    @Test
    void whatTheGameShowsIsTakenOver() {
        Profile profile = Profile.of(ProfileTest.fisher(), GameData.get());
        profile.effects = Set.of("God Potion");
        profile.bait = "Whale Bait";
        Sources sources = new Sources(new Sources.Build(), profile);
        assertEquals("Backwater Bayou", sources.place().name());
        assertEquals(1, sources.level(source("God Potion")));
        assertEquals(1, sources.level(source("Whale Bait")));
        assertEquals(0, sources.level(source("Fish Bait")));
        assertEquals("Titan Line", sources.nameIn("line"));
    }
}
