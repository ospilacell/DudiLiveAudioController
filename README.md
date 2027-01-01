# Dudi LIVE Audio Controller

Android companion controller intended to provide a floating media-control panel while StreamingIn and TikTok LIVE are used on the same phone. The app does not modify StreamingIn.

## Current implementation status

- Native Android companion app; package ID `id.dudi.liveaudio`. It is intended to complement StreamingIn, not replace or modify it.
- User-started floating overlay with drag-to-move, saved position, transparency, A−/A+ size controls, and media transport buttons.
- Local playlist import uses Android's document picker for audio files the user can access. Each import accepts up to 20 new unique tracks; playlist entries can be reviewed, removed, and cleared.
- Local playback is owned by a foreground Android service using `MediaPlayer`, with `MediaSession` metadata and notification/system transport controls. Sequential next/previous and completion handling are implemented.
- Song Request supports manual title entry and an opt-in Android MediaProjection + bundled ML Kit OCR preview. After the user grants screen-capture consent for a session, the service crops a fixed lower-left comment region, runs OCR on-device, matches visible text against the local playlist, deduplicates accepted tracks, and forwards a match to `LocalPlaybackService`. The OCR integration is experimental and requires real TikTok LIVE validation on each target device before it can be considered reliable.
- No direct StreamingIn API integration is implemented. The app remains a companion controller.
- Device validation is still required, including simultaneous use with StreamingIn on the target Samsung A23 and Redmi 9C.

## Build

Open this repository in Android Studio with JDK 17 and Android SDK 35. GitHub Actions builds a **debug APK** on pushes to `main` and on manual runs. The debug artifact is for testing, not a production release.

## Permissions and privacy

- The manifest requests `SYSTEM_ALERT_WINDOW` so the user can explicitly enable and display the floating panel.
- The app declares an Android `NotificationListenerService`; the user must explicitly enable Dudi Audio under Notification Access so Android can expose active media sessions through `MediaSessionManager`. The app code uses that access for YouTube Music metadata and transport controls; it does not inspect or store other notification contents. The manifest does not request INTERNET, contacts, SMS, call logs, microphone, or broad storage permissions.
- Local playback metadata is exposed through Android MediaSession for system media controls. The app does not read notification content.
- The OCR preview does not connect to TikTok accounts or a TikTok API. It processes only a cropped portion of the screen frames that Android allows the user to capture. It does not upload or persist screenshots, recognized comment text, or viewer identifiers. The app still does not request INTERNET permission.

## Release and Play Protect

The current workflow produces a debug APK. It is not a Play Store release build and does not use a project-owned release signing key. A release signing setup must use a stable private key stored securely outside the repository; never commit a keystore or passwords to source control.

A successful GitHub Actions build does not mean Google Play Protect has approved the APK. Play Protect decisions depend on the exact warning and app analysis; signing a release APK is good release practice but is not a guaranteed way to remove a warning. Review the exact warning, declared permissions, app behavior, and dependency contents before requesting a Google review/appeal if appropriate.

## Known limitations

- Overlay behavior and media-key routing vary by Android version and device manufacturer.
- YouTube Music playlist selection/playback is still performed inside the official YouTube Music app; there is no official public API for this companion app to browse or start a YouTube Music playlist. The controller can control an already-active YouTube Music session. TikTok comment automation and direct StreamingIn integration are not implemented.
- A green CI build confirms compilation and artifact upload only; it does not prove the app works correctly on a physical device.

## Pull request validation

- The Android debug build and APK audit workflow also runs for pull requests targeting `main`.
- Unit tests cover command policy, title matching (including accents and ambiguous titles), comment deduplication, request queue limits, retry behavior, and session-level duplicate-track protection.
- Playlist acquisition/download and TikTok LIVE comment ingestion are not implemented in this revision.

## Local playlist import (incremental work)

The current development branch adds an Android Storage Access Framework picker for user-selected local audio files. Read access is persisted so selected documents can remain listed after the app restarts. Each import accepts at most 20 new, non-duplicate tracks, and the queue model supports next/previous/remove/clear operations.

This is a local-file playlist foundation. It does **not** download YouTube Music offline files or scrape YouTube Music. Playback of user-selected local audio is implemented through the foreground service described below.

## Song Request processing (manual local test path implemented; LIVE ingestion not implemented)

`SongRequestMatcher` normalizes input text and matches a complete title phrase against the local playlist; ambiguous matches are rejected. `CommentDeduplicator` suppresses repeated normalized comments for a cooldown window. `SongRequestInbox` holds up to 32 pending requests by default, rejects duplicate track IDs while pending and for a bounded recent session history, and allows retry when a queue-full or no-match condition is resolved. The inbox is in-memory and is not persisted across process restarts. `MainActivity` currently exposes a manual title-entry test path that submits a request, forwards it to `LocalPlaybackService`, and removes it from the inbox after the service command is accepted. There is still no TikTok comment source.


### Active playback enqueue hook

`LocalPlaybackService` exposes `ACTION_ENQUEUE_TRACK` with `EXTRA_TRACK_URI` and `EXTRA_TRACK_TITLE`. The manual request control sends a matched local track to this action. A request is inserted after the current item; when playback is idle, the requested track can start playback. This path needs physical-device validation. Automatic TikTok comment ingestion is not implemented.

## Android-only LIVE comment OCR (experimental preview; device validation required)

The project is intended to remain phone-only. TikFinity Desktop's local Event API is not a viable direct transport for an Android-only setup because it expects the desktop application and its local WebSocket endpoint.

A possible Android-side research path is an explicitly user-started screen-capture session using Android MediaProjection and on-device OCR. This is not implemented in the current APK and must not be treated as a working TikTok comment connector. Before implementation, a device prototype must verify that TikTok LIVE actually renders comment text in the captured frames while StreamingIn and the controller are in use.

Implementation requirements if that feasibility test passes:
- Request MediaProjection consent through Android's system UI for each capture session and show a persistent, user-visible foreground notification.
- Process frames locally; do not upload screenshots, comments, or viewer identifiers.
- Restrict OCR to the visible comment region, throttle frame processing, and avoid retaining raw screenshots.
- Feed only extracted comment text into the existing pure SongRequestMatcher; reject ambiguous matches and deduplicate requests before enqueueing.
- Provide an obvious stop control and stop capture when the user ends the session.
- Validate CPU/RAM/battery use on Samsung A23 and Redmi 9C before enabling continuous LIVE use.

Important limitations: MediaProjection/OCR can only read text that is actually visible in captured frames and inside the configured crop. It cannot guarantee complete comment delivery, recover comments that have scrolled away, or provide viewer role/identity. The current crop is a starting estimate, not a device-calibrated region. If TikTok obscures or excludes comments from capture, or the crop does not isolate comments reliably, this approach must be rejected or redesigned using normal user-visible settings—not by bypassing app protections. Do not treat this preview as ready for unattended LIVE playback until physical-device validation passes.

## Local playback service

The development branch includes a foreground Android `MediaPlayer` service for user-selected local audio URIs, with play, pause/resume, previous, next, stop, and sequential advance on completion. Android `MediaSession` metadata and notification transport controls are exposed. The floating overlay sends transport commands to this service. This integration still needs physical-device testing, especially while StreamingIn is active and the phone is under memory pressure.
