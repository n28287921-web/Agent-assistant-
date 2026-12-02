# AI Mobile Agent 2.0

Native Android Companion App (`com.nasim.aimobileagent`) built with Kotlin & Jetpack Compose alongside a Netlify HTTPS Web Dashboard.

## Included Modules & Files
- `app/src/main/java/com/example/` — Kotlin source code (Gemini AI Logic, Bilingual Hindi/English Female Voice Assistant, Permission Dashboard, WorkManager Automation, Notification Listener, Accessibility Service, Contacts/Call/WhatsApp/Instagram integrations, Netlify HTTPS Client)
- `app/src/main/AndroidManifest.xml` — Permissions, `FileProvider`, `NotificationListenerService`, `AccessibilityService`, and Android 11+ `<queries>`
- `app/src/main/res/` — Adaptive launcher icons, density mipmaps, bundled Google Fonts (`Space Grotesk`, `Plus Jakarta Sans`, `JetBrains Mono`), drawables, XML configs, and string resources
- `gradle/wrapper/` + `gradlew` + `gradlew.bat` — Gradle 9.3.1 Wrapper for local builds without GitHub Actions
- `netlify-dashboard/` — Static web dashboard & serverless HTTPS functions (`agent-sync`, `gemini-chat`, `whatsapp-send`, `instagram-publish`)
- `docs/` — Installation, build, and credentials guides

---

## Local Debug APK Build Instructions (No GitHub Actions Required)

### Prerequisites
1. **JDK 17** (Temurin / OpenJDK 17)
2. **Android SDK** with Platform `36` & Build-Tools installed (`ANDROID_HOME` or `ANDROID_SDK_ROOT` set, or open once in Android Studio)

### Step 1: Materialize `debug.keystore` in the Project Root
`app/build.gradle.kts` signs debug builds with `${rootDir}/debug.keystore` (matching the SHA-1 registered in `app/google-services.json`). Run one of the following in the project root:

**Linux / macOS:**
```bash
base64 -d debug.keystore.base64 > debug.keystore
chmod +x gradlew
```

**Windows (PowerShell):**
```powershell
[IO.File]::WriteAllBytes("debug.keystore", [Convert]::FromBase64String((Get-Content debug.keystore.base64 -Raw)))
```

*(If `debug.keystore.base64` is absent, generate a local debug keystore with `keytool -genkey -v -keystore debug.keystore -storepass android -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"`.)*

### Step 2: Build the Debug APK
**Linux / macOS:**
```bash
./gradlew :app:assembleDebug
```

**Windows:**
```cmd
gradlew.bat :app:assembleDebug
```

**Output Debug APK:**
`app/build/outputs/apk/debug/app-debug.apk`

### Step 3: Install on Android 10+ Device
- Enable USB Debugging or transfer `app-debug.apk` to your phone and install directly, or run:
  ```bash
  adb install -r app/build/outputs/apk/debug/app-debug.apk
  ```
- See `docs/ANDROID_INSTALLATION_GUIDE.md` for enabling runtime permissions, Notification Access, Accessibility Service, and Battery Optimization settings.

---

## Release APK & Netlify Setup
- See `docs/APK_BUILD_INSTRUCTIONS.md` for signed Release APK/AAB builds and Netlify deployment.
- See `docs/CREDENTIALS_AND_PERMISSIONS.md` for Firebase App Check, Netlify tokens, and Meta official API setup.
