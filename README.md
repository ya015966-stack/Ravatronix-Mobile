# Ravatronix Mobile

Native Kotlin Android companion app for secure live viewing of the Ravatronix OV3660 camera.

## Current implementation

- Native Persian right-to-left Compose interface.
- Supabase email/password sign-in, in-memory session storage, and refresh-token support.
- Before opening the camera WebSocket, the app checks whether the access token expires within 60 seconds and refreshes it when needed.
- Authenticated TLS WebSocket viewer for the camera gateway, with binary JPEG validation and preview rendering.
- I420 conversion and local H.264/MP4 recording through Android MediaCodec, MediaMuxer and MediaStore.
- GitHub Actions workflow for JVM unit tests and debug APK assembly.

The current MVP still requires real-device validation of sign-in, refresh-token rotation, gateway authorization, camera rendering, recording playback, app lifecycle interruptions and codec compatibility.

## Build configuration

The project uses the existing Ravatronix Supabase project configuration.

Gradle properties:
- `SUPABASE_URL`: HTTPS URL of the Supabase project.
- `SUPABASE_PUBLISHABLE_KEY`: Supabase publishable key (legacy anon keys are also accepted by Supabase).

CI maps repository secrets to Gradle project properties:
- `SUPABASE_URL` → `ORG_GRADLE_PROJECT_SUPABASE_URL`
- `SUPABASE_PUBLISHABLE_KEY` → `ORG_GRADLE_PROJECT_SUPABASE_PUBLISHABLE_KEY`

Never put user JWTs, refresh tokens, device keys or passwords in source control or build logs. A publishable/anon key is intended for client use; service-role credentials must never be embedded in the app.

## Gateway contract

The app opens:

`wss://ravatronix-camera-gateway-production.up.railway.app/v1/camera/watch/{device_uid}`

It sends the Supabase access token in the HTTP `Authorization: Bearer` header. The Gateway validates the JWT and checks device ownership. Binary messages are JPEG frames within the Gateway's configured size limit.

## Recording behavior

The Gateway relays JPEG images, not H.264 video. The app decodes each JPEG, converts pixels to YUV420, encodes H.264 locally and muxes the encoded stream into an MP4 file. Recording is user-initiated and saved to the phone through MediaStore. Recorded video is not uploaded to the server.

## Device provisioning status

Firmware currently exposes a USB text protocol (`RAVA_USB:HELLO`, `SET_KEY`, `ACTIVATE`, `RESET`). The Android app does not yet implement USB host serial communication or call the Supabase `register-device` Edge Function. Device pairing is therefore not complete; entering a device UID in the current screen is not equivalent to registering and securely provisioning a device.

The next implementation step is a USB-OTG pairing flow that:
1. Discovers and requests permission for the connected ESP32-S3 USB CDC/serial interface.
2. Confirms the device identity using the firmware handshake.
3. Generates a high-entropy device key on the phone.
4. Registers the UID and key with the authenticated `register-device` Edge Function.
5. Sends the key over the USB session using the firmware protocol, without logging or displaying it.
6. Activates the device only after server registration and device provisioning both succeed; supports safe retry after partial failure.

The provisioning component reads commands from stdin and writes replies to stdout, so its transport is whichever ESP-IDF console backend is selected in the firmware build. The separate serial-test profile explicitly selects UART0 at 115200 baud, but the main firmware defaults file does not pin the console backend. An Android USB-OTG implementation must therefore match the actual generated firmware configuration and board wiring; it must not assume native USB CDC or a USB-to-UART bridge without checking. USB VID/PID and the exact ESP32-S3 board connection must be confirmed before filtering or pairing logic is finalized.

## Validation still required

1. Run unit tests and assemble the debug APK on CI.
2. Test a real Supabase sign-in and an expiring-session refresh.
3. Connect to a reachable Gateway with an account that owns the selected device.
4. Confirm preview rendering and behavior when the device or viewer disconnects.
5. Record a short clip on the target phone, stop it, and play the resulting MP4.
6. Test interruption, reconnect, codec errors, app backgrounding and cleanup on Android 15.
7. Test USB pairing on the actual ESP32-S3 board before enabling device registration in the UI.
