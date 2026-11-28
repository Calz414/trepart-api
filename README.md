# Trepart API

Android-app för gruppsamtal med flera AI-deltagare via OpenRouter och Venice. Appen anropar leverantörerna direkt från telefonen, utan lokal server.

- 1–8 AI-deltagare med egna modeller, namn och roller.
- Gemensam samtalshistorik och valbar svarsordning.
- Text- och Markdown-bilagor samt import via Androids delningsmeny.
- API-nycklar lagras krypterade med Android Keystore.
- Mörkt och ljust tema.

## Bygga

Java och Android SDK krävs. Ange `ANDROID_JAR` och `BUILD_TOOLS_DIR` om SDK:t inte finns på sökvägarna i byggskriptet.

```bash
cd android
./build.sh
```

APK skapas i `android/out/Trepart-API.apk`. Ange egna API-nycklar i appen. Byggfiler och signeringsnycklar ingår inte i repot. Behåll signeringsnyckeln lokalt för framtida appuppdateringar.

## Tester

```bash
cd android
./tests/run.sh
./tests/providers.sh
```

Leverantörstesterna använder simulerade svar och gör inga betalda AI-anrop. Testskriptet hämtar vid behov biblioteket org.json från Maven Central.

Se [Android-dokumentationen](android/README.md) för funktioner, begränsningar och verifieringshistorik.
