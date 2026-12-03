<div align="center">

<img src="docs/logo.png" alt="Onyx Fetch Logo" width="128" height="128" style="border-radius: 28px;" />

# Onyx Fetch

A fast, private, and lightweight browser for Android.

[![Build & Release](https://github.com/joseftobbias/onyx-browser-pro/actions/workflows/build.yml/badge.svg)](https://github.com/joseftobbias/onyx-browser-pro/actions/workflows/build.yml)
[![Latest Release](https://img.shields.io/github/v/release/joseftobbias/onyx-browser-pro?color=blue&label=Release)](https://github.com/joseftobbias/onyx-browser-pro/releases/latest)
[![Platform](https://img.shields.io/badge/Platform-Android%208.0%2B-3DDC84.svg?logo=android&logoColor=white)](https://developer.android.com)
[![License](https://img.shields.io/badge/License-GPL%20v3-blue.svg)](LICENSE)

<br />

[**Download APK**](https://github.com/joseftobbias/onyx-browser-pro/releases/latest) • [**Features**](docs/FEATURES.md) • [**Architecture**](docs/ARCHITECTURE.md) • [**Contributing**](CONTRIBUTING.md) • [**Security**](SECURITY.md) • [**Report an Issue**](https://github.com/joseftobbias/onyx-browser-pro/issues)

</div>

---

## About

Onyx Fetch is a lightweight, privacy-focused web browser for Android. Built on Android WebView and powered by Brave’s adblock-rust engine, it delivers fast browsing, built-in ad and tracker blocking, and essential modern browser features in a compact footprint.

---

## Features

- **Adblocking** – Blocks ads, popups, and trackers with Brave's native engine
- **UserScripts** – Built-in Tampermonkey & Violentmonkey engine to run, import, and edit custom scripts
- **Background Play & PiP** – Audio and video keep playing in the background, with Picture-in-Picture
- **Private & Secure** – On-device encrypted storage, per-site shields, and zero tracking
- **Multilingual** – Full native support for English and Spanish (Español)
- **Fast & Lightweight** – Instant startup, low memory usage, and no background bloat
- **Themes** – Google Light, Google Dark, and pure AMOLED black modes
- **Smart Tools** – Passkeys, external download manager handoff, and built-in QR scanner

---

## Download

Get the latest APK from [**GitHub Releases**](https://github.com/joseftobbias/onyx-browser-pro/releases/latest):

- **Most phones (recommended):** `arm64-v8a`
- **Older phones (32-bit):** `armeabi-v7a`
- **Emulators / PC:** `x86_64`
- **Not sure?** Grab the `universal` build

---

## Building from Source

### Option 1: Local Workstation Build (Linux / macOS / WSL2)

Prerequisites: **JDK 17**, **Android SDK (API 35)**, **Android NDK r26b+**, and **Rust stable** + `cargo-ndk`.

```bash
git clone --recurse-submodules https://github.com/joseftobbias/onyx-browser-pro.git
cd onyx-browser-pro
./scripts/setup.sh
./gradlew :core:common:test testReleaseUnitTest assembleRelease
```

See [CONTRIBUTING.md](CONTRIBUTING.md) for full setup instructions and development guidelines.

### Option 2: GitHub Actions CI Build

1. Fork this repository on GitHub.
2. Go to the **Actions** tab in your GitHub fork.
3. Choose **Build Onyx Fetch** and click **Run workflow**.
4. Your compiled APKs will be ready under **Releases** and **Artifacts**.

---

## Credits

- [Brave Software](https://brave.com) – for `adblock-rust` and adblocking filter lists
- [Lucide Icons](https://lucide.dev) – for clean UI vectors
- [SQLCipher](https://www.zetetic.net/sqlcipher/) – for database encryption

---

## License

Onyx Fetch is open-source under the [GNU General Public License v3.0 (GPL-3.0)](LICENSE).
