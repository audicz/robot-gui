# MAROS Phone GPT — Stereo Depth Vision

Branch: `maros-phone-gpt-stereo-depth-v1`

## Camera roles
- CAM-C: existing central wide-angle camera; retain its existing firmware and role.
- CAM-L: new AI Thinker ESP32-CAM / OV2640, left side of front bar.
- CAM-R: new AI Thinker ESP32-CAM / OV2640, right side of front bar.
- CAM-L and CAM-R optical centres: 270 mm baseline, forward-facing, rigid mount.

## Firmware contract
Each edge camera exposes ESPHome status/API on its normal ports, web UI on TCP 80, MJPEG stream on TCP 8080 and JPEG snapshot on TCP 8081. The left/right identity is fixed by its firmware name and node hostname. The Android operator panel should allow IP editing because DHCP addresses depend on the robot router.

## Operator panel requirements
1. Camera connection state, IP, RSSI (when ESPHome API is connected), frame rate and last-frame age.
2. Side-by-side left and right live previews.
3. Pairing diagnostics: left/right receive timestamps, pair delta in ms, stale/dropped frame counters.
4. Stereo controls: baseline defaults to 270 mm; calibration import; focal length/intrinsics; rectification status.
5. Depth/disparity view with explicit UNCALIBRATED watermark until calibration is available.
6. No safety-critical motor control from uncalibrated depth.

## Engineering constraints
OV2640 is rolling-shutter. Two independent ESP32-CAM modules cannot be made exposure-synchronous by NTP, ESP-NOW or synchronized HTTP requests. Pair by capture/arrival-age as best effort, reject pairs outside a configurable tolerance, and show the actual measured delta. A global-shutter trigger-capable camera pair is a future hardware upgrade, not a software setting.

## Validation checklist
- Verify both boards are AI Thinker pin-compatible and have working PSRAM.
- Confirm stable 5–10 fps at the selected resolution on the robot's Wi-Fi.
- Verify stream and snapshot endpoints independently.
- Measure left/right pair delta under motion.
- Calibrate with a checkerboard at the final 270 mm mounting geometry.
- Validate disparity on known distances before enabling metric depth.
