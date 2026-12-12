package com.shokiteufel.shokimod.chat;

import net.minecraft.network.chat.Component;
import com.shokiteufel.shokimod.data.ModConfig.ChatTabCategory;
import com.shokiteufel.shokimod.data.ModConfig.RareDropMessagesCategory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chat > Rare Drop Messages: the messages about rare pets and books become more precise.
 *
 * <ul>
 * <li><b>Pet Drop Rarity</b>: "PET DROP! Baby Yeti" becomes "PET DROP! EPIC Baby Yeti" (the rarity is in the colour of the name, now also as a word); the same
 * for "You caught a [Lvl 1] Squid", "You claimed a Tarantula Pet!", "... has obtained [Lvl 1] Bal" and Oringo's list. An "a" before it becomes "an" if the
 * word starts with a vowel.</li>
 * <li><b>Enchanted Book Name</b>: In "RARE DROP! Enchanted Book" the name of the enchantment ("Angler VI") is shown instead of "Enchanted Book".</li>
 * <li><b>Missing Enchanted Book Message</b>: If a slayer book enters the inventory without Hypixel writing a line, the mod writes "RARE DROP! Smite VII".</li>
 * </ul>
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code RareDropMessages}). From there come the rules: the five messages with the pet, the colour of the name as
 * rarity (white, green, blue, purple, gold, pink ...), the list of slayer books (Smite VI/VII, Ender Slayer VI/VII, Mana Steal I, Smarty Pants I, Bane of
 * Arthropods VI, Critical VI, Fire Aspect III, Ultimate Reiterate I), the window of one second in which a line counts as "recent", and no message in the
 * Dark Auction, the Dungeon Hub, the Catacombs and Kuudra. The implementation is our own work: Java, the patterns run against the plain text, the rarity comes from
 * the style of the pet name ({@link StyledText}).
 *
 * <p>Deviations: (1) SkyHanni changes the already shown line afterwards; that does not exist here. Therefore the line "RARE DROP! Enchanted Book" is held back:
 * if a book is added to the inventory within one and a half seconds, the line is shown with the name of this book, otherwise unchanged after 1.5 seconds.
 * (2) SkyHanni requires both switches at once for the name and for the missing message (the check at the start of {@code onItemAdd}); here each switch works on its own.
 * (3) SkyHanni appends the "User Luck" to the missing message; that does not exist here.
 */
final class RareDropMessages {

    // ---- Pet Drop Rarity ----

    private static final Pattern[] PET = {
            Pattern.compile("(?<start>PET DROP! )(?<petName>[^(.]+)(?<end>(?: .*)?)"),
            Pattern.compile("(?<start>.? ?(?:GOOD|GREAT|OUTSTANDING) CATCH! You caught a \\[Lvl 1] )(?<petName>[^(.]+)(?<end>.*)"),
            Pattern.compile("(?<start>You claimed a )(?<petName>[^(.]+)(?<end>.*You can manage your Pets.*)"),
            Pattern.compile("(?<start>.*has obtained \\[Lvl 1] )(?<petName>[^(.]+)(?<end>.*)"),
            Pattern.compile("(?<start>\\[NPC] Oringo: ✆ • )(?<petName>[^(.]+)(?<end> Pet)"),
    };

    // ---- Enchanted Book Name ----

    /** "RARE DROP! Enchanted Book (+208% ✯ Magic Find)" - the bracket is the sign for Magic Find, the pattern accepts any */
    private static final Pattern BOOK = Pattern.compile("RARE DROP! Enchanted Book(?: \\(\\+\\d+%? \\S+ Magic Find\\))?.*");

    private static final Set<String> SLAYER_BOOKS = Set.of("Smite VI", "Smite VII", "Ender Slayer VI", "Ender Slayer VII", "Mana Steal I",
            "Smarty Pants I", "Bane of Arthropods VI", "Critical VI", "Fire Aspect III", "Reiterate I");

    /** In these areas there is no message for a book that enters the inventory (it is bought there or belongs to the run) */
    private static final Set<String> IGNORED_AREAS = Set.of("dark auction", "dungeon hub", "catacombs", "kuudra's hollow", "kuudra");

    /** This is how long the held-back line waits for its book */
    static final long BOOK_WAIT_MS = 1500L;
    /** This is how long a "RARE DROP!" line counts as recent (SkyHanni: one second) */
    static final long RECENT_MS = 1000L;
    /** How often the inventory is read while a line is waiting / only for observing */
    static final long SCAN_WAITING_MS = 100L;
    static final long SCAN_WATCHING_MS = 500L;

    private StyledText bookLine = null;
    private long bookAt = 0L;
    private Map<String, Integer> bookBefore = Map.of();

    private Map<String, Integer> lastBooks = null;
    private long lastScan = Long.MIN_VALUE / 2;
    private final List<Long> recentAt = new ArrayList<>();
    private final List<String> recentText = new ArrayList<>();

    void reset() {
        bookLine = null;
        bookBefore = Map.of();
        lastBooks = null;
        recentAt.clear();
        recentText.clear();
    }

    /** Is a line waiting or is there something to observe? Then the chat tick has to call {@link #poll} */
    boolean pending() {
        return bookLine != null;
    }

    // ---- Pet Drop Rarity ----

    /** The line with the rarity before the name, or null */
    static StyledText petRarity(StyledText cur) {
        String plain = cur.plain();
        if (!mayBePet(plain)) return null;
        for (Pattern p : PET) {
            Matcher m = p.matcher(plain);
            if (!m.matches()) continue;
            int nameAt = m.end("start");
            char code = StyledText.colourCharOf(cur.styleAt(nameAt));
            String rarity = rarityOf(code);
            if (rarity == null) continue;
            StyledText out = cur;
            int at = nameAt;
            // "a EPIC" would be wrong: "a " before the name becomes "an " if the word starts with a vowel
            if (m.group("start").endsWith("a ") && "AEIOU".indexOf(rarity.charAt(0)) >= 0) {
                out = out.insert(nameAt - 1, "n", cur.styleAt(nameAt - 1));
                at++;
            }
            return out.replace(at, at, StyledText.ofLegacy("§" + code + "§l" + rarity + " "));
        }
        return null;
    }

    /**
     * The line without colour codes, for a pet with the rarity from the colour of the name ("PET DROP! COMMON Slug"). For readers that only get the text:
     * Hypixel names the rarity only as a colour. Independent of the switch "Pet Drop Rarity"; without a recognisable colour {@code plain} remains.
     */
    public static String plainWithPetRarity(Component message, String plain) {
        if (!plain.contains("PET DROP!")) return plain;
        StyledText marked = petRarity(StyledText.of(message));
        return marked == null ? plain : marked.plain();
    }

    /** The cheap look before the patterns: one of the five pieces has to be in the line */
    static boolean mayBePet(String plain) {
        return plain.contains("PET DROP!") || plain.contains("You caught a [Lvl 1] ") || plain.startsWith("You claimed a ")
                || plain.contains("has obtained [Lvl 1] ") || plain.startsWith("[NPC] Oringo:");
    }

    /** The word for the colour of the name, or null if it is not a rarity */
    static String rarityOf(char colour) {
        switch (colour) {
            case 'f':
                return "COMMON";
            case 'a':
                return "UNCOMMON";
            case '9':
                return "RARE";
            case '5':
                return "EPIC";
            case '6':
                return "LEGENDARY";
            case 'd':
                return "MYTHIC";
            case 'b':
                return "DIVINE";
            case 'c':
                return "SPECIAL";
            case '4':
                return "ULTIMATE";
            default:
                return null;
        }
    }

    // ---- Enchanted Book Name ----

    /** Remembers every "RARE DROP!" line: a book for which such a line arrived needs none of its own */
    void noteRareDrop(String plain, long now) {
        if (!plain.startsWith("RARE DROP!")) return;
        prune(now);
        recentAt.add(now);
        recentText.add(plain);
    }

    private void prune(long now) {
        while (!recentAt.isEmpty() && now - recentAt.get(0) > 3 * RECENT_MS) {
            recentAt.remove(0);
            recentText.remove(0);
        }
    }

    /** Has Hypixel written a line in the last second that belongs to this book (with its name, or "Enchanted Book")? */
    private boolean recentMessageFor(String bookName, long now) {
        for (int i = recentAt.size() - 1; i >= 0; i--) {
            if (now - recentAt.get(i) > RECENT_MS) break;
            String text = recentText.get(i);
            if (text.contains(bookName) || BOOK.matcher(text).matches()) return true;
        }
        return false;
    }

    /**
     * The line "RARE DROP! Enchanted Book": hidden and remembered until the book is there. Returns the line that becomes free in the process (a second book before the
     * first one has a name: it is shown unchanged), or null.
     */
    ChatVerdict book(Incoming in, ChatPlace p, long now) {
        if (!in.plain.startsWith("RARE DROP! Enchanted Book") || !BOOK.matcher(in.plain).matches()) return null;
        List<ChatVerdict.Line> freed = bookLine == null ? List.of() : List.of(ChatVerdict.Line.ofComponent(bookLine.toComponent()));
        bookLine = in.styled();
        bookAt = now;
        bookBefore = new HashMap<>(p.enchantedBooks());
        return freed.isEmpty() ? ChatVerdict.HIDE : new ChatVerdict(ChatVerdict.Kind.REPLACE, freed);
    }

    /**
     * Called by the tick: reads the inventory when a line is waiting (often) or the missing message is wanted (rarely), and writes what is due: the
     * line with the name of the book, the line unchanged after the waiting time, the message for a slayer book without a line.
     */
    ChatVerdict poll(ChatTabCategory t, ChatPlace p, long now) {
        RareDropMessagesCategory c = t.rareDrop;
        boolean watch = c != null && c.enchantedBookMissingMessage;
        if (bookLine == null && !watch) return ChatVerdict.SHOW;

        List<ChatVerdict.Line> out = new ArrayList<>();
        Map<String, Integer> books = null;
        long gap = bookLine != null ? SCAN_WAITING_MS : SCAN_WATCHING_MS;
        if (now - lastScan >= gap) {
            lastScan = now;
            books = p.enchantedBooks();
        }

        if (bookLine != null) {
            String named = books == null ? null : increased(bookBefore, books);
            if (named != null) {
                out.add(ChatVerdict.Line.ofComponent(withName(bookLine, named).toComponent()));
                bookLine = null;
            } else if (now - bookAt >= BOOK_WAIT_MS) {
                out.add(ChatVerdict.Line.ofComponent(bookLine.toComponent()));
                bookLine = null;
            }
        }

        if (watch && books != null) {
            if (p.menuOpen() || !p.skyblock() || ignoredArea(p.area())) {
                // Whatever enters the inventory in a window or at such a place is not a drop: only update the state
                lastBooks = books;
            } else {
                if (lastBooks != null) {
                    for (Map.Entry<String, Integer> e : books.entrySet()) {
                        int before = lastBooks.getOrDefault(e.getKey(), 0);
                        if (e.getValue() <= before) continue;
                        String plainName = plainName(e.getKey());
                        if (!isSlayerBook(plainName)) continue;
                        if (recentMessageFor(plainName, now)) continue;
                        out.add(ChatVerdict.Line.of("§r§6§lRARE DROP! " + e.getKey()));
                    }
                }
                lastBooks = books;
            }
        }
        return out.isEmpty() ? ChatVerdict.SHOW : new ChatVerdict(ChatVerdict.Kind.REPLACE, out);
    }

    /** The book of which there are now more in the inventory than at the beginning, or null */
    static String increased(Map<String, Integer> before, Map<String, Integer> now) {
        for (Map.Entry<String, Integer> e : now.entrySet()) {
            if (e.getValue() > before.getOrDefault(e.getKey(), 0)) return e.getKey();
        }
        return null;
    }

    /** The line with "Enchanted Book" replaced by the name (with colour codes); if the words are not in it, it stays as it is */
    static StyledText withName(StyledText line, String legacyName) {
        int at = line.plain().indexOf("Enchanted Book");
        if (at < 0) return line;
        return line.replace(at, at + "Enchanted Book".length(), StyledText.ofLegacy(legacyName));
    }

    private static boolean ignoredArea(String area) {
        return area != null && IGNORED_AREAS.contains(area.trim().toLowerCase(java.util.Locale.ROOT));
    }

    private static String plainName(String legacyName) {
        return legacyName.replaceAll("§.", "").trim();
    }

    /** Is it one of the slayer books? The word "Ultimate" before it does not count */
    static boolean isSlayerBook(String plainName) {
        String n = plainName.startsWith("Ultimate ") ? plainName.substring("Ultimate ".length()) : plainName;
        return SLAYER_BOOKS.contains(n);
    }
}
