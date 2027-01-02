# Security and privacy review

This is a defensive integration review. The reviewed boundaries are text import, the downloader, shared storage, imported artwork, the configured instance and its reverse proxy. It does not certify all dependencies, remote extractors or older features of the app.

## Trust boundaries and controls

| Input or asset | Handling | Residual risk and action |
|---|---|---|
| Clipboard and external intents | Only explicit Paste or SEND text/plain. The share activity extracts one validated HTTPS link and builds a fresh explicit intent. It forwards no file descriptor, stream, grant or arbitrary extras. No download starts until confirmation. | An external sender can show the import UI. Test return navigation and lock behavior across OEMs. |
| Local users | MeeSave checks API level, kids/incognito mode, profile scope and unlock state. The service and main UI are private. The settings form suppresses screen capture and credential autofill. URLs stay out of saved activity state. | Once published, media belongs to shared device storage. Profile deletion does not delete shared files. Verify profile switching and lock timing on devices. |
| Network identity | Explicit origin only. Production rejects cleartext, credentials in URLs, IP literals, local names, private/reserved DNS answers and the public cobalt.tools origin. Normal platform TLS validation. Redirects and proxy inheritance disabled. API authentication is limited to the resolution POST. Tunnel requests are anonymous and same-origin. | A selected instance learns the submitted public link and client IP. Only use infrastructure you trust. A registry host check cannot prove licensing, entitlement or universal detection of private link formats. |
| Request and response data | Service allowlist generated from pinned upstream registry. Bounded JSON, depth and option checks, URL normalization and credential-field rejection. Only sanitized messages cross into the UI. No cookie sharing with the original provider. | An incompatible server fails closed. Review registry and schema changes together. Health describes advertised services only. |
| Persistent data | Device Keystore protects the instance credential. A private profile journal is excluded from backup. Signed delivery URLs and server tokens are transient. Active jobs are bound to the approving server. | Paused/failed jobs retain the public source and associated options for manual retries. Remove history or cancel to clear these. Key loss may require re-entry. |
| Files and codecs | No server path becomes a directory. Bounded file size, free-space checks, format detection, stream and media validation, pending MediaStore publication, scoped read grant on sharing. Local mux avoids processing encrypted material. Imports are bounded, inspected and digest-checked. | A media parser remains a platform attack surface. Require current Android security patches. OS loss between provider insertion and journal commit can leave an orphan pending row until system expiry. |
| Background work | Non-sticky user-initiated dataSync service, one current transfer, cancellable requests, explicit resume, bounded expiration recovery. | Notification visibility depends on OS permission. Test lifecycle restrictions, timeouts, cancellation and storage removal on supported devices. |
| Server-side fetching | Internal-only Docker network by default. Server policy and egress firewall must independently restrict outgoing destinations and DNS, including redirects. Reverse proxy body/connection/request limits, path-free redacted access logs and authenticated extraction. | Android’s DNS restrictions do not protect the server’s own network. No approval for public deployment. This lab did not enforce Docker cgroup controls. A dedicated egress policy and effective limits are release requirements. |
| Supply chain | Pinned backend image digests and upstream revisions. Read-only workflow permissions and pinned CI actions. Android and container component inventories. No production key included. | Component inventory does not replace current advisory, provenance or license checks. An up-to-date full CVE scan of native and embedded dependencies remains open. |

## Verification and response

Run `python3 cinema/aurora/verify.py` to inspect exports, manifest defaults, service registry coverage, Docker isolation and source safeguards. It is a narrow regression guard. See [test report](TEST_REPORT.md) for runtime scope and [deployment](COBALT_DEPLOYMENT.md) for network and key provisioning. No production credentials or public extractor traffic are needed.

If an instance is compromised, revoke its keys server-side, pause or cancel jobs, disconnect the endpoint, inspect aggregate failure counts and provision a clean instance with new keys. Never attach an original URL, API key, tunnel URL, clipboard dump, journal or raw proxy logs to a bug report. Preserve only version, stage, timing and sanitized errors.

## Independent source review

A second reviewer flagged the native list crossing profiles, cached artwork after profile removal, lock-screen video under pressure, half-completed Android Auto switches, local-processing plans that ignored the preference and remote callbacks for private media IDs. The implementation now scopes rows to the active profile, removes that profile's cached imports, checks clip eligibility on the lock-screen tick, reconciles stale car services, refuses unrequested local processing and excludes local IDs from the reviewed remote lookups. The native save label and [privacy notice](../../PRIVACY.md) also changed. Synthetic tests cover those data rules and launcher recovery. Hardware decoder lifecycle and whole-app network traces remain open.

## Dependency gate

Run `bash cinema/aurora/scan.sh` after regenerating the inventories. The optional first argument is a local GitHub Advisory Database archive. The script verifies the digest pinned alongside the revision and exits nonzero on any matched range or unresolved case. Refresh both pins and retest for every release. A generated GitHub archive can change its compression, in which case compare the source revision before accepting a new checksum.

The gate checks the Maven and npm coordinates present in the committed inventories against the [reviewed records](https://github.com/github/advisory-database/tree/b12e9d146fd7e54c43f7fb40f54206300a477992/advisories/github-reviewed). It handles exact versions and ordered numeric ranges with narrow support for release candidates and Android suffixes. It does not resolve all package aliases, third-party JAR internals, native libraries, Alpine packages, FFmpeg, container operating systems or unreviewed advisories. A matching version calls for remediation or documented triage. The scan alone cannot determine reachability.

Pins raised during review include protobuf-javalite 3.22.3 → 3.25.9 in mobile and SABR, jsoup 1.18.3 → 1.23.2 and Jackson 2.16.1 → 2.18.13 in My OTT, and the mobile Guava floor 33.6.0-android → 33.7.2-android. The existing protoc executable generates source at build time and is outside the runtime inventory.

### Findings for this review

The [snapshot output](evidence/advisories.txt) contains 489 affected-package records for names in the two inventories. There were no remaining matched Maven ranges among the scanned coordinates. All **31 matches** were in the pinned backend npm inventory, including **1 critical, 10 high, 15 moderate and 5 low**. Two additional Express ranges require manual handling because their bounds include nonnumeric prereleases. Both refer to 5.x prerelease intervals, while the image reports 4.22.1. Preserve the scanner's conservative result. **The combined gate failed.**

Keep this image isolated. [GHSA-jqcg-44mw-7w3h](https://github.com/advisories/GHSA-jqcg-44mw-7w3h) includes proxy-addr 2.0.7. Require a reviewed replacement with corrected dependencies, validate proxy trust boundaries, regenerate the image SBOM and rerun the full test and advisory matrix before promotion. A reference-image pin preserves reproducibility and cannot substitute for remediation.
