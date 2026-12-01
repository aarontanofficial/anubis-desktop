# ANUBIS Desktop

ANUBIS Desktop is an Android home-screen launcher prototype designed to give a tablet a more desktop-like experience.

## Phase 1

- Liquid Glass-inspired desktop surface
- Installed-app discovery and app launching
- Searchable app launcher
- Favorites dock, saved on-device
- Responsive layout for portrait and landscape
- GitHub Actions debug APK build

## Target device

Designed initially for the HONOR Pad X9a (Android 15 / MagicOS, 6 GB RAM). The app uses standard Android launcher APIs and should also run on other compatible Android devices.

## Build

Open this repository in Android Studio, or use the **Android Debug APK** workflow under the Actions tab. The workflow builds a debug APK and uploads it as an artifact.

## Install and set as Home

1. Download the APK artifact from a successful GitHub Actions run.
2. Install it on the tablet (allow installation from the source if Android asks).
3. Open Settings and find **Default apps → Home app** (the MagicOS wording may vary).
4. Select **ANUBIS Desktop**.

## Notes

- This is an early launcher, not a replacement for Android or MagicOS system functions.
- The launcher requests broad installed-app visibility because discovering apps is its core function. Google Play distribution has additional policy requirements for this permission.
- The first build is a debug APK, not a signed Play Store release.
