# External text-share smoke test

This directory is a test fixture, separate from all Gradle source sets. The one-use caller app has no permissions and never invokes a Save action. It sends only the literal synthetic HTTPS URL in Send.java. Its temporary test signing key is discarded by the build script. Keep the signed Lighting app unchanged.

With the Android SDK, JDK 21 and OpenSSL available, run from the repository root on an isolated lab host.

```sh
bash cinema/aurora/tests/share-driver/build.sh "$PWD/driver-test.apk"
adb install -r driver-test.apk
adb shell am start -n org.aurora.testshare/.Send
```

Use an offline device with Lighting installed in its standard profile. Verify that MeeSave shows the synthetic YouTube link, no automatic submission occurs and the other controls remain available. Separately verify the Android chooser and restricted or locked profiles on real devices. A component-targeted send tests the exported text receiver and app handoff. It does not test chooser ranking.
