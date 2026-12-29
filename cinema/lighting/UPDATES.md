# Maintaining the Lighting update channel

Use the `meetune/hable-studio` source branch. Lighting has its own Android ID, version sequence and signing certificate. Original MeeTube, Cinema, AETHER and My OTT releases have different installation or runtime contracts. Their APKs are never upgrade candidates for this host.

## On a phone

In **Settings → Lighting updates**, check manually or enable **Check daily when I open Lighting**. This uses the network when returning to the main MeeTube or MeeTune screens. A failed check can retry after an hour. Automatic checks skip Kids, Incognito and locked profiles. **Include preview builds** starts enabled for Lighting. Switch it off for stable releases only. Changing channel clears any existing offer and cannot downgrade the installed app. Installing still requires an explicit download and confirmation in Android. The original-project version list is informational.

An in-place update keeps the Android application data directory. Back up important data before trying a preview. Keep the existing installation if Android says a package is incompatible. Check the CPU, Android version, version code and signer first. Uninstalling can erase settings and downloads.

## Review an original release

Start from a clean full clone with submodules. Use Git with `merge-tree --write-tree` support. Run from the repository root.

```sh
python3 cinema/tools/lighting_sync_test.py
python3 cinema/tools/lighting_distribution_test.py
python3 cinema/tools/lighting_sync.py
```

The last command resolves the original developer's latest stable GitHub release. Pass `--tag v3.9.5` to select a specific release. It checks both sides of the tag fetch, history against [the pinned release](upstream.json), bundled submodule references and the displayed MeeTube version. A re-tag, downgrade, disconnected history or failed network check stops the run. The merge inspection leaves the current branch, worktree and index alone.

* **current** means the checkout contains that commit.
* **ready** allows `--stage` to create a new local review branch. It refuses a changed checkout or existing branch. Inspect the result before executing any code.
* **review** exits with status 2. Read the JSON lists for both projects' edits, protected UI, integration files, dependencies and direct conflicts. Do not execute the merged tree until the changes and any new build logic are trusted.

For manual resolution, use a separate worktree at the exact `base` in the report. Set `BASE` and `TIP` to the full audited hashes. Review the original diff, including scripts, manifests, submodule URLs, gitlinks and dependencies, first.

```sh
git diff --stat "$(git merge-base "$BASE" "$TIP")" "$TIP"
git worktree add -b "review/lighting-${TIP:0:12}" ../lighting-review "$BASE"
cd ../lighting-review
git merge --no-ff --no-commit "$TIP"
```

Resolve conflicts on this review branch. Preserve the two parents so the next check compares only new work. Review every protected overlap even if Git made a clean merge. Update approved submodules at their pinned revisions and update `cinema/lighting/upstream.json`, `LightingRelease.UPSTREAM`, the build description in `UpdateActivity`, and Lighting's own version and code in `cinema/cinema.gradle`. Keep the package ID and signing identity. A new binary requires a higher code even when only a bug fix changes. For version 1.0.N use 10000 + N. Commit the reviewed integration and run the preflight again. Check for pending upstream changes before promoting.

## Build and verify

Run the checks below, the changed Android tests and the fork's playback, profile, UI and update tests. Use the [integrated build instructions](../aether/README.md), including preparation of the original projects, [TinyASR](../tinyasr/) and [Joyride](../joyride/). Review the merged manifest, verify the packaged components, and sign aligned single-ABI APKs using the existing protected signing process. Keep signing material out of source, logs and untrusted builds.

```sh
python3 cinema/tools/check.py
python3 cinema/tools/sync_test.py
python3 cinema/tools/release_test.py
python3 cinema/tools/joyride-check/verify.py --source
python3 cinema/ott/verify.py
python3 cinema/aether/verify.py
./gradlew :mobile:testStmobileDebugUnitTest --tests '*.Lighting*Test' --tests '*.MyOttTest' --tests '*.ProfilesTest'
```

Verify Gradle’s resource shortening with the linked universal resource archive and the unsigned universal APK. The checker reproduces path shortening on a temporary copy of the linked resources, reverses the map for semantic comparison, then matches these resources against the actual packaged APK. Running the optimizer on an already optimized APK can rename paths twice.

```sh
python3 cinema/tools/lighting_resources.py "$ANDROID_HOME/build-tools/36.0.0/aapt2" \
    mobile/build/intermediates/linked_resources_binary_format/stmobileRelease/processStmobileReleaseResources/*Universal*.ap_ \
    mobile/build/outputs/apk/stmobile/release/mobile-stmobile-universal-release-unsigned.apk
```

Prepare a new distribution outside the checkout. Substitute the new version and paths. This validates the actual APKs with the SDK, compares code and resources across architectures, checks required native and signaling files, generates SHA256SUMS and tests reassembly. No partial set is promoted on failure.

```sh
VERSION=1.0.23
python3 cinema/tools/lighting_distribution.py --build-tools "$ANDROID_HOME/build-tools/36.0.0" \
    --parts "$VERSION" ../signed ../channel
```

## Publish and recover

1. Push only a reviewed, tested source commit. Keep the stable branch and all existing tags intact. Use a separate binary history for the output directory. Publish those files at the root of a new tag `lighting-apk-1.0.N-1`. Keep individual Git blobs below 100 MiB. When an APK reaches that size, publish its three parts and checksum in the binary tag, and attach the complete signed file to the GitHub release. The pre-release checker requires the parts and the live check also verifies the release asset.
2. Verify the files through the public URLs before announcing a release. Run `python3 cinema/tools/lighting_channel.py ../channel "$VERSION"` for the direct-file layout. The tag must also contain the exact checksum manifest. The old updater can use three numbered parts when a release asset is unavailable.
3. Create the source tag `lighting-1.0.N-1` on the tested commit. Publish a GitHub **prerelease** first. Verify with `python3 cinema/tools/lighting_channel.py ../channel "$VERSION" --live preview`. The last number is the distribution revision. Use `--revision` for values other than 1.
4. Test an in-place upgrade on a supported phone with saved data, permissions, active profiles, media queues and custom settings. Verify playback after restart. Validate frame pacing on real devices before any refresh-rate claim. Promote to stable only after review.
5. If a defect appears, withdraw the release from discovery and ship a corrected build with a higher version code. Existing clients reject older binaries. Preserve the original tags for auditing.

No step automatically merges, publishes or runs unreviewed upstream code on a phone. This process requires a maintainer to approve each integration. GitHub availability and account rate limits can affect checks.
