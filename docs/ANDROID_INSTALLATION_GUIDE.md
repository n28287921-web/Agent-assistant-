# Android Installation & Setup Guide — AI Mobile Agent 2.0

## 1. Install the APK (Android 10+)
1. Transfer `app-debug.apk` (or signed `app-release.apk`) to your Android phone.
2. Tap the APK file and enable **Install unknown apps** for your File Manager / Browser if prompted.
3. Launch **AI Mobile Agent 2.0**.

## 2. First-Run Permission Dashboard Setup
Open the **Permissions** tab inside the app to inspect live `ON / OFF` indicators:

1. **Core Runtime Permissions** — Tap **Grant Core Runtime Permissions** to authorize:
   - **Microphone** (`RECORD_AUDIO`) for Hindi + English speech input
   - **Camera** (`CAMERA`) for photo capture and Gemini Vision analysis
   - **Contacts** (`READ_CONTACTS`) to resolve contact names for calls and WhatsApp
   - **Phone** (`CALL_PHONE`) for confirmed outgoing calls
   - **Notifications** (`POST_NOTIFICATIONS`, Android 13+) for WorkManager alerts
2. **Photo Picker** — Uses Android's zero-permission Photo Picker (no broad storage access required).
3. **Notification Access (Manual Approval)** — Tap **Open Notification Access** → select **AI Mobile Agent 2.0** → toggle **Allow notification access ON**.
4. **Accessibility Service (Manual Approval)** — Tap **Open Accessibility** → **Downloaded Apps** → **AI Mobile Agent 2.0** → toggle **ON** to permit Back/Home/Recents and confirmed UI tap actions.
5. **Battery Optimization** — Tap **Battery Settings** and set **AI Mobile Agent 2.0** to **Unrestricted** if you use 15-minute WorkManager Netlify background syncs.

## 3. Safety Confirmation Guarantee
Every WhatsApp send, phone call, Instagram share/publish, dashboard upload, and Accessibility UI action opens a **Safety Confirmation Dialog** where you can inspect, edit, confirm, or cancel before execution.
