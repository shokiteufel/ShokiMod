package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.util.ItemNames;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.minecraft.client.Minecraft;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sack overview: der Voll-Scan ueber die Mod SkyBlockPv ({@code /pv}, Reiter "Sacks"), seit 2.9.20.
 *
 * <p>Wunsch des Users (4.12.): "wenn ich mit der Profile-View-Mod /pv nutze, seh ich die ganzen Sack-Inhalte, und jeder nutzt diese Mod - kannst du die Infos davon nehmen? (ohne selber PV
 * einzubauen, nur sagen: /pv for full scan)". SkyBlockPv (Meowdding, {@code me.owdding.skyblockpv}) holt die Profildaten aus der Hypixel-API und zeigt sie in eigenen Fenstern; das Fenster
 * "Sacks" ist {@code SacksScreen} mit der oeffentlichen Methode {@code getRawInventory()}: Kennung des Gegenstands zu Anzahl, alle Saecke zusammen (am Jar von 1.8.9 mit javap
 * nachgesehen). Dazu liefert {@code BasePvScreen.getProfile()} das angezeigte Profil mit {@code getId()}, {@code getUserId()} und {@code isOwnProfile()}.
 *
 * <p>Die Mod haengt nicht an SkyBlockPv: Es gibt keinen Verweis auf dessen Klassen, nur Reflexion auf die Namen oben, und das erst, wenn das offene Fenster genau diese Klasse ist. Fehlt die
 * Mod oder passt ein Name nicht mehr, passiert nichts (ein Eintrag im Log, einmal). Gemerkt wird nur das Profil des eigenen Kontos. Die Daten sind so frisch wie die der API (Hypixel haelt
 * sie ein paar Minuten); die Mod merkt sich, wann sie das Fenster gesehen hat, und {@link SackOverview} nimmt je Gegenstand den neueren Stand: einen Sack, den man danach selbst oeffnet, oder
 * den Scan.
 */
public final class PvSacks {

    /** Das Fenster "Sacks" von SkyBlockPv */
    static final String SCREEN = "me.owdding.skyblockpv.screens.windowed.tabs.inventory.SacksScreen";
    /** Die Kennung der Mod fuer den Hinweis "/pv > Sacks for a full scan" */
    static final String MOD_ID = "skyblockpv";
    /** So oft (in Ticks) wird das offene Fenster gelesen */
    private static final int SCAN_TICKS = 20;
    private static final Pattern DASHED = Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private static final Pattern PLAIN = Pattern.compile("(?<![0-9a-fA-F])[0-9a-fA-F]{32}(?![0-9a-fA-F])");

    /** Was das Fenster zeigt: die Kennung des Profils (oder null), ob es das eigene Konto ist, und die Gegenstaende mit ihrer Anzahl */
    public record Scan(String profileKey, boolean own, Map<String, Long> counts) {
    }

    private static int ticks = 0;
    private static boolean warned = false;
    private static int lastHash = 0;

    private PvSacks() {
    }

    /** Rein: Ist das das Fenster "Sacks" von SkyBlockPv? Nach dem Klassennamen, ohne die Klasse zu laden */
    static boolean isSacksScreen(Object screen) {
        return screen != null && SCREEN.equals(screen.getClass().getName());
    }

    /** Rein: Die erste UUID in einem Text ("ProfileId(id=833f3e3c-...)"), klein geschrieben und mit Strichen; auch eine ohne Striche (32 Zeichen) wird erkannt; sonst null */
    static String uuidIn(String text) {
        if (text == null) return null;
        Matcher dashed = DASHED.matcher(text);
        if (dashed.find()) return dashed.group().toLowerCase(Locale.ROOT);
        Matcher plain = PLAIN.matcher(text);
        if (plain.find()) {
            String h = plain.group().toLowerCase(Locale.ROOT);
            return h.substring(0, 8) + "-" + h.substring(8, 12) + "-" + h.substring(12, 16) + "-" + h.substring(16, 20) + "-" + h.substring(20);
        }
        return null;
    }

    /** Rein: Der Farbcode zur Seltenheit ("LEGENDARY" -> "§6"); unbekannt gilt als gewoehnlich (weiss) */
    static String colourOfTier(String tier) {
        if (tier == null) return "§f";
        return switch (tier.toUpperCase(Locale.ROOT)) {
            case "UNCOMMON" -> "§a";
            case "RARE" -> "§9";
            case "EPIC" -> "§5";
            case "LEGENDARY" -> "§6";
            case "MYTHIC" -> "§d";
            case "DIVINE" -> "§b";
            case "SPECIAL", "VERY_SPECIAL" -> "§c";
            default -> "§f";
        };
    }

    /** Rein: Ein lesbarer Name aus der Kennung, wenn Hypixels Liste sie nicht kennt: "ENCHANTED_RAW_SALMON" -> "Enchanted Raw Salmon" */
    static String prettify(String id) {
        if (id == null || id.isBlank()) return "";
        StringBuilder out = new StringBuilder();
        for (String word : id.split("_")) {
            if (word.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(word.charAt(0)).append(word.substring(1).toLowerCase(Locale.ROOT));
        }
        return out.toString();
    }

    /**
     * Rein: Die Posten zu den Anzahlen aus dem Fenster. Edelsteine kommen je Sorte in einen Posten in ganzen Fine (Rough durch 6.400, Flawed durch 80, Fine eins zu eins - die Anzahlen der
     * API sind je Stufe), so wie Hypixels "Sell Sacks Now" sie nennt; alle anderen mit dem Namen aus Hypixels Liste ({@code nameOf}, ersatzweise aus der Kennung), der Farbe der Seltenheit
     * ({@code tierOf}) und den Kennungen fuer den Preis ({@code idsOf}). Anzahlen ab null werden uebergangen.
     */
    static List<SackOverview.Entry> entriesOf(Map<String, Long> counts, Function<String, String> nameOf, Function<String, String> tierOf, Function<String, List<String>> idsOf) {
        Map<String, Long> gems = new LinkedHashMap<>();
        List<SackOverview.Entry> out = new ArrayList<>();
        for (Map.Entry<String, Long> e : counts.entrySet()) {
            String id = e.getKey();
            long n = e.getValue() == null ? 0L : e.getValue();
            if (id == null || n <= 0) continue;
            String fine = ItemValue.fineGemId(id, null);
            if (fine != null) {
                long unit = id.startsWith("FINE_") ? ItemValue.ROUGH_PER_FINE_COUNT : id.startsWith("FLAWED_") ? 80L : 1L;
                gems.merge(fine, n * unit, Long::sum);
                continue;
            }
            String name = nameOf.apply(id);
            if (name == null || name.isBlank()) name = prettify(id);
            out.add(new SackOverview.Entry(name, colourOfTier(tierOf.apply(id)), n, idsOf.apply(id)));
        }
        for (Map.Entry<String, Long> gem : gems.entrySet()) {
            long fineCount = ItemValue.fineCountOfRough(gem.getValue());
            if (fineCount > 0) out.add(new SackOverview.Entry(ItemValue.fineGemName(gem.getKey()), "§9", fineCount, List.of(gem.getKey())));
        }
        return out;
    }

    // ------------------------------------------------------------------ Reflexion

    private static Object call(Object target, String name) throws ReflectiveOperationException {
        Method method = target.getClass().getMethod(name);
        method.setAccessible(true);
        return method.invoke(target);
    }

    private static Object callOrNull(Object target, String name) {
        try {
            return call(target, name);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /**
     * Liest das Fenster "Sacks": die Anzahlen ({@code getRawInventory}), das Profil ({@code getProfile}) mit Kennung, Besitzer und "eigenes Profil". Null, wenn die Anzahlen nicht zu lesen sind
     * (die Namen passen nicht mehr, oder die Daten sind noch nicht geladen); Besitzer und Kennung sind freiwillig: Fehlt der Besitzer, gilt {@code isOwnProfile}, fehlt auch das, ist es nicht eigen.
     */
    static Scan read(Object screen, UUID self) {
        try {
            Object raw = call(screen, "getRawInventory");
            if (!(raw instanceof Map<?, ?> map)) return null;
            Map<String, Long> counts = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : map.entrySet()) {
                if (e.getKey() instanceof String id && e.getValue() instanceof Number n && n.longValue() > 0) counts.merge(id, n.longValue(), Long::sum);
            }
            String key = null;
            boolean own = false;
            Object profile = callOrNull(screen, "getProfile");
            if (profile != null) {
                Object id = callOrNull(profile, "getId");
                key = id == null ? null : uuidIn(String.valueOf(id));
                Object user = callOrNull(profile, "getUserId");
                own = user instanceof UUID u ? u.equals(self) : Boolean.TRUE.equals(callOrNull(profile, "isOwnProfile"));
            }
            return new Scan(key, own, counts);
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!warned) {
                warned = true;
                ShokiMod.LOGGER.warn("[SackOverview] could not read the sacks of the /pv window: {}", e.toString());
            }
            return null;
        }
    }

    // ------------------------------------------------------------------ Tick

    /** Ist das offene Fenster das "Sacks" von SkyBlockPv, wird es alle zwanzig Ticks gelesen und, wenn es das eigene Profil zeigt und sich etwas geaendert hat, an {@link SackOverview} gegeben */
    public static void tick(Minecraft client) {
        if (client.player == null || !FeatureGate.sackOverview()) return;
        Object screen = client.gui.screen();
        if (!isSacksScreen(screen)) {
            ticks = 0;
            return;
        }
        if (ticks > 0) {
            ticks--;
            return;
        }
        ticks = SCAN_TICKS;
        Scan scan = read(screen, client.player.getUUID());
        if (scan == null || scan.counts().isEmpty() || !scan.own()) return;
        int hash = scan.counts().hashCode();
        if (hash == lastHash && SackOverview.scanAgeMillis(System.currentTimeMillis()) >= 0) return;
        lastHash = hash;
        List<SackOverview.Entry> entries = entriesOf(scan.counts(), id -> {
            try {
                return ItemNames.displayName(id);
            } catch (RuntimeException e) {
                return null;
            }
        }, id -> {
            try {
                return ItemNames.tier(id);
            } catch (RuntimeException e) {
                return null;
            }
        }, SkyBlockItems::priceCandidates);
        SackOverview.importScan(scan.profileKey(), entries, System.currentTimeMillis());
    }
}
