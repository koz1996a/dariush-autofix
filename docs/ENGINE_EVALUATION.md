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


## Pinned candidate release reviewed

- Candidate: `singbox-android/libbox`
- Release: `1.14.9` (published 2026-12-14)
- Android artifact: `libbox.aar`
- Upstream release asset SHA-256: `762fc56f5be9664cdd7783ce9296d2452c74d4cb3619f93abf3801f4b091dbac`
- Artifact size: 119,869,771 bytes
- Repository license file: GNU GPL version 3.

The release is recent and provides an Android AAR, but the artifact is large and the project must not consume it until the license decision and reproducible dependency verification are completed. The hash above is recorded for integrity verification if the artifact is later integrated. Do not copy the AAR into this repository.


## Android integration API audit

A source-level review of the upstream SagerNet Android client confirms that embedding libbox is not just adding an AAR dependency. The client implements a substantial Android `PlatformInterface` bridge and a command-server lifecycle:

- Its VPN service implements the libbox platform interface and maps `TunOptions` into Android `VpnService.Builder` configuration.
- It checks `VpnService.prepare()` before opening TUN and calls `Builder.establish()`.
- The returned file descriptor is owned and closed by the command-server/service lifecycle.
- The platform bridge also supplies network-interface discovery, interface monitoring, DNS integration, notifications, and connection-owner callbacks.
- The command server is started with a platform interface and manages the sing-box service lifecycle.

This means the app must port or independently implement the minimum compatible platform bridge for the pinned libbox API. Copying only the VPN service class would be incomplete. The upstream implementation also has a broader app architecture and dependencies; it is not safe to transplant wholesale.

### Integration gate

Before adding the AAR dependency:
1. Confirm the GPL-3.0 distribution obligations and whether they fit the intended distribution model.
2. Pin the AAR release and verify its recorded SHA-256 during dependency acquisition.
3. Inspect the exact generated Java/Kotlin API from the matching `libbox-sources.jar` / release.
4. Implement a minimal platform bridge for TUN, socket protection, interface callbacks, and service lifecycle.
5. Verify TUN descriptor ownership and deterministic shutdown.
6. Only then add a real profile start path and in-tunnel probes.

Reference implementation: [SagerNet sing-box-for-android VPNService](https://github.com/SagerNet/sing-box-for-android/blob/dev/app/src/main/java/io/nekohasekai/sfa/bg/VPNService.kt), [BoxService](https://github.com/SagerNet/sing-box-for-android/blob/dev/app/src/main/java/io/nekohasekai/sfa/bg/BoxService.kt), and [PlatformInterfaceWrapper](https://github.com/SagerNet/sing-box-for-android/blob/dev/app/src/main/java/io/nekohasekai/sfa/bg/PlatformInterfaceWrapper.kt).
