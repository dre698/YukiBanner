# Yuki Banner

LSPosed module that customizes the XOS banner in **Settings** (Infinix).

## Screenshots

<p align="center">
  <img src="screenshots/settings-1.png" alt="Custom banner in Settings" width="24%">
  <img src="screenshots/settings-2.png" alt="Another banner in Settings" width="24%">
  <img src="screenshots/app-banner.png" alt="Banner tab" width="24%">
  <img src="screenshots/app-logo.png" alt="Logo tab" width="24%">
</p>

## Features

- Custom banner: image, GIF/WebP or MP4 video, with light/dark variants
- Banner height, crop, opacity, scrim and text shadow
- Move, resize, recolor or hide the logo and version text (drag on preview)
- Custom texts and fonts
- Presets, backup and restore

## Download

Get the latest signed APK from [Releases](https://github.com/dre698/YukiBanner/releases/latest).

## Requirements

- XOS 14 or newer (Android 14+); XOS 14 is untested
- LSPosed, with the Settings app in the module scope

## Build

```
gradle assembleRelease
```

Requires JDK 17 and Gradle 8.14.3. Without `KEYSTORE_PASSWORD` set, the APK is signed with the debug key.

For release signing, put your keystore at `app/release.jks` (alias `yuki`) and set `KEYSTORE_PASSWORD`.

GitHub Actions secrets: `KEYSTORE_B64`, `KEYSTORE_PASSWORD`, `TG_TOKEN`, `TG_CHAT_ID`, `TG_TOPIC_ID`.

Pushing a tag also publishes a GitHub Release, with notes taken from the commit messages since the previous build.

## License

Licensed under the GNU Affero General Public License v3.0 (AGPL-3.0). See [LICENSE](LICENSE).
