# Trade Wing — Signed Release Build Setup

This repository includes `.github/workflows/build-release.yml` to build and sign production **APK** (`app-release.apk`) and **Google Play App Bundle** (`app-release.aab`) artifacts using Firebase reCAPTCHA App Check (no debug token prompt on end-user devices).

## 1. Generate Your Upload Keystore (One-Time)

Run this locally (keep the `.jks` file backed up safely and **never commit it to Git**):

```bash
keytool -genkey -v \
  -keystore my-upload-key.jks \
  -alias upload \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000
```

> **Important:** `app/build.gradle.kts` expects the key alias **`upload`**.

## 2. Encode the Keystore as Base64

- **Linux / macOS:**
  ```bash
  base64 -w 0 my-upload-key.jks > release-keystore.b64
  ```
- **macOS (if `-w` is unavailable):**
  ```bash
  base64 -i my-upload-key.jks | tr -d '\n' > release-keystore.b64
  ```
- **Windows (PowerShell):**
  ```powershell
  [Convert]::ToBase64String([IO.File]::ReadAllBytes("my-upload-key.jks")) | Set-Content release-keystore.b64
  ```

## 3. Add GitHub Actions Secrets

In your GitHub repository, open **Settings → Secrets and variables → Actions** and add:

| Secret Name | Value |
|---|---|
| `RELEASE_KEYSTORE_BASE64` | Full contents of `release-keystore.b64` |
| `RELEASE_STORE_PASSWORD` | Your keystore password |
| `RELEASE_KEY_PASSWORD` | Your `upload` key password |
| `GOOGLE_SERVICES_JSON` | *(Only if `app/google-services.json` is not committed)* |

## 4. Register Release SHA-1 for Google Sign-In

1. Run **Build Signed Release APK & AAB** (via **Actions → Run workflow** or by pushing a tag like `git tag v1.0.0 && git push origin v1.0.0`).
2. Copy the **SHA-1** (and **SHA-256**) printed in the workflow Summary.
3. Add them in **Firebase Console → Project Settings → Your Android App (`com.aistudio.tradepulse.vktmrx`) → Add fingerprint**.
   - If publishing on **Google Play**, also add Google Play's **App Signing key SHA-1** from Play Console → *App integrity*.
