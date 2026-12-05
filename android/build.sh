#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")"

sdk=${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Android/Sdk}}
a=${ANDROID_JAR:-}
t=${BUILD_TOOLS_DIR:-}

if [[ -z "$a" && -f "$sdk/platforms/android-35/android.jar" ]]; then
 a="$sdk/platforms/android-35/android.jar"
elif [[ -z "$a" && -d "$sdk/platforms" ]]; then
 a=$(find "$sdk/platforms" -maxdepth 2 -name android.jar | sort -V | tail -n 1 || true)
fi
if [[ -z "$t" && -x "$sdk/build-tools/35.0.0/aapt2" ]]; then
 t="$sdk/build-tools/35.0.0"
elif [[ -z "$t" && -d "$sdk/build-tools" ]]; then
 t=$(find "$sdk/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -n 1 || true)
fi
if [[ -z "$a" || ! -f "$a" || -z "$t" || ! -x "$t/aapt2" ]]; then
 echo "Android SDK not found. Set ANDROID_SDK_ROOT (or ANDROID_JAR and BUILD_TOOLS_DIR)." >&2
 exit 1
fi

mkdir -p out
build_dir=$(mktemp -d "out/build.XXXXXX")
trap 'rm -rf "$build_dir"' EXIT
mkdir -p "$build_dir/classes" "$build_dir/dex" "$build_dir/generated"
"$t/aapt2" compile --dir res -o "$build_dir/resources.zip"
"$t/aapt2" link -I "$a" --manifest AndroidManifest.xml --java "$build_dir/generated" -o out/base.apk "$build_dir/resources.zip"
javac --release 11 -cp "$a" -d "$build_dir/classes" OpenRouterActivity.java HistoryRecovery.java RouterConversation.java PanelProtocol.java RouterKeyStore.java RouterProtocol.java ChatProvider.java ProviderApi.java TextAttachments.java "$build_dir/generated/se/calz/trepart/R.java"
"$t/d8" --lib "$a" --min-api 29 --output "$build_dir/dex" "$build_dir/classes/se/calz/trepart"/*.class
zip -qj out/base.apk "$build_dir/dex/classes.dex"
"$t/zipalign" -f -p 4 out/base.apk out/aligned.apk
if [[ ! -f out/signing.p12 ]]; then
 keytool -genkeypair -keystore out/signing.p12 -storepass android -keypass android -alias trepart -keyalg RSA -keysize 2048 -validity 3650 -dname 'CN=Trepart Local'
fi
"$t/apksigner" sign --ks out/signing.p12 --ks-pass pass:android --out out/Trepart-API.apk out/aligned.apk
"$t/apksigner" verify out/Trepart-API.apk
