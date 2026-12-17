# Kidu Soft (MiniXAMPP) Android Project

Local PHP & MySQL (MariaDB) server Android app supporting **32-bit (`armeabi-v7a`)** and **64-bit (`arm64-v8a`)**.

## About Us
- **Title:** Kidu Soft
- **Email:** brukkidanemariam@gmail.com

## How to Build APK

### Option 1: Android Studio
1. Open this extracted `KiduSoft_MiniXAMPP` folder in Android Studio.
2. Add your compiled `libphp.so` and `libmariadbd.so` into:
   - `app/src/main/jniLibs/armeabi-v7a/` (32-bit)
   - `app/src/main/jniLibs/arm64-v8a/` (64-bit)
3. Click **Build > Build Bundle(s) / APK(s) > Build APK(s)**.

### Option 2: GitHub Actions (No PC required)
1. Upload these files to a GitHub repository.
2. Go to the **Actions** tab and run **Build Kidu Soft APK**.
3. Download the generated `app-debug.apk` from **Artifacts**.
