#!/usr/bin/env bash
# Copyright (c) 2026 SMSM. SPDX-License-Identifier: MIT
# Dependency-pinned, standalone alternative to Gradle, for Linux and Android SDK 37.
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?Set ANDROID_HOME to an Android SDK installation}"
bt="$ANDROID_HOME/build-tools/37.0.0"
sdk="$ANDROID_HOME/platforms/android-37/android.jar"
[[ -f "$sdk" ]] || sdk="$ANDROID_HOME/platforms/android-37.0/android.jar"
if [[ ! -x "$bt/aapt2" || ! -f "$sdk" ]]; then echo "Install platform 37 and build tools 37.0.0"; exit 1; fi
variant="${1:-device}"
[[ "$variant" == device || "$variant" == emulator ]] || exit 1
base="app/src/main"
dir="build/$variant"
cache="build/dependencies"
mkdir -p "$dir" "$cache"
rm -rf "$dir/classes" "$dir/gen" "$dir/dex"
mkdir -p "$dir"/{classes,gen,dex}
aar="$cache/compat.aar"
if [[ ! -e "$aar" ]]; then
    curl -fLSs "https://repo.maven.apache.org/maven2/org/lsposed/hiddenapibypass/hiddenapibypass/6.2/hiddenapibypass-6.2.aar" -o "$aar"
fi
echo "dcdbd6fc8f70d722b06700cbe30888ded5d329bc3088d3ad92deddbdc8895db3  $aar" | sha256sum -c -
unzip -p "$aar" classes.jar > "$dir/compat.jar"
sed 's/<manifest /<manifest package="dev.smsm.aircue2" /' "$base/AndroidManifest.xml" > "$dir/AndroidManifest.xml"
src="$base/java/dev/smsm/aircue2"
files=("$src"/*.java)
if [[ "$variant" == emulator ]]; then
    # Test-only transport and seed. Never compiled by the device build.
    files=()
    for file in "$src"/*.java; do [[ "$file" == "$src/PodLink.java" || "$file" == "$src/Headset.java" ]] || files+=("$file"); done
    files+=(tests/emulator/*.java)
    sed -i 's/<application /<application android:name=".Fixture" /;s/android:label="AirCue"/android:label="AirCue Test"/' "$dir/AndroidManifest.xml"
fi
"$bt/aapt2" compile --dir "$base/res" -o "$dir/res.zip"
"$bt/aapt2" link -I "$sdk" -A "$base/assets" --manifest "$dir/AndroidManifest.xml" --java "$dir/gen" \
    --min-sdk-version 33 --target-sdk-version 37 --version-code 400 --version-name 0.4.0 \
    -o "$dir/raw.apk" "$dir/res.zip"
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -source 17 -target 17 -Xlint:-options -d "$dir/classes" \
    -cp "$sdk:$dir/compat.jar" "${files[@]}" "$dir/gen/dev/smsm/aircue2/R.java"
java -m jdk.jartool/sun.tools.jar.Main --create --file "$dir/app.jar" -C "$dir/classes" .
"$bt/d8" --release --min-api 33 --lib "$sdk" --output "$dir/dex" "$dir/app.jar" "$dir/compat.jar"
(cd "$dir/dex"; zip -q -0 ../raw.apk classes*.dex)
"$bt/zipalign" -P 16 -f 4 "$dir/raw.apk" "$dir/aligned.apk"
# An ephemeral local test key is used unless the builder supplies their own.
key="${AIRCUE_KEY:-build/local-testing.p12}"
export AIRCUE_PASS="${AIRCUE_PASS:-android}"
if [[ ! -e "$key" ]]; then
    keytool -genkeypair -keystore "$key" -storepass:env AIRCUE_PASS -keypass:env AIRCUE_PASS -storetype PKCS12 \
        -alias aircue -keyalg RSA -keysize 3072 -validity 7300 -dname 'CN=SMSM, OU=AirCue Test' >/dev/null
fi
out="$dir/AirCue-0.4.0.apk"
"$bt/apksigner" sign --ks "$key" --ks-pass env:AIRCUE_PASS --v4-signing-enabled false --out "$out" "$dir/aligned.apk"
"$bt/zipalign" -c -P 16 4 "$out"
"$bt/apksigner" verify --verbose "$out"
sha256sum "$out"
