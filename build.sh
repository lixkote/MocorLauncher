#!/bin/bash
# needs: aapt dalvik-exchange zipalign apksigner openjdk-8 + android.jar from api 19
set -e
cd "$(dirname "$0")"
JAR=${ANDROID_JAR:-android-19.jar}
J8=${JAVA8:-/usr/lib/jvm/java-8-openjdk-amd64}
KS=${KEYSTORE:-key.jks}
KP=${KEYSTORE_PASS:-android}
rm -rf out && mkdir -p out/gen out/cls
aapt package --auto-add-overlay -f -m -J out/gen -M AndroidManifest.xml -S res -I "$JAR" -F out/raw.apk
"$J8/bin/javac" -nowarn -source 1.7 -target 1.7 -encoding UTF-8 -bootclasspath "$JAR" -d out/cls out/gen/pl/mocor/launcher/R.java src/pl/mocor/launcher/*.java
dalvik-exchange --dex --min-sdk-version=19 --output=out/classes.dex out/cls
(cd out && aapt add raw.apk classes.dex >/dev/null)
zipalign -f 4 out/raw.apk out/aligned.apk
[ -f "$KS" ] || keytool -genkeypair -keystore "$KS" -storepass "$KP" -keypass "$KP" -alias mocor -keyalg RSA -keysize 2048 -sigalg SHA256withRSA -validity 10000 -dname "CN=MocorLauncher"
# 4.4 only gets v1 signatures
apksigner sign --ks "$KS" --ks-pass "pass:$KP" --key-pass "pass:$KP" --v1-signing-enabled true --v2-signing-enabled true --min-sdk-version 19 --out MocorLauncher.apk out/aligned.apk
apksigner verify --min-sdk-version 19 --max-sdk-version 19 -v MocorLauncher.apk
