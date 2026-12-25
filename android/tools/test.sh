#!/usr/bin/env bash
# Lance les tests (après tools/build.sh). Captures d'écran dans build/shots.
# LANGUE=de (en, es, it) : les mêmes tests et captures dans une autre langue, dans build/shots-de.
# Les classes androidx.test, publiées seulement chez Google, sont remplacées par des souches.
set -euo pipefail
cd "$(dirname "$0")/.."
M=$HOME/.m2/repository/org/robolectric; V=14-robolectric-10818077; D=$PWD/build/test
SDK=$M/android-all/$V/android-all-$V.jar
I=$M/android-all-instrumented/$V-i7/android-all-instrumented-$V-i7.jar
rm -rf $D/classes; mkdir -p $D/sdk $D/souches $D/classes/com/android/tools
[ -d $D/lib ] || mvn -q -B -f tools/test/pom.xml dependency:copy-dependencies -DoutputDirectory=$D/lib
[ -f "$I" ] || mvn -q -B dependency:get -Dtransitive=false -Dartifact=org.robolectric:android-all-instrumented:$V-i7
ln -sf "$I" $D/sdk/
[ -d $D/souches/out ] || (cd $D/souches && python3 "$OLDPWD/tools/test/souches_androidx.py" && javac --release 8 -nowarn -cp "$SDK" -d out $(find src -name '*.java'))
cat > $D/classes/com/android/tools/test_config.properties <<F
android_merged_manifest=$PWD/build/apk/AndroidManifest.xml
android_resource_apk=$PWD/build/apk/base.apk
android_custom_package=org.bizen.aiprint
F
CP="build/apk/classes:app/libs/zxing-core-3.5.3.jar:$D/souches/out:$(ls $D/lib/*.jar | tr '\n' ':')$SDK"
javac -nowarn --release 17 -d $D/classes -cp "$CP" app/src/test/java/org/bizen/aiprint/*.java
L=${LANGUE:-fr}; SHOTS=build/shots; [ $L = fr ] || SHOTS=build/shots-$L
run() { java -Dlangue=$L -Dshots=$SHOTS ${VIGNETTE:+-Dvignette=$VIGNETTE} -Drobolectric.offline=true -Drobolectric.dependency.dir=$D/sdk -cp "$D/classes:$CP" org.junit.runner.JUnitCore org.bizen.aiprint.$1 > $D/$1.txt 2>&1; }
run ProtocolTest & P=$!
run ScreenTest & S=$!
run KidsTest & K=$!
run CreationTest & C=$!
run LanguageTest & G=$!
run ImagesTest & I=$!
run FrescoTest & F=$!
R=0; wait $P || R=1; wait $S || R=1; wait $K || R=1; wait $C || R=1; wait $G || R=1; wait $I || R=1; wait $F || R=1
grep -hE '^OK|^Tests run|^[0-9]+\)' $D/*.txt
exit $R
