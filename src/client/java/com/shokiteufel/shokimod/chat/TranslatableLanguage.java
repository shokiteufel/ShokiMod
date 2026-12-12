package com.shokiteufel.shokimod.chat;

import java.util.regex.Pattern;

/**
 * Chat (part 4) > Translator > Your Language: the languages of the selection with their codes (the codes of Google's translator).
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code TranslatableLanguage}). The list of languages, their order, their codes and the spelling in the
 * selection ("English name/Own name", shortened to twenty characters) come from there; they are facts about languages. The implementation is original work: Java.
 *
 * <p>"Other" stands for a language that is not in the list: Then the field "Language Code" counts.
 */
public enum TranslatableLanguage {
    // The language of the mod
    ENGLISH("English", "", "en"),

    // Widespread in Europe and North America
    SPANISH("Spanish", "Español", "es"),
    GERMAN("German", "Deutsch", "de"),
    FRENCH("French", "Français", "fr"),
    DUTCH("Dutch", "Nederlands", "nl"),
    RUSSIAN("Russian", "Русский", "ru"),
    POLISH("Polish", "Polski", "pl"),
    ITALIAN("Italian", "Italiano", "it"),
    UKRAINIAN("Ukrainian", "Українська", "uk"),
    PORTUGUESE("Portuguese", "Português", "pt"),
    TURKISH("Turkish", "Türkçe", "tr"),
    SWEDISH("Swedish", "Svenska", "sv"),

    // World languages
    CHINESE("Chinese", "中文", "zh"),
    ARABIC("Arabic", "العربية", "ar"),
    JAPANESE("Japanese", "日本語", "ja"),
    HINDI("Hindi", "हिन्दी", "hi"),
    BENGALI("Bengali", "বাংলা", "bn"),
    KOREAN("Korean", "한국어", "ko"),
    VIETNAMESE("Vietnamese", "Tiếng Việt", "vi"),
    INDONESIAN("Indonesian", "Bahasa Indonesia", "id"),
    THAI("Thai", "ภาษาไทย", "th"),

    // Others
    PERSIAN("Persian", "فارسی", "fa"),
    TAGALOG("Tagalog", "Tagalog", "tl"),
    PUNJABI("Punjabi", "ਪੰਜਾਬੀ", "pa"),

    // A different language: the code is in the field "Language Code"
    UNKNOWN("Other", "", "");

    /** A Google language code: two or three letters, followed by at most one extension ("zh-CN", "pt-PT") */
    private static final Pattern CODE = Pattern.compile("^[A-Za-z]{2,3}(?:-[A-Za-z0-9]{2,8})?$");

    private final String languageCode;
    private final String displayName;

    TranslatableLanguage(String englishName, String nativeName, String languageCode) {
        this.languageCode = languageCode;
        // Limited to twenty characters so that the font in the setting does not become too small
        String full = nativeName.isBlank() ? englishName : englishName + "/" + nativeName;
        this.displayName = nativeName.isBlank() || full.length() <= 20 ? full : full.substring(0, 20);
    }

    /** The code of this language, empty for "Other" */
    public String languageCode() {
        return languageCode;
    }

    @Override
    public String toString() {
        return displayName;
    }

    /** Is this a language code that Google's translator could know (judging by its form: no special characters that change a request)? */
    public static boolean isValidCode(String code) {
        return code != null && CODE.matcher(code).matches();
    }

    /** The code without surrounding spaces, or an empty text if it is not one */
    public static String cleanCode(String code) {
        if (code == null) return "";
        String c = code.strip();
        return isValidCode(c) ? c : "";
    }

    /**
     * Into which language is translated? The code from the text field if it is one; otherwise the code of the selection; if that is empty too (Other), English.
     *
     * @param choice the selection (may be null)
     * @param typed  the text of the field "Language Code" (may be null)
     */
    public static String targetCode(TranslatableLanguage choice, String typed) {
        String code = cleanCode(typed);
        if (!code.isEmpty()) return code;
        if (choice != null && !choice.languageCode.isEmpty()) return choice.languageCode;
        return ENGLISH.languageCode;
    }
}
