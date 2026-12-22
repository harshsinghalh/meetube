# Maintaining MeeTube Cinema

## What belongs to the fork

Keep new player code, settings, assets and tests under [cinema](./). The [Gradle script](cinema.gradle) adds these directories to MeeTube’s mobile build. A separate app ID lets the original app and Cinema coexist. Signing into one app won’t sign you into the other.

| Integration point | Job |
| --- | --- |
| Mobile build and manifests | Register the Cinema flavour settings, app label and offline test activity. |
| MobilePlaybackActivity and PlayerTimeBar | Attach the lights behind the picture and style existing controls. Remove effects on pause. |
| Haptics and SettingsPages | Route taps to the motion presets and expose Cinema preferences. |
| AppUpdates | Verify the downloaded file before asking Android to install it. |

Cinema saves its choices in `meetube_cinema`. **Use original player** suspends the effects and keeps those choices. The original stream, decoder and account services remain in MeeTube. A change to their interfaces can still require a manual integration fix.

## Bring in upstream changes

Use a clean, full clone of this fork. Keep `origin` pointed at `harshsinghalh/meetube`. Start from the latest stable code and run the sync script from the project root.

```bash
git switch main
git pull --ff-only origin main
cinema/tools/sync.sh
git submodule update --init --recursive
cinema/tools/verify.sh
```

If upstream has advanced, the script creates a local `sync/meetube-…` branch, merges the specific upstream commit and keeps the fork’s README. It checks the player hooks and update channel. A conflict or upstream edits to Cinema or the workflows stop the merge for review. Use `git merge --abort` to abandon a pending merge. Review the diff, especially manifests, Gradle files and submodules, before running unfamiliar upstream code.

For a local sync, run the [device checks](TESTING.md) and push the sync branch for review. Merge the pull request with a merge commit so Git can track the upstream history. Replacing the fork’s main branch with upstream would discard the integration.

The Cinema workflow runs this check on Mondays at 05:35 UTC and on manual dispatch from main. Enable Actions for the fork and allow GitHub Actions to create pull requests in **Settings → Actions → General**. Only the proposal job has permission to push the tested merge. It checks both revisions and the resulting tree again. A sync never publishes an APK.

## Release a new version

1. Retain the original Cinema signing key and password in private backups. Verify the certificate against [signer.sha256](signer.sha256). For automated signing, store the Base64 encoded keystore as the GitHub Actions secret `CINEMA_KEY` and its password as `CINEMA_PASSWORD`. The alias is `cinema`. Keep credentials outside the checkout and out of build logs.
2. Update [release.properties](release.properties). For version 1.2.3 use code 10203. Each code must be greater than every previous code. Start [CHANGES.md](CHANGES.md) with a matching version heading. The first bullet appears on the README.
3. Run `python3 cinema/tools/release.py --refresh`. Update any screenshots and instructions affected by the change. Commit the release files together and run the [test plan](TESTING.md). The check fails on a stale README.
4. After the changes land on main, tag that commit with the exact name printed by `python3 cinema/tools/release.py`. Push only that tag to origin. Reserve `cinema-v*` for Cinema releases. The original project uses `v*`.
5. The workflow verifies the tag, tests the app, builds and signs the ARM APK, then checks its identity and certificate. It uploads the APK, `SHA256SUMS` and `cinema.json` to a draft before making it the latest release. Check the [live manifest](https://github.com/harshsinghalh/meetube/releases/latest/download/cinema.json) against the published APK.

For local signing, use the same key and Android Build Tools. Set `CINEMA_STORE` and `CINEMA_PASSWORD_FILE` to the private paths. The Gradle checkout should have no signing properties of its own.

```bash
./gradlew :mobile:assembleStmobileRelease
tag=$(python3 cinema/tools/release.py)
mkdir -p cinema/build/dist
apk="cinema/build/dist/MeeTube-Cinema-${tag#cinema-v}.apk"
apksigner sign --ks "$CINEMA_STORE" --ks-pass "file:$CINEMA_PASSWORD_FILE" \
  --ks-key-alias cinema --out "$apk" mobile/build/outputs/renamed_apks/stmobileRelease/*_universal.apk
python3 cinema/tools/release.py --apk "$apk" --tag "$tag"
(cd cinema/build/dist && sha256sum -c SHA256SUMS)
```

## How installation stays separate

Cinema reads one update feed from this fork’s latest stable release. A prerelease stays out of that feed. If the feed is unavailable, the user can keep watching on the installed version. The first stable release establishes the feed.

The app checks the APK’s package, newer version code, match with the manifest and signing certificate against the installed Cinema app. Android makes the final installation check. Debug builds have the updater switched off. A public checksum lets someone verify a manual download independently.

If a signed release has a regression, withdraw it from the latest channel. Revert the faulty change on a new branch, give the fix a higher version code and rerun the tests. Check data migrations before publishing. Android normally refuses downgrades. Uninstalling can erase app data and losing the signing key can prevent future in-place updates.
