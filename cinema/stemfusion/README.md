# StemFusion studio

Use music you own or have permission to process. The Android studio opens a prepared `.stemfusion` file and mixes its four stereo tracks in real time. Prepare the tracks on a computer, either from four aligned WAV files or by running [Meta Stem Fission](https://github.com/facebookresearch/stem-fission/tree/5f4ab8b5a12427bba01634497e80f1692f2d6693) on a mix. The separate live stereo controls in the regular players use lightweight signal processing. They cannot isolate four independent instruments from arbitrary streaming audio.

## Pack existing stems

From this directory, use Python 3.11 or later. These shell commands create an isolated environment.

```sh
python3 -m venv .venv
. .venv/bin/activate
python -m pip install 'numpy>=2,<3'
python prepare.py pack /path/to/tracks ./session.stemfusion
```

The input directory must contain `vocals.wav`, `drums.wav`, `bass.wav` and `other.wav` of the same length and sample rate. Align their first sample at the same time. WAV support covers mono or stereo 16/24/32-bit integer PCM and 32-bit float. Mono is duplicated into stereo. All stems receive the same attenuation if any peak would clip during conversion. Summing loud stems can still reach the mixer's output limiter.

Use an existing output directory on a local filesystem that supports hard links. The exporter publishes only complete files and refuses to overwrite an existing destination. Copy the resulting bundle to your device after preparation.

## Separate a mix with Stem Fission

The optional separator uses the Python implementation at commit `5f4ab8b5a12427bba01634497e80f1692f2d6693`. Git and a matching PyTorch and torchaudio pair are required. For example, on Linux with Python 3.12 and CPU wheels, run the following in the activated environment. For CUDA, choose a matching pair from [PyTorch](https://pytorch.org/get-started/locally/) instead.

```sh
python -m pip install --index-url https://download.pytorch.org/whl/cpu torch==2.11.0 torchaudio==2.11.0
python -m pip install -r requirements.txt
```

Obtain the checkpoints first from [Meta's model repository](https://huggingface.co/facebook/stem-fission). If you use the Hugging Face CLI, the Small model can be downloaded with the following command.

```sh
hf download facebook/stem-fission --include 'stem-fission-v1-Small-*.pt' --local-dir ./weights
```

Keep the original file names. The helper requires every checkpoint locally and checks the eight-digit SHA-256 prefix in the pinned model registry before inference. This short integrity check does not establish authenticity. Use a trusted source and verify full digests when available. Do not share tokens or copy weights into the Android app. Keep the directory unchanged while processing.

```sh
python prepare.py separate /path/to/mix.wav ./separated.stemfusion \
  --weights-dir ./weights --model v1-Small --quality medium --device cpu
```

- `v1-Small` needs the encoder and joint separator, about 1.8 GB of weights. `v1-Large` needs the encoder and the three individual separator checkpoints, about 4.1 GB. Use the matching model name in both commands.
- Quality choices are `medium`, `high` and `highest`. Defaults come from upstream. Inference can take longer than playback, especially on CPU. Allow memory for model tensors, resampling and four complete stereo outputs.
- Use at least 100 ms of audio and a conventional sample rate such as 44.1 or 48 kHz. The exporter rejects pathological resampling ratios. No media upload is required.
- The MIT notices for [Stem Fission](LICENSE_Stem_Fission) and [PupuM2D](LICENSE_PupuM2D) accompany this integration. Model checkpoints are separate downloads.

## Listen on Android

1. In a player with the StemFusion shortcut enabled, open **StemFusion → Open a stem mix**.
2. Select the prepared file using Android's file picker. Wait for validation, then press **Play**.
3. Adjust Vocals, Drums, Bass and Other instruments, or drag the playback position. The session is foreground only. Losing audio focus, unplugging headphones or leaving the studio pauses playback.
4. **Close** discards the session. Your source file stays unchanged. Reopen it to start a new session.

The v1 format is a canonical uncompressed ZIP with a compact ASCII JSON manifest followed by four little-endian signed 16-bit stereo PCM members. Do not repackage it. Rates range from 8 to 192 kHz, subject to device output support. The limit is 20 minutes or just under 2 GiB, whichever comes first. Allow 16 bytes per frame, about 42 MB per minute at 44.1 kHz, plus an additional temporary copy on the phone and 64 MiB of free space. The app validates sizes, order, CRCs and directory data. It streams PCM to an unlinked private file and mixes short blocks without loading the full song into memory.

## Verify your setup

```sh
python -m unittest -v test_prepare
STEMFUSION_TEST_MODEL=1 python -m unittest -v test_prepare
```

The first command covers packing and error handling with NumPy alone. The second requires the model dependencies and runs the pinned model pipeline using tiny synthetic checkpoints and generated noise. It tests integration and alignment only. Assess separation quality separately using official checkpoints and licensed material. Android-side format and mixer checks are in `mobile/src/test/java/com/newtube/mobile/stems/StemBundleTest.java`.
