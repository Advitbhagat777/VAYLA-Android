# VAYLA AI — Native Android Studio Project (Kotlin + Jetpack Compose)

VAYLA AI is a Kotlin + Jetpack Compose Android application designed for **Realme P4** (Android 14/15, targetSdk 35) and compatible Android 8.0+ (API 26+) phones, paired with a companion Express + Gemini backend (`server.ts`).

---

## 1. Root Cause Fix for `Value <!doctype ... cannot be converted to JSONObject`

Previously, exporting the Android Studio ZIP embedded `ais-dev-*` (a cookie-authenticated Google AI Studio browser preview URL) as `DEFAULT_SERVER_URL`. When the Android app made an HTTP POST to `/api/chat` without browser login cookies, Google's preview gateway returned a `302` redirect to a Google Sign-In HTML page (`<!doctype html>...`), crashing `JSONObject(body)`.

### How This Has Been Fixed
1. **Android (`GeminiClient.kt`)**:
   - Disables blind redirects (`instanceFollowRedirects = false`) and checks `ConnectivityManager`, HTTP status, `Content-Type`, and leading `<` characters **before** invoking `JSONObject(...)`.
   - Returns clear human-readable diagnostics for **Internet disconnected**, **Server unavailable**, **HTML auth/preview URL**, **Invalid API key**, **AI quota exceeded (429)**, **Request timeout**, **Invalid response**, and **Server errors**.
   - Adds **Test Server** (`GET /api/health`) and **Auto / VAYLA Backend Server / Direct Gemini Key** modes in **Settings -> AI Configuration**.
2. **Backend (`server.ts`)**:
   - Enforces JSON-only responses on all `/api/*` endpoints (including malformed JSON bodies, 413 payload size limits, and an explicit `/api/{*splat}` 404 JSON catch-all before Vite's HTML SPA fallback).
   - Verifies free-tier model availability (`gemini-4-hydrogen`, `gemini-3.5-flash-lite`) and documents why `gemini-3.8-flash` is not used as a general chat model (only TTS variants exist; never switches silently to paid models).

---

## 2. Backend Secret & Deployment Instructions

> **SECURITY RULE**: NEVER put `GEMINI_API_KEY` inside Android source code, `build.gradle.kts`, or your APK, and NEVER commit `.env` or secrets to GitHub.

### A. Configure `GEMINI_API_KEY` Secret
1. Get a free API key from [Google AI Studio](https://aistudio.google.com/app/apikey).
2. **In AI Studio Build**: Open **Settings -> Secrets** and add `GEMINI_API_KEY`.
3. **On Cloud Run / Railway / Render / VPS**: Set `GEMINI_API_KEY` in the platform's environment secrets panel (or `.env` on the server host, which is gitignored).

### B. Deploy the Backend to a Public HTTPS URL (Required for Phone Access)
Because `ais-dev-*` URLs require browser authentication, deploy `/server.ts` to get a public `https://...` URL:
```bash
npm install
npm run build
NODE_ENV=production npm start
```
Optional Cloud Run deploy:
```bash
gcloud run deploy vayla-backend \
  --source . \
  --port 3000 \
  --allow-unauthenticated \
  --set-env-vars NODE_ENV=production \
  --set-secrets GEMINI_API_KEY=GEMINI_API_KEY:latest
```
Verify the deployed server returns valid JSON:
```bash
curl -s https://YOUR-PUBLIC-BACKEND-URL/api/health
```

### C. Connect Your Android App (Auto-Connects on Launch)
On launch, **VAYLA AI** opens directly to **AI Chat** and automatically tests the server URL or saved Gemini key:
- **Zero-Tap Auto-Connect (via Public Backend)**: When you set `VAYLA_BACKEND_URL` in GitHub Repository Variables (or deploy `server.ts` with `PUBLIC_BACKEND_URL`), the compiled APK automatically connects as soon as you open the app—with **zero API keys inside the APK**.
- **15-Second In-App Quick Connect (No Server Required)**: If no public backend URL is configured yet, tap **Get Free Key** right inside the first Chat screen, copy your free key from Google AI Studio, paste it, and tap **Connect Now**. It auto-selects a verified free-tier Gemini model (`gemini-2.5-flash` / `gemini-2.5-flash-lite`) immediately.

---

## 3. Build the APK in GitHub (No Android Studio Needed)

This repository includes `.github/workflows/build-android-apk.yml`:
1. Push this repository to GitHub (use **GitHub** in AI Studio or `git push`).
2. *(Optional for zero-tap auto-connect)* In your GitHub repo go to **Settings -> Secrets and variables -> Actions -> Variables** and add `VAYLA_BACKEND_URL` = your deployed `https://...` backend URL. Never commit `GEMINI_API_KEY` to GitHub!
3. Open your repo's **Actions** tab -> select **Build VAYLA AI Android APK** -> click **Run workflow**.
4. When the workflow finishes (~2–3 minutes), download the **`VAYLA-AI-debug-apk`** artifact zip, extract `app-debug.apk`, and install it on your **Realme P4**.

---

## 4. How to Build the APK Locally in Android Studio

1. Download the ZIP via **Download for Android Studio** inside the web app (or open the `/android` folder in this repository).
2. Extract the ZIP to a clean folder (e.g., `C:\Projects\VAYLA-Android-Studio`).
3. Open **Android Studio** (Ladybug 2024.2 or newer).
4. Select **File -> Open...** and choose the `VAYLA-Android-Studio` folder (must contain `settings.gradle.kts`).
5. Wait for **Gradle Sync** to download dependencies (uses JDK 17).
6. Build APK: **Build -> Build Bundle(s) / APK(s) -> Build APK(s)** (or run `./gradlew assembleDebug`).
7. Locate the output APK at `app/build/outputs/apk/debug/app-debug.apk`.

### Install on Realme P4
- Enable **Developer options** (tap **Build number** 7 times in **About device -> Version**) and turn on **USB debugging**.
- Run `adb install -r app/build/outputs/apk/debug/app-debug.apk` or click **Run ▶** in Android Studio.

---

## 4. Future Robot Integration

See [`ROBOT_ARCHITECTURE.md`](./ROBOT_ARCHITECTURE.md) for the complete 4-module architecture (Android App, ESP32 Motor/Sensor Controller, Onboard Robot Computer, Shared AI Backend), hardware BoM, and BLE/HTTP protocol specifications.
