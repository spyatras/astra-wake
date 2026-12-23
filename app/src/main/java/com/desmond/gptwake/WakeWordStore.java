package com.desmond.gptwake;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Map;

/** Persisted wake phrase, kept in device-protected storage so it survives Direct Boot. */
public final class WakeWordStore {

    public static final String DEFAULT_PHRASE = "Astra";
    public static final String DEFAULT_RUSSIAN_PHRASE = "Астра";
    public static final float DEFAULT_RUSSIAN_THRESHOLD = 0.50f;
    public static final float MIN_RUSSIAN_THRESHOLD = 0.20f;
    public static final float MAX_RUSSIAN_THRESHOLD = 0.80f;
    /** Baseline English keyword, already used in the original app on this device. */
    public static final String DEFAULT_LINE = "AE1 S T R AH0 @Astra";
    public static final String RUSSIAN_LINE = "P R IH0 V EH1 T AE1 S T R AH0 @Privet_Astra";

    private static SharedPreferences sp(Context c) {
        return c.createDeviceProtectedStorageContext()
                .getSharedPreferences("wakeword", Context.MODE_PRIVATE);
    }

    /** One preference snapshot prevents a language change from mixing old and new settings. */
    public static final class Selection {
        public final WakeLanguage language;
        public final String phrase;
        public final String keywordLine;
        public final String japaneseReading;
        public final float russianThreshold;

        Selection(WakeLanguage language, String phrase, String keywordLine, String japaneseReading) {
            this(language, phrase, keywordLine, japaneseReading, DEFAULT_RUSSIAN_THRESHOLD);
        }

        Selection(WakeLanguage language, String phrase, String keywordLine, String japaneseReading,
                  float russianThreshold) {
            this.language = language;
            this.phrase = phrase;
            this.keywordLine = keywordLine;
            this.japaneseReading = japaneseReading;
            this.russianThreshold = russianThreshold;
        }
    }

    public static Selection read(Context c) {
        Map<String, ?> values = sp(c).getAll();
        String language = string(values, "language", values.containsKey("phrase") ? "zh-en" : "ru");
        String stored = string(values, "phrase", DEFAULT_RUSSIAN_PHRASE);
        if ("ru".equals(language) || ("zh-en".equals(language)
                && (DEFAULT_PHRASE.equalsIgnoreCase(stored) || RussianText.valid(stored)))) {
            String phrase = RussianText.valid(stored) ? stored : DEFAULT_RUSSIAN_PHRASE;
            return new Selection(WakeLanguage.RUSSIAN, phrase, "", "", russianThreshold(values));
        }
        return new Selection(WakeLanguage.fromId(language),
                string(values, "phrase", DEFAULT_PHRASE), string(values, "line", DEFAULT_LINE),
                string(values, "japanese_reading", ""));
    }

    private static String string(Map<String, ?> values, String key, String fallback) {
        Object value = values.get(key);
        return value instanceof String ? (String) value : fallback;
    }

    public static WakeLanguage language(Context c) {
        return read(c).language;
    }

    public static String phrase(Context c) {
        return read(c).phrase;
    }

    public static String keywordLine(Context c) {
        return read(c).keywordLine;
    }

    public static void save(Context c, String phrase, String line) {
        sp(c).edit().putString("phrase", phrase).putString("line", line)
                .putString("language", WakeLanguage.ZH_EN.id).remove("japanese_reading").commit();
        L.i("WAKEWORD_SAVED phrase=" + phrase + " line=" + line);
    }

    public static void save(Context c, String phrase, WakeLanguage language,
                            WakeWordTokenizer.Result result) {
        if (!result.ok) throw new IllegalArgumentException("Cannot save an invalid wake phrase");
        if (language == WakeLanguage.RUSSIAN) {
            sp(c).edit().putString("phrase", phrase.trim()).putString("language", language.id)
                    .remove("line").remove("japanese_reading").commit();
            L.i("WAKEWORD_SAVED language=ru phrase=" + phrase);
            return;
        }
        if (language == WakeLanguage.ZH_EN) {
            save(c, phrase, result.keywordLine);
            return;
        }
        sp(c).edit().putString("phrase", JapaneseText.normalizeInput(phrase))
                .putString("language", language.id).putString("japanese_reading", result.readable)
                .remove("line").commit();
        L.i("WAKEWORD_SAVED language=ja phrase=" + phrase + " reading=" + result.readable);
    }

    public static void reset(Context c) {
        sp(c).edit().remove("phrase").remove("line").remove("language")
                .remove("japanese_reading").commit();
        L.i("WAKEWORD_RESET");
    }

    public static float threshold(Context c) {
        float value = sp(c).getFloat("threshold", KwsEngine.DEFAULT_THRESHOLD);
        return Float.isFinite(value) && value >= 0f && value <= 1f
                ? value : KwsEngine.DEFAULT_THRESHOLD;
    }

    public static void saveThreshold(Context c, float value) {
        if (!Float.isFinite(value) || value < 0f || value > 1f) {
            throw new IllegalArgumentException("Threshold must be between 0 and 1");
        }
        sp(c).edit().putFloat("threshold", value).apply();
    }

    private static boolean validRussianThreshold(float value) {
        return Float.isFinite(value) && value >= MIN_RUSSIAN_THRESHOLD && value <= MAX_RUSSIAN_THRESHOLD;
    }

    private static float russianThreshold(Map<String, ?> values) {
        Object raw = values.get("russian_speech_threshold");
        if (!(raw instanceof Float)) return DEFAULT_RUSSIAN_THRESHOLD;
        float value = (Float) raw;
        return validRussianThreshold(value) ? value : DEFAULT_RUSSIAN_THRESHOLD;
    }

    public static float russianThreshold(Context c) {
        return russianThreshold(sp(c).getAll());
    }

    public static void saveRussianThreshold(Context c, float value) {
        if (!validRussianThreshold(value)) throw new IllegalArgumentException("Invalid Russian speech threshold");
        sp(c).edit().putFloat("russian_speech_threshold", value).apply();
    }

    private WakeWordStore() {
    }
}
