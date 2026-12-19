# USB device provisioning contract

This document records the integration contract between the Android app, the ESP32-S3 firmware and the existing Supabase `register-device` Edge Function. It is not a claim that USB pairing is implemented end-to-end.

## Firmware wire protocol

The firmware provisioning task reads newline-terminated commands from the ESP-IDF console input and writes newline-terminated replies to console output.

| Command | Expected reply | Purpose |
|---|---|---|
| `RAVA_USB:HELLO?\n` | `RAVA_USB:HELLO|{uid}|{firmware_version}|{active}\n` | Read identity and activation state |
| `RAVA_USB:SET_KEY|{uid}|{64_hex_key}\n` | `RAVA_USB:KEY_STORED\n` | Store the device key and leave it inactive |
| `RAVA_USB:ACTIVATE|{uid}\n` | `RAVA_USB:ACTIVATED\n` | Activate a stored key |
| `RAVA_USB:RESET|{uid}\n` | `RAVA_USB:RESET_DONE\n` | Remove the stored key and active flag |

Errors use `RAVA_USB:ERROR|{code}\n`. The app must treat unknown, malformed, timed-out or unexpected replies as failures. It must never log command contents because `SET_KEY` contains the device secret.

The Android module `UsbProvisioningProtocol` now builds these commands and parses replies. It does not open a USB connection yet.

## Existing server contract

The active Supabase Edge Function `register-device` requires a valid user bearer token and accepts a JSON body containing:

- `device_uid`: `RAVA-` plus 32 hexadecimal characters.
- `device_key`: exactly 64 hexadecimal characters.
- Optional hardware, modem, camera and firmware metadata.
- `replace_existing`: boolean; defaults to false.

The function hashes the device key with SHA-256 and stores the hash, not the raw key. It checks the authenticated user's ownership and rejects a device already claimed by another user. Replacing a different key for an already-owned device requires `replace_existing: true`; the app must never set this automatically.

## Required pairing state machine

1. **Discover** — enumerate attached USB serial devices and ask Android for permission before opening one.
2. **Identify** — send HELLO and require a well-formed RAVA UID/version/active response. Never choose an arbitrary first serial device without verifying the RAVA handshake.
3. **Prepare key** — create 32 random bytes and encode as 64 lowercase hex characters. Persist a pending key only in encrypted app-private storage so a retry can reuse the same key after a partial failure. Do not write it to logs, analytics, clipboard or UI.
4. **Register** — call `register-device` with the signed-in user's access token and `replace_existing: false`. Treat 201/200 accepted responses as server registration; handle 409 without silently rotating a key.
5. **Provision** — send SET_KEY and require KEY_STORED.
6. **Activate** — only after registration and key storage are both confirmed, send ACTIVATE and require ACTIVATED.
7. **Finalize** — remove the locally pending secret only after both sides confirm success. If any step fails, keep the pending key encrypted and offer retry with the same key. Never auto-send RESET.

## Transport gate

The firmware task uses stdin/stdout, so its serial transport depends on the ESP-IDF console backend selected by the actual firmware build. The separate serial-test profile explicitly selects UART0 at 115200 baud; the main firmware defaults file does not pin the console backend. Before enabling USB pairing in the UI, verify the generated `sdkconfig` and the physical board's USB connector path (native USB CDC versus a USB-to-UART bridge). The Android driver must match the real interface.

The current candidate library is `mik3y/usb-serial-for-android`, which provides Android USB Host serial drivers and supports CDC/ACM plus common USB-UART adapters. Dependency and device compatibility still need to be verified in CI and on the actual board.

## Security and recovery notes

- The app uses the publishable Supabase key only; service-role credentials never belong in the APK.
- Device keys are high-entropy random secrets, not user passwords.
- The server stores only SHA-256 hashes. The device currently stores its key in NVS; physical flash extraction risk must be assessed before treating provisioning as tamper-resistant.
- Existing devices must not be re-keyed without an explicit user confirmation path.
- USB pairing is not complete until a physical-device test confirms the exact console transport and a full registration/provision/activation/retry sequence.
