package com.shokiteufel.shokimod.util;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Which file does "/shoki update" fetch? The newest one with the suffix of one's own Minecraft version.
 *
 * The situation that caused the bug (user report, 28.11.): Since 2.4.10 there are only
 * files for 26.3, the last ones for 26.2 and 26.1.x are 2.4.9. The command only read the
 * first 30 entries of the list - all 26.3 - and found nothing for 26.2 and 26.1.x.
 */
class ModUpdaterTest {

    // ---- Building blocks

    /** A release with the jar and the sources jar, as they are on GitHub */
    private static JsonObject release(String version, String branch) {
        JsonObject release = new JsonObject();
        release.addProperty("draft", false);
        JsonArray assets = new JsonArray();
        assets.add(asset("shokimod-" + version + branch + ".jar"));
        assets.add(asset("shokimod-" + version + branch + "-sources.jar"));
        release.add("assets", assets);
        return release;
    }

    private static JsonObject asset(String name) {
        JsonObject asset = new JsonObject();
        asset.addProperty("name", name);
        asset.addProperty("browser_download_url", "https://example.invalid/" + name);
        return asset;
    }

    /** A page, filled up with entries for 26.3 so that it is full */
    private static JsonArray fullPage(int firstMinor) {
        JsonArray page = new JsonArray();
        for (int i = 0; i < ModUpdater.PAGE_SIZE; i++) {
            page.add(release("2." + firstMinor + "." + i, "+26.3"));
        }
        return page;
    }

    /** Delivers the pages one after another and counts how often it was asked */
    private static final class Source implements ModUpdater.Pages {
        final List<JsonArray> pages;
        final List<Integer> asked = new ArrayList<>();

        Source(JsonArray... pages) {
            this.pages = List.of(pages);
        }

        @Override
        public JsonArray page(int number) {
            asked.add(number);
            return number <= pages.size() ? pages.get(number - 1) : new JsonArray();
        }
    }

    /** Like GitHub on 28.11.: at the very front only 26.3, then 2.4.9 for all three, then older ones */
    private static Source githubOn28November() {
        JsonArray first = fullPage(6);
        JsonArray second = new JsonArray();
        second.add(release("2.4.9", "+26.3"));
        second.add(release("2.4.9", "+26.2"));
        second.add(release("2.4.9", "+26.1.x"));
        second.add(release("2.4.8", "+26.3"));
        second.add(release("2.4.8", "+26.2"));
        second.add(release("2.4.8", "+26.1.x"));
        return new Source(first, second);
    }

    // ---- the reported bug

    @Test
    void anOlderBranchStillFindsItsNewestFileBehindManyNewerReleasesOfAnotherBranch() throws Exception {
        ModUpdater.Found found = ModUpdater.scan(githubOn28November(), "+26.2");

        assertNotNull(found.mine(), "the file for 26.2 is on page 2");
        assertEquals("2.4.9+26.2", found.mine().version());
        assertEquals("shokimod-2.4.9+26.2.jar", found.mine().fileName());
        assertEquals("https://example.invalid/shokimod-2.4.9+26.2.jar", found.mine().url());
    }

    @Test
    void theSameHoldsFor261x() throws Exception {
        ModUpdater.Found found = ModUpdater.scan(githubOn28November(), "+26.1.x");

        assertEquals("2.4.9+26.1.x", found.mine().version());
    }

    @Test
    void theNewestBranchIsFoundOnTheFirstPageAndNothingMoreIsRead() throws Exception {
        Source source = githubOn28November();

        ModUpdater.Found found = ModUpdater.scan(source, "+26.3");

        assertEquals("2.6.99+26.3", found.mine().version(), "the newest number of the first page");
        assertEquals(List.of(1), source.asked, "one request is enough");
    }

    @Test
    void theSearchStopsAtTheFirstPageWithAHit() throws Exception {
        Source source = githubOn28November();
        // There is no third page to read: page 2 has the hit
        ModUpdater.scan(source, "+26.2");

        assertEquals(List.of(1, 2), source.asked);
    }

    // ---- the message why there is nothing new

    @Test
    void whoIsOnTheNewestFileOfAnOldBranchIsToldThatNewerOnesExistElsewhere() throws Exception {
        ModUpdater.Found found = ModUpdater.scan(githubOn28November(), "+26.2");

        assertEquals("2.6.99+26.3", found.overall().version());
        assertTrue(found.newerOnlyElsewhere("2.4.9+26.2"));
    }

    @Test
    void whoCanStillUpdateGetsNoSuchNote() throws Exception {
        ModUpdater.Found found = ModUpdater.scan(githubOn28November(), "+26.2");

        // Whoever is on 2.4.8+26.2 gets 2.4.9 - there is something to fetch
        assertFalse(found.newerOnlyElsewhere("2.4.8+26.2"));
    }

    @Test
    void whoIsOnTheNewestOfTheNewestBranchGetsNoSuchNote() throws Exception {
        ModUpdater.Found found = ModUpdater.scan(githubOn28November(), "+26.3");

        assertFalse(found.newerOnlyElsewhere("2.6.99+26.3"));
    }

    // ---- Limits of the search

    @Test
    void noFileForTheBranchAnywhereGivesNothingAndEndsAtTheShortPage() throws Exception {
        JsonArray only = new JsonArray();
        only.add(release("2.4.9", "+26.3"));
        Source source = new Source(only);

        ModUpdater.Found found = ModUpdater.scan(source, "+26.2");

        assertNull(found.mine());
        assertEquals("2.4.9+26.3", found.overall().version());
        assertEquals(List.of(1), source.asked, "a short page is the last one");
    }

    @Test
    void anEmptyListGivesNothing() throws Exception {
        Source source = new Source(new JsonArray());

        ModUpdater.Found found = ModUpdater.scan(source, "+26.2");

        assertNull(found.mine());
        assertNull(found.overall());
        assertFalse(found.newerOnlyElsewhere("2.4.9+26.2"));
    }

    @Test
    void theSearchNeverReadsMoreThanTheLimit() throws Exception {
        // Nothing but full pages without a hit: without a limit this would run endlessly
        ModUpdater.Pages endless = number -> fullPage(6);
        List<Integer> asked = new ArrayList<>();

        ModUpdater.Found found = ModUpdater.scan(number -> {
            asked.add(number);
            return endless.page(number);
        }, "+26.2");

        assertNull(found.mine());
        assertEquals(ModUpdater.MAX_PAGES, asked.size());
    }

    @Test
    void aFailedPageStopsTheSearchWithItsMessage() {
        IOException broken = assertThrows(IOException.class, () -> ModUpdater.scan(number -> {
            throw new IOException("GitHub answered 403 - try again later.");
        }, "+26.2"));

        assertEquals("GitHub answered 403 - try again later.", broken.getMessage());
    }

    // ---- Selection within a page (already applied before)

    @Test
    void draftsAndSourceJarsAreNeverPicked() {
        JsonArray page = new JsonArray();
        JsonObject draft = release("2.9.0", "+26.2");
        draft.addProperty("draft", true);
        page.add(draft);
        page.add(release("2.4.9", "+26.2"));

        ModUpdater.Release picked = ModUpdater.pick(page, "+26.2");

        assertEquals("2.4.9+26.2", picked.version(), "the draft does not count");
        assertEquals("shokimod-2.4.9+26.2.jar", picked.fileName(), "not the sources jar");
    }

    @Test
    void theBranchSuffixMustMatchExactly() {
        JsonArray page = new JsonArray();
        page.add(release("2.4.9", "+26.1.x"));

        assertNull(ModUpdater.pick(page, "+26.2"));
        assertNotNull(ModUpdater.pick(page, "+26.1.x"));
    }

    // ---- Comparing versions

    @Test
    void versionsAreComparedByNumberNotByText() {
        assertTrue(ModUpdater.newer("2.4.10+26.3", "2.4.9+26.2"), "10 is more than 9");
        assertTrue(ModUpdater.newer("2.10.0", "2.9.0"));
        assertTrue(ModUpdater.newer("3.0.0", "2.99.99"));
        assertFalse(ModUpdater.newer("2.4.9+26.3", "2.4.9+26.2"), "same number, different branch: not newer");
        assertFalse(ModUpdater.newer("2.4.8", "2.4.9"));
    }

    @Test
    void theBranchIsTheTextFromThePlus() {
        assertEquals("+26.1.x", ModUpdater.branch("2.4.9+26.1.x"));
        assertEquals("+26.2", ModUpdater.branch("2.4.9+26.2"));
        assertEquals("", ModUpdater.branch("2.4.9"));
    }
}
