# HA Launcher

*[Deutsche Version](README.md)*

An Android home screen that feels like the [Home Assistant](https://www.home-assistant.io/) frontend: a sidebar on the left, pages with views and cards, all described in a single YAML file.

> This is a private open source project. It is **not an official project** of Home Assistant or the Open Home Foundation and is not endorsed by them. You do not need Home Assistant; the launcher works without it.

<p>
  <img src="docs/screenshots/start.png" width="260" alt="Home page">
  <img src="docs/screenshots/seitenleiste.png" width="260" alt="Sidebar">
  <img src="docs/screenshots/ordner.png" width="260" alt="Folder">
</p>

## Features

- **Apps:** search, launch, uninstall, rename, change icon, hide, app shortcuts
- **Structure:** create your own pages, views and sections; reorder the sidebar and hide pages
- **Cards:** apps as icon or tile, folders, web links; drag and drop to rearrange
- **Android widgets** and **notifications** (badges, a dedicated page, a card for the home screen)
- **Home Assistant:** sign-in, `tile`, `button`, `entities` and `gauge` cards with live states, dashboards as pages
- **Configuration:** one YAML file, editable in the app, synced through Google Drive

## Status

Early version. Please note:

- Tested only on a Pixel 8 running Android 17. Android 15 or later is required.
- The native Home Assistant cards have not been fully tested yet.
- **The user interface is available in German only.** The documentation of the configuration file is also German.
- Missing, among other things: dragging inside folders, auto-scroll while dragging, private space, archived apps.

## Install

A ready-made APK is available under [Releases](https://github.com/jan1678/ha-launcher/releases). Download it on your phone, open it and allow your browser or file manager to install unknown apps. Android 15 or newer is required.

A debug build you made yourself is signed differently: uninstall it before switching to the release APK.

## Build and install

You need Android Studio (or a JDK plus the Android SDK with platform 37.2) and a device with USB debugging enabled.

Windows (PowerShell):

    $env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
    .\gradlew.bat :app:assembleDebug
    & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r app\build\outputs\apk\debug\app-debug.apk

Linux and macOS:

    ./gradlew :app:assembleDebug
    adb install -r app/build/outputs/apk/debug/app-debug.apk

Tests: `./gradlew :app:testDebugUnitTest`

## First steps

1. Open the launcher and tap „Als Startbildschirm festlegen“ (set as home screen).
2. Tap the pencil at the top to add cards and sections.
3. Optionally sign in to Home Assistant under „Einstellungen“ (settings).
4. Optionally create a configuration file in Drive under „Einstellungen“ → „Konfigurationsdatei“.

## Configuration

The format and examples are described in [KONFIGURATION.md](KONFIGURATION.md) (German); the JSON schema for editor validation is [ha-launcher.schema.json](ha-launcher.schema.json). On the device the file is stored as `files/layout.yaml`. With a debug build you can read it like this:

    adb exec-out run-as io.github.jan1678.halauncher cat files/layout.yaml

## Permissions and privacy

The launcher contains no ads and no analytics.

| Permission | Purpose |
|---|---|
| Home screen | Running as a launcher, app shortcuts |
| Widgets | Showing Android widgets |
| Notification access (optional) | Badges and the notification page; contents stay on the device |
| Internet and local network | Connection to Home Assistant |
| Request uninstall | Removing apps from the launcher; Android asks every time |

The Home Assistant sign-in token is stored encrypted (Android Keystore) on the device and is never written to the configuration file.

### Important for `http://` addresses

A local address using `http://` sends your password and token **unencrypted**. The launcher tries the local address first, even while the phone is on a foreign Wi-Fi. If a device there answers on the same address, it can capture the token. It is safer to configure only an `external_url` using `https://`.

## License

[Apache-2.0](LICENSE).

Includes the [Material Design Icons](https://pictogrammers.com/library/mdi/) (see [licenses/MDI.txt](licenses/MDI.txt)). Also uses Jetpack Compose, OkHttp and SnakeYAML Engine (all Apache-2.0).
