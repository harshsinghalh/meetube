# Lighting 1.0.12 for Android 10 and up

[Android source and instructions](https://github.com/harshsinghalh/meetube/tree/lighting-1.0.12-1/cinema/docs/lighting-1.0.12) · [Build and license notices](https://github.com/harshsinghalh/meetube/tree/lighting-1.0.12-1/cinema/aether)

The unqualified APK is for arm64-v8a phones. Use the armeabi-v7a file for 32-bit ARM or x86_64 for compatible emulators. Each standalone APK contains the app. Two optional Automix models are available from MeeTune → Settings → AETHER.

The numbered files contain separate, signed builds with both models included. Concatenate in order, then verify the assembled file before installing. In a directory with all parts and checksums run

```sh
sha256sum -c SHA256SUMS
for name in MeeTube-Lighting-1.0.12 MeeTube-Lighting-1.0.12-x86_64; do
  cat "$name.apk.part1" "$name.apk.part2" "$name.apk.part3" > "$name-offline.apk"
done
sha256sum -c OFFLINE-SHA256SUMS
```

The offline ARM file works on both ARM architectures. All builds use package `io.github.harshsinghalh.meetube.lighting`, version code 10012, and signing certificate SHA-256 `32fdbc9099baba6726b2e3d133d611d3539445df5e9d6eb71f86b6384d425055`.
