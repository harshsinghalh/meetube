# External text-share smoke test

This directory is a test fixture, separate from all Gradle source sets. The one-use caller app has no permissions and never invokes a Save action. It sends only the literal synthetic HTTPS URL in Send.java. Its temporary test signing key is discarded by the build script. Keep the signed Lighting app unchanged.

With the Android SDK, JDK 21 and OpenSSL available, run from the repository root on an isolated lab host.

```sh
bash cinema/aurora/tests/share-driver/build.sh "$PWD/driver-test.apk"
adb install -r driver-test.apk
adb shell am start -n org.aurora.testshare/.Send
```

Use an offline device with Lighting installed in its standard profile. Verify that MeeSave shows the synthetic YouTube link, no automatic submission occurs and the other controls remain available. Separately verify the Android chooser and restricted or locked profiles on real devices. A component-targeted send tests the exported text receiver and app handoff. It does not test chooser ranking.

For a debug Lighting build, append `debug` as the second argument to the driver build command. This selects the debug package at compile time. No caller can set an arbitrary target at runtime. Use a separate clean environment for each target. An Android debug-signed APK is for QA only.

### Replaying the offline debug checks

Build the debug driver and the debug Lighting app. Use two fresh offline Linux guests, TinyDroid 0.11.1, a 360 × 720 display and density 160. Stage the debuggable app at /test.apk and debug-targeting driver at /driver.apk. Run the generator on the host and copy its single line of output to /script in the guest. Use a separate output directory for each run.

```sh
python3 -B cinema/aurora/tests/share-driver/navigation.py navigation
python3 -B cinema/aurora/tests/share-driver/navigation.py stress
```

Inside each isolated disposable guest, with writable scratch space at the root, use the appropriate script.

```sh
./tinydroid --no-game --gl cpu --fps 120 --budget 450 --size 360x720 --dpi 160 \
  --app /test.apk --app /driver.apk --script "$(cat /script)"
```

The navigation sequence captures the incoming synthetic link, empty queue, empty library, disconnected Cobalt view and the state after two more trips through the tabs. The stress sequence schedules 40 Queue → Library → Save cycles, captures the final view and requests landscape and portrait. The script never requests a download. Check each image, the foreground activity and the timing log. If a guest is too slow for the initial waits, the tap coordinates can miss their controls. Classify that attempt separately and adjust startup waits for that runner. Scripted input counts do not prove every transition was presented.
