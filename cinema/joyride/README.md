# Joyride in Lighting

This Android library embeds [fundotinc/joyride 0.1.29](https://github.com/fundotinc/joyride/tree/a1ff07875a8c7a46feb007eba7f57032b617ab0e) under its [MIT license](LICENSE). See also the [Apache 2.0 artwork notice](NOTICE-APACHE-2.0). It is an experimental third-party client. It has no independent launcher, installer or update channel.

## Use it

On a compatible phone, tap a MeeTube, MeeTune or My OTT **player orb** to request a Joyride voice session. Hold the same button for local Hable. The local assistant remains the default on devices without Joyride. A player tap can continue through setup for up to three minutes. Back, Skip, activity recreation and Recents discard the pending shortcut. An active session opens its controls without starting another one.

1. On an ARM phone with Android 13 or later, open **Settings → Hable → Joyride · Skydive** or ask Hable to **open Joyride**. Opening setup starts no recording. Local Hable commands remain available without an account.
2. Follow the introduction, then select **Sign in with ChatGPT**. Verify the browser address is **auth.openai.com** before entering credentials. Return to Lighting when prompted. Only the browser handles the credentials. A successful sign-in does not establish Skydive eligibility.
3. Review **Lighting · Joyride Controls**. Accessibility permission allows reading the focused window, tapping, swiping and editing text. You can skip setup. Leave the permission disabled if you do not want this access.
4. Before starting, hide sensitive content and notification previews. Use **Session limit** to choose 10, 30 or 60 minutes. Select **Start**, allow microphone and notification access, then review the Android screen-sharing prompt. If you agree, the session sends your screen and microphone audio to OpenAI. Remote control is for eligible external windows. Use local Hable commands inside Lighting's players.
5. **Stop** from the notification or Joyride. Muting the microphone leaves sharing and control active. To disconnect the account, use **Sign out** after stopping. Disable **Lighting · Joyride Controls** separately in Android Accessibility settings.

The service decides eligibility for each account and workspace. The [upstream 0.1.30 signaling source](https://github.com/fundotinc/joyride/blob/v0.1.30/kernel/service/src/inc/fun/joyride/skydive/SkydiveSignaling.java#L20-L26) still selects a macOS evaluation setting and explicitly flags pending Android support. Lighting identifies this client as Android. A working standalone session does not establish Android offer support, and a schema error alone does not establish a platform refusal.

## When Start returns to setup

Open **Session details** after the attempt finishes. The HTTP result describes the signaling request. A 201 response and an open channel can still precede a failed connection. The client waits for a matching session confirmation before screen capture. If the service returns a specific error, review that message first. The diagnostic contains counts and stage names, without messages, tokens or screen contents. Copying is optional.

* After a full voice request fails on **drawing**, **keyboard**, **previews**, **reasoning_effort** or **command_extensions**, Session details can offer **Review basic voice sharing**. This is one new request with the optional capabilities omitted. It needs fresh Android consent and leaves your saved mode unchanged. Missing required fields, platform errors, unknown fields and typed tasks never trigger this shortcut. Basic mode retains Android identity, WebRTC binding and input freshness checks.
* A brief disconnection during setup gets up to two seconds to recover within the original timeout. A closed or failed link cannot start sharing. A disconnect after activation ends the session.
* Both text and binary frames can carry UTF-8 JSON. The same 64 KiB limit, strict decoding, protocol validation and session ID check apply to both. A telemetry event cannot authorize a session.
* **Don’t show this tip again** hides the reminder beside Start. Restore it with **⋯ → Show screen sharing tip** when idle. Android controls [screen capture consent](https://developer.android.com/media/grow/media-projection#user-consent) and requires permission for each new session. No reusable screen capture grant is saved.

## Integration boundaries

* The module builds with both `-Plighting` and `-PembeddedOtt`. The release also uses `-PembeddedAether`. The Lighting host keeps its Android 10 minimum. Joyride components are disabled below API 33. The host entry checks the architecture and packaged class. No Hable transcript or session token is passed in the intent.
* The private activity, voice session, browser sign-in service, tile, widget and accessibility service run together in the app’s **:joyride** process. This separates their runtime from playback but shares the Android app UID. The activity checks the active profile through a non-exported receiver on every resume. Missing replies, locked profiles and Kids profiles block entry. The host yields the wake microphone before a session, and the existing cross-process microphone lock still guards capture.
* The module keeps upstream Java, Kotlin and local protocol files. Resource names, notification IDs and preference files are scoped separately. It links the existing My OTT QuickJS types and matching native library so the process has one JNI implementation. The WebRTC Android dependency is pinned in [app/build.gradle](app/build.gradle).
* Browser authentication uses a short-lived IPv4 loopback listener, a one-time state and PKCE. The return URL only closes the browser tab. The callback checks the issuer if supplied, rejects unmatched, malformed, ambiguous or truncated parameters, and never forwards the code in a redirect. An account revision check prevents older refreshes from restoring a signed-out account.
* Android Keystore protects the app-private session using AES-GCM. The host excludes both Joyride preference files from backup and device transfer. HTTP redirects are disabled on the token and signaling requests. The surrounding media app still permits cleartext HTTP for some media sources. No bearer should ever be sent to a media endpoint.
* Only Android's system permission holders can bind Joyride's accessibility and Quick Settings services. Private activation and sharing components reject casual external entry. An active session claims the existing wake detector's device-local microphone lock. Screen lock, loss of controls and blocked session notifications end sharing. An explicit stop is available in the app and notification. The session does not resume at boot.

## Rebuild and verify

Prepare the embedded My OTT and AETHER dependencies using their build instructions, then run from the repository root with Android SDK 37 and JDK 21.

```sh
./gradlew -Plighting -PembeddedOtt -PembeddedAether :joyride:testReleaseUnitTest :mobile:packageStmobileRelease
node --test cinema/joyride/tests/*.test.mjs cinema/tools/joyride-check/bridge.test.mjs
python3 cinema/tools/joyride-check/verify.py
python3 cinema/tools/joyride-check/verify.py --apk /path/to/signed.apk
```

See [offline protocol and bridge benchmarks](../tools/joyride-check/README.md), the [Lighting verification report](../docs/hable/universe/README.md) and [privacy disclosure](../../PRIVACY.md). Refresh upstream source deliberately. Recheck the Android identity, permission gates, renamed resources, shared JS engine, protected account storage and consent flows before accepting an update.
