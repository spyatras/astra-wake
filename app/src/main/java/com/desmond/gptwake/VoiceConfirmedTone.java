package com.desmond.gptwake;

import android.media.AudioManager;
import android.media.ToneGenerator;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Brief, quiet, one-shot confirmation; does not change volume or request audio focus. */
final class VoiceConfirmedTone {
    private static final int VOLUME_PERCENT = 15;
    private static final int DURATION_MS = 90;

    static void play(ScheduledExecutorService executor) {
        ToneGenerator tone = null;
        try {
            tone = new ToneGenerator(AudioManager.STREAM_MUSIC, VOLUME_PERCENT);
            if (!tone.startTone(ToneGenerator.TONE_PROP_BEEP, DURATION_MS)) {
                L.i("VOICE_BEEP_NOT_STARTED");
                return;
            }
            final ToneGenerator playing = tone;
            // Do not tie release to listening state: even if stopped meanwhile, free the resource.
            executor.schedule(playing::release, DURATION_MS + 100, TimeUnit.MILLISECONDS);
            tone = null;
            L.i("VOICE_BEEP");
        } catch (RuntimeException error) {
            L.e("VOICE_BEEP_FAIL", error);
        } finally {
            if (tone != null) {
                try { tone.release(); } catch (RuntimeException ignored) {}
            }
        }
    }

    private VoiceConfirmedTone() {}
}
