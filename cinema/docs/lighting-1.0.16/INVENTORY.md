# MeeVision integration map

Base Lighting 1.0.15 at 198af8801b69f8a10411b1a41630339294d79a57. The previous Android 10 probe reached Settings but failed the switch-label assertion. Its timing limitations are in the [previous report](../lighting-1.0.15/README.md). There is no KVM or attached phone in this workspace.

## Code provenance

Reviewed public project metadata, readmes, repository trees and license files. No code, assets or native runtime are taken from the editor candidates. The new transforms are independent. These repository licenses do not establish permission to redistribute every vendored file or third-party codec.

| Repository | Revision | License at root | Finding |
|---|---|---|---|
| yashoncode/meetube | e209d8bcf46d830ca2e6121e366a6d9b9aeb2f5f | GPL-3.0 | Android player origin, inspect local fork before applying changes |
| tmenov/Concat-videoeditor | f1fd4bc3390b01f953cba99f1d7e04d0bd9ceae1 | AGPL-3.0 | Cross-platform Rust CapCut alternative with Android crate |
| bearcraft-studios/capcraft-android | 31b4109dbee216612c5416eb400532e4d01a8a16 | AGPL-3.0 | Android Kotlin and Rust editor sharing Concat crate names |
| bearcraft-studios/filmcraft-android | c41b58467edd28d098336286528159b24c5203b5 | Apache-2.0 | Rust editor with crates/color/src/grade.rs and lut.rs |
| TheARCreactorGUY/Euthopiar | 21057f853bbbb8066ae6097751d5c221523ddc63 | existing embedded dependency | Pinned public guest, adapted by cinema/ott/prepare.py |

The React package voice-ring 0.2.0 from Jakub Antalik (MIT) supplies a design reference. Use native Canvas in Android to avoid shipping a web runtime. AndroidX Media3 effect, transformer and muxer 1.11.1 (Apache-2.0) match the host Media3 playback graph. Use the existing Java 17 host and Kotlin guest on AGP 9.2.1, JDK 21, SDK 37 and Android 10+ for integrated Lighting. Avoid a new JNI runtime. The activity overlay, diagnostic UI and shared player adapter belong in mobile/src/stmobile/java/com/newtube/mobile/ui. The guest connects through HostHooks in the My OTT process. No media frame crosses a process or goes online for analysis.

## Playback paths inspected before implementation

| Path | Entry | Adapter plan or constraint |
|---|---|---|
| MeeTube, Shorts, local files, downloads, music video, fullscreen and PiP | MobilePlaybackActivity and Media3PlayerInitializer | Main player session, preserve existing track and surface ownership |
| Inline home and Shorts preloads | HomePreviewPlayer, ShortsPeekPlayer | Raw Surface needs an explicit output resolution. Avoid attaching blindly |
| MeeTune artwork and mini strip | JoiArtwork, JoiStripLoop, MeeTunePlayerSkin | Secondary muted decoration and sampling, avoid double-grading or changing original artwork |
| My OTT full player and local intents | PlayerViewModel, PlayerScreen, PlayerControls | Guest hooks before prepare and in existing control row |
| My OTT trailers and hero | TrailerPlayerSurface, AmbientBackdropPlayer | Separate builders, inspect surface availability |
| My OTT YouTube iframe | Android YouTube Player | Remote web renderer outside Media3 |
| AETHER | MusicVideo, ArtistHero, Onboarding, Panther, PlaybackService | Prebuilt AARs, no host ExoPlayer handle. Keep original rendering |
| Audio only | Media3 tail, MeeTuneBeats, VoiceOver, CarMediaService, AETHER helpers | No video effect |
| Cast, DRM, tunneled playback, HDR | remote, protected or incompatible renderer | Preserve original signal. No capture, remux or DRM workarounds |

Media3 ExoPlayer.setVideoEffects requires a matching effect library and initialization before prepare. It excludes protected content and custom renderers. Preserve opt-out and avoid changing ABR or timestamps. Native export goes through the document picker and private staging files. Guard each adapter against upstream drift.
