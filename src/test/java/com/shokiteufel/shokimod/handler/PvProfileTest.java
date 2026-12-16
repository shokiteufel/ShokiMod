package com.shokiteufel.shokimod.handler;

import com.mojang.datafixers.util.Either;
import com.shokiteufel.shokimod.scanner.CalcExport;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The Bestiary out of the /pv window. SkyBlockPv is not there in the test; the dummies have the same public methods, because reading is done only by these names */
class PvProfileTest {

    private static final UUID ME = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private static final List<Integer> STEPS = List.of(2, 4, 6, 10, 15, 20, 25, 35, 50, 75, 150, 300, 500, 750, 1000, 1350);

    public record Mob(String getMobId, long getKills) {
    }

    public record Family(String getName, int getCap, List<String> getMobs, int getBracket, String getBracketType) {
    }

    public record Category(List<Family> getMobs) {
    }

    public record Groups(Map<String, Category> getSubcategories) {
    }

    public record Data(Map<Integer, List<Integer>> getBrackets, Map<String, Either<Category, Groups>> getCategories) {
    }

    public static final class Table {
        public static final Table INSTANCE = new Table();

        public Data getData() {
            Category lava = new Category(List.of(new Family("§6Thunder", 1000, List.of("thunder_400", "thunder_old"), 4, null)));
            Category marsh = new Category(List.of(new Family("The Loch Emperor", 300, List.of("loch_1"), 4, null), new Family("Azure", 125, List.of("azure"), 4, "CRITTER")));
            return new Data(Map.of(4, STEPS), Map.of("fishing", Either.right(new Groups(Map.of("lava", lava))), "foraging_2", Either.left(marsh)));
        }
    }

    public record FakeProfile(UUID getUserId, boolean getSelected, CompletableFuture<Void> getDataFuture) {
        public boolean isEmpty() {
            return false;
        }

        public List<Mob> getBestiaryData() {
            return List.of(new Mob("thunder_400", 30), new Mob("thunder_old", 6), new Mob("loch_1", 9999), new Mob("azure", 50));
        }

        public Map<String, Integer> getEssenceUpgrades() {
            return Map.of("drake_piper", 1);
        }
    }

    public record Window(FakeProfile getProfile) {
    }

    private static CalcExport.Viewer read(UUID user, boolean selected, CompletableFuture<Void> loading) throws ReflectiveOperationException {
        return PvProfile.read(new Window(new FakeProfile(user, selected, loading)), ME, Table.class);
    }

    @Test
    void killsBecomeTiers() throws ReflectiveOperationException {
        CalcExport.Viewer found = read(ME, true, CompletableFuture.completedFuture(null));
        assertEquals(Map.of("thunder", 8, "loch emperor", 12), found.bestiary);
        assertEquals(Map.of("drake_piper", 1), found.upgrades);
        assertEquals(15, PvProfile.tier(5000, 1000, STEPS));
        assertEquals(0, PvProfile.tier(1, 1000, STEPS));
    }

    @Test
    void onlyOnesOwnLoadedProfileCounts() throws ReflectiveOperationException {
        assertNull(read(UUID.randomUUID(), true, CompletableFuture.completedFuture(null)));
        assertNull(read(ME, false, CompletableFuture.completedFuture(null)));
        assertNull(read(ME, true, new CompletableFuture<>()), "still loading");
        assertNull(PvProfile.read(new Window(null), ME, Table.class));
        assertNull(PvProfile.read("a window without a profile", ME, Table.class));
    }
}
