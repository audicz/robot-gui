# MAROS Mobile Vision (POCO X6)

Android VIO / sparse 3D mapping prototype integrated into the `audicz/robot-gui` repository as an isolated Android project.

- Target device: POCO X6 5G, Snapdragon 7s Gen 2 / Adreno, 12 GB RAM, Android 16.
- Application ID: `com.maros.mobilevision`.
- Build target: Android SDK 35, JDK 17, Gradle 8.9.
- Current engine: CameraX + OpenCV ORB feature tracking, Essential Matrix / RANSAC / recoverPose, monocular triangulation and a sparse 3D trajectory/point view.
- Gyroscope and accelerometer are sampled with Android sensor timestamps.

## Build APK

Open the repository's **Actions** tab and run **Build MAROS Mobile Vision APK**, or push a change to this branch. Download the artifact named `MAROS-Mobile-Vision-POCO-X6-debug`.

## Important limitations

This V0.2 is a monocular visual-odometry prototype with IMU capture, not a tightly coupled VIO estimator. IMU preintegration is not yet in the pose optimizer; monocular scale is arbitrary, intrinsics are approximate, and there is no dense depth, loop closure, relocalization or persistent map yet. Do not use its output for motor control or safety-critical navigation.

The original MASt3R-SLAM CUDA/PyTorch implementation is not included and is not claimed to run natively on Adreno. APK must pass the GitHub Actions build and then be tested on the physical POCO X6 before being called validated.
