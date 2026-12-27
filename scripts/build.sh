#!/usr/bin/env bash
# Builds Dinbox Reborn for Android phones from the original Dinbox 5.1 phone app.
#
#   KS_PASS=... scripts/build.sh <original-dinbox-5.1.apk> <keystore.jks> <key-alias> [out.apk]
#
# Needs: Java 11+, Python 3, curl, unzip, zip, and Android's android.jar (API 30 or newer): set ANDROID_JAR, or
# ANDROID_HOME to an Android SDK with a platform installed. The first run downloads apktool 2.10.0, uber-apk-signer
# 1.3.0 and dex-tools 2.4 into tools/.
#
# Use your own key. An app signed with a different key does not install over this one (uninstall first).
set -euo pipefail
VERSION_CODE=5010205
VERSION_NAME=5.1-fix13-beta2
ORIG_SHA256=03cf1b590dd8afb3e208144fe5e16f9a2a8f297323c7c10c0ae793f6ffa9ba29

[ $# -ge 3 ] || { sed -n '2,10p' "$0"; exit 2; }
IN=$(realpath "$1"); KS=$(realpath "$2"); ALIAS=$3
OUT=$(realpath -m "${4:-Dinbox-Reborn-Android-$VERSION_NAME.apk}")
: "${KS_PASS:?set KS_PASS to the keystore password (KEY_PASS too if the key password differs)}"
KEY_PASS=${KEY_PASS:-$KS_PASS}
ROOT=$(cd "$(dirname "$0")/.." && pwd); T=$ROOT/tools; mkdir -p "$T"
AJ=${ANDROID_JAR:-$(ls "${ANDROID_HOME:-/nonexistent}"/platforms/android-*/android.jar 2>/dev/null | sort -V | tail -1 || true)}
[ -f "$AJ" ] || { echo "android.jar not found: set ANDROID_JAR or ANDROID_HOME"; exit 1; }

APKTOOL=$T/apktool_2.10.0.jar; SIGNER=$T/uber-apk-signer-1.3.0.jar; D2J=$T/dex-tools-v2.4
[ -f "$APKTOOL" ] || curl -fsSL -o "$APKTOOL" https://github.com/iBotPeaches/Apktool/releases/download/v2.10.0/apktool_2.10.0.jar
[ -f "$SIGNER" ] || curl -fsSL -o "$SIGNER" https://github.com/patrickfav/uber-apk-signer/releases/download/v1.3.0/uber-apk-signer-1.3.0.jar
[ -d "$D2J" ] || { curl -fsSL -o "$T/dex-tools.zip" https://github.com/pxb1988/dex2jar/releases/download/v2.4/dex-tools-v2.4.zip; unzip -q "$T/dex-tools.zip" -d "$T"; }

echo "== 1/6 check the original"
got=$(sha256sum "$IN" | cut -d' ' -f1)
[ "$got" = "$ORIG_SHA256" ] || { echo "SHA-256 is $got, expected $ORIG_SHA256 (Dinbox 5.1, versionCode 5010200)."; exit 1; }
W=$(mktemp -d); trap 'rm -rf "$W"' EXIT

echo "== 2/6 decode"
java -jar "$APKTOOL" d -f -o "$W/a" "$IN" >/dev/null

echo "== 3/6 compile our classes (src/)"
mkdir "$W/dex" && unzip -q "$IN" 'classes*.dex' -d "$W/dex"; CP=
for d in "$ROOT/media3/media3.dex" "$W"/dex/*.dex; do
  j=$W/$(basename "$d" .dex).jar; sh "$D2J/d2j-dex2jar.sh" -f -o "$j" "$d" >/dev/null 2>&1; CP=$CP:$j
done
mkdir "$W/out"
javac -encoding UTF-8 -source 8 -target 8 -nowarn -Xlint:none -bootclasspath "$AJ" -cp "${CP#:}" -d "$W/out" \
  "$ROOT"/src/com/brentvatne/react/ReactVideoViewManager.java "$ROOT"/src/dinboxfix/*.java 2>&1 | grep -v "^Note:\|^Picked up" || true
(cd "$W/out" && zip -qr "$W/ours.jar" .)
sh "$D2J/d2j-jar2dex.sh" -f -o "$W/classes.dex" "$W/ours.jar" >/dev/null 2>&1
smali() { mkdir -p "$W/x" && cp "$1" "$W/x/classes.dex" && (cd "$W/x" && rm -f x.apk && zip -q x.apk classes.dex) && java -jar "$APKTOOL" d -r -f -o "$2" "$W/x/x.apk" >/dev/null 2>&1; }
smali "$W/classes.dex" "$W/s1"; smali "$ROOT/media3/media3.dex" "$W/s2"

echo "== 4/6 change the app"
rm -f "$W/a/smali/com/brentvatne/react/ReactVideoViewManager.smali"
mkdir -p "$W/a/smali_classes4" && cp -r "$W/s2/smali/." "$W/s1/smali/." "$W/a/smali_classes4/"
python3 "$ROOT/scripts/patch.py" "$W/a" "$VERSION_CODE" "$VERSION_NAME" "$ROOT/src"

echo "== 5/6 build"
java -jar "$APKTOOL" b -o "$W/u.apk" "$W/a" 2>&1 | grep -iE "error|exception|Built"

echo "== 6/6 sign"
java -jar "$SIGNER" -a "$W/u.apk" -o "$W/s" --ks "$KS" --ksAlias "$ALIAS" --ksPass "$KS_PASS" --ksKeyPass "$KEY_PASS" >/dev/null
cp "$W"/s/*.apk "$OUT"; sha256sum "$OUT"
