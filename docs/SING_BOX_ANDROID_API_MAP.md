# Verified sing-box Android API map

This note is based on the upstream Android client source at https://github.com/SagerNet/sing-box-for-android/tree/dev.

## What the official client actually wires together

The integration is not a single libbox call. The upstream client separates the work into these pieces:

- Application.setupLibbox() calls the generated io.nekohasekai.libbox.setup(SetupOptions) once, with app-private base, working, and temporary directories.
- BoxService.startCommandServer() calls newCommandServer(handler, platformInterface), then CommandServer.start().
- The selected profile is passed to CommandServer.startOrReloadService(content, overrideOptions()).
- The Android VPN service implements PlatformInterface.openTun(TunOptions): it configures VpnService.Builder, calls establish(), retains the ParcelFileDescriptor, and returns its fd to libbox.
- The VPN service implements autoDetectInterfaceControl(fd) by calling Android protect(fd), so the engine's own sockets can avoid being routed back into its VPN.
- Shutdown closes the TUN descriptor, stops network monitoring, closes the core service, and finally calls CommandServer.goClose().

Primary upstream source references:

- https://github.com/SagerNet/sing-box-for-android/blob/dev/app/src/main/java/io/nekohasekai/sfa/Application.kt
- https://github.com/SagerNet/sing-box-for-android/blob/dev/app/src/main/java/io/nekohasekai/sfa/bg/BoxService.kt
- https://github.com/SagerNet/sing-box-for-android/blob/dev/app/src/main/java/io/nekohasekai/sfa/bg/VPNService.kt
- https://github.com/SagerNet/sing-box-for-android/blob/dev/app/src/main/java/io/nekohasekai/sfa/bg/PlatformInterfaceWrapper.kt

## Build artifact finding

The official Android app declares local dependencies on app/libs/libbox.aar and app/libs/libbox-legacy.aar. The public sing-box v1.14.9 release assets inspected for this integration contain Android client APKs and command-line archives, but no standalone libbox.aar. An APK is not a safe substitute for the AAR and must not be unpacked and treated as a supported library.

Therefore Dariush must build the AAR from the matching upstream source/toolchain using the upstream-supported build procedure, or obtain it from a verifiable official build pipeline. Do not add a nonexistent Maven coordinate or an unverified binary to Gradle.

## Dariush integration boundary

The current Dariush project has only a placeholder DariushVpnService : VpnService(). It does not yet have:

- generated io.nekohasekai.libbox bindings,
- libbox setup and command-server lifecycle,
- a PlatformInterface implementation,
- TUN establishment and descriptor ownership,
- socket protection for engine traffic,
- a foreground-service notification and full failure/cleanup handling.

The existing local-proxy YouTube probe remains a proxy test, not a VPN-routing test.

## Next implementation gate

Before writing a concrete adapter, obtain and inspect the exact generated AAR/API for the pinned upstream tag. Then implement the smallest supported platform interface needed by Dariush, rather than copying the full upstream client (which has unrelated UI, storage, root, and vendor integrations). Keep upstream notices and GPL-3.0-or-later source/build obligations with any distributed derivative.
