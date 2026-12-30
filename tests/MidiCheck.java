package com.diegoboston.miguidi;

import java.util.*;

public class MidiCheck {
    public static void main(String[] args) {
        for (int slot = 1; slot <= 99; slot++) {
            assert Arrays.equals(Numa.recall(slot), new byte[]{(byte)0xcf, (byte)(slot - 1)});
        }
        for (int slot : new int[]{0, 100}) {
            try {
                Numa.recall(slot);
                throw new AssertionError("Invalid slot accepted");
            } catch (IllegalArgumentException expected) {}
        }
        assert Numa.describe(15, 98).equals("Numa P99");
        Numa.Capture dump = new Numa.Capture();
        dump.read(new byte[]{1, (byte)0xf0, 3, (byte)0xf8}, 1, 3);
        assert !dump.complete();
        dump.read(new byte[]{4, (byte)0xf7, (byte)0xcf, 2, (byte)0xf0, 5, (byte)0xf7}, 0, 7);
        assert dump.complete();
        assert Arrays.equals(dump.snapshot(), new byte[]{-16, 3, 4, -9, -16, 5, -9});
        dump.read(new byte[]{-16, 1, -112}, 0, 3);
        assert !dump.complete();
        Mm6 mm = new Mm6();
        MidiStream input = new MidiStream(mm::accept);
        byte[] example = {(byte)0x90, 60, 90, (byte)0xc3, 11, (byte)0xc0, 33,
                (byte)0xb0, 0, 0, 32, 113, (byte)0xc0, 0,
                (byte)0xb1, 32, 116, (byte)0xc1, 4, (byte)0xc2, 127};
        for (int i = 0; i < example.length; i++) input.read(example, i, 1);
        assert Arrays.equals(mm.messages(), new byte[]{(byte)0xb0, 0, 0, (byte)0xb0, 32, 113,
                (byte)0xc0, 0, (byte)0xb1, 32, 116, (byte)0xc1, 4, (byte)0xc2, 127});
        assert mm.summary().contains("Ch 2 · PC 5 · MSB ? · LSB 116");
        assert Instruments.names.length == 128;
        assert Arrays.equals(MidiStream.change(0, 0, -1, -1), new byte[]{(byte)0xc0, 0});
        byte[] patch = MidiStream.change(15, 127, 3, 4);
        assert Arrays.equals(patch, new byte[]{(byte)0xbf, 0, 3, (byte)0xbf, 32, 4, (byte)0xcf, 127});
        List<String> events = new ArrayList<>();
        MidiStream stream = new MidiStream((ch, pc, hi, lo) -> events.add(ch + "/" + pc + "/" + hi + "/" + lo));
        for (int i = 0; i < patch.length; i++) stream.read(patch, i, 1);
        byte[] data = {0, (byte)0xf8, 1, (byte)0xb0, 0, 7, 32, (byte)0xfe, 8,
                (byte)0xc0, 9, (byte)0xf0, 10, (byte)0xf7, 11};
        stream.read(data, 1, data.length - 1);
        assert events.equals(Arrays.asList("15/127/3/4", "15/1/3/4", "0/9/7/8")) : events;
        System.out.println("MIDI checks passed");
    }
}
