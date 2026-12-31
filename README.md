# Dudi LIVE Audio Controller

Android companion controller for media playback while StreamingIn and TikTok LIVE run on the same phone. StreamingIn is not modified.

## Status

Initial native Android source scaffold. MediaSession control and floating overlay are included; TikTok LIVE comment ingestion is not implemented because no supported connector has been integrated. Device validation is still required.

## Build

Open this repository in Android Studio (JDK 17, Android SDK 35). GitHub Actions workflow builds a debug APK on pushes and manual runs.

## Permissions

The app requires Android Notification Listener access to discover active media sessions and special Display over other apps access to show the floating controller. Grant both explicitly in Android Settings.

## Limitations

Media controls work only when a player exposes an active MediaSession and the requested action. Overlay behavior varies by Android version/manufacturer. No playlist import or TikTok comment automation is claimed yet.
