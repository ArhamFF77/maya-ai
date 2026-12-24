# Maya AI — Voice-Only Anime Girl AI Companion

**Developed by ARHAM**

Maya AI is a native Kotlin + Jetpack Compose Android application designed as a **100% voice-only** anime girl AI companion. There is **no chat screen**, **no text input**, **no text message bubbles**, and **no displayed conversation history** — every interaction happens naturally through voice.

---

## Key Features

- **100% Voice-Only Interface**: Speak into the mic, see Maya's animated expression and glowing audio waveform respond in real time, and hear her voice reply directly. No transcripts or AI replies are displayed as text.
- **Emotion Intelligence (9 Moods)**: Detects happiness, sadness, anger, excitement, loneliness, stress, confusion, fear, and neutral mood using spoken context and optional front-camera facial sensing (strictly **OFF** by default).
- **Animated Anime Avatar**: Consistent silver-lavender hair, sapphire-blue eyes futuristic companion portraits (`img_maya_neutral`, `img_maya_happy`, `img_maya_sad`, `img_maya_blushing`) with smooth expression crossfades, breathing motion, rotating neon orbital halo, floating emotion particles, and collar lip-sync equalizer bars.
- **Multilingual Auto-Detection**: Naturally speaks and responds in **English**, **Urdu**, **Roman Urdu**, **Hindi**, and **Japanese** (where device TTS voices support it).
- **Dual-Engine Anime Voice**:
  - **Built-in Android TextToSpeech (Default)**: Works instantly with zero keys, automatically tuned for pitch/speed per emotion and voice style (`Cute`, `Calm`, `Energetic`).
  - **Optional ElevenLabs Streaming TTS**: Enter your own ElevenLabs API key & Voice ID in **Settings** (encrypted at rest using Android Keystore AES-256-GCM). Streamed audio plays from a temporary cache file deleted immediately after playback.
- **Gemini AI Brain via Firebase AI Logic**: Uses `gemini-4-hydrogen` (with automatic transient failover to `gemini-3.5-flash-lite`), App Check attestation, structured JSON intent/emotion classification, and streaming responses — no client-side `GEMINI_API_KEY` required.
- **Live Voice Mode & Barge-In**:
  - Continuous auto-resume listening after Maya finishes speaking (user-started only; no background/secret listening).
  - Tap the central mic button while Maya speaks to interrupt immediately and talk again.
  - Dedicated Mute and Stop controls.
- **Voice Commands** (with confirmation for sensitive actions):
  - Open YouTube, tell the time, web search, remember/forget preferences, clear all memory, pause/resume memory, change voice style, adjust speech speed, toggle optional camera emotion sensing, stop listening.
- **Privacy-First Local Memory**:
  - Optional Room database stores approved facts and short local context (never displayed as text chat).
  - Zero raw audio recordings are stored.
  - `android:allowBackup="false"` prevents cloud backup of local voice memories.

---

## Architecture

```
app/src/main/java/com/example/
├── MainActivity.kt                  # App Check init, edge-to-edge, runtime permissions
├── ai/
│   ├── AppCheckInit.kt              # Firebase App Check (debug commit + release reCAPTCHA)
│   └── MayaBrain.kt                 # Gemini structured JSON + multimodal emotion + failover
├── data/
│   ├── memory/MemoryDatabase.kt     # Room DB for optional local memory & context
│   ├── model/MayaModels.kt          # Strictly voice-only UI state, emotions, commands
│   ├── preferences/SettingsRepository.kt # DataStore settings
│   └── security/SecureKeyStore.kt   # Android Keystore AES-256-GCM key storage
├── vision/
│   └── EmotionCameraAnalyzer.kt     # Optional CameraX single-frame emotion helper (OFF by default)
├── voice/
│   ├── VoiceInputManager.kt         # Android SpeechRecognizer + RMS waveform meter
│   └── VoiceOutputManager.kt        # ElevenLabs streaming + emotion-tuned Android TTS
├── viewmodel/
│   └── MayaViewModel.kt             # Live voice loop, commands, confirmations, state
└── ui/
    ├── components/                  # MayaAvatar, AudioWaveform, VoiceControls
    ├── screens/                     # MayaVoiceScreen, MayaSettingsSheet
    └── theme/                       # Color, Type (Space Grotesk & Plus Jakarta Sans), Theme
```

---

## Compatibility & Vivo Y83 Optimization

- **Target Devices**: Designed to stay lightweight for **Android 8.1+ (API 27)** and **ARM64** low-RAM phones such as **Vivo Y83** (`minSdk` kept template-compatible at 24).
- Lightweight `Canvas` waveform & halo animations instead of heavy 3D/OpenGL engines.
- Single-frame downscaled (`<= 288px`) camera analysis with immediate Bitmap recycling.
- Temporary TTS audio files are deleted immediately on completion, error, or interruption.
- On older devices, ensure Google App (Speech Services) and Google Text-to-Speech voices (Urdu/Hindi/English) are updated for best recognition and pronunciation.

---

## Building in Android Studio

1. Open the project folder in **Android Studio** (Koala / Ladybug / Meerkat or newer with JDK 17).
2. Let Gradle sync dependencies automatically.
3. Ensure `app/google-services.json` is present (already provisioned for Firebase AI Logic).
4. Connect your ARM64 Android phone (USB Debugging ON) and press **Run**.

### Generate APK via Gradle

```bash
# Debug APK
./gradlew assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk

# Release APK (with your own keystore configured)
./gradlew assembleRelease
# Output: app/build/outputs/apk/release/app-release.apk
```

---

## Building on Android Using Termux

```bash
pkg update && pkg upgrade -y
pkg install -y openjdk-17 git wget unzip gradle

# Install Android command-line tools inside Termux if not installed
mkdir -p $HOME/android-sdk/cmdline-tools
cd $HOME/android-sdk/cmdline-tools
wget https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip
unzip commandlinetools-linux-11076708_latest.zip
mv cmdline-tools latest

export ANDROID_HOME=$HOME/android-sdk
export PATH=$PATH:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools

yes | sdkmanager --licenses
sdkmanager "platforms;android-37" "build-tools;35.0.0"

# Inside the Maya AI project directory:
export ANDROID_SDK_ROOT=$ANDROID_HOME
gradle assembleDebug
```

> Note: On low-RAM phones, add `org.gradle.jvmargs=-Xmx1536m -XX:MaxMetaspaceSize=512m` in `gradle.properties` before building in Termux.

---

## Debugging Tips

- **App Check HTTP 403**: Ensure `configureAppCheck(this, intent)` runs before `setContent` in `MainActivity.onCreate()` and your debug SHA-1/SHA-256 is registered in Firebase.
- **No Speech Recognition**: Install/enable **Speech Services by Google** and verify microphone permission is granted.
- **No Urdu/Hindi Voice**: Open Android **Settings → System → Languages & Input → Text-to-speech output → Google TTS → Install voice data** and download Urdu/Hindi packs.
- **ElevenLabs Falls Back to Android TTS**: Double-check your ElevenLabs API key, remaining quota, and Voice ID inside Maya's Settings sheet.
- **Logcat Filtering**:
  ```bash
  adb logcat -s AppCheckInit MayaBrain VoiceInputManager VoiceOutputManager MayaViewModel
  ```
