# Ravatronix Mobile

Native Android companion app for secure live viewing of the Ravatronix OV3666 camera.

## Current implementation status

- Native Kotlin Android project with Persian right-to-left Compose shell.
- Supabase email/password sign-in client and refresh-token request support.
- Session tokens are held in memory only in this MVP; process restart requires signing in again.
- TLS-only camera viewer client using an authenticated WebSocket upgrade and binary JPEG validation.
- I420 pixel conversion and a local H.264/MP4 recording pipeline using Android MediaCodec, MediaMuxer and MediaStore.
- GitHub Actions workflow runs JVM unit tests and assembles a debug APK.

The current screen is still a UI foundation. The auth and camera services exist as separate components and are not yet wired into the screen. Physical-device testing of Supabase, Gateway access, camera rendering, codec compatibility and local file playback remains required.

## Build configuration

The project intentionally contains no Supabase project credentials.

For a local Gradle build, supply these properties through an untracked local Gradle properties file or secure CI secrets:

- `SUPABASE_URL`: HTTPS URL of the Supabase project.
- `SUPABASE_ANON_KEY`: project publishable/anon key.

Do not put user JWTs, refresh tokens, device keys or passwords in source control or build logs.

## Gateway contract

The app opens the existing viewer endpoint:

`wss://ravatronix-camera-gateway-production.up.railway.app/v1/camera/watch/{device_uid}`

It sends the Supabase access token in the HTTP `Authorization: Bearer` header. The Gateway remains responsible for validating the JWT and checking that the signed-in user owns the device. Binary messages must be JPEG frames within the Gateway's documented size limit.

OkHttp is given the equivalent HTTPS URL for its WebSocket upgrade; the library performs the TLS WebSocket handshake. No insecure cleartext fallback is enabled.

## Recording behavior

The Gateway relays JPEG images, not H.264 video. The app must decode each JPEG, convert pixels to YUV420, encode H.264 locally and mux the encoded stream into an MP4 file. Recording is initiated explicitly by the user and written to the phone's Movies/Ravatronix collection on Android 10+, or the app-specific Movies directory on older Android versions. The app does not upload recorded video.

## Validation still required

1. Configure Supabase project properties and test a real account sign-in.
2. Connect to a reachable Gateway with a user who owns the selected device.
3. Confirm preview rendering and handling of a second viewer / occupied device.
4. Record a short clip on the target phone, stop it, and play the resulting MP4.
5. Test interruption, reconnect, codec errors, app backgrounding and cleanup on Android 15.
