# Root Desktop Controller — Termux & Android Studio Build Guide

## Option A: Build Directly in Termux (No PC Required)
1. Install OpenJDK 17, Gradle, and unzip:
   ```bash
   pkg update && pkg upgrade -y
   pkg install -y openjdk-17 gradle unzip wget aapt2
   ```
2. Install Android SDK Command-Line Tools (if not already installed):
   ```bash
   mkdir -p $HOME/android-sdk/cmdline-tools
   cd $HOME/android-sdk/cmdline-tools
   wget https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip
   unzip commandlinetools-linux-11076708_latest.zip && mv cmdline-tools latest
   export ANDROID_HOME=$HOME/android-sdk
   export PATH=$PATH:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools
   yes | sdkmanager --licenses
   sdkmanager "platform-tools" "platforms;android-35" "build-tools;35.0.0"
   ```
3. Unzip this project, point `aapt2` to Termux's native binary if on ARM64, and build the Debug APK:
   ```bash
   unzip RootDesktopController.zip -d RootDesktopController
   cd RootDesktopController
   echo "android.aapt2FromMavenOverride=$(which aapt2)" >> gradle.properties
   gradle assembleDebug
   ```
   Output APK: `app/build/outputs/apk/debug/app-debug.apk`

## Option B: Build in Android Studio
1. Extract `RootDesktopController.zip`.
2. Open the folder in Android Studio (Koala / Ladybug or newer) with JDK 17.
3. Click **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
