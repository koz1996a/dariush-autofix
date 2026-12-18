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
- Measure DNS, TCP, TLS, tunnel establishment, HTTPS reachability, latency, throughput, and stability.
- Verify YouTube reachability using HTTPS requests made through the VPN tunnel.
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

The current prototype can inspect a pasted profile and save/reload/delete one profile encrypted on the device. It does **not** yet fetch subscription URLs, start a proxy engine, establish a VPN tunnel, or verify YouTube reachability. UI status messages intentionally distinguish permission granted from an active connection.
