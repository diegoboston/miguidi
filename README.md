# MiGuiDi

<img src="app/src/main/res/drawable-nodpi/icon.png" width="180" alt="MiGuiDi">

A small Android 6+ MIDI 1.0 keyboard controller. No network access or account required.

## Studiologic Numa Compact 2x

Connect by USB and select the first keyboard port (SOUND). Save any unsaved edits on the keyboard before switching. Pick P1–P99 and tap **Send saved program**. This sends a single channel 16 Program Change (CF 00 to CF 62) to recall the stored setup. It never writes a program. Compare P1 and P2 with the display to verify numbering on your firmware.

Watch **Received** while changing programs on the keyboard. A sent message is not confirmation. The app does not query the current slot or decode names. If the keyboard transmits a common-channel Program Change, the app shows its number separately from individual sounds.

For a diagnostic export tap **Start SysEx capture**. On the keyboard use Global Edit → Programs Send / Receive → SEND and confirm. After the keyboard finishes, tap **Stop capture** and **Save captured .syx**. Keep the app open during the transfer. This records complete SysEx frames up to 4 MiB and cannot verify that all 99 programs arrived. See the [Studiologic manual](https://www.studiologic-music.com/support/numa_compact2/NumaCompact2-2x_Manual_EN.pdf).

## Yamaha MM6

Enable **Yamaha MM6 mode** and select the connected device. Try **Send test voice** with Power Grand, then play middle C on channel 1 from the app. Bank Select and Program Change address MIDI parts. They may leave the front panel and local keyboard unchanged.

The 8 × 8 slots live in MiGuiDi. They do not select or overwrite the MM6's internal Performance Memory. Select an app bank and memory, enable Keyboard Out on the MM6, tap **Learn from MM6**, then recall a Performance on the keyboard. Review the messages and save. **Send saved voices** replays the last reported bank and program for each captured channel (1–3). Missing bank bytes appear as ? and are omitted. No split points, effects, patterns or other controller settings are stored. If no program arrives, try changing the voice manually. Use the panel buttons for full Performance recall.

See the [Yamaha MM6/MM8 manual](https://data.yamaha.com/files/download/other_assets/6/313666/mm6_mm8_en_om_b0.pdf), pp. 59–60, 78 and the Voice List.

## First experiment

1. Copy the debug APK to a MIDI-capable Android tablet and open it in Files. If prompted, allow installs from that app for this installation.
2. Connect a powered keyboard with a USB data cable and a USB host/OTG adapter if needed. Select its MIDI device. MiGuiDi uses the first input and output ports. Reconnect refreshes the list and selects the first device.
3. Tap **Read next instrument** and change sounds on the keyboard. The app already listens while open. Read waits for an incoming Program Change on any channel. MIDI 1.0 has no universal current-patch query. Check the keyboard's Program Change transmit setting if nothing arrives.
4. Match the receive channel on the keyboard. Choose a preset, pick a General MIDI name or enter 1–128. Tap **Send instrument**, then **Play middle C**. Start with the keyboard volume low. The test note lasts 600 ms.
5. For alternate banks enable Bank Select and enter both MSB and LSB (0–127) from the keyboard manual. Reusing a received program copies only channel and program. Bank values shown are the latest observed on that channel. Names are hints and may differ on custom banks or drum channels.
6. Copy the log for debugging. Newest entries appear first. Raw packets show up to 32 bytes, omitting timing clock and active sensing. For example, C0 28 selects program 41 (GM violin) on channel 1. Sending confirms local transmission only.

## Build

Use JDK 17, Android SDK 34 and Build Tools 34.0.0. Set ANDROID_HOME or sdk.dir in local.properties.

    ./gradlew assembleDebug

The APK is at `app/build/outputs/apk/debug/app-debug.apk`.

Run the protocol checks with assertions enabled.

    mkdir -p build/check
    javac -d build/check app/src/main/java/com/diegoboston/miguidi/{Instruments,MidiStream,Numa,Mm6}.java tests/MidiCheck.java
    java -ea -cp build/check com.diegoboston.miguidi.MidiCheck

## GitHub releases

[Download the latest signed APK](https://github.com/diegoboston/miguidi/releases/latest/download/app.apk)

Android CI runs the MIDI checks and builds on pull requests, manual runs and pushes to main. Only pushes to main sign and publish a release. Uninstall the debug build before installing the first release because the signatures differ.

Keep a secure backup of the release key. The repository Actions secrets MIGUIDI_KEYSTORE (base64 PKCS12, alias miguidi) and MIGUIDI_PASSWORD (store and key password) must stay consistent for Android updates.
