# Dudi LIVE Audio Controller

Android companion controller for media playback while StreamingIn and TikTok LIVE run on the same phone. StreamingIn is not modified.

## Status

Initial native Android source scaffold. MediaSession control and floating overlay are included; TikTok LIVE comment ingestion is not implemented because no supported connector has been integrated. Device validation is still required.

## Build

Open this repository in Android Studio (JDK 17, Android SDK 35). GitHub Actions workflow builds a debug APK on pushes and manual runs.

## Permissions and privacy

- **Notification Listener access:** not requested. Media commands are sent using Android `AudioManager.dispatchMediaKeyEvent`, which avoids reading notification content. Android routes media-button events to the currently active media receiver/session; selecting YouTube Music independently is not guaranteed when another player is active.
- **Display over other apps:** used only to show the user-started floating playback panel.
- The Android manifest does not request `INTERNET`, contacts, SMS, call logs, microphone, or broad storage permissions. The app therefore has no app-level network permission to upload collected data.
- Media title/artist metadata is read locally to identify the active player session. Users can revoke Notification Listener and overlay access in Android Settings at any time.

The previous build requested Notification Listener access, which Google identifies as a sensitive permission that can trigger automatic blocking for internet-sideloaded APKs. The current branch removes that service and permission. This reduces that specific trigger but does not guarantee Play Protect approval; all APKs still need normal security review.

## Limitations

Media controls work only when a player exposes an active MediaSession and the requested action. Overlay behavior varies by Android version/manufacturer. No playlist import or TikTok comment automation is claimed yet.
