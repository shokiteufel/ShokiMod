package com.shokiteufel.shokimod.data;

import io.github.notenoughupdates.moulconfig.gui.GuiOptionEditor;
import io.github.notenoughupdates.moulconfig.gui.editors.GuiOptionEditorAccordion;
import io.github.notenoughupdates.moulconfig.processor.ProcessedOption;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/**
 * What belongs to 26.3 in the settings menu - and therefore disappears as long as the switch in the "26.3" tab is off (user's request, 27.11.: "if you turn it
 * off it should also hide all features that belong to it, so that it looks old again").
 *
 * <p>Two kinds of entries: whole tabs and sub-tabs (listed under the field in {@link ModConfig}, which is how MoulConfig names them - {@code Field.toString()}) and
 * individual entries in tabs that also contain older things (Fishing, Slayer). The same applies to the sub-tabs of a hidden tab as to the tab itself. A
 * folder (accordion) takes its entries with it.
 *
 * <p>The list exists only here. Whoever builds a new feature since 2.4.10 enters its tab or its entries here (and in the test of the list); the test
 * raises an alarm when a field is renamed and the list points into nothing. The settings themselves are never touched: only the display.
 */
public final class Update263Scope {

    /** A field of the list: the class it is in and its name */
    private record Entry(Class<?> owner, String field) {
    }

    /** Tabs and sub-tabs that belong to 26.3 entirely. Their sub-tabs (Chat: Tab Complete ...) go with them */
    private static final List<Entry> CATEGORIES = List.of(
            // Whole tabs: everything in them was added since 2.4.10 (Misc and UI & Visuals consist only of 26.3 features)
            new Entry(ModConfig.class, "chatTab"),
            new Entry(ModConfig.class, "skillProgress"),
            new Entry(ModConfig.class, "misc"),
            new Entry(ModConfig.class, "uiVisuals"),
            // Dojo (since 2.11.16): everything in it came with 26.3
            new Entry(ModConfig.class, "dojo"),
            // Fishing: the three sub-tabs
            new Entry(ModConfig.FishingCategory.class, "hookDisplay"),
            new Entry(ModConfig.FishingCategory.class, "baitDisplay"),
            new Entry(ModConfig.FishingCategory.class, "cocoon"),
            // Garden
            new Entry(ModConfig.GardenCategory.class, "shoppingList"),
            new Entry(ModConfig.GardenCategory.class, "rewardWarning"),
            new Entry(ModConfig.GardenCategory.class, "plots"),
            // Inventory: Estimated Item Value (Auction house and Bazaar have been folders in the Bazaar / Auction House sub-tab since 2.11.9, see below; Bazaar flips is older and stays)
            new Entry(ModConfig.InventoryCategory.class, "itemValue"));

    /** Individual entries in tabs that also contain older things. A folder is listed here with its header and takes everything inside it along */
    private static final List<Entry> OPTIONS = List.of(
            new Entry(ModConfig.FishingCategory.class, "shortenFishingMessage"),
            new Entry(ModConfig.FishingCategory.class, "compactDoubleHook"),
            new Entry(ModConfig.FishingCategory.class, "compactDoubleHookPosition"),
            // Slayer: the folders "Cocoon" and "Spawn particles"
            new Entry(ModConfig.SlayerCategory.class, "cocoonFolder"),
            new Entry(ModConfig.SlayerCategory.class, "spawnParticleFolder"),
            // Inventory > Bazaar / Auction House: the Auction house and Bazaar folders were added with 2.4.10
            new Entry(ModConfig.BazaarAuctionCategory.class, "auctions"),
            new Entry(ModConfig.BazaarAuctionCategory.class, "bazaar"),
            // Inventory > Pets: Pet Drop Rarity came with the Chat tab (26.3) and has lived here since 2.12.8
            new Entry(ModConfig.PetsCategory.class, "petRarity"));

    private static final List<Field> CATEGORY_FIELDS = resolve(CATEGORIES);
    private static final List<Field> OPTION_FIELDS = resolve(OPTIONS);
    private static final Set<String> CATEGORY_IDS = identifiers(CATEGORY_FIELDS);

    private Update263Scope() {
    }

    /**
     * The fields for the entries. A field that no longer exists is simply missing here (the menu stays usable); the test of the list then raises an alarm.
     */
    private static List<Field> resolve(List<Entry> entries) {
        List<Field> fields = new ArrayList<>();
        for (Entry entry : entries) {
            try {
                fields.add(entry.owner().getField(entry.field()));
            } catch (NoSuchFieldException e) {
                System.err.println("26.3 scope: " + entry.owner().getSimpleName() + "." + entry.field() + " no longer exists.");
            }
        }
        return List.copyOf(fields);
    }

    private static Set<String> identifiers(List<Field> fields) {
        Set<String> ids = new HashSet<>();
        for (Field field : fields) ids.add(field.toString());
        return Set.copyOf(ids);
    }

    /** The fields of the tabs and sub-tabs of the list (for the test) */
    public static List<Field> categoryFields() {
        return CATEGORY_FIELDS;
    }

    /** The fields of the individual entries of the list (for the test) */
    public static List<Field> optionFields() {
        return OPTION_FIELDS;
    }

    /**
     * Is this tab hidden? Only with the 26.3 switch off, and only for the tabs of the list and their sub-tabs.
     *
     * Asked several times per frame: only read a field and look it up in a set, build nothing.
     *
     * @param identifier       the ID of the tab (MoulConfig: {@code ProcessedCategory.getIdentifier()})
     * @param parentIdentifier the ID of its parent tab, or null
     */
    public static boolean categoryHidden(String identifier, String parentIdentifier) {
        if (FeatureGate.update263()) return false;
        return identifier != null && CATEGORY_IDS.contains(identifier) || parentIdentifier != null && CATEGORY_IDS.contains(parentIdentifier);
    }

    /**
     * The individual entries that belong to 26.3: those of the list and everything that lies in one of their folders (including folders within folders).
     *
     * Pure: it does not ask the switch. Whoever calls it decides whether they apply.
     *
     * @param all     all entries of the menu
     * @param byField looks up the entry for a field (MoulConfig: {@code getOptionFromField}); null if there is none
     */
    public static Set<ProcessedOption> optionsToHide(Collection<? extends ProcessedOption> all, Function<Field, ProcessedOption> byField) {
        Set<ProcessedOption> hide = new HashSet<>();
        Set<Integer> folders = new HashSet<>();
        for (Field field : OPTION_FIELDS) {
            ProcessedOption option = byField.apply(field);
            if (option == null) continue;
            hide.add(option);
            addFolder(option, folders);
        }
        // What lies in a folder goes with it. A folder inside it brings its entries along: repeat until nothing more is added
        boolean grew = !folders.isEmpty();
        while (grew) {
            grew = false;
            for (ProcessedOption option : all) {
                int folder = option.getAccordionId();
                if (folder >= 0 && folders.contains(folder) && hide.add(option)) {
                    addFolder(option, folders);
                    grew = true;
                }
            }
        }
        return hide;
    }

    private static void addFolder(ProcessedOption option, Set<Integer> folders) {
        GuiOptionEditor editor = option.getEditor();
        if (editor instanceof GuiOptionEditorAccordion accordion) folders.add(accordion.getAccordionId());
    }
}
