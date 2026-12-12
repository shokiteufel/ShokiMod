package com.shokiteufel.shokimod.paket.anschluss;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.paket.PaketBus;
import com.shokiteufel.shokimod.paket.PaketKopf;
import com.shokiteufel.shokimod.paket.PaketPhase;
import com.shokiteufel.shokimod.paket.kern.Ereignis;
import com.shokiteufel.shokimod.paket.kern.Kern;
import com.shokiteufel.shokimod.paket.kern.KernProtokoll;
import com.shokiteufel.shokimod.paket.kern.PetItems;
import com.shokiteufel.shokimod.paket.kern.Stapel;
import com.shokiteufel.shokimod.paket.zustand.PaketAnsicht;
import com.shokiteufel.shokimod.paket.zustand.PaketZustaende;
import com.shokiteufel.shokimod.scanner.ItemChanges;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.HashedStack;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerInventoryPacket;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.network.protocol.game.ServerboundChatCommandSignedPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

/**
 * Connection of the packet core to the {@link PaketBus}: the only place that knows Minecraft packets for the inventory. Translates them into
 * neutral {@link Ereignis}se; what the {@link Kern} reads from them goes to the profit tracker ({@link ItemChanges#zugang}) and into the
 * log ({@link KernProtokoll}, file {@code logs/shokimod-kern.jsonl}, off by default: switch in the Logs tab or
 * {@code -Dshokimod.kern.protokoll=an}).
 *
 * <p>The core is the only source for finds from the inventory. {@code -Dshokimod.paketzugaenge=aus} turns it off (then nothing
 * from the inventory is counted). Needs {@link PaketZustaende} (chat and world change). Only on the main thread (the bus calls there).
 */
public final class KernAnschluss {
    private static final Kern KERN = new Kern();
    private static boolean aus;
    private static boolean initialisiert;
    private static boolean playerInventoryGemeldet;

    private KernAnschluss() {
    }

    public static Kern kern() {
        return KERN;
    }

    static boolean ausgeschaltet(String wert) {
        return wert != null && "aus".equalsIgnoreCase(wert.trim());
    }

    /** Once at startup, after {@link PaketZustaende#init()}. */
    public static void init() {
        if (initialisiert) {
            return;
        }
        aus = ausgeschaltet(System.getProperty("shokimod.paketzugaenge"));
        if (aus) {
            ShokiMod.LOGGER.warn("[Kern] -Dshokimod.paketzugaenge=aus: the profit tracker gets no finds from the inventory");
            return;
        }
        initialisiert = true;
        PaketBus.init();
        protokollAbgleichen();
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (++protokollTakt >= 20) {
                protokollTakt = 0;
                protokollAbgleichen();
            }
        });
        ItemChanges.verbinden(KERN);
        KERN.hoeren(new Kern.Hoerer() {
            @Override
            public void zugang(Kern.Zugang z) {
                KernProtokoll.neu(z);
                ItemChanges.zugang(z);
            }

            @Override
            public void abgang(Kern.Abgang a) {
                KernProtokoll.neu(a);
            }
        });
        anmelden();
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            KernProtokoll.summe();
            KERN.bei(new Ereignis.Welt(PaketBus.laufendeNummer()));
        });
        ShokiMod.LOGGER.info("[Kern] Packet core is running, log: {}", KernProtokoll.an() ? KernProtokoll.datei() : "off (switch in the Logs tab)");
    }

    private static int protokollTakt;

    // ------------------------------------------------------------------ Demand

    /** The question whether anyone needs the finds from the inventory; only tests replace it */
    private static java.util.function.BooleanSupplier bedarfFrage = com.shokiteufel.shokimod.data.FeatureGate::itemChanges;
    private static boolean bedarfLief;

    /**
     * Does anyone need the finds from the inventory (Profit Tracker, rare loot inventory monitoring, mineshaft balance)? Only then does the core
     * compute along: By default all of it is off, and then an inventory packet costs nothing. When demand switches on, the core starts fresh and fills
     * its mirror from your own inventory (otherwise the whole inventory would count as new); when it switches off, the buffered data is discarded.
     */
    static boolean bedarf() {
        boolean soll = bedarfFrage.getAsBoolean();
        if (soll != bedarfLief) {
            bedarfLief = soll;
            if (soll) {
                anlaufen();
            } else {
                ItemChanges.verwerfen();
            }
        }
        return soll;
    }

    private static void anlaufen() {
        ItemChanges.verwerfen();
        KERN.uhr(System.nanoTime());
        List<Stapel> lokal = new ArrayList<>();
        Minecraft client = Minecraft.getInstance();
        if (client != null && client.player != null && client.player.inventoryMenu != null) {
            for (net.minecraft.world.inventory.Slot platz : client.player.inventoryMenu.slots) {
                lokal.add(stapel(platz.getItem()));
            }
        }
        spiegelFuellen(KERN, PaketBus.laufendeNummer(), lokal);
        ShokiMod.LOGGER.info("[Kern] the finds of the inventory are needed now - the core starts with {} slots read from the inventory", lokal.size());
    }

    /**
     * Resets the core and gives it the state of the player inventory (container 0) as the starting point: what is already in the inventory is not an
     * addition. Without slots (not in a world) it stays at the reset; the next full contents then provide the starting state.
     */
    static void spiegelFuellen(Kern kern, long nr, List<Stapel> lokal) {
        kern.bei(new Ereignis.Welt(nr));
        if (!lokal.isEmpty()) {
            kern.bei(new Ereignis.Inhalt(nr, 0, lokal));
        }
    }

    /** For tests only: replaces the demand question (null = the settings again) and resets the state */
    static void bedarfFuerTests(java.util.function.BooleanSupplier frage) {
        bedarfFrage = frage != null ? frage : com.shokiteufel.shokimod.data.FeatureGate::itemChanges;
        bedarfLief = false;
    }

    /** Keeps the log in line with the switch in the Logs tab (off by default): on = file open, off = closed. */
    static void protokollAbgleichen() {
        boolean soll = com.shokiteufel.shokimod.data.ModConfig.INSTANCE.logs.kernLog
                || "an".equalsIgnoreCase(System.getProperty("shokimod.kern.protokoll", "").trim());
        if (soll && !KernProtokoll.an()) {
            KernProtokoll.init(FabricLoader.getInstance().getGameDir().resolve("logs").resolve("shokimod-kern.jsonl"));
        } else if (!soll && KernProtokoll.an()) {
            KernProtokoll.summe();
            KernProtokoll.schliessen();
        }
    }

    /** An event to the core, with the clock of the tap. */
    private static void bei(PaketKopf kopf, Ereignis e) {
        KERN.uhr(kopf.nanos());
        KERN.bei(e);
        // The packet tick closes drop lines whose slot update was waited for in vain
        ItemChanges.takt(kopf.laufendeNummer(), kopf.nanos());
    }

    /** A subscriber of the core: runs only when someone needs the finds (see {@link #bedarf}) */
    private static <P extends net.minecraft.network.protocol.Packet<?>> void abo(Class<P> typ, PaketPhase phase, String name,
                                                                                  com.shokiteufel.shokimod.paket.PaketAbonnent<? super P> abonnent) {
        PaketBus.abonnieren(typ, phase, name, (p, k) -> {
            if (bedarf()) {
                abonnent.bei(p, k);
            }
        });
    }

    static void anmelden() {
        abo(ClientboundOpenScreenPacket.class, PaketPhase.VOR, "Core menu open",
                (p, k) -> bei(k, new Ereignis.MenueAuf(k.laufendeNummer(), p.getContainerId(), p.getTitle().getString())));
        abo(ClientboundContainerClosePacket.class, PaketPhase.VOR, "Core menu closed",
                (p, k) -> bei(k, new Ereignis.MenueZu(k.laufendeNummer(), p.getContainerId())));
        abo(ServerboundContainerClosePacket.class, PaketPhase.VOR, "Core menu closed (own)",
                (p, k) -> bei(k, new Ereignis.MenueZu(k.laufendeNummer(), p.getContainerId())));
        abo(ServerboundContainerClickPacket.class, PaketPhase.VOR, "Kern Klick", KernAnschluss::klick);
        abo(ServerboundChatCommandPacket.class, PaketPhase.VOR, "Kern Befehl",
                (p, k) -> bei(k, new Ereignis.Befehl(k.laufendeNummer())));
        abo(ServerboundChatCommandSignedPacket.class, PaketPhase.VOR, "Kern Befehl (signiert)",
                (p, k) -> bei(k, new Ereignis.Befehl(k.laufendeNummer())));
        abo(ClientboundContainerSetSlotPacket.class, PaketPhase.VOR, "Kern Platz",
                (p, k) -> bei(k, new Ereignis.Platz(k.laufendeNummer(), p.getContainerId(), p.getSlot(), stapel(p.getItem(), p.getContainerId() == 0))));
        abo(ClientboundContainerSetContentPacket.class, PaketPhase.VOR, "Kern Inhalt", KernAnschluss::inhalt);
        abo(ClientboundEntityEventPacket.class, PaketPhase.VOR, "Kern Mob-Tod", KernAnschluss::ereignis);
        abo(ClientboundAddEntityPacket.class, PaketPhase.VOR, "Kern Item-Entity", KernAnschluss::entitaet);
        abo(ClientboundTakeItemEntityPacket.class, PaketPhase.VOR, "Kern Aufsammeln", KernAnschluss::aufsammeln);
        abo(ClientboundSetPlayerInventoryPacket.class, PaketPhase.VOR, "Core player inventory (only reported)", (p, k) -> {
            // Hypixel does not use this packet in any recording; its slot numbers differ from container 0, therefore not processed
            if (!playerInventoryGemeldet) {
                playerInventoryGemeldet = true;
                ShokiMod.LOGGER.warn("[Kern] SetPlayerInventory seen (slot {}), the core does not evaluate it yet", p.slot());
            }
        });
        PaketZustaende.chatHoeren((klartext, inhalt, kopf) -> {
            if (!bedarf()) {
                return;
            }
            bei(kopf, new Ereignis.Chat(kopf.laufendeNummer(), klartext));
            ItemChanges.chat(inhalt, klartext, kopf.nanos(), kopf.laufendeNummer());
        });
        PaketZustaende.weltHoeren((weltart, zwischenwelt, neueWelt, kopf) -> {
            if (neueWelt && bedarf()) {
                bei(kopf, new Ereignis.Welt(kopf.laufendeNummer()));
            }
        });
    }

    // ------------------------------------------------------------------ Translating

    static Stapel stapel(ItemStack s) {
        return stapel(s, true);
    }

    /**
     * @param eigenesInventar whether the stack comes from the player's inventory (window 0). Only there is its name color the rarity:
     *                        A menu colors names to its own taste, and the first color the tracker remembered then stayed
     *                        wrong in the box forever (Gold Ingot in cyan, user 20.11.)
     */
    static Stapel stapel(ItemStack s, boolean eigenesInventar) {
        if (s == null || s.isEmpty()) {
            return Stapel.LEER;
        }
        String vanilla = BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
        String id = ItemChanges.countedId(s);
        String uuid = null;
        if (id != null) {
            if (eigenesInventar) {
                ItemChanges.beobachte(id, s);
            }
            // The core recognizes pet items by the last line of the description ("LEGENDARY PET ITEM"); read once per ID
            if (PetItems.lesenNoetig(id)) {
                ItemLore lore = s.get(DataComponents.LORE);
                if (lore != null && !lore.lines().isEmpty()) {
                    PetItems.pruefen(id, lore.lines().get(lore.lines().size() - 1).getString());
                }
            }
            CustomData daten = s.get(DataComponents.CUSTOM_DATA);
            if (daten != null) {
                String u = com.shokiteufel.shokimod.util.SkyBlockItems.uuidOf(daten);
                uuid = u.isEmpty() ? null : u;
            }
        }
        return new Stapel(id, vanilla, s.getHoverName().getString(), s.getCount(), uuid);
    }

    private static Ereignis.Kurz kurz(HashedStack h) {
        if (h instanceof HashedStack.ActualItem a) {
            return new Ereignis.Kurz(BuiltInRegistries.ITEM.getKey(a.item().value()).toString(), a.count());
        }
        return Ereignis.Kurz.LEER;
    }

    private static void klick(ServerboundContainerClickPacket p, PaketKopf kopf) {
        if (p.containerId() != 0 && !KERN.offen(p.containerId())) {
            return;
        }
        Map<Integer, Ereignis.Kurz> geaendert = new HashMap<>();
        for (Int2ObjectMap.Entry<HashedStack> e : p.changedSlots().int2ObjectEntrySet()) {
            geaendert.put(e.getIntKey(), kurz(e.getValue()));
        }
        bei(kopf, new Ereignis.Klick(kopf.laufendeNummer(), p.containerId(), p.slotNum(), p.containerInput().name(), geaendert, kurz(p.carriedItem())));
    }

    private static void inhalt(ClientboundContainerSetContentPacket p, PaketKopf kopf) {
        List<ItemStack> items = p.items();
        List<Stapel> liste = new ArrayList<>(items.size());
        for (ItemStack s : items) {
            liste.add(stapel(s, p.containerId() == 0));
        }
        bei(kopf, new Ereignis.Inhalt(kopf.laufendeNummer(), p.containerId(), liste));
    }

    private static void ereignis(ClientboundEntityEventPacket p, PaketKopf kopf) {
        if (p.getEventId() != 3) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            return;
        }
        Entity tier = p.getEntity(client.level);
        // A player, an armor stand (name tag, health bar) or an unknown entity drops nothing
        if (tier instanceof LivingEntity && !(tier instanceof Player) && !(tier instanceof ArmorStand)) {
            bei(kopf, new Ereignis.MobTod(kopf.laufendeNummer(), tier.getId()));
        }
    }

    private static void entitaet(ClientboundAddEntityPacket p, PaketKopf kopf) {
        if (PaketAnsicht.istItemEntity(p)) {
            bei(kopf, new Ereignis.ItemEntity(kopf.laufendeNummer(), p.getId()));
        }
    }

    private static void aufsammeln(ClientboundTakeItemEntityPacket p, PaketKopf kopf) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null && p.getPlayerId() == client.player.getId()) {
            bei(kopf, new Ereignis.Aufsammeln(kopf.laufendeNummer(), p.getItemId()));
        }
    }
}
