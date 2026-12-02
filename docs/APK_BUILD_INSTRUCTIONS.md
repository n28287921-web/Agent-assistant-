# APK Build Instructions — AI Mobile Agent 2.0

- **App Name:** AI Mobile Agent 2.0
- **Application ID / Package:** `com.nasim.aimobileagent`
- **Min SDK:** Android 7.0 (API 24) — full Android 10+ (API 29–36) compatibility
- **Target / Compile SDK:** 36

## 1. Prerequisites
- JDK 17 (or Android Studio Ladybug / Meerkat)
- Android SDK Platform 36 & Build-Tools
- `app/google-services.json` (already provisioned for Firebase AI Logic + App Check)

## 2. Build Debug APK (Standalone, No GitHub Actions Required)
From the project root, materialize `debug.keystore` and run the included Gradle Wrapper:

```bash
base64 -d debug.keystore.base64 > debug.keystore
chmod +x gradlew
./gradlew :app:assembleDebug
```
On Windows PowerShell:
```powershell
[IO.File]::WriteAllBytes("debug.keystore", [Convert]::FromBase64String((Get-Content debug.keystore.base64 -Raw)))
.\gradlew.bat :app:assembleDebug
```
Output APK:
`app/build/outputs/apk/debug/app-debug.apk`

## 3. Build Signed Release APK / AAB
Configure your upload keystore environment variables:
```bash
export KEYSTORE_PATH=/path/to/my-upload-key.jks
export STORE_PASSWORD=your_store_password
export KEY_PASSWORD=your_key_password
```
Then build:
```bash
gradle :app:assembleRelease
# or Android App Bundle for Google Play:
gradle :app:bundleRelease
```
Release outputs:
- APK: `app/build/outputs/apk/release/app-release.apk`
- AAB: `app/build/outputs/bundle/release/app-release.aab`

For release builds, ensure your reCAPTCHA Enterprise site key is set in `app/src/main/res/values/firebase_applet_config.xml` (`recaptcha_site_key`) so Firebase App Check attestation succeeds.

## 4. Automated GitHub Actions Release APK (`.github/workflows/release-apk.yml`)
1. Generate your upload keystore (`keyAlias = "upload"`) if you don't have one yet:
   ```bash
   keytool -genkey -v -keystore my-upload-key.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload
   base64 -w 0 my-upload-key.jks
   ```
2. Add these 3 secrets in **GitHub Repository Settings → Secrets and variables → Actions**:
   - `RELEASE_KEYSTORE_BASE64` — base64 string of `my-upload-key.jks`
   - `STORE_PASSWORD` — keystore password
   - `KEY_PASSWORD` — key password
3. Push a git tag (e.g. `git tag v2.0.0 && git push origin v2.0.0`) or run **Build & Publish Release APK** manually from the Actions tab. The workflow builds with JDK 17 + Gradle 9.3.1 and attaches the signed APK to the GitHub Release using `GITHUB_TOKEN`.

## 5. Deploy Netlify Web Dashboard
1. Push `/netlify-dashboard` (or set Netlify Base Directory to `netlify-dashboard`).
2. Add environment variables in **Netlify Site Settings → Environment Variables**:
   - `AGENT_SYNC_TOKEN` — strong random secret shared with your Android app's **Connect** tab
   - `GEMINI_API_KEY` — used server-side by `/.netlify/functions/gemini-chat`
   - `WHATSAPP_ACCESS_TOKEN` — optional, for official Meta WhatsApp Cloud API
   - `INSTAGRAM_ACCESS_TOKEN` — optional, for official Meta Instagram Graph API
3. Open the **Connect** tab inside the Android app, enter `https://<your-site>.netlify.app` and your `AGENT_SYNC_TOKEN`, save, and tap **Sync Now**.
