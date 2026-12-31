# Dudi LIVE Audio Controller

Android companion controller intended to provide a floating media-control panel while StreamingIn and TikTok LIVE are used on the same phone. The app does not modify StreamingIn.

## Current implementation status

- Native Android app with package ID `id.dudi.liveaudio`.
- User-started floating overlay with drag-to-move, saved position, transparency control, and close action.
- Play, pause, previous, next, and stop buttons send standard Android media-button events through `AudioManager.dispatchMediaKeyEvent`.
- The media command is routed by Android to the active media-button receiver/session. The app does not currently select a specific player such as YouTube Music, so the result depends on which player is active and supports the requested action.
- A command policy/gate data model exists in source, but no TikTok comment connector or live-comment ingestion is integrated. Therefore viewer comments do not currently trigger playback commands.
- Device validation is still required, including simultaneous use with StreamingIn on the target Samsung and Redmi devices.

## Build

Open this repository in Android Studio with JDK 17 and Android SDK 35. GitHub Actions builds a **debug APK** on pushes to `main` and on manual runs. The debug artifact is for testing, not a production release.

## Permissions and privacy

- The manifest requests `SYSTEM_ALERT_WINDOW` so the user can explicitly enable and display the floating panel.
- The manifest does not request Notification Listener, INTERNET, contacts, SMS, call logs, microphone, or broad storage permissions.
- Playback controls send Android media-button events. The current implementation does not read notification content or media title/artist metadata.
- No TikTok comments, account data, or viewer information are collected by the current implementation because no TikTok comment integration is present.

## Release and Play Protect

The current workflow produces a debug APK. It is not a Play Store release build and does not use a project-owned release signing key. A release signing setup must use a stable private key stored securely outside the repository; never commit a keystore or passwords to source control.

A successful GitHub Actions build does not mean Google Play Protect has approved the APK. Play Protect decisions depend on the exact warning and app analysis; signing a release APK is good release practice but is not a guaranteed way to remove a warning. Review the exact warning, declared permissions, app behavior, and dependency contents before requesting a Google review/appeal if appropriate.

## Known limitations

- Overlay behavior and media-key routing vary by Android version and device manufacturer.
- No playlist import, TikTok comment automation, or direct StreamingIn integration is implemented.
- A green CI build confirms compilation and artifact upload only; it does not prove the app works correctly on a physical device.

## Pull request validation

- The Android debug build and APK audit workflow also runs for pull requests targeting `main`.
- Command-policy unit tests cover role authorization, stop queue behavior, cooldowns, and unknown commands.
- Playlist acquisition/download and TikTok LIVE comment ingestion are not implemented in this revision.

## Local playlist import (incremental work)

The current development branch adds an Android Storage Access Framework picker for user-selected local audio files. Read access is persisted so selected documents can remain listed after the app restarts. Each import accepts at most 20 new, non-duplicate tracks, and the queue model supports next/previous/remove/clear operations.

This is a local-file playlist foundation only. It does **not** download YouTube Music offline files, scrape YouTube Music, or play the imported files yet. Playback integration and a lawful playlist-source workflow remain separate implementation tasks.

## Initial local playback controls

The development branch now includes an initial Android MediaPlayer path for user-selected local audio URIs, with play, pause/resume, previous, next, and sequential advance on completion. This first implementation is Activity-owned: playback is not yet guaranteed to continue after the app is backgrounded or the Activity is destroyed. A foreground media playback service with MediaSession/notification controls is still required before LIVE use. The floating overlay has not yet been connected to this local player.
