package com.desmond.gptwake;

/**
 * Conservative silence gate for the English/Chinese keyword spotter.
 * Always capture audio, but skip neural inference on quiet frames. Replay up to
 * 960 ms of pre-roll when sound starts and keep 1.28 s of trailing context.
 * No recording is saved or transmitted.
 */
final class QuietGate {
    static final double RMS_FLOOR = 60.0;
    static final int PRE_ROLL = 12;
    static final int TAIL_FRAMES = 16;

    interface Decoder { String accept(float[] frame); }

    private final float[][] history;
    private int next, count, tail;
    private boolean open;

    QuietGate(int frameSamples) {
        history = new float[PRE_ROLL][frameSamples];
    }

    void clear() {
        next = count = tail = 0;
        open = false;
    }

    String accept(float[] frame, double rms, Decoder decoder, Runnable reset) {
        if (rms >= RMS_FLOOR) {
            tail = TAIL_FRAMES;
            if (!open) {
                open = true;
                int first = (next - count + PRE_ROLL) % PRE_ROLL;
                int n = count;
                count = 0;
                for (int i = 0; i < n; i++) {
                    String hit = decoder.accept(history[(first + i) % PRE_ROLL]);
                    if (hit != null) return hit;
                }
            }
            return decoder.accept(frame);
        }
        if (open) {
            String hit = decoder.accept(frame);
            if (--tail <= 0) {
                open = false;
                next = count = 0;
                if (hit == null) reset.run();
            }
            return hit;
        }
        System.arraycopy(frame, 0, history[next], 0, frame.length);
        next = (next + 1) % PRE_ROLL;
        count = Math.min(PRE_ROLL, count + 1);
        return null;
    }
}
