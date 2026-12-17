# Ravatronix Mobile

Native Android companion app for the Ravatronix robot.

## Goal

A simple Persian-language Android app for securely viewing the robot's OV3660 camera and manually recording video to the phone.

## Planned features

- Secure viewer connection over TLS WebSocket (WSS).
- Supabase-authenticated viewer access, with device ownership enforced by the Gateway.
- Live display of JPEG frames relayed by the Ravatronix Camera Gateway.
- Manual start/stop recording, with recordings saved locally on the Android device.
- Clear connection, camera, and recording status in a lightweight Persian UI.

## Important media design note

The Gateway currently relays individual JPEG frames, not an H.264 video stream. The Android app must therefore encode received frames locally (for example, with Android MediaCodec) before muxing them into an MP4 file. The app must not label a sequence of JPEG frames as an MP4 recording.

## Security

- Use WSS only; never disable TLS certificate validation.
- Obtain viewer authentication through the approved Supabase sign-in flow.
- Never commit Supabase tokens, device keys, or other credentials.
- Do not store camera video on the server. Recording is phone-local only.

## Project boundaries

This repository contains the Android client only. It must not make unapproved changes to the Ravatronix firmware or Gateway backend.

## Status

Project foundation. Live camera integration and on-device MP4 encoding have not yet been implemented or hardware-tested.
