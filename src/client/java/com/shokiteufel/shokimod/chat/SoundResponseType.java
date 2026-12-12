package com.shokiteufel.shokimod.chat;

import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * The animal sounds that "Sound Responses" plays, and the words in chat on which they play.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code ChatSoundResponse}, {@code SoundResponseTypes}). The fifteen types, their names, the sounds
 * (entries from Minecraft's {@code sounds.json}, "entity.cat.ambient" ...) and the words on which they play come from there (as patterns: "m+e*o*w+" matches "meow", "meooow",
 * "mmeww"). The rule: The line must contain the word as a whole word - at the start or after a space, followed at most by spaces and "!", "?"
 * and "." up to the end or the next word, case does not matter. The implementation is original work: Java; the line is read as plain text, without color codes,
 * which is why the pattern lacks the color codes that SkyHanni's patterns tolerate before and after the word.
 */
public enum SoundResponseType {
    CAT("Cat Meow", "entity.cat.ambient", "m+e*o*w+", "m+e*a+o+w+"),
    CATPURR("Cat Purr", "entity.cat.purr", "p+u*rr+"),
    CATPURREOW("Cat Purreow", "entity.cat.purreow", "m+r+e*o*w+", "m+r+e*a+o+w+"),
    CATHISS("Cat Hiss", "entity.cat.hiss", "h+i+ss+"),
    DOG("Dog Bark", "entity.wolf.ambient", "bark", "a*w*r+u*f+", "w+oo+f+"),
    DOGGROWL("Dog Growl", "entity.wolf.growl", "g+rr+"),
    DOGHOWL("Dog Howl", "entity.wolf.death", "a+w+oo+"),
    SHEEP("Sheep", "entity.sheep.ambient", "baa+h*"),
    COW("Cow", "entity.cow.ambient", "moo+"),
    PIG("Pig", "entity.pig.ambient", "o+i+n+k+"),
    CHICKEN("Chicken", "entity.chicken.ambient", "cl+u+c+k+"),
    FROG("Frog", "entity.frog.hurt", "ribbit"),
    HORSE("Horse", "entity.horse.angry", "neigh"),
    GOAT("Goat", "entity.goat.screaming.ambient", "bleat"),
    FOX("Fox", "entity.fox.ambient", "y+i+p+");

    private static final String START = "(?:^|^.* )(?i)";
    private static final String END = "(?: |!|\\?|\\.)*(?:$| .*$)";

    private final String displayName;
    private final String soundId;
    private final Pattern pattern;

    SoundResponseType(String displayName, String soundId, String... triggers) {
        this.displayName = displayName;
        this.soundId = soundId;
        this.pattern = Pattern.compile(START + "(?:" + String.join("|", triggers) + ")" + END);
    }

    public String displayName() {
        return displayName;
    }

    /** The ID of the sound in {@code sounds.json}, without namespace ("entity.cat.ambient") */
    public String soundId() {
        return soundId;
    }

    /** Does this sound play for this line (plain text)? */
    public boolean matches(String plain) {
        return plain != null && pattern.matcher(plain).matches();
    }

    /**
     * The first enabled type that matches the line - in SkyHanni's order; only one sound plays per line.
     *
     * @param enabled which types are enabled
     * @return the type, or null if none matches
     */
    public static SoundResponseType match(String plain, Predicate<SoundResponseType> enabled) {
        if (plain == null || plain.isEmpty()) return null;
        for (SoundResponseType type : values()) {
            if (enabled.test(type) && type.matches(plain)) return type;
        }
        return null;
    }
}
