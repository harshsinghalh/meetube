# Joi reference review

## Evidence

I inspected all seven supplied recordings and the four editor screenshots. The clearest reference was the 14.46-second editor recording ending in 7360668. I sampled it at one-second intervals. The screenshot with the small album preview has the five color roles. The recording has a version with four. I retained five roles so lyrics can be styled independently.

### Public sources

* [Socialayf’s Joi Tunes privacy notice](https://github.com/socialayf/joi-tunes-privacy-policy/blob/53e8d9c9e97f1e67159784f19230c95813fe1423/index.html) names the application and Socialayf A.S. The notice gives no editor controls, version or feature count.
* A [community request in BitChord](https://github.com/TeamBitChord/BitChord/issues/2613) names Joi Tunes and Mono as inspirations for editing fonts, album covers and artist pages. It does not say which app supports each feature. There is no evidence here to count artist-page editing as a Joi control.
* Requests to [Apple’s software search](https://itunes.apple.com/search?term=joi%20music&entity=software) and [YouTube Music](https://music.youtube.com/) returned access errors in this environment. I could not match an App Store version to the clips or verify an exhaustive tool list.

### What the recordings establish

This inventory covers **32 observed controls and behaviors**. It is a lower bound for this set of references. A visible control demonstrates its existence only. Any behavior inferred from its label still needs confirmation.

| # | Evidence in supplied reference | MeeTune 1.0.14 implementation or gap |
|---|---|---|
| 1 | Album overflow, about 1 s | Album actions and direct Joi editor shortcut |
| 2 | Customize command, about 1 s | Joi editor entry on albums, playlists and Settings |
| 3 | Cancel at upper left, 2 s | Discards the edit session |
| 4 | Disabled Done, 2 s | Save unavailable until there is an edit |
| 5 | Rounded album preview, 2 s | Uses the actual album header inside a scaled Android frame |
| 6 | Back and More inside preview | Preview representations only |
| 7 | Grouped navigation inside preview | Home, Library and Search sit together with selected state |
| 8 | Mini-player inside preview | Cover, song, artist, playback icons. Preview is isolated from playback |
| 9 | Artwork tool row, 2–4 s | Horizontally scrollable controls |
| 10 | Tall artwork | Tall 3:4 crop |
| 11 | Square artwork | Square crop |
| 12 | Original image | Original framing follows the album preference |
| 13 | Framed square | Framed card |
| 14 | Fit square | Fit without cropping |
| 15 | Fill square | Square fill |
| 16 | Filter | Original, Mono, Vivid, Amber, Silver |
| 17 | Adjust | Exposure and contrast |
| 18 | Motion | Automatic, Still, Drift, Pulse |
| 19 | Spatial | Flat or animated depth. The depth treatment is a motion approximation |
| 20 | Photo | Android document picker scoped to a collection |
| 21 | Selected category, 3–5 s | Scrollable selected tab with a visible highlight |
| 22 | Color roles, 5–12 s and Colors screenshot | Primary, Secondary, Tertiary, Lyrics and Background |
| 23 | Automatic indicators | Automatic or Custom on each color role. Tap Automatic to release a manual color |
| 24 | Hue slider, 6–12 s | Continuous hue with live updates |
| 25 | Saturation and brightness field | Two-axis control with live updates |
| 26 | Album track list in preview, 7–13 s | Scrollable list of up to 40 titles. Preview rows are simplified |
| 27 | Undo and redo, 8–13 s | 64-step edit history with one undo step per slider drag |
| 28 | Edited tracks carry over after Done, 13–14 s | Saved collection styles feed the album, list and player. Some player chrome still follows global settings |
| 29 | Text and logo switching, Title screenshot | Collection-specific text and document-picked logo |
| 30 | Blend, Title screenshot | Title or logo opacity |
| 31 | Independent font roles, Fonts screenshot | Four roles using Android font families |
| 32 | Size, spacing and effects, Font screenshot | Title size offset, letter spacing, line height, shadow, glow and strength |

## Additional observations

* The recordings ending in 49104 and 49114 show dark and blue album presentations with a rectangular detail over the high-contrast area. The track strip and the mini-player occupy separate layers.
* The clips ending in 25034, 25038 and 25042 show full-page lyrics, yellow artwork and red artwork respectively. The crop, contrast and foreground detail vary. The clips do not establish which segmentation model or source the original app uses.
* The 36.42-second recording beginning with Record_2026 is a MeeTune comparison. Its controls should be checked against the shipped player separately from the iOS references.

## Android-specific additions

Hold the editor heading to preview the saved style. Release it to return to the draft. **More → Automatic palette and motion** chooses artwork-derived colors for automatic roles and resets motion while preserving custom colors, framing, filters, exposure and contrast. **Choose a look** deliberately replaces selected colors and typography. It can be undone. The seven choices are Automatic, Cinematic, AMOLED, Porcelain, Midnight, Monochrome and Sunset.

**Copy style** and **Paste style** transfer a filtered, versioned text representation using the clipboard. Only numeric design properties are copied. Images, logos, titles and media identifiers stay private. **Save preset** explicitly replaces one reusable preset independently of Done. A library of named presets, file-based backups, automatic draft recovery, custom font imports, arbitrary logo dragging and gesture-based image cropping remain open work.
