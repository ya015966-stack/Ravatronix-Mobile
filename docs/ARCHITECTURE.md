# Android client architecture

## Existing service contract

- Gateway base host: `ravatronix-camera-gateway-production.up.railway.app`
- Viewer WebSocket route: `/v1/camera/watch/{device_uid}`
- Transport: TLS WebSocket (WSS).
- Viewer authentication: Supabase JWT Bearer token.
- Authorization: Gateway verifies that the signed-in user owns the requested device.
- Payload: binary JPEG frames; expected frame size 4–98,304 bytes.
- Gateway behavior: relays frames without video storage or a frame queue; one active viewer per device.

## Client responsibilities

1. Obtain a valid Supabase access token from the app's sign-in session.
2. Open the WSS viewer connection using the documented Gateway contract.
3. Decode JPEG frames and render the latest frame without building an unbounded queue.
4. Handle disconnects, expired authentication, and an already-occupied viewer session.
5. On explicit user action, encode frames locally to H.264 with Android MediaCodec and mux to MP4 with MediaMuxer.
6. Save the finished MP4 in user-visible phone storage using Android's supported media APIs.

## Recording correctness

The Gateway sends JPEG images, not H.264 packets. MP4 recording therefore requires a real local video-encoding pipeline. Preserve frame timestamps/pacing, handle rotation and encoder failures, and finalize the muxer safely when recording stops or the app is interrupted. Never claim MP4 support until this pipeline is implemented and tested.

## Security boundaries

- WSS only; no cleartext fallback.
- Do not log access tokens, device keys, or authorization headers.
- Keep credentials out of source control and build artifacts.
- Do not persist camera frames or recordings on the Gateway.
- Keep firmware and backend repositories unchanged from this app project.

## Initial implementation sequence

1. Android project and Persian UI shell.
2. Supabase sign-in/session integration.
3. WSS viewer client and bounded JPEG frame pipeline.
4. Camera preview lifecycle and reconnect/error states.
5. Local H.264/MP4 recording.
6. Unit/instrumentation tests and device validation.
