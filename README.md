<div align="center">

<img src="docs/banner.svg" alt="ReelVault" width="100%" />

# ReelVault

**save any reel. keep it yours.**

[![Platform](https://img.shields.io/badge/Android-24%2B-FF4D6D?style=for-the-badge&logo=android&logoColor=white)](#)
[![Kotlin](https://img.shields.io/badge/Kotlin-1.9.24-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](#)
[![Gradle](https://img.shields.io/badge/Gradle-8.7-02303A?style=for-the-badge&logo=gradle&logoColor=white)](#)
[![License](https://img.shields.io/badge/License-MIT-141821?style=for-the-badge)](#)

[![Download APK](https://img.shields.io/badge/⬇_DOWNLOAD_APK-FF4D6D?style=for-the-badge&logo=android&logoColor=white)](https://github.com/Ximanta99Error/reelvault/releases/latest)
[![Releases](https://img.shields.io/badge/RELEASES-141821?style=for-the-badge&logo=github&logoColor=white)](https://github.com/Ximanta99Error/reelvault/releases)
[![Source](https://img.shields.io/badge/SOURCE-141821?style=for-the-badge&logo=github&logoColor=white)](https://github.com/Ximanta99Error/reelvault)

</div>

---

## ✨ What it does

| | |
|---|---|
| 📥 | Download any **public** Instagram reel or post video to your phone |
| 🔗 | **Share sheet** — tap Share in Instagram → ReelVault opens with the link already loaded |
| 📋 | **Paste** — copy a link, open ReelVault, tap Paste → Fetch |
| 🖼️ | **Thumbnail preview** before you commit to a download |
| 📁 | Saves straight to `Movies/ReelVault` via MediaStore — shows in Gallery instantly |
| 🔒 | No login, no tracking, no backend, no ads |

---

## 📱 How to use

### From Instagram
1. Open any reel or post
2. Tap **Share** → **ReelVault**
3. Thumbnail loads → tap **Download to phone**

### From a copied link
1. Copy the reel URL from Instagram
2. Open **ReelVault** → tap **Paste** → **Fetch**
3. Tap **Download to phone**

---

## 🛠️ Build & release — all from the GitHub web UI

No terminal, no local Gradle, no Android Studio needed. Everything below is browser-only.

### 1️⃣ Generate the signing keystore (one time)

1. Go to **Actions** tab → **Generate Keystore (one-time)** → **Run workflow** → **Run workflow**
2. Wait ~30 s → open the finished run → scroll to **Artifacts** → download **`reelvault-keystore-secrets`**
3. Unzip → open `keystore-secrets.txt` — it has four lines:
   - `KEYSTORE_BASE64`
   - `KEYSTORE_PASSWORD`
   - `KEY_ALIAS`
   - `KEY_PASSWORD`
4. **Back this file up somewhere safe.** If you lose it, you can never ship an update under the same package name.

### 2️⃣ Add the four secrets

1. Repo → **Settings** → **Secrets and variables** → **Actions** → **New repository secret**
2. Add all four, one at a time, pasting each value from the file above
3. Names must match exactly: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`

### 3️⃣ Cut a release

1. Repo → **Releases** → **Draft a new release**
2. **Choose a tag** → type `v1.0.0` → **Create new tag on publish**
3. Title: `ReelVault v1.0.0` · write notes · **Publish release**
4. The tag push fires **Release Build** → APK builds, signs, and attaches to the release automatically
5. Refresh the release page — **`ReelVault-v1.0.0.apk`** is there under Assets

Every future version is the same: `v1.1.0`, `v1.2.0`, `v2.0.0` — bump the tag, publish, done.

---

## 🗂️ Project layout

```
.github/workflows/
├── generate-keystore.yml   → one-time keystore generator
└── release.yml             → tag-triggered signed APK build + release upload
app/src/main/
├── java/com/ximanta/reelvault/MainActivity.kt
├── res/layout/activity_main.xml
├── res/drawable/ic_logo.xml
├── res/mipmap-anydpi*/     → adaptive + legacy launcher icons
├── res/values/             → colors, strings, theme
└── AndroidManifest.xml     → share + view intent filters
```

---

## 🔒 Privacy

ReelVault talks only to `instagram.com` to resolve a public media URL, and to the CDN hosting the video. No account, no analytics, no server of ours in the loop.

---

## 📄 License

MIT — do whatever, just don't blame us.
