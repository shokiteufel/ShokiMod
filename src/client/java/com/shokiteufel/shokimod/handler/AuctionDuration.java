package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.mixin.AbstractContainerScreenAccessor;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.font.TextFieldHelper;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Auction duration (Inventory > Auction duration, seit 2.9.18): Im Fenster "Auction Duration" des Auktionshauses sitzt neben "Custom Duration" ein Knopf fuer die laengste Zeit (14 Tage).
 *
 * <p>Wunsch des Users (4.12., drei Bilder: das Fenster mit den Knoepfen bis "2 Days" und der Uhr fuer die eigene Zeit, der Tooltip von "2 Days" und der von "Duration: 14 Days"): "ist es
 * moeglich, hier noch einen Button zu platzieren, mit dem man Items fuer 14 Tage (max time) ins AH stellt? 2 Days waere der hoechste normale Button, und fuer Max muss man aktuell Custom
 * druecken und auf einem Sign die Zeit eintragen".
 *
 * <p><b>Was der Klick tut:</b> Der Knopf liegt auf einem leeren Platz im Fenster, direkt neben der Uhr ("Custom Duration"), im Bild also hinter "2 Days". Ein Klick darauf gibt EINEN Klick
 * an den Server weiter, genau den, den man selbst auf die Uhr machen wuerde (so wie das Leap Menu einen Klick auf einen Kopf weitergibt); der Server oeffnet das Schild. Sobald es aufgeht,
 * schreibt die Mod "14d" hinein - nur in das Textfeld, auf dem Rechner. Bestaetigt wird nicht: Enter oder "Done" bleibt dem Spieler, damit aus einem Klick nicht mehrere Handlungen
 * am Server werden (die Regeln von Hypixel fuer Mods; vorsichtshalber so). Skyblocker fuellt Schilder mit Knoepfen auf aehnliche Art ({@code BazaarQuickQuantities}: {@code messages[0] = value}),
 * dort sitzen die Knoepfe aber im Schild selbst.
 *
 * <p><b>Woher die Plaetze kommen:</b> Die Uhr wird als Platz mit einer Uhr erkannt (vom Namen "Custom" als Rueckfall), der Knopf liegt links neben ihr, wenn der Platz leer ist, sonst rechts
 * (immer in derselben Reihe). Ist beides belegt, gibt es keinen Knopf. Der Titel muss "Auction Duration" sein.
 *
 * <p><b>Was "leer" heisst (seit 2.11.10):</b> Hypixel fuellt die freien Plaetze seiner Fenster mit Glasscheiben ohne Namen. Sie sehen leer aus (mit Resourcenpaket oder Mod gar nicht
 * zu sehen), sind aber Gegenstaende - bis 2.11.9 galt dort "kein freier Platz", und es gab keinen Knopf (Meldung des Users, 5.12.: "da ist kein Button, obwohl die Funktion an ist";
 * "wenn man draufdrueckt, taucht er kurz auf, aber es passiert nichts": Der Klick hob die Scheibe im Client kurz auf, der Platz war einen Augenblick leer, der Server stellte sie
 * wieder her). Jetzt gilt eine Glasscheibe ohne Namen als freier Platz ({@link #isFiller}); der Knopf wird ueber sie gezeichnet, und sein Tooltip ersetzt den leeren der Scheibe. Eigene Funktion, keine der 26.3-Umstellung
 * ({@link FeatureGate#auctionDuration()}), von Haus aus aus; die Tage sind einstellbar (3 bis 14).
 */
public final class AuctionDuration {

    static final String TITLE = "Auction Duration";
    static final int MIN_DAYS = 3;
    static final int MAX_DAYS = 14;
    private static final int COLUMNS = 9;
    /** So lange nach dem Klick gilt ein aufgehendes Schild als das fuer die Dauer */
    private static final long PENDING_MILLIS = 6_000L;
    /** Zwei Klicks naeher beieinander gelten als einer */
    private static final long CLICK_GAP_MILLIS = 400L;
    private static final int FILL = 0xFF5A3D00;
    private static final int FILL_HOVER = 0xFF8A5E00;
    private static final int BORDER = 0xFFFFAA00;

    /** Ein Platz im Fenster, so wie ihn die Suche nach den Plaetzen braucht: Nummer, leer?, liegt eine Uhr darin?, Name, Kennung des Gegenstands (ohne "minecraft:", "" wenn leer) */
    record Cell(int index, boolean empty, boolean clock, String name, String item) {
        /** Ohne Kennung des Gegenstands (fuer die Suche nach den Plaetzen reicht das, solange keine Glasscheibe im Spiel ist) */
        Cell(int index, boolean empty, boolean clock, String name) {
            this(index, empty, clock, name, "");
        }
    }

    private static volatile int customSlot = -1;
    private static volatile int buttonSlot = -1;
    /** Liegt auf dem Platz des Knopfes eine Fuellscheibe (statt nichts)? Im Tick gelesen, im Zeichnen nur abgefragt */
    private static volatile boolean buttonOnFiller = false;
    /** Das Zeichen auf dem Knopf und der Tooltip, gebaut wenn sich die Tage aendern - nicht in jedem Bild */
    private static int builtDays = -1;
    private static Component builtLabel = Component.empty();
    private static List<Component> builtTooltip = List.of();
    private static String lastLayoutLog = "";
    private static long pendingUntil = 0L;
    private static String pendingText = "";
    private static long lastClick = 0L;
    private static boolean signLogged = false;

    private AuctionDuration() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(AuctionDuration::tick);
        // Die Scheibe unter dem Knopf hat einen (leeren) Tooltip: Er wird durch den des Knopfes ersetzt
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> onTooltip(stack, lines));
    }

    private static int days() {
        return clampDays(ModConfig.INSTANCE.inventory.bazaarAuction.auctionDuration.days);
    }

    // ------------------------------------------------------------------ rein

    /** Rein: Ist das der Titel des Fensters "Auction Duration"? (ohne Farbcodes, ohne Gross und Klein) */
    static boolean isDurationTitle(String title) {
        return title != null && title.replaceAll("§.", "").trim().equalsIgnoreCase(TITLE);
    }

    /** Rein: Die Tage in den Bereich bringen: 3 (mehr als "2 Days") bis 14 (das Hoechste im Auktionshaus) */
    static int clampDays(int days) {
        return Math.max(MIN_DAYS, Math.min(MAX_DAYS, days));
    }

    /** Rein: Der Text fuer das Schild: "14d" */
    static String durationText(int days) {
        return clampDays(days) + "d";
    }

    /**
     * Rein: Ist das eine Fuellscheibe - eine Glasscheibe (jede Farbe, auch die glatte) ohne Namen? So fuellt Hypixel die freien Plaetze seiner Fenster. Ein Platz mit einer Scheibe, die
     * einen Namen traegt, oder mit etwas anderem ohne Namen zaehlt nicht.
     *
     * @param item die Kennung des Gegenstands ohne "minecraft:" ("black_stained_glass_pane"); null oder "" fuer nichts
     * @param name der Name im Platz (mit Farbcodes)
     */
    static boolean isFiller(String item, String name) {
        if (item == null || !item.endsWith("glass_pane")) return false;
        return name == null || name.replaceAll("§.", "").isBlank();
    }

    /** Ein Platz, auf dem der Knopf sitzen darf: leer oder eine Fuellscheibe */
    private static boolean isEmptyCell(Cell cell) {
        return cell != null && (cell.empty() || isFiller(cell.item(), cell.name()));
    }

    /** Rein: Der Platz fuer das Log: "empty" oder "<Kennung> '<Name>'" (Farbcodes weg) */
    static String describe(Cell cell) {
        if (cell == null) return "none";
        if (cell.empty()) return "empty";
        return cell.item() + " '" + (cell.name() == null ? "" : cell.name().replaceAll("§.", "")) + "'";
    }

    /**
     * Rein: Wo die Uhr ("Custom Duration") liegt und wo der Knopf hin soll: {Platz der Uhr, Platz des Knopfes}. Die Uhr ist der erste Platz mit einer Uhr, ersatzweise einer, dessen Name
     * "custom" enthaelt. Der Knopf liegt links daneben, wenn der Platz leer und in derselben Reihe ist, sonst rechts daneben; ist beides nicht frei, ist er -1. Ohne Uhr {-1, -1}.
     */
    static int[] layout(List<Cell> cells) {
        Map<Integer, Cell> byIndex = new HashMap<>();
        for (Cell cell : cells) byIndex.put(cell.index(), cell);
        int custom = -1;
        for (Cell cell : cells) {
            if (cell.clock() && !cell.empty()) {
                custom = cell.index();
                break;
            }
        }
        if (custom < 0) {
            for (Cell cell : cells) {
                if (!cell.empty() && cell.name() != null && cell.name().toLowerCase(Locale.ROOT).contains("custom")) {
                    custom = cell.index();
                    break;
                }
            }
        }
        if (custom < 0) return new int[] {-1, -1};
        int button = -1;
        int left = custom - 1;
        int right = custom + 1;
        if (custom % COLUMNS != 0 && isEmptyCell(byIndex.get(left))) button = left;
        else if (right % COLUMNS != 0 && isEmptyCell(byIndex.get(right))) button = right;
        return new int[] {custom, button};
    }

    /** Rein: Gilt ein vorgemerktes Schild noch? {@code until} ist 0, wenn keins vorgemerkt ist */
    static boolean pendingValid(long until, long now) {
        return until > 0L && now <= until;
    }

    /** Rein: Die Zeilen im Tooltip des Knopfes (mit Farbcodes) */
    static List<String> tooltipLines(int days) {
        int d = clampDays(days);
        List<String> out = new ArrayList<>();
        out.add("§a" + d + " Days");
        out.add(d == MAX_DAYS ? "§7The longest time an auction can run." : "§7An auction that runs " + d + " days.");
        out.add(" ");
        out.add("§7Opens the custom duration and types §e" + durationText(d) + "§7 for you.");
        out.add("§7Then press Enter to confirm.");
        out.add(" ");
        out.add("§eClick to pick!");
        return out;
    }

    // ------------------------------------------------------------------ Tick

    private static void tick(Minecraft client) {
        if (!FeatureGate.auctionDuration() || client.player == null || !GameState.Server.isSkyblock()
                || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)
                || !isDurationTitle(screen.getTitle().getString())) {
            customSlot = -1;
            buttonSlot = -1;
            buttonOnFiller = false;
            return;
        }
        List<Cell> cells = new ArrayList<>();
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container instanceof Inventory) continue;
            ItemStack stack = slot.getItem();
            String item = stack.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
            cells.add(new Cell(slot.index, stack.isEmpty(), stack.is(Items.CLOCK), stack.isEmpty() ? "" : stack.getHoverName().getString(), item));
        }
        int[] at = layout(cells);
        customSlot = at[0];
        buttonSlot = at[1];
        buttonOnFiller = false;
        for (Cell cell : cells) {
            if (cell.index() == at[1]) buttonOnFiller = !cell.empty();
        }
        logLayout(cells, at);
    }

    /**
     * Einmal je Aenderung ins Log: wo die Uhr liegt und wo der Knopf sitzt. Fehlt der Knopf, steht hier warum: keine Uhr gefunden (dann die belegten Plaetze mit Kennung und Namen), oder
     * kein freier Platz daneben (dann was links und rechts neben der Uhr liegt). Ein Fenster, das noch leer ist, wird nicht gemeldet.
     */
    private static void logLayout(List<Cell> cells, int[] at) {
        String summary;
        if (at[0] >= 0) {
            if (at[1] >= 0) {
                summary = "clock slot " + at[0] + ", button slot " + at[1] + (buttonOnFiller ? " (on a filler pane)" : " (empty)");
            } else {
                Cell left = null;
                Cell right = null;
                for (Cell cell : cells) {
                    if (cell.index() == at[0] - 1) left = cell;
                    if (cell.index() == at[0] + 1) right = cell;
                }
                summary = "clock slot " + at[0] + ", no free slot beside it: left " + describe(left) + ", right " + describe(right);
            }
        } else {
            StringBuilder used = new StringBuilder();
            int shown = 0;
            for (Cell cell : cells) {
                if (cell.empty()) continue;
                if (shown++ < 12) used.append(cell.index()).append('=').append(describe(cell)).append("; ");
            }
            if (shown == 0) return;
            summary = "no clock slot found in the window, " + shown + " slots hold an item: " + used;
        }
        if (!summary.equals(lastLayoutLog)) {
            lastLayoutLog = summary;
            ShokiMod.LOGGER.info("[AuctionDuration] {}", summary);
        }
    }

    // ------------------------------------------------------------------ Zeichnen

    private static List<Component> components(List<String> texts) {
        List<Component> out = new ArrayList<>(texts.size());
        for (String text : texts) out.add(Component.literal(text));
        return out;
    }

    /** Das Zeichen auf dem Knopf und den Tooltip neu bauen, wenn sich die Tage geaendert haben (selten): nie im Zeichenaufruf */
    private static void buildTexts() {
        int days = days();
        if (days == builtDays) return;
        builtLabel = Component.literal(durationText(days)).withStyle(ChatFormatting.BOLD);
        builtTooltip = components(tooltipLines(days));
        builtDays = days;
    }

    /**
     * Vom Ereignis der Tooltips: Liegt der Zeiger auf dem Knopf und ist darunter eine Fuellscheibe, bekommt der Tooltip den Text des Knopfes statt des leeren der Scheibe. Eine Liste,
     * die sich nicht aendern laesst, bleibt, wie sie ist - dann steht der Tooltip aus dem Zeichnen da.
     */
    private static void onTooltip(ItemStack stack, List<Component> lines) {
        if (!buttonOnFiller || buttonSlot < 0 || stack == null) return;
        try {
            Minecraft client = Minecraft.getInstance();
            if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
            Slot hovered = ((AbstractContainerScreenAccessor) screen).shokimod$hoveredSlot();
            if (hovered == null || hovered.index != buttonSlot || hovered.container instanceof Inventory) return;
            ItemStack under = hovered.getItem();
            if (under != stack && !ItemStack.isSameItemSameComponents(under, stack)) return;
            buildTexts();
            lines.clear();
            lines.addAll(builtTooltip);
        } catch (RuntimeException e) {
            // eine unveraenderliche Liste: der Tooltip aus dem Zeichnen bleibt
        }
    }

    private static int[] mouse(Minecraft client) {
        var window = client.getWindow();
        double sx = (double) window.getGuiScaledWidth() / window.getScreenWidth();
        double sy = (double) window.getGuiScaledHeight() / window.getScreenHeight();
        return new int[] {(int) (client.mouseHandler.xpos() * sx), (int) (client.mouseHandler.ypos() * sy)};
    }

    /**
     * Vom Einsprung gerufen, nachdem der Platz gezeichnet ist ({@code SlotBackgroundMixin}): Auf dem Platz des Knopfes steht ein goldumrandetes Feld mit "14d"; liegt der Zeiger darauf,
     * kommt der Tooltip dazu. Ohne Knopf kostet der Aufruf je Platz einen Vergleich. Nur Plaetze des Fensters, nicht die des eigenen Inventars.
     */
    public static void onSlotDrawn(GuiGraphicsExtractor graphics, Slot slot) {
        int target = buttonSlot;
        if (target < 0 || slot.index != target || slot.container instanceof Inventory) return;
        // Leer, oder eine Fuellscheibe (im Tick gelesen); etwas anderes bekommt keinen Knopf
        if (!slot.getItem().isEmpty() && !buttonOnFiller) return;
        buildTexts();
        Minecraft client = Minecraft.getInstance();
        boolean hover = client.gui.screen() instanceof AbstractContainerScreen<?> screen
                && ((AbstractContainerScreenAccessor) screen).shokimod$hoveredSlot() == slot;
        int x = slot.x;
        int y = slot.y;
        graphics.fill(x, y, x + 16, y + 16, hover ? FILL_HOVER : FILL);
        graphics.fill(x, y, x + 16, y + 1, BORDER);
        graphics.fill(x, y + 15, x + 16, y + 16, BORDER);
        graphics.fill(x, y, x + 1, y + 16, BORDER);
        graphics.fill(x + 15, y, x + 16, y + 16, BORDER);
        Font font = client.font;
        Component text = builtLabel;
        float scale = 0.75f;
        float width = font.width(text) * scale;
        graphics.pose().pushMatrix();
        graphics.pose().translate(x + (16f - width) / 2f, y + (16f - 9f * scale) / 2f);
        graphics.pose().scale(scale, scale);
        graphics.text(font, text, 0, 0, 0xFFFFFFFF, true);
        graphics.pose().popMatrix();
        if (hover) {
            int[] m = mouse(client);
            graphics.setComponentTooltipForNextFrame(font, builtTooltip, m[0], m[1]);
        }
    }

    // ------------------------------------------------------------------ Klick und Schild

    /**
     * Vom Einsprung in {@code slotClicked} gerufen (am Anfang, mit der Moeglichkeit abzubrechen): Gilt der Klick dem Knopf, wird er nicht an den Server gegeben (auf einen leeren Platz
     * gaebe es nichts zu tun), sondern ein Klick auf die Uhr, und das Schild wird vorgemerkt. Andere Klickarten auf den Knopf (Umschalt, Mitte) tun nichts. Gibt true zurueck, wenn der
     * Klick damit erledigt ist.
     */
    public static boolean onSlotClick(AbstractContainerScreen<?> screen, Slot slot, ContainerInput type) {
        if (!FeatureGate.auctionDuration()) return false;
        int target = buttonSlot;
        int custom = customSlot;
        if (target < 0 || custom < 0 || slot == null || slot.index != target || slot.container instanceof Inventory) return false;
        if (type != ContainerInput.PICKUP) return true;
        long now = System.currentTimeMillis();
        Minecraft client = Minecraft.getInstance();
        if (now - lastClick < CLICK_GAP_MILLIS || client.player == null || client.gameMode == null) return true;
        lastClick = now;
        pendingUntil = now + PENDING_MILLIS;
        pendingText = durationText(days());
        com.shokiteufel.shokimod.util.ModSound.playUi(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f, 1.0f);
        client.gameMode.handleContainerInput(screen.getMenu().containerId, custom, 0, ContainerInput.PICKUP, client.player);
        return true;
    }

    /**
     * Vom Einsprung in {@code AbstractSignEditScreen.init} gerufen (am Ende): Ist ein Schild vorgemerkt und der Klick noch keine sechs Sekunden her, steht danach "14d" im Textfeld (eine
     * vorhandene Zeile wird ersetzt, der Cursor steht dahinter). Bestaetigt wird nicht. Das vorgemerkte Schild gilt nur fuer das naechste Schild.
     */
    public static void onSignOpened(String[] messages, TextFieldHelper field) {
        long until = pendingUntil;
        if (until == 0L) return;
        pendingUntil = 0L;
        if (!pendingValid(until, System.currentTimeMillis()) || !FeatureGate.auctionDuration() || field == null) return;
        // Einmal ins Log: die vier Zeilen des Schildes - so sieht man, ob es wirklich das fuer die Dauer war
        if (!signLogged) {
            signLogged = true;
            ShokiMod.LOGGER.info("[AuctionDuration] sign lines: {}", Arrays.toString(messages));
        }
        field.selectAll();
        field.insertText(pendingText);
    }

    /** Nur fuer Pruefungen */
    static int buttonSlotForTest() {
        return buttonSlot;
    }
}
