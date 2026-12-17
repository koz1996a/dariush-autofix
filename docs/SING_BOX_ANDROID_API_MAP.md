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

## Exact generated API verified from the repository's own CI artifact

The AAR used by the successful Android CI run was downloaded from the repository's
`libbox-android-v1.14.9` workflow artifact and its embedded `classes.jar` was
inspected with `javap`. This confirms the API against the exact binary used by
the build, rather than relying only on documentation or guessed method names.

Artifact provenance:
- sing-box tag: `v1.14.9`
- sing-box source commit: `45705f2fd5aaece9b64ee55802b5ec04e658c6a0`
- Go: `go1.26.0`
- Android NDK: `28.0.13004108`
- JDK: `17`
- SHA-256 `libbox.aar`: `2c3474bf941f207bee8a3e649fc9f604f540191de3ef1a31a0c82f216804ee0c`
- SHA-256 `libbox-legacy.aar`: `71a0952e18473229846adf2844bb65a2d996f4ee202a6af4545713df08e6e651`

Verified entry points:
- `Libbox.setup(SetupOptions)`
- `Libbox.newCommandServer(CommandServerHandler, PlatformInterface)`
- `CommandServer.start()`
- `CommandServer.startOrReloadService(String, OverrideOptions)`
- `CommandServer.closeService()` and `CommandServer.close()`
- `PlatformInterface.openTun(TunOptions)`
- `PlatformInterface.autoDetectInterfaceControl(int)`

The generated `PlatformInterface` also requires explicit implementations for
interface enumeration, default-interface monitoring, notifications, DNS cache,
connection-owner lookup, and the optional shell/bridge/Wi-Fi capabilities. A
minimal Dariush implementation must deliberately return safe unsupported values
or implement each capability; it must not omit interface methods or assume
that `VpnService.Builder.establish()` alone creates a working sing-box service.

The generated `TunOptions` exposes IPv4/IPv6 addresses, routes, DNS servers,
MTU, package include/exclude lists, and HTTP proxy settings. The Android service
must translate these options, retain the established `ParcelFileDescriptor`,
return its fd, and close the descriptor on every failure and stop path.

## Current implementation boundary after this audit

This audit is a preparation milestone only. The app still has no concrete
`PlatformInterface`, no `CommandServer` lifecycle, no profile-to-sing-box
configuration conversion, and no established TUN. The TCP endpoint check added
in the current feature branch must not be presented as a VPN test. The next
implementation must add those pieces in separate testable steps and verify
real traffic on an Android device before claiming VPN support.
