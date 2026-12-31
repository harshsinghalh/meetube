# Privacy Policy for MeeTube

**Last updated:** December 31, 2026

This Privacy Policy applies to **MeeTube**, an open-source YouTube client for
Android phones (package ID `io.yash.meetube`) and the Lighting build (`io.github.harshsinghalh.meetube.lighting`). MeeTube is an
independent, unofficial fork of NewTube and SmartTube. It is not affiliated with Google,
YouTube, or SmartTube's developer.

## 1. Summary

MeeTube has **no backend of its own**, except a small relay used only while you
are in a Party (section 5), and its developer collects **no personal data**. The app talks to YouTube/Google, a small set of community services
you can disable, and (for update checks) GitHub. The Lighting build also includes optional Hable speech services described below. There are no analytics, no
trackers, no advertising, and no crash reporting.

## 2. Data the developer collects

**None.** Apart from the Party relay (section 5), which keeps nothing about you,
MeeTube has no developer-controlled server, no account system of its own, and no telemetry or analytics frameworks (no Firebase, no Crashlytics, no
Sentry, no ad SDKs). The developer does not receive, store, or have access to
any information about you or your usage.

### MeeSave and animated covers in Lighting

MeeSave starts without a Cobalt server. Pasting or sharing a link opens the form.
If you choose an instance, its operator can see your IP address. A status check
requests server information without sending your media link. Saving via Cobalt
sends the normalized link, format choices and configured authentication to that
instance. Use an operator you trust. Its own retention and privacy policy applies.
The app protects stored credentials with Android Keystore. Retryable jobs keep
their source link in private app storage. Completed downloads are saved to shared
storage, where other apps with access may see them. Disconnecting the server
does not remove saved files.

For custom motion artwork the system picker gives the app access to a file you
select. The document provider may fetch it from a cloud account. The player
keeps a private cached copy on this device. Clear artwork cache removes these
copies and track assignments, leaving your originals in place.

### Hable voice controls in Lighting

Voice and background listening start off. Using typed commands or the player
shortcut does not require access to your microphone. If you choose to train
“Hey Habble”, three examples are converted to voice features on the device.
Raw samples are discarded. Features remain in app-private, no-backup storage
until you use **Forget voice examples**, clear app data or uninstall.

**Listen outside MeeTube** runs a microphone foreground service while the
phone is unlocked. Use **Stop listening** in its notification to turn off wake
detection. With separate **Display over other apps** approval, a successful
match can show a short-lived Hable control over the launcher or another app.
This access is optional. Without it, tap the wake notification. Neither the
control nor the glow reads the contents of other windows. The detector can
mistake nearby speech for your wake phrase. It cannot verify your identity.

Automatic commands require Android's on-device recognizer. For manually
started commands, enabling **Allow system speech fallback** permits the
device's speech provider to process audio under its own policy, potentially
online. Spoken searches use the same services as typed searches.

The Universe orb renders locally. During a command, the animation uses the
sound levels reported by speech recognition. The expanded scene preview and
the resting orb do not request the microphone. If wake detection is enabled,
it continues to use the listening session described above.

The Android backup and device transfer rules exclude My OTT's embedded
browser profile and settings store because that store can contain service
keys and login credentials. Some preferences need to be set again on a new
device. Installing an update over the same signed package keeps local data.

### Optional Joyride sessions in Lighting

**Open Joyride** takes you to setup. It never sends a typed Hable command, voice
recording or transcript to Joyride. Sign-in opens your browser and uses a
one-time PKCE callback bound to this device at 127.0.0.1. The app stores the
session in a separate encrypted preferences file protected by Android Keystore.
Sign out from Joyride’s menu to clear the local session. Signing out does not
sign out your browser or disable Android accessibility access.

During a session, Joyride shares your screen and, for voice interaction, microphone
audio with OpenAI. It uses an accessibility service to read the focused window
and act on instructions, including taps, swipes and text editing. This can expose
private information visible on screen. Close sensitive apps and hide notification
previews before you share. Android’s access grant persists across sessions until
you revoke it under **Accessibility → Lighting · Joyride Controls**. A session
requires a separate **Start** and Android screen-sharing consent. Stop from
Joyride or its notification. Locking the phone ends the session. Muting the mic
alone leaves sharing and control active.

Local Hable wake recording pauses for Joyride. The local assistant and the
optional online session use separate command paths. The service decides
account, platform and regional eligibility. Review [OpenAI’s privacy
policy](https://openai.com/policies/privacy-policy/) before using this option.

## 3. YouTube / Google

- **Sign-in is optional.** You can use MeeTube fully signed out. If you choose to
  sign in, MeeTube uses Google's official OAuth 2.0 **device-code flow** — you
  authorize the app on Google's own page; your password is never seen by, or
  shared with, the developer.
- **Tokens stay on your device.** Authentication tokens are stored in the
  app's local storage on your device. They are never transmitted to, or stored
  by, the developer. Since 1.15.1, neither Android's own device backup and
  phone-to-phone transfer nor the app's own Backup & restore include them, so
  a new install restored or moved that way starts signed out. Backup files
  made by the app before 1.15.1 still contain them.
- **Direct connection.** Video streams, search, and account data are fetched
  directly from YouTube/Google servers to your device. Your use of YouTube's
  services through MeeTube is also subject to Google's and YouTube's own terms
  and privacy policies.

## 4. Community services (optional, per-feature)

When the corresponding feature is enabled, MeeTube sends **only the ID of the
video you are viewing** to these community-run services to retrieve crowd-sourced
data. These requests are read-only and contain no account tokens, names, emails,
or other personal identifiers:

- **SponsorBlock** (`sponsor.ajay.app`) — sponsor-segment timestamps.
- **DeArrow** (`sponsor.ajay.app`, `dearrow-thumb.ajay.app`) — de-clickbait
  titles and thumbnails.
- **Return YouTube Dislike** (`returnyoutubedislikeapi.com`) — estimated dislike
  counts. Off by default from version 1.10.3 (Settings → Player → Dislike counts).

Each of these can be turned off in Settings. They are operated by their
respective projects under their own privacy policies, not by MeeTube.

## 5. Party (optional)

Watching or listening with friends goes through a small relay run by the
developer on Cloudflare (`party.meetubeapp.workers.dev`). The app contacts it only
when you start or join a party. It passes on what the host plays: the ID, title and
artist of the video or song, the position, the speed, and whether it is playing.
It also passes on the name you type for the party, which can be any name you like.
Everyone in the party, and anyone who has its code, can see these.

No account or token is sent. The relay keeps your name only while you are
connected, and the last thing played until the party ends (24 hours at most), then
deletes it. Like any web request it
exposes your IP address to Cloudflare, and the relay uses it for a moment to
limit abuse; it does not store or log it.

## 6. Update checks

Unless you installed MeeTube from a store that manages updates for you (such as
F-Droid or IzzyOnDroid), the app periodically checks MeeTube's **GitHub
Releases** for a newer version. This is a normal web request to `github.com`;
like any web request it exposes your IP address to GitHub, but it sends no
account data or personal identifiers, and no data goes to the developer. You can
avoid these checks by installing and updating through F-Droid/IzzyOnDroid.

## 7. No profiling, no advertising, no monetization

MeeTube does not profile you, does not use analytics or automated
decision-making about you, and shows no ads. MeeTube is a free, non-commercial
project: it does **not** solicit donations or payments and contains no in-app
purchases.

## 8. Your rights (GDPR / CCPA)

Because MeeTube stores and transmits no personal data to the developer, the
developer holds no identifiable records associated with you, and therefore has
nothing to export or delete on request. Data held by Google/YouTube or the
community services above is governed by their respective policies.

## 9. Contact

For questions about this policy or MeeTube's privacy design, please open an issue
on the project's GitHub repository.
