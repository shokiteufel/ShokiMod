package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.Update263Scope;

import io.github.notenoughupdates.moulconfig.gui.MoulConfigEditor;
import io.github.notenoughupdates.moulconfig.processor.ProcessedCategory;
import io.github.notenoughupdates.moulconfig.observer.GetSetter;
import io.github.notenoughupdates.moulconfig.processor.MoulConfigProcessor;
import io.github.notenoughupdates.moulconfig.processor.ProcessedOption;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * The settings window with tabs that are not in the list.
 *
 * "Mob Visuals" is fully present and editable, but does not appear
 * on the left. It only becomes visible when exactly the code word is in the search field - then and
 * only then do all of its settings count as search matches. For the code word
 * upper and lower case matter.
 *
 * "ikohS" (ShokiMod's own features: Funny Map, The Mist, star mobs) is hidden as well and opens with the same code word.
 *
 * "Bug hunt" (the tools for troubleshooting) is hidden as well and comes up when
 * searching for "bug" - regardless of upper and lower case, because it is no secret,
 * just nothing you need in everyday use.
 *
 * MoulConfig itself searches in lower case, therefore the raw text of the search field
 * is read and not the search term that the search function receives.
 */
public class ShokiConfigEditor extends MoulConfigEditor<ModConfig> {

    /**
     * The SHA-256 of the code word, not the code word itself.
     *
     * Whoever reads the source code or the jar only finds the hash here - and from it
     * the word cannot be computed back. The check is done by hashing the input
     * and comparing it with this value.
     */
    private static final String SECRET_SHA256 = "a1fff415837736c26b3f69c1c49ef08667ebc0226cbcb3e24295b986b6d12916";

    /** The search word for troubleshooting */
    private static final String BUG_WORD = "bug";

    /** The search word for the logs: The "Logs" tab - and with it the troubleshooting tab, because that one writes to the log too */
    private static final String LOG_WORD = "log";

    /**
     * A hidden tab: its field in {@link ModConfig} and the question whether the search field
     * currently unlocks it.
     *
     * MoulConfig keeps categories under {@code Field.toString()}. The same call
     * here returns the same key - and throws as soon as the field is renamed.
     * Then the tab stays hidden instead of silently showing up again.
     */
    private record Hidden(String id, Predicate<String> unlockedBy) {
    }

    private static final List<Hidden> HIDDEN = List.of(
            hidden("mobVisuals", ShokiConfigEditor::isSecret),
            // ikohS (ShokiMod's own features) is hidden as well and opens with the same code word
            hidden("ikohS", ShokiConfigEditor::isSecret),
            hidden("bugHunt", typed -> BUG_WORD.equalsIgnoreCase(typed.trim()) || LOG_WORD.equalsIgnoreCase(typed.trim())),
            hidden("logs", typed -> LOG_WORD.equalsIgnoreCase(typed.trim())));

    /**
     * The code word result of the last search text. The menu asks at well over twenty places per frame whether a hidden tab is open; computing SHA-256 each time
     * (with 32 formattings for the hex text) was the most expensive part of it. The text only changes while typing.
     */
    private record SecretCheck(String text, boolean match) {
    }

    private static volatile SecretCheck lastSecret = new SecretCheck(null, false);

    /** Is the code word in the search field? The result is remembered for the same text */
    static boolean isSecret(String typed) {
        SecretCheck last = lastSecret;
        if (typed.equals(last.text())) return last.match();
        boolean match = SECRET_SHA256.equals(sha256(typed.trim()));
        lastSecret = new SecretCheck(typed, match);
        return match;
    }

    /** MoulConfig's list of the entries that are currently visible (private). Null if it is named differently: then the 26.3 entries of the list remain */
    private static final Field VISIBLE_OPTIONS = findVisibleOptions();

    /** State of the 26.3 switch at the last build of the entries: if it changes, they are rebuilt */
    private boolean appliedUpdate263 = true;

    /** Is the constructor finished? Before that the superclass already calls {@link #updateSearchResults(boolean)}, in the middle of building its tables */
    private boolean constructed = false;

    /** The raw text of the search field. Null if MoulConfig no longer stores it this way */
    private final GetSetter<String> searchText;

    /** How long the search text has to stay unchanged before it is written to disk */
    private static final long SEARCH_SAVE_DELAY_MS = 600L;

    /** The tab that was saved last - so that writing happens only on a change */
    private String lastSaved;

    /** The search text that was saved last, the one currently waiting while typing, and since when */
    private String savedSearch = "";
    private String waitingSearch = "";
    private long waitingSince = 0L;

    public ShokiConfigEditor(MoulConfigProcessor<ModConfig> processor) {
        super(processor);
        this.searchText = findSearchField();
        setSearchFunction((editor, search) -> {
            Hidden hidden = hiddenOf(editor.getOption().getCategory());
            if (hidden != null) return unlocked(hidden);
            return editor.fulfillsSearch(search);
        });
        this.lastSaved = getSelectedCategory();
        this.savedSearch = typed();
        this.waitingSearch = savedSearch;
        // The superclass has already built the entries once, but before this constructor and possibly before its lookup tables: once more
        this.constructed = true;
        this.appliedUpdate263 = FeatureGate.update263();
        hideUpdate263Options();
        hideDependentOptions();
    }

    /**
     * With the 26.3 switch off: we take the individual 26.3 entries (in tabs that also contain older things) out of the list of visible ones.
     *
     * With an empty search field MoulConfig does not even ask which entries match: It takes all of them. So the search filter does not apply here, but the
     * result does: From MoulConfig's set of visible entries, those named by {@link Update263Scope} drop out. Whole tabs are removed by
     * {@link #getCurrentlyVisibleCategories()}. The settings themselves stay untouched.
     */
    @Override
    public void updateSearchResults(boolean reset) {
        super.updateSearchResults(reset);
        hideUpdate263Options();
        hideDependentOptions();
    }

    /**
     * An entry that is only listed while another switch is on: its field in {@link ModConfig} and the question whether that switch is on. The user's request
     * (19.12.): "Still show Shard LS" is only shown when Hide loot share is on.
     */
    private record Dependent(Field field, java.util.function.BooleanSupplier shown) {
    }

    private static final List<Dependent> DEPENDENT = dependents();

    private static List<Dependent> dependents() {
        try {
            return List.of(new Dependent(ModConfig.FrozenBlazeCategory.class.getField("stillShowShardLootshare"),
                    () -> ModConfig.INSTANCE.fishing.frozenBlaze.hideLootshare),
                    new Dependent(ModConfig.ProfitCategory.class.getField("kuudraArmorSalvageEssence"),
                            () -> com.shokiteufel.shokimod.handler.ProfitTracker.cfg().kuudraArmorSalvage));
        } catch (ReflectiveOperationException | RuntimeException e) {
            ShokiMod.LOGGER.warn("A dependent entry of the settings was not found, it stays listed.", e);
            return List.of();
        }
    }

    /** Which of the dependent entries are shown, as bits: if it changes, the entries are rebuilt */
    private int appliedDependents = -1;

    private static int dependentState() {
        int bits = 0;
        for (int i = 0; i < DEPENDENT.size(); i++) if (DEPENDENT.get(i).shown().getAsBoolean()) bits |= 1 << i;
        return bits;
    }

    @SuppressWarnings("unchecked")
    private void hideDependentOptions() {
        // Noted first: whatever happens below, the entries are not rebuilt in every frame
        appliedDependents = dependentState();
        if (VISIBLE_OPTIONS == null || DEPENDENT.isEmpty()) return;
        try {
            Set<ProcessedOption> visible = (Set<ProcessedOption>) VISIBLE_OPTIONS.get(this);
            if (visible == null) return;
            for (Dependent dependent : DEPENDENT) {
                if (dependent.shown().getAsBoolean()) continue;
                ProcessedOption option = getOptionFromField(dependent.field());
                if (option != null) visible.remove(option);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (constructed) ShokiMod.LOGGER.warn("Could not hide a dependent entry of the settings.", e);
        }
    }

    @SuppressWarnings("unchecked")
    private void hideUpdate263Options() {
        if (FeatureGate.update263() || VISIBLE_OPTIONS == null) return;
        try {
            Set<ProcessedOption> visible = (Set<ProcessedOption>) VISIBLE_OPTIONS.get(this);
            if (visible == null) return;
            visible.removeAll(Update263Scope.optionsToHide(getAllOptions(), this::getOptionFromField));
        } catch (ReflectiveOperationException | RuntimeException e) {
            // In the middle of the superclass's construction the lookup tables are still missing; the constructor calls it again afterwards. After that it is a real error
            if (constructed) ShokiMod.LOGGER.warn("Could not hide the 26.3 entries of the settings.", e);
        }
    }

    private static Field findVisibleOptions() {
        try {
            Field field = MoulConfigEditor.class.getDeclaredField("currentlyVisibleOptions");
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException | RuntimeException e) {
            ShokiMod.LOGGER.warn("MoulConfig's list of visible options not readable, the 26.3 entries stay in the menu.", e);
            return null;
        }
    }

    /**
     * Every frame: If the 26.3 switch has changed, the entries are rebuilt - otherwise hiding (and bringing back) would only happen at the next typing
     * in the search.
     */
    void refreshForUpdate263() {
        boolean on = FeatureGate.update263();
        if (on == appliedUpdate263 && dependentState() == appliedDependents) return;
        appliedUpdate263 = on;
        updateSearchResults();
    }

    /**
     * Open the window the way it was last time: first the search text, then the tab.
     *
     * The order matters. The hidden tabs (Mob Visuals, ikohS, Bug hunt, Logs) are only visible as long as the
     * search field contains their word - so the text has to be in the field before the tab is chosen. A
     * hidden tab only comes back if it is then also open; otherwise the remembered one would be an empty one.
     * If the identifier is unknown (the tab was renamed or removed), it stays at the first one.
     */
    public void restoreLast() {
        restoreSearch();
        restoreTab();
    }

    private void restoreSearch() {
        String text = ModConfig.INSTANCE.lastSearch;
        if (searchText != null && text != null && !text.isEmpty()) {
            try {
                // First the raw text, which the hidden tabs read too, then the search that filters the list
                searchText.set(text);
                search(text);
            } catch (RuntimeException e) {
                ShokiMod.LOGGER.warn("Could not restore the config search '{}'", text, e);
            }
        }
        savedSearch = typed();
        waitingSearch = savedSearch;
    }

    private void restoreTab() {
        String id = ModConfig.INSTANCE.lastTab;
        if (id != null && !id.isBlank()) {
            try {
                ProcessedCategory category = getAllCategories().get(id);
                // A 26.3 tab does not come back as long as the switch is off (it is then not in the list)
                if (category != null && !Update263Scope.categoryHidden(category.getIdentifier(), category.getParentCategoryId())) {
                    Hidden hidden = hiddenOf(category);
                    if (hidden == null || unlocked(hidden)) setSelectedCategory(category);
                }
            } catch (RuntimeException e) {
                ShokiMod.LOGGER.warn("Could not reopen config tab '{}'", id, e);
            }
        }
        lastSaved = getSelectedCategory();
    }

    /**
     * Every frame: If the tab has changed, it is remembered.
     *
     * It is remembered on switching and not only on closing: The window has several ways to close (Esc, a click
     * beside it, ModMenu, the HUD editor), and a way that bypasses the marker would silently forget the tab.
     * One comparison per frame costs nothing; writing happens only on a switch.
     */
    @Override
    public void render() {
        refreshForUpdate263();
        super.render();
        rememberTab();
        rememberSearch();
    }

    void rememberTab() {
        String now = getSelectedCategory();
        if (now == null || now.equals(lastSaved)) return;
        lastSaved = now;
        // A hidden tab is remembered too: It is only open as long as the search field contains its word, and
        // that is remembered as well. If the word is missing next time, it does not come back (see restoreTab)
        ModConfig.INSTANCE.lastTab = now;
        ModConfig.INSTANCE.lastSearch = typed();
        savedSearch = typed();
        waitingSearch = savedSearch;
        ModConfig.INSTANCE.saveNow();
    }

    /**
     * Every frame: If the search text has changed, it is remembered.
     *
     * In memory right away - then a window that is reopened immediately finds it -, to disk only
     * once it has stayed unchanged for a while. Otherwise every letter would rewrite the whole settings file.
     * A change of tab writes it along anyway (rememberTab).
     */
    void rememberSearch() {
        if (searchText == null) return;
        String now = typed();
        if (now.equals(savedSearch)) {
            // Typing that leads back to the saved text counts too
            waitingSearch = now;
            ModConfig.INSTANCE.lastSearch = now;
            return;
        }
        long time = System.currentTimeMillis();
        if (!now.equals(waitingSearch)) {
            waitingSearch = now;
            waitingSince = time;
            ModConfig.INSTANCE.lastSearch = now;
        }
        if (time - waitingSince >= SEARCH_SAVE_DELAY_MS) {
            savedSearch = now;
            ModConfig.INSTANCE.saveNow();
        }
    }

    /** The raw text of the search field, never null */
    private String typed() {
        if (searchText == null) return "";
        String typed = searchText.get();
        return typed == null ? "" : typed;
    }

    @Override
    public LinkedHashMap<String, ProcessedCategory> getCurrentlyVisibleCategories() {
        LinkedHashMap<String, ProcessedCategory> visible = super.getCurrentlyVisibleCategories();
        visible.entrySet().removeIf(entry -> {
            // With the 26.3 switch off: the 26.3 tabs (and their sub-tabs) are missing, the menu looks as it did before 2.4.10
            ProcessedCategory category = entry.getValue();
            if (Update263Scope.categoryHidden(category.getIdentifier(), category.getParentCategoryId())) return true;
            Hidden hidden = hiddenOf(category);
            return hidden != null && !unlocked(hidden);
        });
        return visible;
    }

    /** Which hidden tab does this belong to? The tab itself and every sub-tab below it */
    private static Hidden hiddenOf(ProcessedCategory category) {
        if (category == null) return null;
        for (Hidden hidden : HIDDEN) {
            if (hidden.id() == null) continue;
            if (hidden.id().equals(category.getIdentifier())
                    || hidden.id().equals(category.getParentCategoryId())) {
                return hidden;
            }
        }
        return null;
    }

    private boolean unlocked(Hidden hidden) {
        if (searchText == null) return false;
        String typed = searchText.get();
        if (typed == null) return false;
        return hidden.unlockedBy().test(typed);
    }

    private static String sha256(String text) {
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) hex.append(String.format("%02x", b));
            return hex.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            return "";
        }
    }

    private static Hidden hidden(String field, Predicate<String> unlockedBy) {
        try {
            return new Hidden(ModConfig.class.getField(field).toString(), unlockedBy);
        } catch (NoSuchFieldException e) {
            ShokiMod.LOGGER.warn("Hidden config category '{}' no longer exists.", field);
            return new Hidden(null, typed -> false);
        }
    }

    /**
     * Open the right corner right away.
     *
     * Two steps, because one alone is not enough: The search hides what does not
     * match, but leaves the category chosen last in place - and on
     * opening that is the first one. Therefore the category whose
     * display name was searched for is selected in addition.
     */
    public void preset(String text) {
        if (text == null || text.isBlank()) return;
        try {
            search(text);
            for (ProcessedCategory kategorie : getCurrentlySearchedCategories().values()) {
                if (Update263Scope.categoryHidden(kategorie.getIdentifier(), kategorie.getParentCategoryId())) continue;
                String name = kategorie.getDisplayName().getText();
                if (name != null && name.trim().equalsIgnoreCase(text.trim())) {
                    setSelectedCategory(kategorie);
                    return;
                }
            }
            // No exact match: then at least the first one of the filtered list (a hidden 26.3 tab does not count)
            for (ProcessedCategory kategorie : getCurrentlySearchedCategories().values()) {
                if (Update263Scope.categoryHidden(kategorie.getIdentifier(), kategorie.getParentCategoryId())) continue;
                setSelectedCategory(kategorie);
                return;
            }
        } catch (RuntimeException e) {
            // The search is a side matter - a window without a preselection is better than none
            ShokiMod.LOGGER.warn("Could not preselect config category '{}'", text, e);
        }
    }

    @SuppressWarnings("unchecked")
    private GetSetter<String> findSearchField() {
        try {
            Field field = MoulConfigEditor.class.getDeclaredField("searchFieldContent");
            field.setAccessible(true);
            return (GetSetter<String>) field.get(this);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // Without the raw text the code word cannot be checked. Then the
            // tab stays hidden - better unreachable than accidentally visible
            ShokiMod.LOGGER.warn("MoulConfig search field not readable, hidden category stays hidden.", e);
            return null;
        }
    }
}
