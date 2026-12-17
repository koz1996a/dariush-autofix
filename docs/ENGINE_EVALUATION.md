# Android VPN Engine Evaluation

## Current direction

**Provisional first candidate: sing-box through its Android libbox integration.**

The project needs an Android-native VPN lifecycle, not merely a command-line executable launched as a child process. The engine must expose a supported TUN/VpnService integration path and a maintainable API boundary.

## Evidence reviewed

- The Android-focused `singbox-android/libbox` project describes itself as an Android library for sing-box and publishes a Gradle/JitPack integration path. Its repository declares GPL-3.0. The release page currently lists 1.14.9.
- The upstream SagerNet Android client build also integrates libbox as an Android library artifact.
- Xray-core remains a candidate for protocol coverage and possible future adapter support, but this initial review did not identify an equally direct, maintained official Android library artifact suitable for embedding as the first engine.

## Important licensing gate

The reviewed libbox Android repository declares GPL-3.0. Before shipping or distributing an APK that bundles it, the project must confirm license compatibility, provide required notices and corresponding source obligations, and pin the exact upstream source/release and artifact checksums. Do not copy prebuilt binaries into this repository before that review.

## Integration requirements

- Use the engine's supported Android integration API and VPN lifecycle.
- Request user approval through Android `VpnService.prepare()`.
- Keep engine-specific APIs behind `EngineAdapter`.
- Pin exact engine version and artifact checksum.
- Preserve upstream license and attribution files.
- Do not use a standalone CLI process as a substitute for Android TUN integration.
- Add a small integration test proving that diagnostic HTTPS requests are routed through the VPN.

## Decision status

Not yet locked. The first implementation milestone is to inspect the exact libbox API and its source/release provenance, then make the license decision explicit. Xray support can be added later as a separate adapter if it offers a maintainable Android integration path.
