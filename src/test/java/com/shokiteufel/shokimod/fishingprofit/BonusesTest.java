package com.shokiteufel.shokimod.fishingprofit;

import com.shokiteufel.shokimod.scanner.CalcExport;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static com.shokiteufel.shokimod.fishingprofit.ProfileTest.menu;
import static com.shokiteufel.shokimod.fishingprofit.ProfileTest.slot;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

/** What a stat is made of, the event perks and the Starborn Temple. Names and values as they were seen in game, the layout of the slots put together from what SBO reads there */
class BonusesTest {

    private static int level(Profile p, String name) {
        return new Sources(new Sources.Build(), p).read(Sources.all().stream().filter(s -> s.name.equals(name)).findFirst().orElseThrow());
    }

    private static Profile read(CalcExport.Export export) {
        return Profile.of(export, GameData.get());
    }

    private static CalcExport.Entry bonus(String name, String category, String value) {
        return slot(10, name, category, "", "Value: +" + value + "✯");
    }

    @Test
    void theListOfBonusesSaysWhatThePlayerHas() {
        CalcExport.Export export = new CalcExport.Export();
        menu(export, "Tracking ➜ Flat Bonuses", "Torrhus Canyon", bonus("Brain Food", "Consumable", "5"), bonus("Beastslayer's Codex", "Accessory Bag", "2"),
                slot(49, "Close"));
        menu(export, "(1/2) Magic Find ➜ Flat Bonuses", "Torrhus Canyon", bonus("Magic Find", "Attribute", "5"), bonus("Magic Find", "Community Shop", "4"),
                bonus("Pulse Heirloom", "Accessory Bag", "2"), bonus("Pet Score Bonus", "Innate", "13"));
        Profile p = read(export);
        assertEquals(new Profile.Bonus("Brain Food", "Consumable", 5), p.bonuses("Tracking").get(0));
        assertEquals(2, p.bonuses("Tracking").size(), "a button is no bonus");
        assertEquals(5, level(p, "Brain Food"));
        assertEquals(2, level(p, "Beastslayer's Codex (Mythic)"));
        assertEquals(0, level(p, "Enderman Slayer 9"), "the list is complete and does not name it");
        assertEquals(4, level(p, "Community Shop"));
        assertEquals(4, level(p, "Pulse Heirloom"));
        assertEquals(13, level(p, "Pet Score"));
        assertEquals(-1, level(p, "Divine Gift"), "the second page is missing");
        assertEquals(-1, level(p, "Extremely Real Shuriken"));
    }

    @Test
    void groupedBonusesAreTakenApart() {
        CalcExport.Export export = new CalcExport.Export();
        menu(export, "Tracking ➜ Flat Bonuses", "", slot(10, "Consumable", "", "+4✯ Brain Food", "", "Value: +4✯"));
        assertEquals(List.of(new Profile.Bonus("Brain Food", "", 4)), read(export).bonuses("Tracking"));
        assertEquals(4, level(read(export), "Brain Food"));
    }

    @Test
    void eventPerks() {
        CalcExport.Export export = new CalcExport.Export();
        menu(export, "Tasks ➜ Event", "", slot(12, "Carnival", "✔ Elusive Hunter (2/2)", "✖ Diana's Favor (1/3)"),
                slot(13, "Fishing", "✔ Shark Sonar (5/5)", "✖ Spooky Savant (3/5)", "✖ Denture Collector (0/3)", "✔ Effervescent Bouillon", "✖ Bone Broth"));
        Profile p = read(export);
        Map<Input, String> inputs = Inputs.readings(p, Inputs.Live.UNKNOWN);
        assertEquals("2", inputs.get(Input.ELUSIVE_HUNTER));
        assertEquals("true", inputs.get(Input.SHARK_SONAR));
        assertFalse(inputs.containsKey(Input.SPOOKY_SAVANT), "half a perk is left to the player");
        assertEquals(2, level(p, "Elusive Hunter"));
        assertEquals(0, level(p, "Denture Collector"));
        assertEquals(1, level(p, "Effervescent Bouillon"));
        assertEquals(0, level(p, "Bone Broth"));
        assertEquals(-1, level(p, "Smelly Jelly"));
    }

    @Test
    void theCarnivalPerkCountsOnElusiveCreaturesOnly() {
        GameData data = GameData.get();
        Calc.Settings with = new Calc.Settings();
        with.elusiveHunter = 2;
        Calc old = new Calc(data, new Profile(), new Calc.Settings(), id -> 0, id -> 0), now = new Calc(data, new Profile(), with, id -> 0, id -> 0);
        GameData.Creature elusive = data.creatures.stream().filter(c -> c.is("Elusive")).findFirst().orElseThrow();
        GameData.Creature other = data.creatures.stream().filter(c -> !c.is("Elusive")).findFirst().orElseThrow();
        Calc.Spot spot = Calc.SPOTS.get(0);
        assertEquals(5, now.tracking(elusive, spot, with.rig) - old.tracking(elusive, spot, with.rig), 1e-9);
        assertEquals(0, now.tracking(other, spot, with.rig) - old.tracking(other, spot, with.rig), 1e-9);
    }

    @Test
    void theTempleStandsInTheTabList() {
        Temple temple = Temple.read(List.of("Stats:", " Hunting Fortune: 181", "Starborn Temple:", " Benefactor Bonus: 66d 15h 10m 21s", " Hunting Fortune: 3.96", "Skills:"), 1000);
        assertEquals(3.96, temple.fortune());
        assertEquals(1000 + ((66L * 24 + 15) * 3600 + 10 * 60 + 21) * 1000, temple.until());
        assertNull(Temple.read(List.of("Starborn Temple:", "Stats:", " Hunting Fortune: 181"), 1000));
        assertNull(Temple.read(List.of("Stats:", " Hunting Fortune: 181"), 1000));

        Profile p = new Profile();
        assertEquals(-1, level(p, Sources.TEMPLE));
        p.temple = 3.96;
        double before = new Sources(new Sources.Build(), new Profile()).sum(null).menu[Stat.HF];
        assertEquals(3.96, new Sources(new Sources.Build(), p).sum(null).menu[Stat.HF] - before, 1e-9);
    }
}
