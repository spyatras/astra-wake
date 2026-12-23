package com.desmond.gptwake;

import android.content.res.AssetManager;
import com.k2fsa.sherpa.onnx.OfflineModelConfig;
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig;
import com.k2fsa.sherpa.onnx.OfflineRecognizer;
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig;
import com.k2fsa.sherpa.onnx.OfflineStream;
import com.k2fsa.sherpa.onnx.SileroVadModelConfig;
import com.k2fsa.sherpa.onnx.Vad;
import com.k2fsa.sherpa.onnx.VadModelConfig;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * VAD runs on capture frames; Russian ASR runs on a separate worker after a short silence.
 * Only one decode and one waiting segment are retained. All public calls are serialized by
 * KwsEngine; the worker exclusively owns OfflineStreams and never changes capture state.
 */
final class RussianWakeEngine {
    static final String DIR = "ru";
    static final int SAMPLE_RATE = 16000;
    static final int WINDOW = 512;
    static final float MAX_SPEECH_SECONDS = 8f;
    private Vad vad;
    private float vadThreshold;
    private final OfflineRecognizer recognizer;
    private final ExecutorService worker;
    private final float[] window = new float[WINDOW];
    private int windowLength;
    private long generation;
    private long pendingGeneration;
    private Future<String> pending;
    private float[] waiting;
    private String phrase;
        private boolean active;
    private boolean closed;

    static RussianWakeEngine load(AssetManager assets, float threshold) throws Exception {
        // Check files before entering JNI: invalid native model configurations can abort.
        for (String name : new String[]{"encoder.int8.onnx", "decoder.onnx", "joiner.int8.onnx",
                "tokens.txt", "silero_vad.onnx"}) {
            try (var file = assets.open(DIR + "/" + name)) {
                if (file.read() < 0) throw new IllegalStateException("Empty Russian model: " + name);
            }
        }
        OfflineTransducerModelConfig transducer = new OfflineTransducerModelConfig();
        transducer.setEncoder(DIR + "/encoder.int8.onnx");
        transducer.setDecoder(DIR + "/decoder.onnx");
        transducer.setJoiner(DIR + "/joiner.int8.onnx");
        OfflineModelConfig model = new OfflineModelConfig();
        model.setTransducer(transducer);
        model.setTokens(DIR + "/tokens.txt");
        model.setNumThreads(1);
        model.setProvider("cpu");
        OfflineRecognizerConfig config = new OfflineRecognizerConfig();
        config.setModelConfig(model);
        OfflineRecognizer recognizer = new OfflineRecognizer(assets, config);
        boolean ready = false;
        try {
            Vad vad = createVad(assets, threshold);
            RussianWakeEngine engine = new RussianWakeEngine(vad, recognizer,
                    Executors.newSingleThreadExecutor(r -> new Thread(r, "russian-asr")));
            engine.vadThreshold = threshold;
            ready = true;
            L.i("RU_MODEL_READY model=small-zipformer-ru-2024-09-18 vadThreshold=" + threshold);
            return engine;
        } finally {
            if (!ready) recognizer.release();
        }
    }

    private static Vad createVad(AssetManager assets, float threshold) {
        SileroVadModelConfig silero = new SileroVadModelConfig();
        silero.setModel(DIR + "/silero_vad.onnx");
        silero.setThreshold(threshold);
        silero.setMinSilenceDuration(0.35f);
        silero.setMinSpeechDuration(0.25f);
        silero.setMaxSpeechDuration(MAX_SPEECH_SECONDS);
        silero.setWindowSize(WINDOW);
        VadModelConfig vadConfig = new VadModelConfig();
        vadConfig.setSileroVadModelConfig(silero);
        vadConfig.setSampleRate(SAMPLE_RATE);
        vadConfig.setNumThreads(1);
        return new Vad(assets, vadConfig);
    }

    /** Called under the KwsEngine lock. Keep the ASR model resident on slider changes. */
    void updateThreshold(AssetManager assets, float threshold) {
        if (Float.compare(vadThreshold, threshold) == 0) return;
        if (closed) throw new IllegalStateException("Russian engine is closed");
        Vad replacement = createVad(assets, threshold);
        releaseStream();
        Vad old = vad;
        vad = replacement;
        vadThreshold = threshold;
        old.release();
        L.i("RU_VAD_THRESHOLD=" + threshold);
    }

    RussianWakeEngine(Vad vad, OfflineRecognizer recognizer, ExecutorService worker) {
        this.vad = vad;
        this.recognizer = recognizer;
        this.worker = worker;
    }

    void newStream(String phrase) {
        releaseStream();
        if (closed) throw new IllegalStateException("Russian engine is closed");
        if (!RussianText.valid(phrase)) throw new IllegalArgumentException("Invalid Russian phrase");
        this.phrase = phrase;
        active = true;
    }

    void releaseStream() {
        active = false;
        generation++;
        waiting = null;
        windowLength = 0;
        if (!closed) vad.reset();
        // An in-flight decode must finish before its native resources can be released. Its
        // generation is now stale, so it can never trigger the next listening session.
    }

    String accept(float[] samples, int sampleRate) {
        if (!active || closed) return null;
        if (sampleRate != SAMPLE_RATE) throw new IllegalArgumentException("Expected 16 kHz audio");
        String hit = completedHit();
        if (hit != null) return hit;
        for (int offset = 0; offset < samples.length;) {
            int count = Math.min(WINDOW - windowLength, samples.length - offset);
            System.arraycopy(samples, offset, window, windowLength, count);
            offset += count;
            windowLength += count;
            if (windowLength < WINDOW) continue;
            windowLength = 0;
            vad.acceptWaveform(window);
            while (!vad.empty()) {
                float[] speech = vad.front().getSamples();
                vad.pop();
                if (speech.length < SAMPLE_RATE / 4 || speech.length > SAMPLE_RATE * 9) continue;
                if (pending == null) submit(speech);
                else {
                    if (waiting != null) L.i("RU_ASR_OVERLOAD replacedWaitingSegment=true");
                    waiting = speech;
                }
            }
        }
        return null;
    }

    private void submit(float[] samples) {
        String expectedPhrase = phrase;
        pendingGeneration = generation;
        pending = worker.submit(() -> {
            OfflineStream stream = recognizer.createStream();
            if (stream.getPtr() == 0) throw new IllegalStateException("Russian ASR stream rejected");
            try {
                long started = System.nanoTime();
                stream.acceptWaveform(samples, SAMPLE_RATE);
                KwsEngine.decodeCalls.incrementAndGet();
                recognizer.decode(stream);
                String transcript = recognizer.getResult(stream).getText();
                boolean matched = RussianText.matches(transcript, expectedPhrase);
                L.i("RU_ASR_STATS audioMs=" + samples.length * 1000L / SAMPLE_RATE
                        + " decodeMs=" + (System.nanoTime() - started) / 1_000_000L
                        + " matched=" + matched);
                // Do not write transcriptions of ambient conversations to the event log.
                return matched ? expectedPhrase : null;
            } finally {
                ThreadCpu.publish("russian-asr");
                stream.release();
            }
        });
    }

    private String completedHit() {
        if (pending == null || !pending.isDone()) return null;
        String hit;
        try {
            hit = pending.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Russian recognition interrupted", e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("Russian recognition failed", e.getCause());
        }
        pending = null;
        if (pendingGeneration != generation) hit = null;
        if (hit == null && waiting != null) {
            float[] next = waiting;
            waiting = null;
            submit(next);
        }
        return hit;
    }

    void release() {
        if (closed) return;
        releaseStream();
        closed = true;
        try {
            vad.release();
        } finally {
            // FIFO release waits for any native decode without blocking microphone handoff.
            worker.execute(() -> {
                try {
                    if (pending != null) pending.get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    L.e("RU_ASR_SHUTDOWN_INTERRUPTED", e);
                } catch (ExecutionException e) {
                    L.e("RU_ASR_DECODE_FAIL", e.getCause());
                } finally {
                    recognizer.release();
                }
            });
            worker.shutdown();
        }
    }
}
