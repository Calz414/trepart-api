# Trepart API

An Android app for group conversations with multiple AI participants through OpenRouter and Venice. The app connects to providers directly from your phone, with no local server required.

- 1–8 AI participants, each with their own model, name, and role.
- Shared conversation history and a configurable response order.
- Panel mode: independent answers, anonymous shuffled inputs to a chosen judge, and an expandable record of original answers.
- Text and Markdown attachments, with imports through Android's share menu.
- API keys stored encrypted using Android Keystore.
- Dark and light themes.

## Build

Java and the Android SDK are required. The build script checks `ANDROID_SDK_ROOT` / `ANDROID_HOME` (defaulting to `$HOME/Android/Sdk`), or you can set `ANDROID_JAR` and `BUILD_TOOLS_DIR` explicitly.

```bash
cd android
./build.sh
```

The APK is generated at `android/out/Trepart-API.apk`. Enter your own API keys in the app. Build outputs and signing keys are excluded from this repository. Keep your signing key locally so you can install future updates to the same app.

## Tests

```bash
cd android
./tests/run.sh
./tests/providers.sh
```

Provider tests use simulated responses and make no paid AI calls. The test script downloads the org.json library from Maven Central if needed.

See the [Android documentation (in Swedish)](android/README.md) for detailed features, limitations, and verification history.

## History recovery

Unreadable saved history pauses chat instead of allowing unsaved conversations. The app offers an explicit backup-and-start-fresh action. See [the failure explanation, recovery guarantees and tests](docs/history-recovery.md).
