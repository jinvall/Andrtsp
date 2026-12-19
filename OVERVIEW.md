# Project Overview

Minimal fullscreen Android TV client for RTSP video streams. The app occupies the
entire screen with nothing but the RTSP video feed — no player controls, no URL
input, no buttons, no status overlay.

## Architecture

- App entry point: `MainActivity` (fullscreen, immersive)
- UI: Media3 `PlayerView` with `use_controller="false"` (controller UI disabled)
- Playback engine: ExoPlayer with RTSP support (`RtspMediaSource`)
- Configuration: stream URL resolved from intent extra → saved preference → default (`rtsp://10.0.0.147:8554/eyes`)

## Current status

The app launches, auto-connects to the configured RTSP stream, and renders video
fullscreen with zero on-screen chrome. If the stream is unavailable the surface
stays black — there is intentionally no error UI.
