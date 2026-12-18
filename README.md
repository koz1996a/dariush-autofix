# Dariush AutoFix

An Android VPN diagnostics and profile-recovery client focused on evidence-based connectivity checks.

## Project status

This repository is the new home for Dariush AutoFix. It is intentionally separate from the older Dariush VPN repository.

The first milestone is a secure Android foundation and a testable engine architecture. No VPN connection is reported as working unless the app verifies real traffic through the active tunnel.

## Planned capabilities

- Import subscription URLs and individual supported proxy profiles.
- Conservatively recognize supported profile formats locally, with a 1 MiB input limit.
- Save, reload, and delete a profile using Android Keystore-backed AES-GCM encryption.
- Integrate a maintained Android VPN engine behind an adapter interface.
- Distinguish TCP endpoint reachability from actual HTTPS traffic through the active Android VPN.
- Verify HTTPS reachability through Android's active VPN network against independent endpoints.
- Detect public IPv6 on the physical cellular/Wi-Fi network and use IPv4-only TUN routes when IPv6 is unavailable.
- Measure DNS, TCP, TLS, tunnel establishment, latency, throughput, and stability.
- Apply only known, reversible AutoFix actions; preserve originals and support rollback.
- Keep secrets out of logs, analytics, CI artifacts, and repository history.

## Security principles

- Never disable TLS certificate or hostname verification as an automatic fix.
- Never invent credentials or silently weaken cryptographic settings.
- Treat public/free relays as untrusted; their operators may observe connection metadata.
- Store imported profiles locally and protect sensitive values.
- Clearly report when no profile passes the required checks.

## Development

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) and [docs/ROADMAP.md](docs/ROADMAP.md).

The Android app must request the system VPN permission through Android `VpnService`. A successful build or tunnel handshake alone is not proof of usable internet access.


## Current prototype scope

The current feature branch includes profile import/conversion, encrypted local profile storage, the sing-box libbox Android service, full-device TUN routing, and an end-to-end HTTPS check bound to Android's active VPN network. The HTTPS check is the connectivity acceptance test; TCP reachability and a successful engine start are not treated as proof of working internet.

When the physical network has no public IPv6 address, the full-tunnel policy removes the IPv6 TUN address and default route and configures IPv4-only routing. This avoids forcing IPv6 traffic into a carrier path that does not provide native IPv6. IPv6-only destinations will not be reachable in this mode.

A build passing CI proves only that the APK compiles and unit tests pass. Real connectivity still needs to be tested on the target mobile carrier with a real profile.
