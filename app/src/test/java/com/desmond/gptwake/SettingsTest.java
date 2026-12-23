package com.desmond.gptwake;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowSettings;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SettingsTest {
    private Context context;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.RECORD_AUDIO);
        ShadowSettings.setCanDrawOverlays(true);
    }

    @Test
    public void newInstallDoesNotStartListeningAtBoot() {
        new BootReceiver().onReceive(context, new Intent(Intent.ACTION_LOCKED_BOOT_COMPLETED));
        assertNull(shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity());
    }

    @Test
    public void startChoiceSurvivesDirectBootAndStopDisablesIt() {
        Prefs.setListeningEnabled(context, true);
        var receiver = new BootReceiver();
        receiver.onReceive(context.createDeviceProtectedStorageContext(),
                new Intent(Intent.ACTION_LOCKED_BOOT_COMPLETED));
        Intent start = shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity();
        assertNotNull(start);
        assertEquals(ShimActivity.class.getName(), start.getComponent().getClassName());

        Prefs.setListeningEnabled(context, false);
        receiver.onReceive(context, new Intent(Intent.ACTION_BOOT_COMPLETED));
        assertNull(shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity());
    }

    @Test
    public void bootDoesNotTryToStartWithoutMicrophonePermission() {
        Prefs.setListeningEnabled(context, true);
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(Manifest.permission.RECORD_AUDIO);
        new BootReceiver().onReceive(context, new Intent(Intent.ACTION_BOOT_COMPLETED));
        assertNull(shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity());
    }

    @Test
    public void sensitivityAndPhraseAreAvailableBeforeUnlock() {
        WakeWordStore.save(context, "open sesame", "OW1 P AH0 N S EH1 S AH0 M IY0 @open_sesame");
        WakeWordStore.saveThreshold(context, 0.25f);
        Context lockedContext = context.createDeviceProtectedStorageContext();
        assertEquals(0.25f, WakeWordStore.threshold(lockedContext), 0f);
        assertEquals("open sesame", WakeWordStore.phrase(lockedContext));
        WakeWordStore.reset(context);
        assertEquals("", WakeWordStore.keywordLine(lockedContext));
        assertEquals("Астра", WakeWordStore.phrase(lockedContext));
        assertEquals(0.25f, WakeWordStore.threshold(lockedContext), 0f);
    }

    @Test
    public void russianPhraseSurvivesDirectBoot() {
        var result = WakeWordTokenizer.convertRussian("Астра, привет");
        WakeWordStore.save(context, "Астра, привет", WakeLanguage.RUSSIAN, result);
        var stored = WakeWordStore.read(context.createDeviceProtectedStorageContext());
        assertEquals(WakeLanguage.RUSSIAN, stored.language);
        assertEquals("Астра, привет", stored.phrase);
    }

    @Test
    public void russianSensitivityIsIndependentAndSurvivesDirectBoot() {
        assertEquals(0.50f, WakeWordStore.russianThreshold(context), 0f);
        WakeWordStore.saveThreshold(context, 0.25f);
        WakeWordStore.saveRussianThreshold(context, 0.35f);
        var locked = context.createDeviceProtectedStorageContext();
        assertEquals(0.35f, WakeWordStore.read(locked).russianThreshold, 0f);
        assertEquals(0.25f, WakeWordStore.threshold(locked), 0f);
        WakeWordStore.reset(context);
        assertEquals(0.35f, WakeWordStore.russianThreshold(locked), 0f);
        assertThrows(IllegalArgumentException.class, () -> WakeWordStore.saveRussianThreshold(context, Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> WakeWordStore.saveRussianThreshold(context, 0.1f));
    }

    @Test
    public void invalidThresholdCannotReachNativeDecoder() {
        assertThrows(IllegalArgumentException.class, () -> WakeWordStore.saveThreshold(context, Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> WakeWordStore.saveThreshold(context, 1.1f));
    }

    @Test
    public void japaneseLanguageAndReadingSurviveDirectBootAndReset() throws Exception {
        var tokenizer = new WakeWordTokenizer();
        tokenizer.load(context.getAssets());
        var result = tokenizer.convert("明日", WakeLanguage.JAPANESE, "あす");
        WakeWordStore.save(context, "明日", WakeLanguage.JAPANESE, result);
        var locked = context.createDeviceProtectedStorageContext();
        var stored = WakeWordStore.read(locked);
        assertEquals(WakeLanguage.JAPANESE, stored.language);
        assertEquals("明日", stored.phrase);
        assertEquals("あす", stored.japaneseReading);

        WakeWordStore.reset(context);
        assertEquals(WakeLanguage.RUSSIAN, WakeWordStore.language(locked));
        assertEquals("", WakeWordStore.read(locked).keywordLine);
        assertEquals("", WakeWordStore.read(locked).japaneseReading);
    }

    @Test
    public void legacySettingsKeepTheirOriginalLanguageAndPhrase() {
        context.createDeviceProtectedStorageContext().getSharedPreferences("wakeword", 0)
                .edit().putString("phrase", "open sesame").putString("line", "old tokens")
                .remove("language").commit();
        var stored = WakeWordStore.read(context);
        assertEquals(WakeLanguage.ZH_EN, stored.language);
        assertEquals("open sesame", stored.phrase);
        assertEquals("old tokens", stored.keywordLine);
    }
}
