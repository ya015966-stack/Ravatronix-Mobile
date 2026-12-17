# Ravatronix Mobile Implementation Plan

> **For agentic workers:** Use the host's available task-by-task implementation workflow. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a native Persian Android client that securely views Ravatronix JPEG camera frames and records locally to MP4.

**Architecture:** A single-activity Kotlin app uses a small Supabase Auth REST client for sign-in/session refresh and OkHttp for the authenticated WSS viewer. JPEG frames flow through a bounded latest-frame pipeline to preview and, only while recording, a local MediaCodec H.264 encoder and MediaMuxer.

**Tech Stack:** Kotlin, Android SDK, AndroidX, Material 3 Compose, OkHttp, Gradle Kotlin DSL, JUnit.

## Global Constraints

- WSS only; retain normal TLS certificate validation.
- Never commit Supabase credentials, JWTs, device keys, or passwords.
- Viewer authorization remains enforced by the existing Gateway.
- Gateway binary payloads are JPEG frames; they are not H.264.
- MP4 must be encoded locally from JPEG frames and saved only on the phone.
- Do not modify firmware or Gateway repositories.
- Hardware/network behavior must not be reported as tested unless tested on a physical device.

---

### Task 1: Android project and Persian application shell

**Files:**
- Create: `settings.gradle.kts`, root `build.gradle.kts`, `gradle.properties`
- Create: `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/java/com/ravatronix/mobile/MainActivity.kt`
- Create: `app/src/main/res/values/strings.xml`, `app/src/main/res/values/themes.xml`
- Create: `.github/workflows/android.yml`

**Interfaces:**
- Produces application ID `com.ravatronix.mobile`, minSdk 26, Compose-based RTL Persian screen, and a reproducible CI build entry point.

- [ ] Add a UI state test asserting the app title and initial disconnected state.
- [ ] Run focused unit tests and confirm the expected missing-project failure before implementation.
- [ ] Create the Gradle Android app, Material 3 Compose shell, RTL layout, and status/action controls.
- [ ] Run the focused test and then the Gradle debug assemble task.
- [ ] Add CI using a pinned Gradle distribution and Android SDK platform; CI must build debug APK and run unit tests.
- [ ] Commit the passing project foundation.

### Task 2: Supabase session and secure WSS viewer

**Files:**
- Create: `app/src/main/java/com/ravatronix/mobile/auth/SupabaseAuthClient.kt`
- Create: `app/src/main/java/com/ravatronix/mobile/auth/SessionStore.kt`
- Create: `app/src/main/java/com/ravatronix/mobile/camera/CameraGatewayClient.kt`
- Create: `app/src/main/java/com/ravatronix/mobile/camera/CameraViewModel.kt`
- Create: corresponding JUnit tests under `app/src/test/java/com/ravatronix/mobile/`

**Interfaces:**
- `SupabaseAuthClient.signIn(email, password)` and `refresh(refreshToken)` return access/refresh tokens and expiry.
- `CameraGatewayClient.connect(deviceUid, accessToken, listener)` opens the configured WSS viewer endpoint and delivers binary JPEG frames.
- `CameraViewModel` exposes connection status, latest preview frame, and recording state to Compose.

- [ ] Test Auth response parsing, missing configuration, HTTP errors, and token refresh behavior.
- [ ] Observe failing tests before implementing the REST client and in-memory session handling.
- [ ] Test WSS URL construction, binary frame delivery, malformed payload rejection, close/error handling, and no insecure URL fallback.
- [ ] Implement the viewer connection with Authorization Bearer header and bounded latest-frame delivery.
- [ ] Run focused tests and Android build.
- [ ] Commit the authenticated viewer integration.

### Task 3: JPEG preview and local MP4 recording

**Files:**
- Create: `app/src/main/java/com/ravatronix/mobile/recording/Yuv420Converter.kt`
- Create: `app/src/main/java/com/ravatronix/mobile/recording/LocalMp4Recorder.kt`
- Create: `app/src/main/java/com/ravatronix/mobile/recording/RecordingRepository.kt`
- Create: focused recording unit tests.

**Interfaces:**
- `LocalMp4Recorder.start(outputDescriptor, width, height)`, `offerFrame(bitmap, presentationTimeUs)`, and `stop()`.
- Recorder converts decoded JPEG frames to YUV420 input for MediaCodec AVC encoding and muxes encoded output with MediaMuxer.
- Recording output uses Android MediaStore in Movies/Ravatronix and is created only after the user starts recording.

- [ ] Test YUV conversion with known pixel colors, dimensions, and even-size constraints; observe expected failure.
- [ ] Implement deterministic YUV420 conversion and pass the same tests.
- [ ] Add MediaCodec/MediaMuxer pipeline with codec output-format handling, timestamps, stop/finalization, and cleanup on failure.
- [ ] Add tests for recording state transitions and output naming/path policy.
- [ ] Run unit tests and debug build; document device-only codec validation separately.
- [ ] Commit local MP4 recording.

### Task 4: Integration, reliability, and release checks

**Files:**
- Modify: app UI/view-model and CI workflow as required by integration findings.
- Modify: `README.md`, `docs/ARCHITECTURE.md`
- Create: `docs/TESTING.md`

**Interfaces:**
- End-to-end UI supports sign-in, device UID entry, connect/disconnect, preview, and manual record start/stop.
- Explicit user-visible states cover missing configuration, auth failure, expired session, occupied viewer, network loss, camera stream timeout, recording failure, and successful local save.

- [ ] Add tests for reconnect policy and state transitions with deterministic fake clients.
- [ ] Integrate UI lifecycle with WSS and recorder cleanup.
- [ ] Run all unit tests and assemble debug APK in CI.
- [ ] Verify repository tree and inspect changes for secrets and accidental backend/firmware modifications.
- [ ] Document required Supabase build configuration and physical-device acceptance steps.
- [ ] Commit the integrated app and report which checks ran versus which require the physical Ravatronix device.

---

## Unresolved external configuration

- Supabase project URL and publishable/anon key must be supplied through local Gradle properties or CI secrets; they are intentionally not embedded in source control.
- Physical-device acceptance of WSS authentication, camera rendering, hardware codec support, and MediaStore output requires a signed-in account and a reachable Ravatronix device.
