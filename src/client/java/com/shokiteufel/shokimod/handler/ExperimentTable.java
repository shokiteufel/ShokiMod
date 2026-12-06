package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.paket.PaketBus;
import com.shokiteufel.shokimod.paket.PaketPhase;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Die Helfer fuer die Spiele am Experimentation Table (Wunsch des Users, 6.12.: ein eigener Solver fuer 26.3, der perfekt funktioniert und falsche Klicks sperrt; Vorbild
 * SkyHanni "Chronomatron and Ultrasequencer helpers" und Skyblocker). Hier laeuft, was alle Spiele teilen: welches Fenster offen ist, das Lesen, das Markieren und das Sperren
 * falscher Klicks. Die Regeln je Spiel stehen in ihren Zustandsautomaten ({@link ChronomatronCore}, {@link UltrasequencerCore}, {@link SuperpairsCore}).
 *
 * <p>Es wird immer nur ein Fenster verfolgt. Das Chronomatron liest seine Plaetze aus den Paketen (der Bus der Mod, Haupt-Thread, vor der Bearbeitung durch das Spiel): Das
 * Aufleuchten einer Farbe dauert nur kurz, und der genaue Augenblick, in dem ein Platz glaenzt oder aufhoert, ist der Inhalt des Spiels. Ultrasequencer und Superpairs lesen das
 * Fenster einmal je Tick (wie Skyblocker): Sie brauchen den Stand aller Plaetze auf einmal, nicht den Weg dorthin.
 */
public final class ExperimentTable {

    private static final Pattern CHRONOMATRON_TITLE = Pattern.compile("^Chronomatron \\(\\w+\\)$");
    private static final Pattern ULTRASEQUENCER_TITLE = Pattern.compile("^Ultrasequencer \\(\\w+\\)$");
    private static final Pattern SUPERPAIRS_TITLE = Pattern.compile("^Superpairs \\(\\w+\\)$");
    /** Das Inventar des Spielers unter dem Fenster: so viele Plaetze (drei Reihen und die Schnellleiste) */
    private static final int PLAYER_SLOTS = 36;
    /** Wie viele Zeilen das Protokoll je Fenster hoechstens schreibt */
    private static final int LOG_MAX = 14;

    /** Welches Spiel gerade verfolgt wird */
    enum Kind {
        NONE, CHRONOMATRON, ULTRASEQUENCER, SUPERPAIRS
    }

    private static final ChronomatronCore chronomatron = new ChronomatronCore();
    private static final UltrasequencerCore ultrasequencer = new UltrasequencerCore();
    private static final SuperpairsCore superpairs = new SuperpairsCore();
    private static Kind kind = Kind.NONE;
    /** Die Nummer des Fensters, das gerade verfolgt wird (-1: keins) */
    private static int trackedId = -1;
    private static int logged = 0;

    private ExperimentTable() {
    }

    // ------------------------------------------------------------------ rein

    /** Ist das der Titel des Chronomatron-Fensters ("Chronomatron (High)" usw.)? */
    static boolean isChronomatronTitle(String title) {
        return title != null && CHRONOMATRON_TITLE.matcher(title).matches();
    }

    /** Ist das der Titel des Ultrasequencer-Fensters ("Ultrasequencer (High)" usw.)? */
    static boolean isUltrasequencerTitle(String title) {
        return title != null && ULTRASEQUENCER_TITLE.matcher(title).matches();
    }

    /** Ist das der Titel des Superpairs-Fensters ("Superpairs (High)" usw.)? */
    static boolean isSuperpairsTitle(String title) {
        return title != null && SUPERPAIRS_TITLE.matcher(title).matches();
    }

    /** Soll ein Klick gesperrt werden? Nur ein falscher Klick, und nur wenn die Sperre an ist */
    static boolean shouldBlock(boolean wrong, boolean blockEnabled) {
        return blockEnabled && wrong;
    }

    /** Die Farbe eines Stuecks aus seinem Namen im Register (leere Plaetze und alles andere: null) */
    static String colourOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        return ChronomatronCore.colourOf(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath());
    }

    /** Die Farbe einer gefaerbten Glasscheibe (Ultrasequencer) oder null */
    private static String paneColourOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        return UltrasequencerCore.paneColourOf(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath());
    }

    /** Ein Platz im Superpairs: Schluessel aus Gegenstand, Name und Anzahl, der Name der Anzeige, und ob es ein verdeckter Knopf oder Rahmen ist */
    private static SuperpairsCore.Cell cellOf(ItemStack stack) {
        String path = stack == null || stack.isEmpty() ? "air" : BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        String name = nameOf(stack);
        return new SuperpairsCore.Cell(SuperpairsCore.keyOf(path, name, stack == null ? 0 : stack.getCount()), name, SuperpairsCore.hiddenPath(path));
    }

    // ------------------------------------------------------------------ Anbindung

    /** Beim Start der Mod anmelden (nach PaketBus.init): die Plaetze des Chronomatron und der Takt */
    public static void init() {
        PaketBus.abonnieren(ClientboundContainerSetSlotPacket.class, PaketPhase.VOR, "Experiment Platz",
                (p, k) -> onSlot(p.getContainerId(), p.getSlot(), p.getItem()));
        PaketBus.abonnieren(ClientboundContainerSetContentPacket.class, PaketPhase.VOR, "Experiment Inhalt", (p, k) -> {
            if (!FeatureGate.experimentChronomatron()) return;
            int slot = 0;
            // Das Inhalts-Paket ist auf 26.3 ein Record (containerId()), das Platz-Paket hat noch getContainerId() - wie im Kern der Mod
            for (ItemStack stack : p.items()) onSlot(p.containerId(), slot++, stack);
        });
        ClientTickEvents.END_CLIENT_TICK.register(ExperimentTable::tick);
    }

    /** Das offene Fenster, wenn es ein Container-Fenster mit dieser Nummer ist */
    private static AbstractContainerScreen<?> screenWithId(Minecraft client, int containerId) {
        if (client.gui.screen() instanceof AbstractContainerScreen<?> screen && screen.getMenu().containerId == containerId) return screen;
        return null;
    }

    /** Verfolgt das Fenster mit dieser Nummer, wenn es das Chronomatron ist und der Helfer an ist; gibt zurueck, ob es verfolgt wird */
    private static boolean ensureChronomatron(int containerId) {
        if (kind == Kind.CHRONOMATRON && containerId == trackedId) return true;
        Minecraft client = Minecraft.getInstance();
        AbstractContainerScreen<?> screen = screenWithId(client, containerId);
        if (screen == null) return false;
        String title = screen.getTitle().getString();
        if (!isChronomatronTitle(title) || !FeatureGate.experimentChronomatron()) return false;
        stop();
        kind = Kind.CHRONOMATRON;
        trackedId = containerId;
        logged = 0;
        boolean oneRow = ChronomatronCore.singleRowTitle(title);
        chronomatron.start(oneRow);
        log("Chronomatron: window opened (container {}, {})", containerId, oneRow ? "one row" : "two rows");
        return true;
    }

    /** Beginnt Ultrasequencer oder Superpairs, wenn ihr Fenster offen ist und der Helfer an ist (jeden Tick geprueft, solange nichts verfolgt wird) */
    private static void tryStartPolled(Minecraft client) {
        boolean ultra = FeatureGate.experimentUltrasequencer();
        boolean pairs = FeatureGate.experimentSuperpairs();
        if (!ultra && !pairs) return;
        if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
        String title = screen.getTitle().getString();
        Kind found = ultra && isUltrasequencerTitle(title) ? Kind.ULTRASEQUENCER : pairs && isSuperpairsTitle(title) ? Kind.SUPERPAIRS : Kind.NONE;
        if (found == Kind.NONE) return;
        kind = found;
        trackedId = screen.getMenu().containerId;
        logged = 0;
        ultrasequencer.reset();
        superpairs.reset();
        log("{}: window opened (container {})", found == Kind.ULTRASEQUENCER ? "Ultrasequencer" : "Superpairs", trackedId);
    }

    private static void stop() {
        if (trackedId < 0) return;
        trackedId = -1;
        kind = Kind.NONE;
        chronomatron.reset();
        ultrasequencer.reset();
        superpairs.reset();
        ExperimentHighlights.clear();
    }

    private static void log(String message, Object... args) {
        if (logged >= LOG_MAX) return;
        logged++;
        ShokiMod.LOGGER.info("[Experiments] " + message, args);
    }

    private static void onSlot(int containerId, int slot, ItemStack stack) {
        if (!FeatureGate.experimentChronomatron() || containerId == 0 || !ensureChronomatron(containerId)) return;
        ChronomatronCore.State before = chronomatron.state();
        int known = chronomatron.colours().size();
        chronomatron.onSlot(slot, colourOf(stack), stack != null && stack.hasFoil(), stack == null ? "" : stack.getHoverName().getString());
        if (chronomatron.state() != before) {
            log("Chronomatron: {} -> {} ({} colours known)", before, chronomatron.state(), chronomatron.colours().size());
        } else if (chronomatron.colours().size() != known) {
            log("Chronomatron: colour list now {}", chronomatron.colours());
        }
    }

    /** Ist der Helfer des verfolgten Spiels noch an? */
    private static boolean stillOn() {
        return switch (kind) {
            case CHRONOMATRON -> FeatureGate.experimentChronomatron();
            case ULTRASEQUENCER -> FeatureGate.experimentUltrasequencer();
            case SUPERPAIRS -> FeatureGate.experimentSuperpairs();
            default -> false;
        };
    }

    /** Einmal je Tick: Fenster zu oder anderes Fenster - alles vergessen; sonst lesen (Ultrasequencer, Superpairs) und die Plaetze der naechsten Antwort markieren */
    private static void tick(Minecraft client) {
        if (trackedId < 0) {
            tryStartPolled(client);
            return;
        }
        AbstractContainerScreen<?> screen = screenWithId(client, trackedId);
        if (screen == null || !stillOn()) {
            stop();
            return;
        }
        ExperimentHighlights.clear();
        switch (kind) {
            case CHRONOMATRON -> tickChronomatron(screen);
            case ULTRASEQUENCER -> tickUltrasequencer(screen);
            case SUPERPAIRS -> tickSuperpairs(screen);
            default -> {
            }
        }
    }

    private static void tickChronomatron(AbstractContainerScreen<?> screen) {
        String next = chronomatron.nextColour();
        if (next == null) return;
        AbstractContainerMenu menu = screen.getMenu();
        List<Slot> slots = menu.slots;
        int top = slots.size() - PLAYER_SLOTS;
        for (int i = 0; i < top && i < slots.size(); i++) {
            if (next.equals(colourOf(slots.get(i).getItem()))) ExperimentHighlights.mark(slots.get(i).index, ExperimentHighlights.GREEN);
        }
    }

    private static void tickUltrasequencer(AbstractContainerScreen<?> screen) {
        List<Slot> slots = screen.getMenu().slots;
        String status = slots.size() > UltrasequencerCore.STATUS_SLOT ? nameOf(slots.get(UltrasequencerCore.STATUS_SLOT).getItem()) : "";
        List<UltrasequencerCore.Cell> cells = new ArrayList<>();
        for (int i = UltrasequencerCore.FIRST_CELL; i <= UltrasequencerCore.LAST_CELL && i < slots.size(); i++) {
            ItemStack stack = slots.get(i).getItem();
            cells.add(new UltrasequencerCore.Cell(i, nameOf(stack), paneColourOf(stack)));
        }
        UltrasequencerCore.State before = ultrasequencer.state();
        int known = ultrasequencer.known();
        ultrasequencer.tick(status, cells);
        if (ultrasequencer.state() != before) {
            log("Ultrasequencer: {} -> {} ({} numbers known, status '{}')", before, ultrasequencer.state(), ultrasequencer.known(), status);
        } else if (ultrasequencer.known() != known) {
            log("Ultrasequencer: {} numbers known, first at slot {}", ultrasequencer.known(), ultrasequencer.nextSlot());
        }
        int next = ultrasequencer.nextSlot();
        if (next > 0) ExperimentHighlights.mark(next, ExperimentHighlights.GREEN);
    }

    private static void tickSuperpairs(AbstractContainerScreen<?> screen) {
        List<Slot> slots = screen.getMenu().slots;
        int top = slots.size() - PLAYER_SLOTS;
        Map<Integer, SuperpairsCore.Cell> display = new LinkedHashMap<>();
        for (int i = 0; i < top && i < slots.size(); i++) display.put(slots.get(i).index, cellOf(slots.get(i).getItem()));
        int known = superpairs.known();
        superpairs.tick(display);
        if (superpairs.known() != known) {
            log("Superpairs: {} buttons known, {} of them in pairs", superpairs.known(), superpairs.duplicates().size());
        }
        for (Map.Entry<Integer, SuperpairsCore.Colour> e : superpairs.colours(display).entrySet()) {
            int argb = switch (e.getValue()) {
                case GREEN -> ExperimentHighlights.GREEN;
                case YELLOW -> ExperimentHighlights.YELLOW;
                case RED -> ExperimentHighlights.RED;
            };
            ExperimentHighlights.mark(e.getKey(), argb);
        }
    }

    private static String nameOf(ItemStack stack) {
        return stack == null || stack.isEmpty() ? "" : stack.getHoverName().getString();
    }

    /** Ein Klick auf einen Platz (aus ExperimentClickMixin, vor dem Senden an den Server): true sperrt ihn */
    public static boolean onSlotClick(AbstractContainerScreen<?> screen, Slot slot) {
        if (slot == null || trackedId < 0) return false;
        AbstractContainerMenu menu = screen.getMenu();
        if (menu.containerId != trackedId) return false;
        // Nur das Fenster selbst, nicht das Inventar des Spielers darunter
        if (slot.index >= menu.slots.size() - PLAYER_SLOTS) return false;
        return switch (kind) {
            case CHRONOMATRON -> clickChronomatron(slot);
            case ULTRASEQUENCER -> clickUltrasequencer(slot);
            case SUPERPAIRS -> clickSuperpairs(slot);
            default -> false;
        };
    }

    private static boolean clickChronomatron(Slot slot) {
        if (!FeatureGate.experimentChronomatron()) return false;
        String expected = chronomatron.nextColour();
        ChronomatronCore.Verdict verdict = chronomatron.onClick(colourOf(slot.getItem()));
        boolean wrong = verdict == ChronomatronCore.Verdict.WRONG;
        boolean block = shouldBlock(wrong, FeatureGate.experimentsBlock());
        if (wrong) {
            log("Chronomatron: wrong click on slot {} ({}), next is {}{}", slot.index, colourOf(slot.getItem()), expected, block ? " - blocked" : "");
        } else if (verdict == ChronomatronCore.Verdict.CORRECT && chronomatron.state() == ChronomatronCore.State.END) {
            log("Chronomatron: round finished");
        }
        return block;
    }

    private static boolean clickUltrasequencer(Slot slot) {
        if (!FeatureGate.experimentUltrasequencer()) return false;
        int expected = ultrasequencer.nextSlot();
        UltrasequencerCore.State state = ultrasequencer.state();
        UltrasequencerCore.Verdict verdict = ultrasequencer.onClick(slot.index);
        boolean wrong = verdict == UltrasequencerCore.Verdict.WRONG;
        boolean block = shouldBlock(wrong, FeatureGate.experimentsBlock());
        if (wrong) {
            log("Ultrasequencer: wrong click on slot {} (state {}), next is slot {}{}", slot.index, state, expected, block ? " - blocked" : "");
        }
        return block;
    }

    /** Superpairs: Beim Suchen ist jeder Klick erlaubt; hier wird nur gemerkt, welcher Platz angeklickt wurde */
    private static boolean clickSuperpairs(Slot slot) {
        if (FeatureGate.experimentSuperpairs()) superpairs.onClick(slot.index);
        return false;
    }
}
