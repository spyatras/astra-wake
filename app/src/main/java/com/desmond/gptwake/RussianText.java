package com.desmond.gptwake;

import java.text.Normalizer;
import java.util.Locale;

/** Exact utterance matching, tolerant of case, punctuation, and е/ё. */
public final class RussianText {
    public static String normalize(String value) {
        if (value == null) return "";
        return Normalizer.normalize(value, Normalizer.Form.NFC)
                .toLowerCase(Locale.ROOT).replace('ё', 'е')
                .replaceAll("[\\p{P}\\s]+", " ").trim();
    }
    public static boolean valid(String phrase) {
        if (phrase == null || phrase.length() > 100) return false;
        return normalize(phrase).matches("[а-я]+(?: [а-я]+)*");
    }
    public static boolean matches(String actual, String expected) {
        return valid(expected) && normalize(expected).equals(normalize(actual));
    }
    public static int syllables(String phrase) {
        int n = 0;
        for (char c : normalize(phrase).toCharArray())
            if ("аеёиоуыэюя".indexOf(c) >= 0) n++;
        return n;
    }
    private RussianText() {}
}
