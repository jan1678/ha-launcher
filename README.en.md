# HA Launcher

*[Deutsche Version](README.md)*

An Android home screen that feels like the [Home Assistant](https://www.home-assistant.io/) frontend: a sidebar on the left, pages with views and cards, all described in a single YAML file.

> This is a private open source project. It is **not an official project** of Home Assistant or the Open Home Foundation and is not endorsed by them. You do not need Home Assistant; the launcher works without it.

<p>
  <img src="docs/screenshots/start.png" width="260" alt="Home page">
  <img src="docs/screenshots/seitenleiste.png" width="260" alt="Sidebar">
  <img src="docs/screenshots/ordner.png" width="260" alt="Folder">
</p>

**[Read the user guide](docs/GUIDE.en.md)**: setup, controls and everything the launcher can do.

## Features

- **Apps:** search, launch, uninstall, rename, change icon, hide, app shortcuts, private space
- **Structure:** create your own pages, views and sections; reorder the sidebar and hide pages
- **Cards:** apps as icon or tile, folders, web links; drag and drop to rearrange, also inside folders; accept shortcuts and widgets from other apps
- **Android widgets** and **notifications** (badges, a dedicated page, a card for the home screen)
- **Home Assistant:**
  - native cards with live states: tile with controls, button, gauge, history graph, glance, weather, chips
  - create your own [action buttons](docs/GUIDE.en.md#action-buttons), optionally asking before they run
  - detail dialog with controls and history
  - convert [dashboards](docs/GUIDE.en.md#using-your-dashboards) into native cards, including common Mushroom cards, or show them unchanged as a page
- **Configuration:** one YAML file, editable in the app, synced through Google Drive

## Status

Early version. Please note:

- Tested only on a Pixel 8 running Android 17. Android 15 or later is required.
- The native Home Assistant cards have not been fully tested yet.
- The interface is German when the device language is German, and English otherwise. The documentation of the configuration file is German only.
- Missing, among other things: dragging apps into a folder or from one folder to another.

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

The [user guide](docs/GUIDE.en.md) has the details. In short:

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

A local address using `http://` is **unencrypted**. If it is the only address, signing in also sends your password and token unencrypted.

If an `https://` address is configured as well, signing in happens through that one only; the launcher also connects through it first and renews the sign-in token only there. The `http://` address is then the fallback; at most a short-lived access token (about 30 minutes) goes over it. Without internet access the local connection therefore only lasts while that token is valid.

With only an `http://` address, the long-lived token goes over it too. On a foreign Wi-Fi, a device answering on the same address can then capture it.

## License

[Apache-2.0](LICENSE).

Includes the [Material Design Icons](https://pictogrammers.com/library/mdi/) (see [licenses/MDI.txt](licenses/MDI.txt)). Also uses Jetpack Compose, OkHttp and SnakeYAML Engine (all Apache-2.0).
