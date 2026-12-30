# MiGuiDi

<img src="app/src/main/res/drawable-nodpi/icon.png" width="180" alt="MiGuiDi">

A small Android 6+ MIDI 1.0 keyboard controller. No network access or account required.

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
    javac -d build/check app/src/main/java/com/diegoboston/miguidi/{Instruments,MidiStream}.java tests/MidiCheck.java
    java -ea -cp build/check com.diegoboston.miguidi.MidiCheck

## GitHub releases

[Download the latest signed APK](https://github.com/diegoboston/miguidi/releases/latest/download/app.apk)

Android CI runs the MIDI checks and builds on pull requests, manual runs and pushes to main. Only pushes to main sign and publish a release. Uninstall the debug build before installing the first release because the signatures differ.

Keep a secure backup of the release key. The repository Actions secrets MIGUIDI_KEYSTORE (base64 PKCS12, alias miguidi) and MIGUIDI_PASSWORD (store and key password) must stay consistent for Android updates.
