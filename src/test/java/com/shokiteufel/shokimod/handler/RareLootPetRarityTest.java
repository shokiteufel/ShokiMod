package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.chat.ChatFilters;
import com.shokiteufel.shokimod.data.RareLootParser;

import net.minecraft.network.chat.Component;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The alert on "PET DROP!": the rarity comes from the colour of the name, and without it there is no guessing. */
class RareLootPetRarityTest {

    private static List<String> ids(String legacy) {
        String plain = legacy.replaceAll("\u00a7.", "");
        String line = ChatFilters.plainWithPetRarity(Component.literal(legacy), plain);
        return RareLootHandler.withoutGuessing(line, RareLootParser.parse(line)).itemIdCandidates();
    }

    @Test
    void theColourOfTheNameDecidesTheTier() {
        assertEquals(List.of("SLUG;0"), ids("\u00a76\u00a7lPET DROP! \u00a7r\u00a7fSlug \u00a7r\u00a7b(+160.9)"));
        assertEquals(List.of("SLUG;4"), ids("\u00a76\u00a7lPET DROP! \u00a7r\u00a76Slug \u00a7r\u00a7b(+160.9)"));
    }

    @Test
    void withoutAColourTheLowestTierCounts() {
        assertEquals(List.of("SLUG;0"), ids("PET DROP! Slug (+160.9)"));
    }
}