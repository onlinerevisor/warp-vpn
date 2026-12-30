#!/data/data/com.termux/files/usr/bin/bash
set -e
source ~/android-env.sh
cd ~/warp-app
rm -rf classes gen base.apk classes.dex aar
mkdir -p classes gen aar
cd aar && unzip -q ../libs/tunnel-1.0.20251231.aar && cd ..
aapt2 compile --dir res -o res.zip
aapt2 link -o base.apk -R res.zip -A assets -I ~/android-sdk/platforms/android-35/android.jar --manifest AndroidManifest.xml --java gen
javac -encoding UTF-8 -source 17 -target 17 -cp ~/android-sdk/platforms/android-35/android.jar:aar/classes.jar:libs/okhttp-4.12.0.jar:libs/okio-jvm-3.6.0.jar:libs/kotlin-stdlib-1.8.21.jar -d classes $(find src -name '*.java')
d8 --lib ~/android-sdk/platforms/android-35/android.jar --output . $(find classes -name '*.class') aar/classes.jar libs/okhttp-4.12.0.jar libs/okio-jvm-3.6.0.jar libs/kotlin-stdlib-1.8.21.jar
zip -q base.apk classes.dex
mkdir -p lib
cp -r aar/jni/* lib/ 2>/dev/null || true
# zip native libs uncompressed-ish (stored ok for extractNativeLibs default true on old target; we use deflate)
zip -q -r base.apk lib
if [ ! -f debug.keystore ]; then
  keytool -genkeypair -keystore debug.keystore -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi
apksigner sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android --out warpapp.apk base.apk
apksigner verify warpapp.apk
ls -lh warpapp.apk
