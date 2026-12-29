# Yuki Banner

LSPosed module that customizes the My Phone banner in **Settings** on Transsion OS (XOS, HiOS, itelOS).

## Screenshots

<p align="center">
  <img src="screenshots/settings-1.png" alt="Custom banner in Settings" width="24%">
  <img src="screenshots/settings-2.png" alt="Another banner in Settings" width="24%">
  <img src="screenshots/app-banner.png" alt="Banner tab" width="24%">
  <img src="screenshots/app-logo.png" alt="Logo tab" width="24%">
</p>

## Features

**Banner**

- Image, GIF/WebP or MP4 video (with optional sound), plus a separate dark mode image
- Slideshow of up to 20 images: next one on each opening or on a timer, crossfade, shuffle, reorder
- Height, crop and zoom (also by pinch and drag on the preview), corner radius
- Blur, darken/lighten, opacity, edge scrims and vignette

**Logo and text**

- Stock, custom text, PNG or hidden logo
- Edit or hide the version, "Based on Android" and "New version found" lines
- Color (or matched to the banner), bold, italic, opacity, shadow, size and position per element
- Customize or hide the Update button
- Extra text, stickers and custom fonts

**App**

- Live preview with undo and redo
- Material 3 Expressive UI colored from the banner
- Presets, backup and restore

## Download

Get the latest signed APK from [Releases](https://github.com/dre698/YukiBanner/releases/latest).

## Requirements

- Transsion OS (XOS, HiOS, itelOS) 14 or newer (Android 14+)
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

Proprietary. You may use the app and share the unmodified official APK for free, with credit. Modifying, redistributing the source or selling it is not allowed. See [LICENSE](LICENSE).
