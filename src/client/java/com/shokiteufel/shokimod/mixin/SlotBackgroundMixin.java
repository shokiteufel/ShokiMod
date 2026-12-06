package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.handler.AuctionDuration;
import com.shokiteufel.shokimod.handler.BazaarCustomIcons;
import com.shokiteufel.shokimod.handler.ChocolateFactory;
import com.shokiteufel.shokimod.handler.BookLevels;
import com.shokiteufel.shokimod.handler.HeartPerks;
import com.shokiteufel.shokimod.handler.HuntingBoxValue;
import com.shokiteufel.shokimod.handler.PetLevelNumbers;
import com.shokiteufel.shokimod.handler.SackOverview;
import com.shokiteufel.shokimod.handler.SackValue;
import com.shokiteufel.shokimod.handler.StatsTuning;
import com.shokiteufel.shokimod.handler.ShopValues;
import com.shokiteufel.shokimod.handler.TrashBooks;
import com.shokiteufel.shokimod.handler.VisitorWindow;
import com.shokiteufel.shokimod.handler.WindowHighlights;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ein Untergrund hinter dem Stueck in einem Slot - vor dem Zeichnen des Stuecks, damit es oben liegt.
 *
 * Dieselbe Stelle, die Feesh nimmt: in {@code extractSlot} der Aufruf, der das Stueck zeichnet. Sie ist in
 * 26.1, 26.2 und 26.3 dieselbe (am Bytecode nachgesehen). Der Mixin zeichnet nur und greift nicht ein.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class SlotBackgroundMixin {

    @Inject(method = "extractSlot(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/inventory/Slot;II)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;item(Lnet/minecraft/world/item/ItemStack;III)V"))
    private void shokimod$beforeItem(GuiGraphicsExtractor graphics, Slot slot, int x, int y, CallbackInfo ci) {
        TrashBooks.onSlot(graphics, slot);
        // Inventory > Bazaar: Purchase helper und Order helper markieren Plaetze des Behaelters
        WindowHighlights.onSlot(graphics, slot);
        // Inventory > NPC Shop Values: das Stueck, auf dessen Zeile in der Liste der Zeiger liegt, leuchtet auf
        ShopValues.onSlot(graphics, slot);
        // Inventory > Sack value: der Posten, auf dessen Zeile in der Liste der Zeiger liegt, leuchtet im Sack auf
        SackValue.onSlot(graphics, slot);
        // Inventory > Sack overview: im Menue "Sack of Sacks" der Knopf eines Sacks, der noch nie geoeffnet wurde, rot hinterlegt
        SackOverview.onSlot(graphics, slot);
        // Inventory > Hunting Box value: der Shard, auf dessen Zeile in der Liste der Zeiger liegt, leuchtet in der Box auf
        HuntingBoxValue.onSlot(graphics, slot);
        // Inventory > Heart perks: das farbige Feld hinter dem Perk in den Fenstern Heart of the Mountain und Heart of the Forest
        HeartPerks.onSlot(graphics, slot);
        // Experiments: im Fenster des Experimentation Table der Platz mit der naechsten Farbe
        com.shokiteufel.shokimod.handler.ExperimentHighlights.onSlot(graphics, slot);
    }

    /**
     * Nach dem Stueck, noch vor der Beschreibung: Der gesperrte Knopf im Fenster eines Besuchers wird abgedunkelt, der bessere bekommt einen Rand. Das liegt hier und nicht
     * nach dem ganzen Fenster, weil die Beschreibung (Tooltip) am Ende des Fensters gezeichnet wird - was danach kaeme, laege ueber ihrem Text (bis 2.5.15 ein graues
     * Quadrat auf "Accept Offer"). Dieselbe Methode wie oben, dieselbe Signatur (in 26.1, 26.2 und 26.3 am Bytecode nachgesehen); RETURN gibt es in jeder Methode.
     */
    @Inject(method = "extractSlot(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/inventory/Slot;II)V", at = @At("RETURN"))
    private void shokimod$afterSlot(GuiGraphicsExtractor graphics, Slot slot, int x, int y, CallbackInfo ci) {
        VisitorWindow.onSlotDrawn(graphics, slot);
        // Inventory > Bazaar > Order icons: das kleine Zeichen oben links im Platz, ueber dem Stueck
        WindowHighlights.onSlotDrawn(graphics, slot);
        // Inventory > Book level: die Stufe eines verzauberten Buches, unten rechts im Platz
        BookLevels.onSlotDrawn(graphics, slot);
        // Inventory > Pet level number: die Stufe eines Pets, das noch nicht fertig ist, unten rechts im Platz
        PetLevelNumbers.onSlotDrawn(graphics, slot);
        // Inventory > Auction duration: der Knopf fuer die laengste Zeit auf dem leeren Platz neben "Custom Duration"
        AuctionDuration.onSlotDrawn(graphics, slot);
        // Inventory > Bazaar > Custom icons: "Buy" oder "Sell" auf dem Zettel statt der Karte
        BazaarCustomIcons.onSlotDrawn(graphics, slot);
        // Inventory > Heart perks: die Stufe des Perks unten rechts im Platz
        HeartPerks.onSlotDrawn(graphics, slot);
        // Inventory > Stats tuning: die Punkte im Wert und die freien Punkte unten rechts im Platz
        StatsTuning.onSlotDrawn(graphics, slot);
        // Inventory > Chocolate Factory: die Stufe der Mitarbeiter und Upgrades unten rechts im Platz
        ChocolateFactory.onSlotDrawn(graphics, slot);
    }
}
