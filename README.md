# Andrtsp

Andrtsp is an Android TV app for playing RTSP streams with a simple launch-and-connect flow.

## Features

- Android TV launcher entry point (LEANBACK_LAUNCHER)
- Media3/ExoPlayer RTSP playback
- Auto-connects to an RTSP URL on launch
- Stream URL resolved from: intent extra → saved preference → `rtsp://10.0.0.147:8554/eyes` (default)
- **Fullscreen-only: the screen shows nothing but the video feed — no player controls, no buttons, no input fields**

## Requirements

- Android Studio Ladybug or newer
- JDK 17
- Android SDK with API 36 or compatible platform installed

## Build

```bash
./gradlew assembleDebug
```

## Run

Install the debug APK onto a connected Android TV or emulator and launch the app. By default it connects to `rtsp://10.0.0.147:8554/eyes`. To override at launch, pass an intent extra:

```bash
adb shell am start -n com.jinnvall.andrtsp/com.jinnvall.andrtsp.MainActivity \
  --es com.jinnvall.andrtsp.EXTRA_STREAM_URL rtsp://10.0.0.147:8554/eyes
```

When the stream is playing the entire screen is occupied by video — controller
UI, URL input, buttons, and status text are all disabled. If the stream cannot
connect the surface remains black.
# Andrtsp
