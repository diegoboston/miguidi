package com.diegoboston.miguidi;

import java.util.Arrays;

final class MidiStream {
    interface Listener {
        void program(int channel, int number, int high, int low);
    }

    private final Listener listener;
    private final int[] high = new int[16], low = new int[16];
    private int status, controller = -1;

    MidiStream(Listener listener) {
        this.listener = listener;
        Arrays.fill(high, -1);
        Arrays.fill(low, -1);
    }

    // Running status can cross packet boundaries. Realtime bytes can occur anywhere.
    void read(byte[] data, int offset, int count) {
        for (int i = offset; i < offset + count; i++) {
            int b = data[i] & 255;
            if (b >= 0xf8) continue;
            if (b >= 128) {
                status = b < 0xf0 ? b : 0;
                controller = -1;
                continue;
            }
            int ch = status & 15;
            if ((status & 0xf0) == 0xc0) {
                listener.program(ch, b, high[ch], low[ch]);
            } else if ((status & 0xf0) == 0xb0) {
                if (controller < 0) {
                    controller = b;
                    continue;
                }
                if (controller == 0) high[ch] = b;
                if (controller == 32) low[ch] = b;
                controller = -1;
            }
        }
    }

    static byte[] change(int channel, int program, int high, int low) {
        byte pc = (byte)(0xc0 | channel), cc = (byte)(0xb0 | channel);
        if (high < 0) return new byte[]{pc, (byte)program};
        return new byte[]{cc, 0, (byte)high, cc, 32, (byte)low, pc, (byte)program};
    }
}
