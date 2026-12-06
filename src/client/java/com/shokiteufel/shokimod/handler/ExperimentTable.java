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

import java.util.List;
import java.util.regex.Pattern;

/**
 * Die Helfer fuer die Spiele am Experimentation Table (Wunsch des Users, 6.12.: ein eigener Solver fuer 26.3, der perfekt funktioniert und falsche Klicks sperrt; Vorbild
 * SkyHanni "Chronomatron and Ultrasequencer helpers" und Skyblocker). Hier laeuft, was alle Spiele teilen: welches Fenster offen ist, die Plaetze aus den Paketen, das
 * Markieren und das Sperren falscher Klicks. Die Regeln je Spiel stehen in ihrem Zustandsautomaten ({@link ChronomatronCore}).
 *
 * <p>Die Plaetze kommen aus den Paketen (der Bus der Mod, Haupt-Thread, vor der Bearbeitung durch das Spiel), nicht aus einer Abtastung je Tick: Das Aufleuchten einer Farbe
 * im Chronomatron dauert nur kurz, und der genaue Augenblick, in dem ein Platz glaenzt oder aufhoert, ist der Inhalt des Spiels.
 */
public final class ExperimentTable {

    private static final Pattern CHRONOMATRON_TITLE = Pattern.compile("^Chronomatron \\(\\w+\\)$");
    /** Das Inventar des Spielers unter dem Fenster: so viele Plaetze (drei Reihen und die Schnellleiste) */
    private static final int PLAYER_SLOTS = 36;
    /** Wie viele Zeilen das Protokoll je Fenster hoechstens schreibt */
    private static final int LOG_MAX = 14;

    private static final ChronomatronCore chronomatron = new ChronomatronCore();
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

    /** Soll ein Klick gesperrt werden? Nur ein falscher Klick, und nur wenn die Sperre an ist */
    static boolean shouldBlock(ChronomatronCore.Verdict verdict, boolean blockEnabled) {
        return blockEnabled && verdict == ChronomatronCore.Verdict.WRONG;
    }

    /** Die Farbe eines Stuecks aus seinem Namen im Register (leere Plaetze und alles andere: null) */
    static String colourOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        return ChronomatronCore.colourOf(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath());
    }

    // ------------------------------------------------------------------ Anbindung

    /** Beim Start der Mod anmelden (nach PaketBus.init): die Plaetze des Fensters und der Takt */
    public static void init() {
        PaketBus.abonnieren(ClientboundContainerSetSlotPacket.class, PaketPhase.VOR, "Experiment Platz",
                (p, k) -> onSlot(p.getContainerId(), p.getSlot(), p.getItem()));
        PaketBus.abonnieren(ClientboundContainerSetContentPacket.class, PaketPhase.VOR, "Experiment Inhalt", (p, k) -> {
            if (!FeatureGate.experiments()) return;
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
    private static boolean ensureTracked(int containerId) {
        if (containerId == trackedId) return true;
        Minecraft client = Minecraft.getInstance();
        AbstractContainerScreen<?> screen = screenWithId(client, containerId);
        if (screen == null) return false;
        String title = screen.getTitle().getString();
        if (!isChronomatronTitle(title) || !FeatureGate.experimentChronomatron()) return false;
        trackedId = containerId;
        logged = 0;
        chronomatron.start(ChronomatronCore.singleRowTitle(title));
        log("Chronomatron: window opened (container {}, {})", containerId, ChronomatronCore.singleRowTitle(title) ? "one row" : "two rows");
        return true;
    }

    private static void stop() {
        if (trackedId < 0) return;
        trackedId = -1;
        chronomatron.reset();
        ExperimentHighlights.clear();
    }

    private static void log(String message, Object... args) {
        if (logged >= LOG_MAX) return;
        logged++;
        ShokiMod.LOGGER.info("[Experiments] " + message, args);
    }

    private static void onSlot(int containerId, int slot, ItemStack stack) {
        if (!FeatureGate.experimentChronomatron() || containerId == 0 || !ensureTracked(containerId)) return;
        ChronomatronCore.State before = chronomatron.state();
        int known = chronomatron.colours().size();
        chronomatron.onSlot(slot, colourOf(stack), stack != null && stack.hasFoil(), stack == null ? "" : stack.getHoverName().getString());
        if (chronomatron.state() != before) {
            log("Chronomatron: {} -> {} ({} colours known)", before, chronomatron.state(), chronomatron.colours().size());
        } else if (chronomatron.colours().size() != known) {
            log("Chronomatron: colour list now {}", chronomatron.colours());
        }
    }

    /** Einmal je Tick: Fenster zu oder anderes Fenster - alles vergessen; sonst die Plaetze der naechsten Farbe markieren */
    private static void tick(Minecraft client) {
        if (trackedId < 0) return;
        AbstractContainerScreen<?> screen = screenWithId(client, trackedId);
        if (screen == null || !FeatureGate.experimentChronomatron()) {
            stop();
            return;
        }
        ExperimentHighlights.clear();
        String next = chronomatron.nextColour();
        if (next == null) return;
        AbstractContainerMenu menu = screen.getMenu();
        int top = menu.slots.size() - PLAYER_SLOTS;
        List<Slot> slots = menu.slots;
        for (int i = 0; i < top && i < slots.size(); i++) {
            if (next.equals(colourOf(slots.get(i).getItem()))) ExperimentHighlights.mark(slots.get(i).index, ExperimentHighlights.GREEN);
        }
    }

    /** Ein Klick auf einen Platz (aus ExperimentClickMixin, vor dem Senden an den Server): true sperrt ihn */
    public static boolean onSlotClick(AbstractContainerScreen<?> screen, Slot slot) {
        if (slot == null || trackedId < 0 || !FeatureGate.experimentChronomatron()) return false;
        AbstractContainerMenu menu = screen.getMenu();
        if (menu.containerId != trackedId) return false;
        // Nur das Fenster selbst, nicht das Inventar des Spielers darunter
        if (slot.index >= menu.slots.size() - PLAYER_SLOTS) return false;
        String expected = chronomatron.nextColour();
        ChronomatronCore.Verdict verdict = chronomatron.onClick(colourOf(slot.getItem()));
        boolean block = shouldBlock(verdict, FeatureGate.experimentsBlock());
        if (verdict == ChronomatronCore.Verdict.WRONG) {
            log("Chronomatron: wrong click on slot {} ({}), next is {}{}", slot.index, colourOf(slot.getItem()), expected, block ? " - blocked" : "");
        } else if (verdict == ChronomatronCore.Verdict.CORRECT && chronomatron.state() == ChronomatronCore.State.END) {
            log("Chronomatron: round finished");
        }
        return block;
    }
}
