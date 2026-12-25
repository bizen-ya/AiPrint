#!/usr/bin/env bash
# Construit AiPrint.apk sans Android Studio ni SDK Google.
# Paquets Ubuntu : aapt apksigner zipalign dalvik-exchange, JDK 17 ou plus, Maven.
# Variables : KEYSTORE et KEYSTORE_PASS_FILE (clé de signature et fichier de son mot de passe).
set -euo pipefail
cd "$(dirname "$0")/.."
VERSION_CODE=16
VERSION_NAME=0.13.1
SDK=14-robolectric-10818077   # les classes et ressources d'Android 14, publiées par Robolectric
JAR=${ANDROID_JAR:-$HOME/.m2/repository/org/robolectric/android-all/$SDK/android-all-$SDK.jar}
[ -f "$JAR" ] || mvn -q -B dependency:get -Dtransitive=false -Dartifact=org.robolectric:android-all:$SDK
O=build/apk
rm -rf $O && mkdir -p $O/gen $O/classes
aapt2 compile --dir app/src/main/res -o $O/res.zip
sed 's#<manifest #<manifest package="org.bizen.aiprint" #' app/src/main/AndroidManifest.xml > $O/AndroidManifest.xml
aapt2 link -I "$JAR" --manifest $O/AndroidManifest.xml --java $O/gen --auto-add-overlay \
  --min-sdk-version 28 --target-sdk-version 34 --version-code $VERSION_CODE --version-name $VERSION_NAME \
  -A app/src/main/assets -o $O/base.apk $O/res.zip
# Pas de lambdas : dalvik-exchange ne sait pas les convertir.
javac -nowarn -Xlint:-options -encoding UTF-8 --release 8 -cp "$JAR:app/libs/zxing-core-3.5.3.jar" \
  -d $O/classes $(find app/src/main/java $O/gen -name '*.java')
dalvik-exchange --dex --min-sdk-version=28 --output=$O/classes.dex $O/classes app/libs/zxing-core-3.5.3.jar
(cd $O && zip -q base.apk classes.dex)
zipalign -f 4 $O/base.apk $O/aligned.apk
apksigner sign --ks "$KEYSTORE" --ks-pass "file:$KEYSTORE_PASS_FILE" --min-sdk-version 28 --v2-signing-enabled true --v3-signing-enabled true --out build/AiPrint.apk $O/aligned.apk
apksigner verify --min-sdk-version 28 build/AiPrint.apk
ls -l build/AiPrint.apk
