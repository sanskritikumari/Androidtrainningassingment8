# ConfigLab: Android training assignment 8

1. **Project settings:** `compileSdk` / `minSdk` / `targetSdk`, `applicationId` vs `namespace`, versions, 3 build types × 2 product flavors (6 variants), BuildConfig fields, resValues, manifest placeholders, per-variant sources, R8, signing, target devices, and shared run configurations (Android's version of Xcode schemes).
2. **Manifest:** normal and dangerous permissions (with version limits), hardware/sensor `<uses-feature>` with required/optional, screens, package visibility, backup, network security, deep link, FileProvider.

The app reads all of it back on the device. CI tests it on **Android 7.0 (minSdk 24)** and **Android 14 (targetSdk 34)**, including the real system permission dialog.

See **[REPORT.md](REPORT.md)** for the explanation, tables of measured values and screenshots.

| Build | Permissions | System dialog | Features |
|---|---|---|---|
| ![](docs/screenshots/api34_1_build.png) | ![](docs/screenshots/api34_4_permissions.png) | ![](docs/screenshots/api34_9_system_dialog.png) | ![](docs/screenshots/api34_5_features.png) |
