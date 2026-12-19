# FML

## What actually happened

The project was not a finished RTSP Android TV app. It was a partial scaffold that compiled, but it did not satisfy the requested product requirement.

The build had to be fixed first because the project had a Gradle/AGP mismatch and some missing Compose/Material configuration. That work was necessary, but it was not the real app implementation.

The bigger issue is that the project still lacked the actual functionality the request required:

- a real Android TV launcher flow
- a real RTSP stream source input path
- actual auto-connect behavior
- real Media3/ExoPlayer streaming logic
- visible failure states instead of a blank screen

## What should have happened from the start

The workflow should have been:

1. Confirm the real requirement
   - Android TV app that plays RTSP streams
   - auto-connect on launch when a valid stream URL is available
   - visible states for idle, buffering, error, and playback

2. Implement the real app entry point
   - `MainActivity`
   - read stream URL from `EXTRA_STREAM_URL`
   - fallback to saved config or last-used URL
   - show a clear state when no stream exists

3. Create the real player UI
   - full-screen `PlayerView`
   - status overlay
   - no placeholder-only blank screen

4. Hook up ExoPlayer
   - initialize player
   - set `MediaItem.fromUri(...)`
   - call `prepare()`
   - set `playWhenReady = true`

5. Add real lifecycle handling
   - initialize on start
   - pause/release on stop/destroy
   - avoid leaks and background playback issues

6. Add real error handling
   - invalid URL warnings
   - connection failures
   - buffering state
   - retry flows where appropriate

7. Validate with a real camera stream
   - launch on emulator or Android TV
   - connect to a live RTSP source
   - confirm video actually appears
   - confirm blank screen is not accepted as success

8. Only then mark it done
   - not when it merely compiles
   - only when it successfully plays a real RTSP stream

## Honest status

The project was not fully implemented. The current state is closer to a compile-safe scaffold than a finished Android TV RTSP player.

The build success proved only that the project could be compiled. It did not prove the app matched the product request.

## The real requirement

The app must be able to:

- launch on Android TV
- accept an RTSP URL
- auto-connect when launched with that URL
- show live video instead of a blank screen
- display correct error states when the stream is unavailable or invalid

## Final note

This is the engineering workflow that should have been executed from the beginning, and it should have been written down before any claim of completion.
