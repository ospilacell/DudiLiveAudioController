# Dudi LIVE Audio Controller

Android companion controller intended to provide a floating media-control panel while StreamingIn and TikTok LIVE are used on the same phone. The app does not modify StreamingIn.

## Current implementation status

- Native Android companion app; package ID `id.dudi.liveaudio`. It is intended to complement StreamingIn, not replace or modify it.
- User-started floating overlay with drag-to-move, saved position, transparency, A−/A+ size controls, and media transport buttons.
- Local playlist import uses Android's document picker for audio files the user can access. Each import accepts up to 20 new unique tracks; playlist entries can be reviewed, removed, and cleared.
- Local playback is owned by a foreground Android service using `MediaPlayer`, with `MediaSession` metadata and notification/system transport controls. Sequential next/previous and completion handling are implemented.
- Pure Kotlin Song Request foundations exist: normalized title matching, a bounded in-memory request inbox (32 pending by default), repeated-comment cooldown, and per-session duplicate-track protection. These components have unit tests but are not connected to a TikTok comment source or the playback service. Viewer comments therefore do not currently control playback.
- No direct StreamingIn API integration is implemented. The app remains a companion controller.
- Device validation is still required, including simultaneous use with StreamingIn on the target Samsung A23 and Redmi 9C.

## Build

Open this repository in Android Studio with JDK 17 and Android SDK 35. GitHub Actions builds a **debug APK** on pushes to `main` and on manual runs. The debug artifact is for testing, not a production release.

## Permissions and privacy

- The manifest requests `SYSTEM_ALERT_WINDOW` so the user can explicitly enable and display the floating panel.
- The manifest does not request Notification Listener, INTERNET, contacts, SMS, call logs, microphone, or broad storage permissions.
- Local playback metadata is exposed through Android MediaSession for system media controls. The app does not read notification content.
- No TikTok comments, account data, or viewer information are collected by the current implementation because no TikTok comment integration is present.

## Release and Play Protect

The current workflow produces a debug APK. It is not a Play Store release build and does not use a project-owned release signing key. A release signing setup must use a stable private key stored securely outside the repository; never commit a keystore or passwords to source control.

A successful GitHub Actions build does not mean Google Play Protect has approved the APK. Play Protect decisions depend on the exact warning and app analysis; signing a release APK is good release practice but is not a guaranteed way to remove a warning. Review the exact warning, declared permissions, app behavior, and dependency contents before requesting a Google review/appeal if appropriate.

## Known limitations

- Overlay behavior and media-key routing vary by Android version and device manufacturer.
- YouTube Music playlist acquisition/download, TikTok comment automation, and direct StreamingIn integration are not implemented.
- A green CI build confirms compilation and artifact upload only; it does not prove the app works correctly on a physical device.

## Pull request validation

- The Android debug build and APK audit workflow also runs for pull requests targeting `main`.
- Unit tests cover command policy, title matching (including accents and ambiguous titles), comment deduplication, request queue limits, retry behavior, and session-level duplicate-track protection.
- Playlist acquisition/download and TikTok LIVE comment ingestion are not implemented in this revision.

## Local playlist import (incremental work)

The current development branch adds an Android Storage Access Framework picker for user-selected local audio files. Read access is persisted so selected documents can remain listed after the app restarts. Each import accepts at most 20 new, non-duplicate tracks, and the queue model supports next/previous/remove/clear operations.

This is a local-file playlist foundation. It does **not** download YouTube Music offline files or scrape YouTube Music. Playback of user-selected local audio is implemented through the foreground service described below.

## Song Request processing foundation (implemented, not yet connected to LIVE/player)

`SongRequestMatcher` normalizes viewer text and matches a complete title phrase against the local playlist; ambiguous matches are rejected. `CommentDeduplicator` suppresses repeated normalized comments for a cooldown window. `SongRequestInbox` holds up to 32 pending requests by default, rejects duplicate track IDs while pending and for a bounded recent session history, and allows retry when a queue-full or no-match condition is resolved. The inbox is in-memory and is not persisted across process restarts. No component currently supplies TikTok comments to this inbox, and no adapter currently drains the inbox into `LocalPlaybackService`.


### Active playback enqueue hook

`LocalPlaybackService` exposes `ACTION_ENQUEUE_TRACK` with `EXTRA_TRACK_URI` and `EXTRA_TRACK_TITLE`. A caller can append a locally accessible track to the active playback session without restarting the current item; an already queued URI is ignored. This is a service-level hook only: `SongRequestInbox` is not yet connected to a TikTok comment source or to this action, and requests cannot start playback when no local playback session is active.

## Android-only LIVE comment integration (planned, not implemented)

The project is intended to remain phone-only. TikFinity Desktop's local Event API is not a viable direct transport for an Android-only setup because it expects the desktop application and its local WebSocket endpoint.

A possible Android-side research path is an explicitly user-started screen-capture session using Android MediaProjection and on-device OCR. This is not implemented in the current APK and must not be treated as a working TikTok comment connector. Before implementation, a device prototype must verify that TikTok LIVE actually renders comment text in the captured frames while StreamingIn and the controller are in use.

Implementation requirements if that feasibility test passes:
- Request MediaProjection consent through Android's system UI for each capture session and show a persistent, user-visible foreground notification.
- Process frames locally; do not upload screenshots, comments, or viewer identifiers.
- Restrict OCR to the visible comment region, throttle frame processing, and avoid retaining raw screenshots.
- Feed only extracted comment text into the existing pure SongRequestMatcher; reject ambiguous matches and deduplicate requests before enqueueing.
- Provide an obvious stop control and stop capture when the user ends the session.
- Validate CPU/RAM/battery use on Samsung A23 and Redmi 9C before enabling continuous LIVE use.

Important limitations: MediaProjection/OCR can only read text that is actually visible in captured frames. It cannot guarantee complete comment delivery, recover comments that have scrolled away, or provide viewer role/identity reliably. If TikTok obscures or excludes comments from capture, this approach must be rejected rather than bypassing app protections.

## Local playback service

The development branch includes a foreground Android `MediaPlayer` service for user-selected local audio URIs, with play, pause/resume, previous, next, stop, and sequential advance on completion. Android `MediaSession` metadata and notification transport controls are exposed. The floating overlay sends transport commands to this service. This integration still needs physical-device testing, especially while StreamingIn is active and the phone is under memory pressure.
