#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")"
sdk=${TREPART_SDK:-$HOME/.hermes/cache/scratch/pixel-recipe-sdk}
a=${ANDROID_JAR:-$sdk/android-35/android.jar}
t=${BUILD_TOOLS_DIR:-$sdk/android-15}
if [[ ! -f "$a" && -f "$HOME/Work/ai-travel-sidekick/.android-sdk/platforms/android-36/android.jar" ]]; then
 a="$HOME/Work/ai-travel-sidekick/.android-sdk/platforms/android-36/android.jar"
 t="$HOME/Work/ai-travel-sidekick/.android-sdk/build-tools/36.0.0"
fi
mkdir -p out
build_dir=$(mktemp -d "out/build.XXXXXX")
mkdir -p "$build_dir/classes" "$build_dir/dex" "$build_dir/generated"
"$t/aapt2" compile --dir res -o "$build_dir/resources.zip"
"$t/aapt2" link -I "$a" --manifest AndroidManifest.xml --java "$build_dir/generated" -o out/base.apk "$build_dir/resources.zip"
javac --release 11 -cp "$a" -d "$build_dir/classes" OpenRouterActivity.java RouterConversation.java RouterKeyStore.java RouterProtocol.java ChatProvider.java ProviderApi.java TextAttachments.java "$build_dir/generated/se/calz/trepart/R.java"
"$t/d8" --lib "$a" --min-api 29 --output "$build_dir/dex" "$build_dir/classes/se/calz/trepart"/*.class
zip -qj out/base.apk "$build_dir/dex/classes.dex"
"$t/zipalign" -f -p 4 out/base.apk out/aligned.apk
if [[ ! -f out/signing.p12 ]]; then
 keytool -genkeypair -keystore out/signing.p12 -storepass android -keypass android -alias trepart -keyalg RSA -keysize 2048 -validity 3650 -dname 'CN=Trepart Local'
fi
"$t/apksigner" sign --ks out/signing.p12 --ks-pass pass:android --out out/Trepart-API.apk out/aligned.apk
"$t/apksigner" verify out/Trepart-API.apk
