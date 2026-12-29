# Offline speech for Lighting

The Android app uses [TinyASR at 8bdecc4d](https://github.com/dkaraush/tinyasr/tree/8bdecc4d2bdd3eb53f3c7961372f8b102ea86dd0). The Rust library and C headers in [upstream](upstream) are the inputs to the build. [Checksums](UPSTREAM.sha256) cover the pinned upstream files. Cargo also creates a dependency-free lockfile. The C adapter in [bridge.c](bridge.c) belongs to this integration.

## Build

On Linux x86_64, use JDK 21, Android NDK 28.2.13676358 and Rust 1.101.0 with the aarch64-linux-android, armv7-linux-androideabi and x86_64-linux-android standard libraries. Prepare the existing Lighting build dependencies, including the embedded modules and the public update verification keys. Run the native build **after** any Gradle clean, from the repository root.

```sh
bash cinema/tinyasr/build.sh
./gradlew -Plighting -PembeddedOtt -PembeddedAether -PemulatorAbi \
  :joyride:testReleaseUnitTest :mobile:packageStmobileRelease
```

The build script checks the upstream file digests, compiler versions, JNI export and ELF alignment. The Lighting release requires all three libraries under `mobile/build/generated/habbleJni`. Only ARM Android 13+ has experimental Joyride support. Local speech runs independently and checks for a compatible native runtime. Android speech remains the initial selection. A missing offline engine or language pack never opts a user into a network recognizer.

## Models and data

[SpeechPacks](../../mobile/src/stmobile/java/com/newtube/mobile/ui/hable/SpeechPacks.java) pins the exact HTTPS origin, revision, compressed and expanded lengths and SHA-256 values. Downloads are explicit. English needs the [English model](https://github.com/dkaraush/tinyasr/blob/8bdecc4d2bdd3eb53f3c7961372f8b102ea86dd0/models/en-ru-uk.tzf.gz), Hindi needs the [Hindi model](https://github.com/dkaraush/tinyasr/blob/8bdecc4d2bdd3eb53f3c7961372f8b102ea86dd0/models/hi-mr-ur.tzf.gz), and each uses [Silero VAD](https://github.com/dkaraush/tinyasr/blob/8bdecc4d2bdd3eb53f3c7961372f8b102ea86dd0/models/silero_vad.onnx.gz). Both language slots are required for the mixed mode. The optional language identifier is excluded.

The app stages files in its no-backup area. It checks both streams, loads the expanded model, checks its advertised languages and runs a silence test before replacing the active slot pointer. Storage is shared between the players. Reinstalling a language can retain an additional verified copy until removal. A new turn checks the expanded digests first. Decoders are released after the turn.

Hable keeps a bounded ten-second PCM buffer in memory. Android microphone permission, unlock state, the microphone lease and remote sharing state are checked before recording. Wait for **Listening** after the enrolled wake phrase. Speech during the handoff may be lost. Mixed mode requests English and Hindi separately on one recording. Limits on backlog, capture duration and second-pass time can result in a request to repeat. The pause score is never a transcription confidence score. Check the editable draft before pressing Send. Voice and background wake remain separate opt-ins.

## Host checks

```sh
export CARGO_TARGET_DIR="$PWD/mobile/build/habble-rust"
bash cinema/tinyasr/build.sh --host
src=mobile/src/stmobile/java/com/newtube/mobile/ui/hable
out=mobile/build/habble-check
mkdir -p "$out"
javac -d "$out" "$src"/{TinyAsrNative,SpeechPacks}.java \
  cinema/tinyasr/check/{NativeSafety,NativeStream,PackRoundTrip,PackRecovery}.java
java -Djava.library.path="$CARGO_TARGET_DIR/host" -cp "$out" \
  com.newtube.mobile.ui.hable.PackRoundTrip
```

PackRoundTrip makes network requests for both languages in a disposable directory. It interrupts each download, retries, verifies and loads it and then removes the test files. Run `com.newtube.mobile.ui.hable.PackRecovery` in the same environment with the path to the expanded models directory. It uses disposable copies and needs no network. NativeSafety and NativeStream expect separately prepared expanded models. NativeStream accepts the model directory, synthetic PCM directory, thread count, beam width, low-CPU flag and optional local title. Speech fixture files remain private. Follow the [evaluation notes](../docs/hable/tinyasr/README.md) for scope and limitations.

## License and attribution

TinyASR, including its models, is licensed under [GPL version 3 or later](upstream/LICENSE) with the [additional permission for app stores](upstream/LICENSE-EXCEPTION.md). Distribute the corresponding source and license with this version. See the [upstream license and attribution](https://github.com/dkaraush/tinyasr/blob/8bdecc4d2bdd3eb53f3c7961372f8b102ea86dd0/README.md#license), [ESPnet YODAS v3](https://huggingface.co/datasets/espnet/yodas3) under [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/) and [Silero VAD](https://github.com/snakers4/silero-vad) under the [MIT license](https://github.com/snakers4/silero-vad/blob/master/LICENSE). Test-only synthetic voices, their models, and recordings are excluded from the app.
