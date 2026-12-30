## Lighting 1.0.25 for Android 10 and later

[Download for most ARM64 phones](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.25-1/MeeTube-Lighting-1.0.25.apk) · [32-bit ARM](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.25-1/MeeTube-Lighting-1.0.25-armeabi-v7a.apk) · [x86-64](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.25-1/MeeTube-Lighting-1.0.25-x86_64.apk) · [SHA-256](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.25-1/SHA256SUMS)

### MeeTune performance preview

- Home displays the first usable feed while optional suggestions load. Explore cover requests no longer compete with searches for a worker. Fast switches discard outdated search results and restore the selected filter.
- Large libraries use an index for saved items and pins. Downloads update affected cards in place. Cover glows reuse masks and the mini-player pauses background work when hidden.
- Joi keeps the current settings controls alive while choices change. The editor reuses tool panels, coalesces slider previews and stops hidden artwork playback.
- Lyrics reuse highlight buffers and seek directly to the current line. Video ambience runs off the main thread with only one sample in flight.

Install over the previous signed Lighting preview to retain your settings. Choose ARM64 for the OPPO A74 5G. This is a performance preview. Host tests and an offline launch check cannot confirm physical frame rates or streaming on your phone.

The Android host checks passed after reruns. The full Joi editor still missed frame deadlines in software tests. A side-by-side comparison measured 11.01 ms median per full page switch, up from 10.59 ms previously. This build is for evaluation.

[Verification, timing data and limitations](https://github.com/harshsinghalh/meetube/tree/lighting-1.0.25-1/cinema/docs/tune25)
