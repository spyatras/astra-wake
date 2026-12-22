package com.desmond.gptwake;

import static org.junit.Assert.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

public class QuietGateTest {
    @Test public void silenceSkipsInferenceAndReplaysBoundedHistory() {
        QuietGate gate = new QuietGate(1);
        List<Float> decoded = new ArrayList<>();
        QuietGate.Decoder decoder = f -> { decoded.add(f[0]); return null; };
        for (int i = 0; i < 30; i++) gate.accept(new float[]{i}, 0, decoder, () -> {});
        assertTrue(decoded.isEmpty());
        gate.accept(new float[]{30}, 100, decoder, () -> {});
        assertEquals(13, decoded.size());
        for (int i = 0; i < 13; i++) assertEquals(18f + i, decoded.get(i), 0);
    }
    @Test public void trailingContextThenResetAndSleep() {
        QuietGate gate = new QuietGate(1);
        AtomicInteger calls = new AtomicInteger(), resets = new AtomicInteger();
        QuietGate.Decoder decoder = f -> { calls.incrementAndGet(); return null; };
        gate.accept(new float[]{1}, 100, decoder, resets::incrementAndGet);
        for (int i = 0; i < 30; i++) gate.accept(new float[]{0}, 0, decoder, resets::incrementAndGet);
        assertEquals(17, calls.get());
        assertEquals(1, resets.get());
        gate.clear();
        gate.accept(new float[]{0}, 0, decoder, resets::incrementAndGet);
        assertEquals(17, calls.get());
    }
    @Test public void hitDuringPrerollIsReturnedImmediately() {
        QuietGate gate = new QuietGate(1);
        gate.accept(new float[]{1}, 0, f -> null, () -> {});
        assertEquals("wake", gate.accept(new float[]{2}, 100,
                f -> f[0] == 1 ? "wake" : null, () -> {}));
    }
}
