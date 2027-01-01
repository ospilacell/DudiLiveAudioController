# Dudi LIVE Audio Controller

Android companion controller intended to provide a floating media-control panel while StreamingIn and TikTok LIVE are used on the same phone. The app does not modify StreamingIn.

## Current implementation status

- Native Android companion app; package ID `id.dudi.liveaudio`. It is intended to complement StreamingIn, not replace or modify it.
- User-started floating overlay with drag-to-move, saved position, transparency, A−/A+ size controls, and media transport buttons.
- Local playlist import uses Android's document picker for audio files the user can access. Each import accepts up to 20 new unique tracks; playlist entries can be reviewed, removed, and cleared.
- Local playback is owned by a foreground Android service using `MediaPlayer`, with `MediaSession` metadata and notification/system transport controls. Sequential next/previous and completion handling are implemented.
- Song Request supports manual title entry and an opt-in Android MediaProjection + bundled ML Kit OCR preview. After the user grants screen-capture consent for a session, the service crops a fixed lower-left comment region, runs OCR on-device, matches visible text against the local playlist and deduplicates accepted tracks. A match is reported in the persistent notification for the host to search manually in YouTube Music; OCR does not switch playback to the separate local-file player. The OCR integration is experimental and requires real TikTok LIVE validation on each target device before it can be considered reliable.
- No direct StreamingIn API integration is implemented. The app remains a companion controller.
- Device validation is still required, including simultaneous use with StreamingIn on the target Samsung A23 and Redmi 9C.

## Build

Open this repository in Android Studio with JDK 17 and Android SDK 35. GitHub Actions builds a **debug APK** on pushes to `main`, the development branches, and on manual runs. The debug artifact is for testing, not a production release.

## Permissions and privacy

- The manifest requests `SYSTEM_ALERT_WINDOW` so the user can explicitly enable and display the floating panel.
- The app declares an Android `NotificationListenerService`; the user must explicitly enable Dudi Audio under Notification Access so Android can expose active media sessions through `MediaSessionManager`. The app code uses that access for YouTube Music metadata and transport controls; it does not inspect or store other notification contents. The manifest does not request INTERNET, contacts, SMS, call logs, microphone, or broad storage permissions.
- Local playback metadata is exposed through Android MediaSession for system media controls. The app does not read notification content.
- The OCR preview does not connect to TikTok accounts or a TikTok API. Android 13+ users must grant notification permission so the active capture session remains visible with a stop action; every session also requires fresh MediaProjection consent. It processes only a cropped portion of screen frames locally and does not upload or persist screenshots, recognized comment text, or viewer identifiers. The packaged APK is audited to ensure it does not request INTERNET or ACCESS_NETWORK_STATE; the bundled Latin OCR model works on-device without a network connection.

## Release and Play Protect

The current workflow produces a debug APK. It is not a Play Store release build and does not use a project-owned release signing key. A release signing setup must use a stable private key stored securely outside the repository; never commit a keystore or passwords to source control.

A successful GitHub Actions build does not mean Google Play Protect has approved the APK. Play Protect decisions depend on the exact warning and app analysis; signing a release APK is good release practice but is not a guaranteed way to remove a warning. Review the exact warning, declared permissions, app behavior, and dependency contents before requesting a Google review/appeal if appropriate.

## Known limitations

- Overlay behavior and media-key routing vary by Android version and device manufacturer.
- YouTube Music playlist selection/playback is still performed inside the official YouTube Music app; there is no official public API for this companion app to browse or start a YouTube Music playlist. The controller can control an already-active YouTube Music session. TikTok comment ingestion is available only as the experimental screen-capture OCR preview described below; direct StreamingIn integration is not implemented.
- A green CI build confirms compilation and artifact upload only; it does not prove the app works correctly on a physical device.

## Pull request validation

- The Android debug build and APK audit workflow also runs for pull requests targeting `main`.
- Unit tests cover command policy, title matching (including accents and ambiguous titles), comment deduplication, request queue limits, retry behavior, and session-level duplicate-track protection.
- Playlist acquisition/download is not implemented. TikTok LIVE comment ingestion is experimental and uses the opt-in OCR preview, not an official TikTok API.

## Local playlist import (incremental work)

The current development branch adds an Android Storage Access Framework picker for user-selected local audio files. Read access is persisted so selected documents can remain listed after the app restarts. Each import accepts at most 20 new, non-duplicate tracks, and the queue model supports next/previous/remove/clear operations.

This is a local-file playlist foundation. It does **not** download YouTube Music offline files or scrape YouTube Music. Playback of user-selected local audio is implemented through the foreground service described below.

## Song Request processing (manual path and experimental OCR preview)

`SongRequestMatcher` normalizes input text and matches a complete title phrase against the local playlist; ambiguous matches are rejected. `CommentDeduplicator` suppresses repeated normalized comments for a cooldown window. `SongRequestInbox` holds up to 32 pending requests by default, rejects duplicate track IDs while pending and for a bounded recent session history, and allows retry when a queue-full or no-match condition is resolved. The inbox is in-memory and is not persisted across process restarts. `MainActivity` currently exposes a manual title-entry test path that submits a request, forwards it to `LocalPlaybackService`, and removes it from the inbox after the service command is accepted. There is still no TikTok comment source.


### Active playback enqueue hook

`LocalPlaybackService` exposes `ACTION_ENQUEUE_TRACK` with `EXTRA_TRACK_URI` and `EXTRA_TRACK_TITLE`. The manual request control can send a matched local track to this action. The experimental OCR preview deliberately does not: it reports a recognized title so the host can search in YouTube Music without unexpectedly switching away from the active YT Music session. A request is inserted after the current item; when playback is idle, the requested track can start playback. Both paths need physical-device validation. OCR only sees visible text inside its configured crop and is not a complete LIVE comment feed.

## Android-only LIVE comment OCR (experimental preview; device validation required)

The project is intended to remain phone-only. TikFinity Desktop's local Event API is not a viable direct transport for an Android-only setup because it expects the desktop application and its local WebSocket endpoint.

The development branch now contains an explicitly user-started Android MediaProjection service and bundled Latin ML Kit OCR. The app requests Android screen-capture consent for each session, shows a persistent foreground notification with a stop action, crops a fixed lower-left region of each captured frame, throttles OCR to roughly one frame every 1.5 seconds, and passes recognized text through the existing song matcher and duplicate protection. A recognized title is surfaced in the persistent notification; it is not automatically sent to the local-file player because Android/YouTube Music expose no public API for searching or enqueueing catalogue tracks in an active YouTube Music playlist. The OCR model is bundled in the APK so first-use recognition does not require a model download.

Privacy safeguards:
- The user must approve each capture session through Android's system UI; no silent or boot-time capture is performed.
- Only the configured lower-left crop is passed to OCR. Raw frames are released after cropping; cropped bitmaps are released after recognition.
- Recognized text is transient in memory only. Screenshots, comment text, account data, and viewer identifiers are not uploaded or persisted.
- The app does not request INTERNET permission.
- The persistent notification and in-app control provide a stop action.

This is an experimental prototype, not yet a validated TikTok comment connector. The crop is a starting estimate, not a device-calibrated region. Actual comment visibility, crop alignment, OCR accuracy, CPU/RAM/battery use, and playback handoff must be tested on Samsung A23 and Redmi 9C before continuous LIVE use. MediaProjection/OCR can only read text that is visible in captured frames and inside the configured crop; it cannot recover comments that have scrolled away or reliably identify viewer roles. If TikTok obscures/excludes comments, or the crop cannot isolate them, reject or redesign the approach using normal user-visible settings—not by bypassing app protections. Do not treat this preview as ready for unattended LIVE playback until physical-device validation passes.

## Local playback service

The development branch includes a foreground Android `MediaPlayer` service for user-selected local audio URIs, with play, pause/resume, previous, next, stop, and sequential advance on completion. Android `MediaSession` metadata and notification transport controls are exposed. The floating overlay sends transport commands to this service. This integration still needs physical-device testing, especially while StreamingIn is active and the phone is under memory pressure.
