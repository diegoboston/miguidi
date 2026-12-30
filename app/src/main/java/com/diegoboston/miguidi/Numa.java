package com.diegoboston.miguidi;

import java.io.ByteArrayOutputStream;

final class Numa {
    static final int COMMON = 15; // MIDI channel 16

    static byte[] recall(int slot) {
        if (slot < 1 || slot > 99) throw new IllegalArgumentException("Program must be 1–99");
        return MidiStream.change(COMMON, slot - 1, -1, -1);
    }

    static String describe(int channel, int program) {
        if (channel != COMMON) return Instruments.label(program);
        return program < 99 ? "Numa P" + (program + 1) : "Program " + (program + 1);
    }

    // A dump can span USB packets and contain multiple SysEx frames.
    static final class Capture {
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        private int start = -1, frames;
        private boolean invalid;

        void read(byte[] packet, int offset, int count) {
            for (int i = offset; i < offset + count && !invalid; i++) {
                int b = packet[i] & 255;
                if (b >= 0xf8) continue;
                if (start < 0) {
                    if (b != 0xf0) continue;
                    start = bytes.size();
                } else if (b >= 128 && b != 0xf7) {
                    invalid = true;
                    return;
                }
                if (bytes.size() >= 4 * 1024 * 1024) {
                    invalid = true;
                    return;
                }
                bytes.write(b);
                if (b == 0xf7) {
                    frames++;
                    start = -1;
                }
            }
        }

        boolean complete() { return !invalid && start < 0 && frames > 0; }

        byte[] snapshot() {
            if (!complete()) throw new IllegalStateException();
            return bytes.toByteArray();
        }

        String summary() {
            if (invalid) return "Broken or oversized SysEx. Restart capture.";
            return frames + " SysEx messages · " + bytes.size() + " bytes"
                    + (start >= 0 ? " · receiving…" : "");
        }
    }
}
