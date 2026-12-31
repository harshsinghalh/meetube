# Cobalt deployment and recovery

**Isolated lab only.** The reviewed version of the reference image has unresolved npm advisories, including a critical proxy-addr match. Do not run the online overlay on these pins. Its configuration documents the network boundary for a future approved deployment. First refresh and test the dependency set, regenerate both inventories, review licenses, enforce cgroup and egress policies, and repeat authentication and fault-injection checks. See [the security review](SECURITY_REVIEW.md).

The default stack has no host port and no external network. It is suitable for validation. Online operation requires an approved hostname, TLS materials, an egress firewall, provider authorization and an operator. No shared server, secret or provider account ships with the application. The public website is never an application backend.

## Frozen inputs

Run commands from `cinema/aurora/backend`. The reference platform was Linux amd64 with Docker Compose 2.40.3. Use a current supported Docker engine and Compose that support health check start intervals, secret files and network merging. Verify resource controls on the host. Compose pins these images by digest.

| Image | Digest |
| --- | --- |
| ghcr.io/imputnet/cobalt:11.7.1 | sha256:c1b2020054d178d874c9e5e1fd3324d04c7dce9c8038ff787562722639ef26f5 |
| nginx:1.29.6-alpine | sha256:f46cb72c7df02710e693e863a983ac42f6a9579058a59a35f1ae36c9958e4ce0 |

Cobalt source [a636575b09de1fc55d9b8cd98cac88f5f2f16b42](https://github.com/imputnet/cobalt/tree/a636575b09de1fc55d9b8cd98cac88f5f2f16b42) is the API compatibility reference. The pinned API image reported version 11.7.1 in the test. A digest fixes bytes. Independent publisher signature verification, provenance and vulnerability review remain release requirements.

## Reproduce the isolated test

Use a trusted local Docker host. This procedure executes code from the two pinned images. Review those images before pulling. The runner needs Python 3.10+, OpenSSL, FFmpeg with the testsrc2, anullsrc, H.264 and AAC encoders, and a JDK on PATH. Use a private scratch directory on the Docker host. Avoid shared remote daemons.

```sh
git clone https://github.com/imputnet/cobalt.git /tmp/aurora-cobalt-source
git -C /tmp/aurora-cobalt-source checkout --detach a636575b09de1fc55d9b8cd98cac88f5f2f16b42
python3 -B registry.py /tmp/aurora-cobalt-source --check
python3 -B test_backend.py
docker pull ghcr.io/imputnet/cobalt:11.7.1@sha256:c1b2020054d178d874c9e5e1fd3324d04c7dce9c8038ff787562722639ef26f5
docker pull nginx:1.29.6-alpine@sha256:f46cb72c7df02710e693e863a983ac42f6a9579058a59a35f1ae36c9958e4ce0
python3 -B sbom.py > /tmp/aurora-backend.cdx.json
chmod 0644 nginx.conf tests/fixture.conf
python3 -B smoke.py
```

For a bounded recovery run use `python3 -B smoke.py --count 30`. A full-day lab workload uses `--count 10800` at eight-second intervals after startup, plus the initial checks. Record actual elapsed time separately. The test measures combined authenticated extraction and hash-verified transfer from the API container over local TLS. It excludes Android, the Internet, third-party servers and production contention. Run the optional soak on dedicated infrastructure. Configure separate CPU, RSS, thermal and restart monitoring. Do not direct this workload at a live provider.

The harness creates an internal-only network, ephemeral test keys, separate temporary trust anchors and a one-second generated MP4 with silence. An isolated DNS alias resolves the Streamable extractor's API hostname to a fixture container. No service account, public platform call or pre-recorded media is required. It verifies public health, blocked routes, size and schema enforcement, authentication denial, direct response shape without following the link, signed MP4 integrity, local processing plan shape, silent MP3 conversion, expiry, throttling, restart recovery and the proxy log schema. A failed check returns nonzero. `finally` removes the uniquely named project. After host termination inspect `docker compose ls`, remove only the affected test project and destroy its private temporary directory. Never mix the test and online overlays or install fixture certificates outside the test containers.

### Android provider on the JVM

A separate test runs the production provider, protocol, registry and key formatting classes with a test-only OkHttp client, limited to `edge.test` and a per-run trust store. Production Android trust and DNS checks stay enabled outside this fixture. The host JVM test excludes Android lifecycle, credential persistence, MediaStore publication and device playback.

Use a clean, private staging directory outside the repository. Place the runtime JARs for com.squareup.okhttp3:okhttp-jvm:5.4.0, okio-jvm 3.17.0, kotlin-stdlib 2.3.21 and org.robolectric:android-all:9-robolectric-4913185-2 in its `client` directory. Use the project's resolved versions and verify the artifacts. The lab used the official host JVM variant of OkHttp 5.4.0 (Maven SHA-256 `b15e605ca0a4b12c62ea7f657dad413c236c947e875854767349cdbe20df473c`). The Android binary invokes platform logging through JNI and raised UnsatisfiedLinkError on a stock JVM. This substitution is limited to the isolated test runtime. Android still uses the original Android artifact. The Android test jar supplies platform JSON classes in the JVM container. The platform SDK stub jar belongs only on the compile classpath. Set `STAGING` and `ANDROID_JAR` to absolute paths, use JDK 21 and SDK 37.0 and run this in Bash from the backend directory. Do not mount your regular SDK or Gradle home.

```bash
MAIN=../../../mobile/src/stmobile/java/com/newtube/mobile/meesave
TEST=../../../mobile/src/test/java/com/newtube/mobile/meesave
mkdir -p "$STAGING/classes"
javac --release 17 -proc:none -d "$STAGING/classes" -cp "$ANDROID_JAR:$STAGING/client/*" \
  "$MAIN"/{CobaltServices,CobaltProtocol,CobaltProvider,InstanceKey,DownloadProvider,MediaVerifier}.java \
  "$TEST/Fixture.java"
jar --create --file "$STAGING/client/fixture.jar" -C "$STAGING/classes" .
jlink --add-modules java.base,java.logging,jdk.crypto.ec,java.naming,java.security.jgss,jdk.unsupported,java.sql,java.management,java.desktop \
  --strip-debug --no-man-pages --no-header-files --compress zip-6 --output "$STAGING/runtime"
docker pull debian:bookworm-slim@sha256:8fc23199a66929a35c183c2592c022cd5a99f07fd512fc0e1b9cee4b7329fe2c
python3 -B android_core.py "$STAGING/runtime" "$STAGING/client"
```

The Debian container is used only by the JVM test. Its mounts contain the reduced runtime, dedicated test JARs, the ephemeral edge certificate and the temporary client's scoped test credential. The read-only container has a writable tmpfs for media staging. Never deploy that test client or distribute its test dependencies with the APK.

### Lab observations

A controlled workload of 30 consecutive authenticated resolutions and SHA-256-verified MP4 transfers after an API restart took 232,910 ms including deliberate eight-second spacing. Nearest-rank combined p50 was 362.42 ms, p95 was 801.61 ms and the maximum was 904.98 ms. The Node client includes request handling, local TLS, the 13,921-byte transfer and checksum computation in each sample. The run also exercised a 17,309-byte silent MP3 conversion, missing and invalid keys, strict schema, tunnel expiration, redirect shape, proxying and rate limiting before restart. The edge produced 81 redacted events. The run covered less than four minutes of recovery traffic.

A first retest exposed a health probe following a Docker-injected proxy. Explicitly clearing proxy settings and setting wget to ignore proxies fixed the failure. The cloud daemon reported cgroup driver `none` and lacked per-container memory, PID and CPU quota enforcement. Its reported container statistics included shared workspace totals. Treat the resource limits as configured values. This environment correctly fails the online resource preflight. It cannot validate production resource isolation or throughput.

## Approving an online instance

1. Obtain rights for each service, operation and media asset. Disable all others. Do not configure platform cookies, account workarounds or gateway exceptions. The upstream extractor list and DNS support are separate from authorization.
2. Allocate a **dedicated** external Docker network with a host or infrastructure egress policy. The network name alone enforces no filtering. Permit only approved public media origins and necessary CDN destinations over TLS, plus controlled DNS. Block all other routes including Docker management, metadata, host services, other workloads, private, reserved, loopback, link-local, carrier-grade NAT, IPv6 ULA, multicast and mapped equivalents. Apply checks to actual connection targets after every DNS resolution and redirect. Block cleartext origin traffic. Test both address families and rebinding resistance before enabling ingress. Isolate the API namespace and preserve Cobalt's required internal loopback processing. A general Internet bridge or an HTTP proxy environment variable alone is inadequate.
3. Restrict ingress to approved clients. The overlay adds an independent ingress network for the proxy and binds only host loopback. Block traffic initiated by the edge except for private API and required DNS. Terminate TLS at the supplied edge through a trusted TCP router. A TLS-terminating outer proxy needs full certificate verification, the same no-log rules for credentials and URL queries, no caching or response buffering, and must preserve the external origin. Avoid forwarding arbitrary client IP headers. A single upstream router can aggregate clients into one edge rate bucket.
4. Provision a publicly trusted certificate for a DNS hostname. The production Android client rejects private addresses, literal IP addresses, userinfo, non-HTTPS, subpaths and cobalt.tools origins. The configured URL must match the client origin, external port and root path with a trailing slash. Do not use the isolated test as an Android endpoint.
5. Keep the three mounted secret files outside Git and backups. Use an owner-only directory on a local filesystem. Local Compose mounts retain host file modes. Prefer ACLs readable only by the mapped container UID where available. The example uses read-only file modes inside a directory inaccessible to every other user. Do not expose these files through hard links or broad parent mounts.

```sh
umask 077
export AURORA_SECRET_DIR="$HOME/.aurora-cobalt-private"
export AURORA_PUBLIC_URL="https://media.example.invalid/"
export AURORA_FILTERED_NETWORK="approved-cobalt-egress"
export AURORA_HTTPS_PORT=9443
# Example selection. Replace it with the explicitly authorized service IDs.
AURORA_DISABLED_SERVICES="$(python3 -B keys.py "$AURORA_SECRET_DIR" streamable)" || exit 1
export AURORA_DISABLED_SERVICES
install -m 0444 /secure/tls/fullchain.pem "$AURORA_SECRET_DIR/fullchain.pem"
install -m 0444 /secure/tls/privkey.pem "$AURORA_SECRET_DIR/privkey.pem"
chmod 0644 nginx.conf
python3 -B preflight.py || exit 1
docker compose -f compose.yaml -f compose.online.yaml config --quiet || exit 1
docker compose -f compose.yaml -f compose.online.yaml up --pull never -d --wait
```

The example domain is deliberately unusable. Replace it and the network and certificate paths before starting. The helper refuses to replace an existing key file and prints **only** a disabled service list. Store this list and the non-secret environment values in the operator's deployment configuration. On restart restore those values without regenerating keys. The `keys.json` format is a mapping from lower-case UUIDv4 keys to `limit` and `allowedServices` per client. Use distinct keys, deliver each through a protected credential channel and rotate on loss. Never put keys into shell arguments, source, app resources or logs. MeeSave accepts the UUID alone. It sends the key only on the extraction POST. Recreate the API after a file replacement, verify denial with a revoked client, verify one approved request, then admit traffic. Key rotation does not revoke an already issued signed tunnel immediately.

## Operations

| Concern | Behavior and action |
| --- | --- |
| Trust boundary | Only GET and POST on the root and GET on the signed tunnel are proxied. The app validates TLS, refuses foreign media origins and does not forward API credentials on the tunnel. The backend trusts the operator and can see the source URL and clear media. |
| Capacity | One API worker, 1.75 CPU, 768 MiB, 96 PIDs, 384 MiB Node heap. Edge 0.5 CPU, 128 MiB, 96 PIDs. Read-only filesystems, no added capabilities, no-new-privileges, bounded temporary RAM mounts, no disk media cache. |
| Abuse controls | 1 KiB JSON, 5 requests/s per edge peer with burst 10, six active connections per peer, 10 extraction requests/min per provisioned key and 30 tunnel requests/min per upstream limiter bucket, 90-second tunnel expiry and 3,600-second configured media duration cap. The duration check depends on available metadata. Apply bandwidth and total transfer budgets at the infrastructure layer too. |
| Timeouts | 10-second header and body idle timers, proxy connect 5 seconds, upstream send 15 seconds, upstream read 90 seconds and downstream send 60 seconds. These are inactivity limits. |
| Metrics | `docker compose logs --no-log-prefix edge` emits bounded JSON events with route category, status, seconds and response bytes. Aggregate counts, tail latency, 429, 5xx and bytes without request identifiers. Use `docker compose exec -T edge wget -Y off -qO- http://127.0.0.1:9091/status` for internal stub_status counters. Monitor health, `docker stats`, restart counts, CPU pressure, disk and TLS expiry independently. |
| Privacy | Proxy query strings and headers are excluded, API container log collection is disabled, nginx error output is suppressed and media responses stream without disk buffering. Keep diagnostic dumps and host-level proxy logs disabled or strictly redacted. Signed URLs are short-lived credentials. |
| Recovery | Compose restarts on process exit. A health check failure alone needs an operator or supervisor. GET confirms version and active services. An anonymous POST must fail. Neither proves an authorized download. Monitor a controlled, owned canary asset separately. |
| Scaling | The reference has one replica and in-memory tunnel state. Additional instances require reviewing upstream Redis support, key consistency, rate limits, isolation, routing, retention and signed tunnel availability. Scale only after validating cross-instance transfers. |

For a planned stop, remove ingress first, drain active streams, stop the edge, then stop the API. nginx receives SIGQUIT with up to 30 seconds of worker drain and containers have 35 seconds of stop grace. Upstream API in-flight behavior beyond the grace interval is unverified. Active transfers may need fresh extraction. A new container loses in-memory tunnel state. This deployment provides no durable media archive.

## Upgrades and rollback

Keep an immutable copy of the last tested configuration, registry and image digests. Review the new API schema, enabled services, authentication, metadata, license, lockfiles and image provenance. Update `registry.py` only after inspecting source deltas, regenerate both files, rerun tests and validate the app against a staged instance. Refresh the SBOM, scan dependencies, compare throughput and recovery, then drain traffic before switching. No automatic image updater is included.

To roll back, withdraw ingress, stop the changed stack, restore the previous configuration and pinned digests, restore the approved service policy, reapply current uncompromised keys and start with the same Compose project name. Check health, denied unauthorized access and an authorized synthetic transfer before restoring ingress. Never restore a revoked key. Rotate compromised credentials, destroy old test material and issue new tunnel plans.
