#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "$0")" && pwd)"
sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
: "${sdk:?Set ANDROID_SDK_ROOT to an Android SDK with platform 35 and Build Tools 35.0.0}"
tools="${TV_ANDROID_BUILD_TOOLS:-$sdk/build-tools/35.0.0}"
platform="$sdk/platforms/android-35/android.jar"
output="${1:-$root/build}"
mkdir -p "$output"
output="$(cd "$output" && pwd)"
temp="$(mktemp -d)"
trap 'rm -rf "$temp"' EXIT
mkdir -p "$temp"/{classes,tests,dex,generated}

package="$root/src/main/java/online/shangshui/starriver/tv"
javac --release 8 -d "$temp/tests" "$package/TableLink.java" "$root/test/TableLinkTest.java"
java -cp "$temp/tests" online.shangshui.starriver.tv.TableLinkTest
"$tools/aapt2" compile --dir "$root/src/main/res" -o "$temp/resources.zip"
"$tools/aapt2" link -I "$platform" --manifest "$root/src/main/AndroidManifest.xml" \
    --java "$temp/generated" -o "$temp/unaligned.apk" "$temp/resources.zip"
javac --release 8 -classpath "$platform" -d "$temp/classes" "$package/"*.java \
    "$temp/generated/online/shangshui/starriver/tv/R.java"
jar cf "$temp/classes.jar" -C "$temp/classes" .
"$tools/d8" --min-api 23 --lib "$platform" --output "$temp/dex" "$temp/classes.jar"
(
    cd "$temp/dex"
    zip -q -j "$temp/unaligned.apk" ./*.dex
)
"$tools/zipalign" -f 4 "$temp/unaligned.apk" "$temp/aligned.apk"

if [ -z "${TV_KEYSTORE:-}" ]; then
    cp "$temp/aligned.apk" "$output/star-river-tv-unsigned.apk"
    printf '%s\n' "Unsigned build: $output/star-river-tv-unsigned.apk"
    exit 0
fi

: "${TV_KEYSTORE_PASSWORD_FILE:?Set TV_KEYSTORE_PASSWORD_FILE to the path of the signing password file}"
"$tools/apksigner" sign --ks "$TV_KEYSTORE" --ks-key-alias "${TV_KEY_ALIAS:-starriver-tv}" \
    --ks-pass "file:$TV_KEYSTORE_PASSWORD_FILE" \
    --out "$temp/star-river-tv.apk" "$temp/aligned.apk"
"$tools/apksigner" verify --verbose "$temp/star-river-tv.apk"
cp "$temp/star-river-tv.apk" "$output/star-river-tv.apk"
printf '%s\n' "Signed APK: $output/star-river-tv.apk"
