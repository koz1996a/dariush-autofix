# Architecture

## 1. Product contract

Dariush AutoFix imports user-supplied VPN profiles, tests them through a real Android tunnel, and ranks only profiles that pass explicit checks. A profile is never marked "working" based solely on parsing, ping, DNS resolution outside the tunnel, or a successful handshake.

## 2. Proposed layers

- **Android UI**: import, permissions, diagnostics, results, and user consent.
- **Profile domain**: normalized profile model, validation, redaction, and secure local persistence.
- **Engine adapter**: narrow interface around a maintained Android VPN engine (initial evaluation: sing-box/libbox and Xray-core).
- **Connectivity diagnostics**: DNS, TCP, TLS, tunnel state, HTTPS probes, YouTube endpoint checks, throughput, and stability.
- **AutoFix planner**: maps classified failures to a small allowlist of reversible changes.
- **Supervisor**: health checks, retry policy, and failover to another already-imported profile.

## 3. Engine selection

Evaluate sing-box/libbox and Xray-core against:
- official Android integration guidance and supported protocols;
- active maintenance and release cadence;
- Android API compatibility and ABI support;
- license obligations and redistribution requirements;
- resource use, crash behavior, and testability.

Do not vendor binaries or copy implementation code until the license, provenance, version, and integrity checks are documented. Keep engine-specific code behind an adapter so the choice can be changed without rewriting the UI or diagnostics.

## 4. Import pipeline

1. Accept a subscription URL or pasted profile.
2. Enforce input size, timeout, redirect, and scheme limits.
3. Parse supported formats into a normalized model.
4. Validate required fields and reject malformed or unsupported profiles.
5. Redact secrets from diagnostics and user-visible error messages.
6. Persist profiles locally; never upload profile contents to CI or analytics.

Subscription fetching must avoid leaking credentials through logs and must clearly disclose that the subscription provider can observe fetch metadata.

## 5. Real tunnel verification

A check is valid only when its traffic is routed through the active VPN interface / engine tunnel.

Required stages:
1. Engine start and Android VPN permission granted.
2. Tunnel interface established.
3. DNS query through the tunnel.
4. TCP and TLS connection through the tunnel with certificate and hostname verification enabled.
5. HTTPS request to a neutral reachability endpoint.
6. YouTube checks through the tunnel (web/API and, where practical, a small media-range request).
7. Latency, download/upload throughput, and stability sampling.

Report each stage separately. A blocked YouTube endpoint must not be hidden by a successful generic HTTPS test.

## 6. AutoFix policy

AutoFix is a deterministic planner, not an unrestricted config mutator.

Allowed examples after failure classification:
- retry with bounded backoff;
- switch to another imported profile;
- switch between documented engine-supported transport modes already present in the profile;
- correct a known serialization/default mismatch without changing security semantics;
- restore the last known-good profile.

Forbidden automatic actions:
- disabling TLS verification or hostname checks;
- inventing credentials, keys, SNI values, or server addresses;
- silently changing trust roots or cryptographic policy;
- rewriting unknown fields;
- claiming censorship bypass or connectivity without successful in-tunnel probes.

Every change records a redacted before/after diff, reason, and rollback point.

## 7. Privacy and security

- Keep profile secrets on-device.
- Do not log full subscription URLs, UUIDs, passwords, private keys, or complete configs.
- Do not send user profiles to GitHub Actions, crash analytics, or third-party test endpoints.
- Use HTTPS and retain certificate validation.
- Treat public relays as untrusted and explain metadata exposure.
- Keep dependency versions pinned and preserve upstream license notices.

## 8. Initial acceptance criteria

- Invalid profiles are rejected with actionable, redacted errors.
- Imported profiles survive app restart without exposing secrets in logs.
- VPN permission denial is handled without a false success state.
- A profile is "connected" only after the tunnel is established.
- YouTube is "reachable" only after a real request through the tunnel succeeds.
- AutoFix changes are reversible and never weaken TLS validation.
- If no profile passes, the app clearly says no tested profile worked.

## 9. Milestones

1. Android project skeleton, CI build, and security baseline.
2. Profile import and normalized domain model.
3. Engine adapter and VPN permission lifecycle.
4. In-tunnel diagnostics and YouTube verification.
5. AutoFix planner, rollback, and failover.
6. Device testing, performance tuning, and release signing.
