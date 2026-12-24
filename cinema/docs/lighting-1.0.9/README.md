# Lighting 1.0.9 screen captures

The images below come from the app’s Android view and Compose code rendered in Robolectric with Android 14 native graphics. They show the layouts at a point in time. They cannot measure motion or device frame rate.

## My OTT

The release test starts the public Euthopiar activity, selects Guest, creates the Living Room profile and goes through the real setup pages. The test checks that the app saved the completed setup flag. With no live catalog connection, the preview has empty poster slots and Home shows the offline source prompt.

<img alt="Starting My OTT" src="ott-launch.png" width="234"> <img alt="Guest profile and avatar selection" src="ott-profile.png" width="234"> <img alt="Content region selection" src="ott-regions.png" width="234">

<img alt="Layout and appearance settings with offline poster slots" src="ott-appearance.png" width="234"> <img alt="Playback preferences" src="ott-playback.png" width="234"> <img alt="Offline home and first-run guide" src="ott-home.png" width="234">

## MeeTune

The host tests render the artwork, strip, controls and mini-player with sample track information and a controlled playback clock. This artwork is a test input. The APK loads each song’s own artwork or the user’s chosen media.

<img alt="Joi artwork and mini-player" src="joi.png" width="262"> <img alt="Joi playback controls" src="transport.png" width="262">
