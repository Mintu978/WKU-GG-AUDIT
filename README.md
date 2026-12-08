# WKU Audit — Wolkite University Gibi Gubae Audit & Inspection Portal

Android application built with Kotlin, Jetpack Compose, Material 3, Firebase Firestore, Google Sign-In (Credential Manager), and Firebase AI Logic.

## GitHub Actions APK Build Setup

AI Studio excludes `app/google-services.json` when pushing to GitHub. To build a working APK via the **Build Android APK** workflow (`.github/workflows/build-apk.yml`), add the following repository secrets under **Settings → Secrets and variables → Actions**:

1. **`GOOGLE_SERVICES_JSON`** *(Required)*: Paste the full JSON contents of `app/google-services.json` from your AI Studio workspace.
2. **`DEBUG_KEYSTORE_BASE64`** *(Optional if `debug.keystore.base64` is present in the repo)*: Paste the contents of `debug.keystore.base64` so every APK is signed with the SHA-1 fingerprint registered in Firebase.

After adding the secrets, go to **Actions → Build Android APK → Run workflow** to generate and publish `WKU-Audit.apk` under **Releases**.
