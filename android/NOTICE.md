# Box Iris · third-party notices

Box Iris is distributed under GNU GPL version 3. The Android UI, application state, subscription handling and controller integration are developed independently. No original BoxProxy APK resources, signatures, DEX files or binaries are required to build it.

- [boxproxy/boxproxy, boxctl](https://github.com/boxproxy/boxproxy/tree/c68d3471a5fc01494e965e436d69fd8c395cf7a4/boxctl), GPL v3. Adapted Rust configuration, rule handling, platform, file and logging modules. Box Iris changes include local defaults, separate routing identifiers, removal of shared database and global sysctl changes, and an independent process controller.
- [MetaCubeX/Mihomo v1.19.35](https://github.com/MetaCubeX/mihomo/releases/tag/v1.19.35), GPL v3. The APK contains the unmodified Android arm64-v8 core from upstream. The source archive attached to the GitHub Release corresponds to that release. See mihomo.json and prepare.py for the version, SHA-256 digests and release URL.
- [Google Material Icons](https://github.com/google/material-design-icons), Apache License 2.0. Rounded icons were converted from SVG to Android vector drawables. The custom line drawing for the launcher icon references the [ollvm-adaplite organization avatar](https://github.com/ollvm-adaplite).
- Jetpack Compose, Material 3, AndroidX, Kotlin, Gradle Wrapper and SnakeYAML are distributed under their respective open source licenses including Apache License 2.0. See MATERIAL-LICENSE. Dependency versions are declared in the Gradle files. Rust dependency versions are in runtime/Cargo.lock.
