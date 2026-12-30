package com.diegoboston.miguidi;

import android.app.Activity;
import android.media.midi.*;
import android.os.Bundle;
import android.os.Handler;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import java.io.Closeable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private final Handler ui = new Handler();
    private MidiManager manager;
    private MidiDevice device;
    private MidiInputPort sender;
    private MidiOutputPort monitor;
    private int generation;
    private LinearLayout page;
    private Spinner devices, channel, program;
    private TextView status, received, sent;
    private CheckBox bank;
    private EditText high, low;
    private Button send, audition, read;
    private EditText number;
    private TextView log;
    private final StringBuilder history = new StringBuilder();
    private int lastChannel = -1, lastProgram;
    private int noteChannel = -1;
    private final Runnable noteOff = this::stopNote;
    private final MidiManager.DeviceCallback changes = new MidiManager.DeviceCallback() {
        @Override public void onDeviceAdded(MidiDeviceInfo info) { refresh(); }
        @Override public void onDeviceRemoved(MidiDeviceInfo info) { refresh(); }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        int pad = (int)(20 * getResources().getDisplayMetrics().density);
        page.setPadding(pad, pad, pad, pad);
        scroll.addView(page);
        setContentView(scroll);
        label("MiGuiDi", 30);
        label("MIDI keyboard", 15);
        devices = add(new Spinner(this));
        status = label("", 15);
        button("Reconnect").setOnClickListener(v -> refresh());
        label("Last received · any channel", 15);
        received = label("", 20);
        read = button("Read next instrument");
        read.setOnClickListener(v -> {
            received.setText("Waiting… Change instrument on the keyboard.");
            record("Listening for Program Change on all channels");
        });
        button("Use last received channel and program").setOnClickListener(v -> {
            if (lastChannel < 0) {
                received.setText("No Program Change received yet.");
                return;
            }
            channel.setSelection(lastChannel);
            choose(lastProgram);
        });
        label("Send on channel", 15);
        channel = add(new Spinner(this));
        List<String> channels = new ArrayList<>();
        for (int i = 1; i <= 16; i++) channels.add("Channel " + i);
        options(channel, channels);
        label("Instrument · General MIDI", 15);
        program = add(new Spinner(this));
        List<String> programs = new ArrayList<>();
        for (int i = 0; i < 128; i++) programs.add(Instruments.label(i));
        options(program, programs);
        number = number("Program 1–128");
        number.setVisibility(View.VISIBLE);
        number.setText("1");
        number.setOnFocusChangeListener((v, focused) -> {
            if (focused) number.selectAll();
        });
        number.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(android.text.Editable text) {
                int index = inputProgram();
                if (index >= 0 && index != program.getSelectedItemPosition()) {
                    program.setSelection(index);
                }
            }
        });
        program.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> parent) {}
            public void onItemSelected(AdapterView<?> parent, View v, int i, long id) {
                if (i != inputProgram()) choose(i);
            }
        });
        LinearLayout presets = add(new LinearLayout(this));
        for (int i : new int[]{0, 16, 40, 73}) {
            Button b = new Button(this);
            b.setAllCaps(false);
            b.setText(i == 0 ? "Piano" : i == 16 ? "Organ" : i == 40 ? "Violin" : "Flute");
            b.setOnClickListener(v -> choose(i));
            presets.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
        }
        bank = add(new CheckBox(this));
        bank.setText("Send Bank Select first");
        high = number("Bank MSB (0–127)");
        low = number("Bank LSB (0–127)");
        bank.setOnCheckedChangeListener((v, checked) -> {
            high.setVisibility(checked ? View.VISIBLE : View.GONE);
            low.setVisibility(high.getVisibility());
        });
        send = button("Send instrument");
        send.setOnClickListener(v -> transmit());
        sent = label("", 16);
        audition = button("Play middle C · 0.6 s");
        audition.setOnClickListener(v -> {
            stopNote();
            noteChannel = channel.getSelectedItemPosition();
            note(0x90, 80);
            ui.postDelayed(noteOff, 600);
        });
        label("MIDI log · hexadecimal", 17);
        button("Copy log").setOnClickListener(v -> {
            getSystemService(android.content.ClipboardManager.class).setPrimaryClip(
                    android.content.ClipData.newPlainText("MiGuiDi", history.toString()));
            Toast.makeText(this, "Log copied", Toast.LENGTH_SHORT).show();
        });
        button("Clear log").setOnClickListener(v -> {
            history.setLength(0);
            log.setText("");
        });
        log = label("", 13);
        log.setTypeface(android.graphics.Typeface.MONOSPACE);
        log.setTextIsSelectable(true);
        manager = getSystemService(MidiManager.class);
    }

    private <T extends View> T add(T view) {
        page.addView(view, -1, -2);
        view.setMinimumHeight((int)(48 * getResources().getDisplayMetrics().density));
        return view;
    }

    private TextView label(String text, int size) {
        TextView view = add(new TextView(this));
        view.setText(text);
        view.setTextSize(size);
        view.setGravity(android.view.Gravity.CENTER_VERTICAL);
        view.setMinimumHeight((int)(size * 2 * getResources().getDisplayMetrics().density));
        return view;
    }

    private Button button(String title) {
        Button button = add(new Button(this));
        button.setText(title);
        return button;
    }

    private EditText number(String hint) {
        EditText field = add(new EditText(this));
        field.setHint(hint);
        field.setInputType(InputType.TYPE_CLASS_NUMBER);
        field.setVisibility(View.GONE);
        return field;
    }

    private void options(Spinner spinner, List<String> names) {
        spinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, names));
    }

    @Override protected void onStart() {
        super.onStart();
        if (manager != null) manager.registerDeviceCallback(changes, ui);
        refresh();
    }

    @Override protected void onStop() {
        if (manager != null) manager.unregisterDeviceCallback(changes);
        devices.setOnItemSelectedListener(null);
        disconnect();
        super.onStop();
    }

    private void refresh() {
        disconnect();
        devices.setOnItemSelectedListener(null);
        MidiDeviceInfo[] list = manager == null ? new MidiDeviceInfo[0] : manager.getDevices();
        List<String> names = new ArrayList<>();
        for (MidiDeviceInfo info : list) {
            names.add(info.getProperties().getString(MidiDeviceInfo.PROPERTY_NAME, "Device " + info.getId()));
        }
        options(devices, names);
        if (list.length == 0) {
            status.setText(manager == null ? "MIDI unavailable" : "Connect a USB MIDI keyboard.");
            return;
        }
        connect(list[0]);
        devices.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            private int selected = 0;
            @Override public void onNothingSelected(AdapterView<?> parent) {}
            @Override public void onItemSelected(AdapterView<?> parent, View view, int i, long id) {
                if (selected == i) return;
                selected = i;
                connect(list[i]);
            }
        });
    }

    private void connect(MidiDeviceInfo info) {
        disconnect();
        int token = generation;
        status.setText("Connecting…");
        manager.openDevice(info, opened -> {
            if (token != generation) {
                close(opened);
                return;
            }
            device = opened;
            if (device == null) {
                status.setText("Could not open keyboard. Try reconnecting.");
                return;
            }
            if (info.getInputPortCount() > 0) sender = device.openInputPort(0);
            if (info.getOutputPortCount() > 0) monitor = device.openOutputPort(0);
            send.setEnabled(sender != null);
            audition.setEnabled(sender != null);
            read.setEnabled(monitor != null);
            record(devices.getSelectedItem() + " · inputs " + info.getInputPortCount()
                    + " · outputs " + info.getOutputPortCount());
            status.setText((sender == null ? "Send unavailable" : "Ready to send")
                    + (monitor == null ? " · Receive unavailable" : " · Listening"));
            if (monitor == null) return;
            received.setText("Change the sound on your keyboard.");
            MidiStream stream = new MidiStream((ch, pc, msb, lsb) -> ui.post(() -> {
                if (token == generation) {
                    lastChannel = ch;
                    lastProgram = pc;
                    received.setText("Ch " + (ch + 1) + " · " + Instruments.label(pc)
                            + (msb < 0 ? "" : " · MSB " + msb)
                            + (lsb < 0 ? "" : " · LSB " + lsb));
                    record(received.getText().toString());
                }
            }));
            monitor.connect(new MidiReceiver() {
                @Override public void onSend(byte[] data, int offset, int count, long time) {
                    String raw = hex(data, offset, count);
                    if (!raw.isEmpty()) ui.post(() -> {
                        if (generation == token) record("IN  " + raw);
                    });
                    stream.read(data, offset, count);
                }
            });
        }, ui);
    }

    private void choose(int index) {
        program.setSelection(index);
        number.setText(String.valueOf(index + 1));
        number.setSelection(number.length());
    }

    private int inputProgram() {
        try {
            int value = Integer.parseInt(number.getText().toString());
            if (value >= 1 && value <= 128) return value - 1;
        } catch (NumberFormatException ignored) {}
        return -1;
    }

    private void note(int command, int velocity) {
        if (sender == null) return;
        byte[] bytes = {(byte)(command | noteChannel), 60, (byte)velocity};
        try {
            sender.send(bytes, 0, bytes.length);
            record("OUT " + hex(bytes, 0, bytes.length));
        } catch (IOException e) {
            record("Note failed: " + e.getMessage());
        }
    }

    private void stopNote() {
        ui.removeCallbacks(noteOff);
        if (noteChannel >= 0) note(0x80, 0);
        noteChannel = -1;
    }

    private void record(String message) {
        history.insert(0, android.text.format.DateFormat.format("HH:mm:ss", System.currentTimeMillis())
                + " " + message + "\n");
        if (history.length() > 6000) history.setLength(6000);
        log.setText(history.toString());
    }

    private static String hex(byte[] bytes, int start, int count) {
        StringBuilder result = new StringBuilder();
        for (int i = start; i < start + count && i < start + 32; i++) {
            int value = bytes[i] & 255;
            if (value == 0xf8 || value == 0xfe) continue;
            result.append(Integer.toHexString(value + 256).substring(1)).append(' ');
        }
        if (count > 32) result.append("…");
        return result.toString().toUpperCase(java.util.Locale.ROOT);
    }

    private void transmit() {
        if (sender == null) return;
        int ch = channel.getSelectedItemPosition(), pc = inputProgram();
        if (pc < 0) {
            sent.setText("Enter a program from 1 to 128.");
            return;
        }
        int msb = -1, lsb = -1;
        if (bank.isChecked()) {
            try {
                msb = Integer.parseInt(high.getText().toString());
                lsb = Integer.parseInt(low.getText().toString());
                if (msb < 0 || lsb < 0 || msb > 127 || lsb > 127) throw new NumberFormatException();
            } catch (NumberFormatException e) {
                sent.setText("Enter both bank numbers from 0 to 127.");
                return;
            }
        }
        byte[] bytes = MidiStream.change(ch, pc, msb, lsb);
        try {
            sender.send(bytes, 0, bytes.length);
            record("OUT " + hex(bytes, 0, bytes.length));
            sent.setText("Sent on ch " + (ch + 1) + " · " + Instruments.label(pc));
        } catch (IOException e) {
            sent.setText("Send failed. Reconnect the keyboard.");
        }
    }

    private void disconnect() {
        stopNote();
        lastChannel = -1;
        audition.setEnabled(false);
        read.setEnabled(false);
        generation++;
        close(monitor);
        close(sender);
        close(device);
        monitor = null;
        sender = null;
        device = null;
        send.setEnabled(false);
        received.setText("—");
        sent.setText("");
    }

    private static void close(Closeable port) {
        if (port != null) {
            try { port.close(); } catch (IOException ignored) {}
        }
    }
}
