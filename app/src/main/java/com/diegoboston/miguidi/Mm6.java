package com.diegoboston.miguidi;

import java.io.ByteArrayOutputStream;

// Capture only bank and program messages, never notes or arbitrary SysEx.
final class Mm6 {
    private final byte[][] parts = new byte[3][];

    void accept(int channel, int pc, int msb, int lsb) {
        if (channel < 0 || channel >= parts.length) return;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (msb >= 0) {
            out.write(0xb0 | channel);
            out.write(0);
            out.write(msb);
        }
        if (lsb >= 0) {
            out.write(0xb0 | channel);
            out.write(32);
            out.write(lsb);
        }
        out.write(0xc0 | channel);
        out.write(pc);
        parts[channel] = out.toByteArray();
    }

    byte[] messages() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            if (part != null) out.write(part, 0, part.length);
        }
        return out.toByteArray();
    }

    static String describe(int ch, int pc, int msb, int lsb) {
        return "Ch " + (ch + 1) + " · PC " + (pc + 1)
                + " · MSB " + (msb < 0 ? "?" : msb)
                + " · LSB " + (lsb < 0 ? "?" : lsb);
    }

    String summary() {
        StringBuilder result = new StringBuilder();
        new MidiStream((ch, pc, hi, lo) -> {
            if (result.length() > 0) result.append('\n');
            result.append(describe(ch, pc, hi, lo));
        }).read(messages(), 0, messages().length);
        return result.toString();
    }
}
