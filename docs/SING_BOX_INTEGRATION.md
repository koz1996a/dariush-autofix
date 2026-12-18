# sing-box engine integration notes

This document records the verified integration path before adding native binaries or wiring a VPN tunnel.

## Upstream facts verified

- Upstream project: https://github.com/SagerNet/sing-box
- Version selected for evaluation: `v1.14.9` (release published 2026-12-11).
- Upstream license file: https://github.com/SagerNet/sing-box/blob/v1.14.9/LICENSE
- The license is GNU GPL version 3 or later and includes an additional restriction: derivative works may not use the name or imply association with the upstream application without prior consent.
- The official Android client builds against a locally produced `app/libs/libbox.aar`, rather than a normal Maven Central artifact. Reference: https://github.com/SagerNet/sing-box-for-android/blob/dev/app/build.gradle.kts (libbox dependency declarations).

## Integration decision

Dariush AutoFix remains independently named. Do not use upstream logos, product identity, or wording that implies endorsement. Preserve the upstream copyright and complete license notices when distributing any derived binary, and publish the corresponding source and build instructions required by GPL-3.0-or-later. Have the final distribution model reviewed for license compliance.

## Required engineering sequence

1. Build the matching Android `libbox.aar` from the exact sing-box tag using the upstream-supported toolchain. Do not download an unofficial or unverified AAR.
2. Record the source tag, commit, build command, toolchain versions, ABI list, and SHA-256 of the resulting AAR.
3. Add the AAR as a vendored dependency and include its notices in the app's open-source notices screen and release archive.
4. Implement a concrete `EngineAdapter` backed by the generated libbox API. Verify method signatures against the generated AAR/API; do not guess signatures.
5. Implement `VpnService` consent, TUN descriptor ownership, protect-socket handling, foreground notification, start/stop cleanup, and service restart/error states.
6. Validate with a local test profile first, then test DNS, HTTPS, and YouTube over the established TUN. A local HTTP proxy test is not evidence of a VPN tunnel.
7. Only mark a release as VPN-capable after device-level tests confirm traffic traverses the TUN and stop reliably restores normal networking.

## Current app status

The app currently has profile/subscription import and a local-proxy YouTube check. `DariushVpnService` is only a lifecycle placeholder and `EngineAdapter` has no libbox implementation. No real VPN connection is currently established.
