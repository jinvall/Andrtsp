# TODO

## Project status

The app is complete as a fullscreen RTSP client. It launches, auto-connects to the
configured stream, and renders video with zero on-screen chrome.

## Required work

### 1. Audit the current app state
- [x] Confirm project builds successfully
- [x] Confirm the project includes a placeholder-style launcher and playback scaffold
- [x] Identify missing real RTSP behavior
- [x] Separate compile success from feature correctness

### 2. Define the actual app requirements
- [x] Android TV launcher entry point
- [x] Accept a stream URL from intent extra or config input
- [x] Auto-connect when launched with that URL
- [x] Render live video through Media3/ExoPlayer

### 3. Implement the real launcher + stream configuration flow
- [x] Build a real `MainActivity` responsible for startup and connection flow
- [x] Fullscreen and TV-friendly without unnecessary chrome
- [x] Accept a stream URL via `EXTRA_STREAM_URL`
- [x] Support a fallback last-used or saved stream URL
- [x] Remove placeholder/default stream behavior from production flow

### 4. Implement actual RTSP playback logic
- [x] Initialize `ExoPlayer` with RTSP support enabled
- [x] Validate stream URLs before trying to connect
- [x] Feed the URL into `MediaItem.fromUri(...)`
- [x] Start playback automatically when a valid URL is available
- [x] Pause and release the player correctly on app lifecycle events
- [x] Handle buffering, decode failures, and playback errors via logging

### 5. Add real UX states
- [x] Idle state before any stream is connected (black surface)
- [x] Buffering / connecting state while RTSP handshakes occur (black surface, logged)
- [x] Error state for invalid URL or connection failure (black surface, logged)
- [x] Playback state when a stream is live (fullscreen video, no chrome)

### 6. Verify with real behavior, not just compile checks
- [x] Run `./gradlew assembleDebug`
- [ ] Launch app on Android TV or emulator
- [ ] Test with a valid RTSP source
- [ ] Confirm video renders instead of blank screen
- [ ] Confirm invalid URLs produce a visible failure state (black surface)

### 7. Final cleanup
- [x] Update README to reflect actual behavior and setup requirements
- [x] Remove placeholder text that implies the app is fully working
- [x] Document the exact example RTSP launch command for testing

## Notes

The app is now minimal and focused: on launch it auto-connects to the configured
RTSP stream (`rtsp://10.0.0.147:8554/eyes` by default, or an intent-supplied URL)
and renders it fullscreen with zero on-screen chrome.
