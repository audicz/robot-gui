# MAROS stereo camera pair (AI Thinker ESP32-CAM + OV2640)

Two independent ESPHome nodes for the forward-facing stereo pair:
- `maros-stereo-left.yaml` = LEFT camera
- `maros-stereo-right.yaml` = RIGHT camera
- Mechanical baseline: **270 mm**, measured optical-centre to optical-centre.
- Both cameras point forward and must be rigidly mounted, parallel as a starting point.
- Existing central wide-angle camera is not changed and is not part of this stereo pair.

## Provisioning
1. Copy `secrets.example.yaml` to your ESPHome secrets file and set real credentials.
2. Flash each YAML to its own AI Thinker ESP32-CAM with PSRAM.
3. Reserve DHCP leases in your router. Suggested names: `maros-stereo-left`, `maros-stereo-right`.
4. Record the actual IPs in MAROS Phone GPT. Do not assume a fixed subnet.
5. The camera module must have PSRAM enabled. The configuration uses two PSRAM frame buffers.

## Endpoints
- `http://CAMERA_IP/` — ESPHome web UI (port 80).
- `http://CAMERA_IP:8080/` — MJPEG stream.
- `http://CAMERA_IP:8081/` — latest JPEG snapshot.

The built-in ESPHome camera server does not provide calibrated capture timestamps or sensor-trigger synchronization. The Android client must timestamp request/response arrival, pair frames by measured age, and reject stale pairs. This is software pairing only; OV2640 is rolling-shutter and the two exposures are not guaranteed simultaneous.

## Initial capture profile
QVGA 320x240, JPEG quality 12, up to 10 fps. This is a conservative starting point for Wi-Fi and ESP32-CAM stability. Tune only after checking dropped frames, RSSI and thermal behaviour.

## Stereo calibration required
A 270 mm baseline alone is not enough to compute metric depth. Calibrate each camera's intrinsics and stereo extrinsics, rectify both images, then compute disparity. Until calibration is imported, any depth display must be labelled PREVIEW / UNCALIBRATED and must not be used for autonomous collision avoidance.
