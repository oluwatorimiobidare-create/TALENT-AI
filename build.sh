#!/data/data/com.termux/files/usr/bin/bash
set -e
cd "$(dirname "$0")"

JARS="$PREFIX/share/java"
ANDROID_JAR="$HOME/android-platform/android-13/android.jar"
RES_JAR="$HOME/android-platform/android-13/android.jar"
KEYSTORE="$HOME/.talent-debug.keystore"

echo "1/6 Cleaning old build..."
rm -rf build
mkdir -p build/classes build/dex

echo "2/6 Compiling icon and color files..."
aapt2 compile --dir res -o build/res.zip

echo "3/6 Compiling Java..."
ecj -proc:none -bootclasspath "$ANDROID_JAR" \
    -d build/classes $(find src -name '*.java')

echo "4/6 Converting to Android format (dex)..."
java -cp "$JARS/d8.jar" com.android.tools.r8.D8 \
    --release --min-api 26 --lib "$ANDROID_JAR" \
    --output build/dex $(find build/classes -name '*.class')

echo "5/6 Packaging the APK..."
aapt2 link -o build/app.unsigned.apk -I "$RES_JAR" \
    --manifest AndroidManifest.xml \
    --min-sdk-version 26 --target-sdk-version 29 \
    --version-code 12 --version-name 2.1 \
    build/res.zip
(cd build/dex && zip -q ../app.unsigned.apk classes.dex)

zip -qr build/app.unsigned.apk assets
echo "6/6 Signing..."
if [ ! -f "$KEYSTORE" ]; then
    echo "   Creating a personal test signing key (one time)..."
    keytool -genkeypair -keystore "$KEYSTORE" -alias talent \
        -keyalg RSA -keysize 2048 -validity 10000 \
        -storepass android -keypass android -dname "CN=Talent Test"
fi
apksigner sign --ks "$KEYSTORE" --ks-pass pass:android \
    --key-pass pass:android --out build/Talent.apk build/app.unsigned.apk
apksigner verify build/Talent.apk

echo ""
echo "DONE: build/Talent.apk"
