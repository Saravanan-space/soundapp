# Sound Booster – Android APK

A full-featured Android app providing system-level volume control and background audio playback.

## Features
- 🔊 Maximize device volume with one tap
- ▶ Background foreground service – plays audio for 10 seconds even when app is closed
- 🎵 Custom MP3 selection from device storage
- 🔄 Survives app closure and device reboots (BootReceiver)
- 📢 Persistent notification with Stop action
- ✅ All permissions declared in AndroidManifest.xml

## Setup

### Add your sound file
Place your `.mp3` file in `app/src/main/res/raw/` named exactly:
```
default_sound.mp3
```

### Build
```bash
./gradlew assembleDebug   # Debug APK
./gradlew assembleRelease # Release APK
```

### Run Tests
```bash
./gradlew test                  # Unit tests
./gradlew connectedAndroidTest  # Instrumented tests (device required)
```

## Requirements
- Android Studio Hedgehog (2023.1.1) or newer
- JDK 17
- Android SDK 34
- Min SDK: 21 (Android 5.0)

## Package
`com.soundbooster.app`
