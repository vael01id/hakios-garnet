#!/usr/bin/env python3
"""Build, align, and sign HakiOS-Switcher.apk cleanly using Windows JDK 21 + WSL Android SDK tools."""
import glob
import os
import subprocess

APP_WIN = os.path.dirname(os.path.abspath(__file__))
APP_WSL = "/mnt/" + APP_WIN[0].lower() + APP_WIN[2:].replace("\\", "/")
OUT_WSL = os.path.dirname(os.path.dirname(APP_WSL)) + "/HakiOS-Switcher.apk"
BUILD_WIN = os.path.join(APP_WIN, "build")
JAVAC = r"C:\Program Files\OpenLogic\jdk-21.0.8.9-hotspot\bin\javac.exe"
KEYTOOL = r"C:\Program Files\OpenLogic\jdk-21.0.8.9-hotspot\bin\keytool.exe"
SDK = "/home/garnet/android-tiny-sdk"

os.makedirs(os.path.join(BUILD_WIN, "classes"), exist_ok=True)

print("[1/4] Compiling resources with aapt2...")
step1 = f"""set -e
B="{APP_WSL}/build"
rm -rf "$B/res_flat" "$B/gen" "$B/unsigned.apk" "$B/aligned.apk" "$B/dex" "$B/classes"
mkdir -p "$B/res_flat" "$B/gen" "$B/dex" "$B/classes"
"{SDK}/android-14/aapt2" compile --dir "{APP_WSL}/res" -o "$B/res_flat/res.zip"
"{SDK}/android-14/aapt2" link -o "$B/base.apk" -I "{SDK}/android-34/android.jar" --manifest "{APP_WSL}/AndroidManifest.xml" --java "$B/gen" "$B/res_flat/res.zip"
cp "{SDK}/android-34/android.jar" "$B/android.jar"
"""
subprocess.run(["wsl", "-e", "bash", "-c", step1], check=True)

print("[2/4] Compiling Java sources with JDK 21 (--release 11)...")
java_files = [
    os.path.join(BUILD_WIN, "gen", "com", "hakios", "switcher", "R.java"),
    os.path.join(APP_WIN, "src", "com", "hakios", "switcher", "RootOps.java"),
    os.path.join(APP_WIN, "src", "com", "hakios", "switcher", "MainActivity.java"),
    os.path.join(APP_WIN, "src", "com", "hakios", "switcher", "BootIosTileService.java"),
]
subprocess.run([
    JAVAC, "--release", "11",
    "-classpath", os.path.join(BUILD_WIN, "android.jar"),
    "-d", os.path.join(BUILD_WIN, "classes"),
] + java_files, check=True)

print("[3/4] Ensuring signing keystore...")
ks_win = os.path.join(APP_WIN, "hakios-switcher.jks")
if not os.path.exists(ks_win):
    subprocess.run([
        KEYTOOL, "-genkeypair", "-v",
        "-keystore", ks_win,
        "-storepass", "hakios165", "-keypass", "hakios165",
        "-alias", "hakios", "-keyalg", "RSA", "-keysize", "2048", "-validity", "10000",
        "-dname", "CN=HakiOS Switcher, O=HakiOS Garnet, C=ID",
    ], check=True)

print("[4/4] Running d8, zip, zipalign, and apksigner...")
step4 = f"""set -e
B="{APP_WSL}/build"
cd "$B/classes"
"{SDK}/android-14/d8" --min-api 29 --lib "{SDK}/android-34/android.jar" --output "$B/dex" $(find . -name '*.class')
cp "$B/base.apk" "$B/unsigned.apk"
python3 -c '
import zipfile, os
with zipfile.ZipFile("{APP_WSL}/build/unsigned.apk", "a", zipfile.ZIP_DEFLATED) as zf:
    zf.write("{APP_WSL}/build/dex/classes.dex", "classes.dex")
'
"{SDK}/android-14/zipalign" -f -p 4 "$B/unsigned.apk" "$B/aligned.apk"
"{SDK}/android-14/apksigner" sign --ks "{APP_WSL}/hakios-switcher.jks" --ks-pass pass:hakios165 --key-pass pass:hakios165 --out "{OUT_WSL}" "$B/aligned.apk"
"{SDK}/android-14/apksigner" verify --verbose "{OUT_WSL}" | head -n 6
ls -lh "{OUT_WSL}"
"""
subprocess.run(["wsl", "-e", "bash", "-c", step4], check=True)
print("APK BUILD SUCCESS!")
