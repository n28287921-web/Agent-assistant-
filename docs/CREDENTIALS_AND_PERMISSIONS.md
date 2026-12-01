# External Credentials & Manual Approval Reference

## 1. Gemini AI (Android & Web)
- **Android APK:** Uses **Firebase AI Logic** (`Firebase.ai` + **Firebase App Check**) configured via `app/google-services.json`. No `GEMINI_API_KEY` is embedded in the APK.
- **Netlify Web Dashboard:** Uses `GEMINI_API_KEY` stored securely in Netlify Environment Variables (`process.env.GEMINI_API_KEY`) inside `netlify/functions/gemini-chat.mjs`.

## 2. Netlify HTTPS Companion Sync
- Configure `AGENT_SYNC_TOKEN` in Netlify Environment Variables.
- Enter your `https://<site>.netlify.app` URL and Bearer token inside the app's **Connect** tab (stored locally in private `DataStore`, excluded from Android cloud backup).

## 3. WhatsApp & Instagram Official APIs
- **Zero-credential official Intents (work out of the box):**
  - WhatsApp: `https://wa.me/<phone>?text=<msg>` and `Intent.ACTION_SEND` (`com.whatsapp`)
  - Instagram: `Intent.ACTION_SEND` (`image/*` to `com.instagram.android`)
- **Optional Cloud/Graph API mode (Business/Creator accounts):**
  - Requires Meta Developer App credentials stored **only** on Netlify (`WHATSAPP_ACCESS_TOKEN`, `INSTAGRAM_ACCESS_TOKEN`) plus your Meta Phone Number ID / Instagram Business User ID entered in the **Connect** tab.

## 4. Manual Android System Approvals
Android restricts special services to explicit user toggles in System Settings:
- **Notification Listener Access** (`Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`)
- **Accessibility Service** (`Settings.ACTION_ACCESSIBILITY_SETTINGS`)
- **Unrestricted Battery Usage** (`Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`)
