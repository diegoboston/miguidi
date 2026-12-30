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
    private Spinner mmBank, mmSlot;
    private Button mmSend, mmLearn, mmTest, mmSave, mmCancel;
    private TextView mmInfo, mmResult;
    private Mm6 learning;
    private boolean yamaha;
    private Spinner slots;
    private Button recall, captureButton, save;
    private TextView sentSlot, readSlot, captureStatus;
    private volatile Numa.Capture capture;
    private byte[] dump;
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
        CheckBox model = add(new CheckBox(this));
        model.setText("Yamaha MM6 mode");
        LinearLayout root = page;
        LinearLayout numaPanel = add(new LinearLayout(this));
        numaPanel.setOrientation(LinearLayout.VERTICAL);
        page = numaPanel;
        addNumaControls();
        page = root;
        LinearLayout mmPanel = add(new LinearLayout(this));
        mmPanel.setOrientation(LinearLayout.VERTICAL);
        page = mmPanel;
        addMm6Controls();
        page = root;
        mmPanel.setVisibility(View.GONE);
        model.setOnCheckedChangeListener((v, checked) -> {
            yamaha = checked;
            getPreferences(MODE_PRIVATE).edit().putBoolean("yamaha", checked).apply();
            finishCapture();
            cancelLearn();
            numaPanel.setVisibility(checked ? View.GONE : View.VISIBLE);
            mmPanel.setVisibility(checked ? View.VISIBLE : View.GONE);
            received.setText("—");
        });

        label("Instrument tools", 22);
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
        model.setChecked(getPreferences(MODE_PRIVATE).getBoolean("yamaha", false));
        manager = getSystemService(MidiManager.class);
    }

    private void addMm6Controls() {
        label("Yamaha MM6", 24);
        label("App banks · voices only, not full Performance Memory", 16);
        mmBank = add(new Spinner(this));
        mmSlot = add(new Spinner(this));
        List<String> banks = new ArrayList<>(), memories = new ArrayList<>();
        for (int i = 1; i <= 8; i++) {
            banks.add("Bank " + i);
            memories.add("Memory " + i);
        }
        options(mmBank, banks);
        options(mmSlot, memories);
        mmInfo = label("", 16);
        mmSend = button("Send saved voices");
        mmSend.setOnClickListener(v -> sendMm6(savedMm6()));
        mmLearn = button("Learn from MM6");
        mmLearn.setOnClickListener(v -> {
            learning = new Mm6();
            updateMm6();
        });
        mmSave = button("Save to app slot");
        mmSave.setOnClickListener(v -> {
            if (learning == null || learning.messages().length == 0) return;
            getPreferences(MODE_PRIVATE).edit().putString(mmKey(),
                    android.util.Base64.encodeToString(learning.messages(), android.util.Base64.NO_WRAP)).apply();
            cancelLearn();
        });
        mmCancel = button("Cancel learning");
        mmCancel.setOnClickListener(v -> cancelLearn());
        mmResult = label("", 15);
        AdapterView.OnItemSelectedListener selection = new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> parent) {}
            public void onItemSelected(AdapterView<?> parent, View v, int pos, long id) {
                mmResult.setText("");
                updateMm6();
            }
        };
        mmBank.setOnItemSelectedListener(selection);
        mmSlot.setOnItemSelectedListener(selection);
        label("Test a Yamaha voice · channel 1", 16);
        Spinner examples = add(new Spinner(this));
        options(examples, java.util.Arrays.asList("Power Grand", "Bright Piano", "Vintage '74",
                "Click Organ", "Church Organ"));
        int[][] patches = {{113, 1}, {112, 2}, {116, 5}, {112, 18}, {112, 20}};
        mmTest = button("Send test voice");
        mmTest.setOnClickListener(v -> {
            int[] patch = patches[examples.getSelectedItemPosition()];
            sendMm6(MidiStream.change(0, patch[1] - 1, 0, patch[0]));
        });
    }

    private String mmKey() {
        return "mm6." + mmBank.getSelectedItemPosition() + "." + mmSlot.getSelectedItemPosition();
    }

    private byte[] savedMm6() {
        return android.util.Base64.decode(getPreferences(MODE_PRIVATE).getString(mmKey(), ""),
                android.util.Base64.NO_WRAP);
    }

    private void cancelLearn() {
        learning = null;
        mmResult.setText("");
        updateMm6();
    }

    private void updateMm6() {
        boolean active = learning != null;
        byte[] saved = savedMm6();
        mmBank.setEnabled(!active);
        mmSlot.setEnabled(!active);
        mmSend.setEnabled(!active && sender != null && saved.length > 0);
        mmLearn.setEnabled(!active && monitor != null);
        mmTest.setEnabled(!active && sender != null);
        mmCancel.setVisibility(active ? View.VISIBLE : View.GONE);
        mmSave.setVisibility(active ? View.VISIBLE : View.GONE);
        mmSave.setEnabled(active && learning.messages().length > 0);
        mmSave.setText(saved.length == 0 ? "Save to app slot" : "Replace saved app slot");
        if (active) {
            mmInfo.setText("Select a Performance on the MM6 with Keyboard Out on. Listening on channels 1–3.\n"
                    + learning.summary());
        } else {
            Mm6 memory = new Mm6();
            new MidiStream(memory::accept).read(saved, 0, saved.length);
            mmInfo.setText(saved.length == 0 ? "Empty app slot" : memory.summary());
        }
    }

    private void sendMm6(byte[] bytes) {
        if (sender == null || bytes.length == 0) return;
        try {
            stopNote();
            sender.send(bytes, 0, bytes.length);
            record("OUT " + hex(bytes, 0, bytes.length));
            mmResult.setText("Sent " + hex(bytes, 0, bytes.length));
        } catch (IOException e) {
            mmResult.setText("Send failed. Reconnect the keyboard.");
        }
    }

    private void addNumaControls() {
        label("Numa Compact 2x", 24);
        label("Saved program 1–99 · USB port 1 · channel 16", 15);
        slots = add(new Spinner(this));
        List<String> choices = new ArrayList<>();
        for (int i = 1; i <= 99; i++) choices.add("P" + i);
        options(slots, choices);
        recall = button("Send saved program");
        recall.setOnClickListener(v -> {
            if (sender == null) return;
            int slot = slots.getSelectedItemPosition() + 1;
            if (slot < 1 || slot > 99) return;
            byte[] data = Numa.recall(slot);
            try {
                stopNote();
                sender.send(data, 0, data.length);
                sentSlot.setText("Sent P" + slot + " · " + hex(data, 0, data.length));
                record("OUT " + hex(data, 0, data.length));
            } catch (IOException e) {
                sentSlot.setText("Send failed. Reconnect the keyboard.");
            }
        });
        sentSlot = label("", 15);
        readSlot = label("", 18);
        label("Change programs on the keyboard to see incoming selections.", 14);
        captureButton = button("Start SysEx capture");
        captureButton.setOnClickListener(v -> {
            if (capture != null) {
                finishCapture();
                return;
            }
            dump = null;
            save.setEnabled(false);
            capture = new Numa.Capture();
            captureButton.setText("Stop capture");
            captureStatus.setText("Use Global Edit → Programs → SEND on the Numa. Stop after it finishes.");
        });
        captureStatus = label("", 14);
        save = button("Save captured .syx");
        save.setEnabled(false);
        save.setOnClickListener(v -> {
            android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(android.content.Intent.CATEGORY_OPENABLE)
                    .setType("application/octet-stream")
                    .putExtra(android.content.Intent.EXTRA_TITLE, "numa-programs.syx");
            startActivityForResult(intent, 99);
        });
    }

    private void finishCapture() {
        if (capture == null) return;
        captureButton.setText("Start SysEx capture");
        captureStatus.setText(capture.summary() + (capture.complete() ? "" : " · No complete dump to save"));
        dump = capture.complete() ? capture.snapshot() : null;
        save.setEnabled(dump != null);
        capture = null;
    }

    @Override protected void onActivityResult(int request, int result, android.content.Intent intent) {
        super.onActivityResult(request, result, intent);
        if (request != 99 || result != RESULT_OK || intent == null || intent.getData() == null) return;
        if (dump == null) {
            captureStatus.setText("Capture lost. Please repeat the transfer.");
            return;
        }
        try (java.io.OutputStream out = getContentResolver().openOutputStream(intent.getData())) {
            if (out == null) throw new IOException();
            out.write(dump);
            captureStatus.setText("Saved " + dump.length + " bytes");
        } catch (IOException | SecurityException e) {
            captureStatus.setText("Could not save. Choose another location.");
        }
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
            updateMm6();
            recall.setEnabled(sender != null);
            captureButton.setEnabled(monitor != null);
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
                    if (learning != null && ch < 3) {
                        learning.accept(ch, pc, msb, lsb);
                        updateMm6();
                    }
                    if (!yamaha && ch == Numa.COMMON && pc < 99) {
                        readSlot.setText("Received P" + (pc + 1) + " · channel 16");
                    }
                    lastChannel = ch;
                    lastProgram = pc;
                    received.setText(yamaha ? Mm6.describe(ch, pc, msb, lsb) : "Ch " + (ch + 1) + " · " + Numa.describe(ch, pc)
                            + (msb < 0 ? "" : " · MSB " + msb)
                            + (lsb < 0 ? "" : " · LSB " + lsb));
                    record(received.getText().toString());
                }
            }));
            monitor.connect(new MidiReceiver() {
                @Override public void onSend(byte[] data, int offset, int count, long time) {
                    Numa.Capture active = capture;
                    if (active != null) {
                        byte[] packet = java.util.Arrays.copyOfRange(data, offset, offset + count);
                        ui.post(() -> {
                            if (generation != token || active != capture) return;
                            active.read(packet, 0, packet.length);
                            captureStatus.setText(active.summary());
                        });
                        stream.read(data, offset, count);
                        return;
                    }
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
            sent.setText("Sent on ch " + (ch + 1) + " · " + (yamaha ? "PC " + (pc + 1) : Numa.describe(ch, pc)));
        } catch (IOException e) {
            sent.setText("Send failed. Reconnect the keyboard.");
        }
    }

    private void disconnect() {
        stopNote();
        finishCapture();
        readSlot.setText("No program received yet");
        sentSlot.setText("");
        recall.setEnabled(false);
        captureButton.setEnabled(false);
        lastChannel = -1;
        audition.setEnabled(false);
        read.setEnabled(false);
        generation++;
        close(monitor);
        close(sender);
        close(device);
        monitor = null;
        sender = null;
        cancelLearn();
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
