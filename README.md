# HA Launcher

*[English version](README.en.md)*

Ein Android-Startbildschirm, der sich wie die Oberfläche von [Home Assistant](https://www.home-assistant.io/) anfühlt: Seitenleiste links, Seiten mit Ansichten und Karten, alles in einer YAML-Datei.

> Dies ist ein privates Open-Source-Projekt. Es ist **kein offizielles Projekt** von Home Assistant oder der Open Home Foundation und wird von ihnen nicht unterstützt. Home Assistant muss man nicht verwenden; der Launcher funktioniert auch ohne.

<p>
  <img src="docs/screenshots/start.png" width="260" alt="Startseite">
  <img src="docs/screenshots/seitenleiste.png" width="260" alt="Seitenleiste">
  <img src="docs/screenshots/ordner.png" width="260" alt="Ordner">
</p>

**[Zur Anleitung](docs/ANLEITUNG.md)**: Einrichtung, Bedienung und alle Möglichkeiten.

## Funktionen

- **Apps:** suchen, starten, deinstallieren, umbenennen, Symbol ändern, ausblenden, App-Verknüpfungen, privater Bereich
- **Aufbau:** Seiten, Ansichten und Abschnitte frei anlegen; Seitenleiste sortieren und Seiten ausblenden
- **Karten:** Apps als Icon oder Kachel, Ordner, Links ins Web; Verschieben per Ziehen, auch innerhalb von Ordnern; Verknüpfungen und Widgets aus anderen Apps annehmen
- **Android-Widgets** und **Benachrichtigungen** (Zähler, eigene Seite, Karte für die Startseite)
- **Home Assistant:**
  - native Karten mit Live-Zuständen: Kachel mit Bedienelementen, Button, Messanzeige, Verlauf, Übersicht, Wetter, Chips
  - [Aktionsknöpfe](docs/ANLEITUNG.md#aktionsknöpfe) selbst anlegen, auf Wunsch mit Rückfrage
  - Detaildialog mit Bedienung und Verlauf
  - [Dashboards](docs/ANLEITUNG.md#dashboards-übernehmen) in native Karten umwandeln, samt gängiger Mushroom-Karten, oder unverändert als eigene Seite zeigen
- **Konfiguration:** eine YAML-Datei, in der App bearbeitbar, mit Abgleich über Google Drive

## Stand

Frühe Version. Bitte vorher wissen:

- Getestet nur auf einem Pixel 8 mit Android 17. Mindestens nötig ist Android 15.
- Die nativen Home-Assistant-Karten sind noch nicht vollständig erprobt.
- Die Oberfläche ist deutsch bei deutscher Gerätesprache, sonst englisch.
- Es fehlt unter anderem: Apps per Ziehen in einen Ordner oder von einem in den anderen schieben.

## Installieren

Die fertige APK liegt unter [Releases](https://github.com/jan1678/ha-launcher/releases). Auf dem Handy herunterladen, öffnen und dem Browser oder Dateimanager einmalig das Installieren unbekannter Apps erlauben. Nötig ist Android 15 oder neuer.

Eine selbst gebaute Debug-Version ist anders signiert: Vor dem Wechsel zur Release-APK muss sie deinstalliert werden.

## Bauen und installieren

Nötig sind Android Studio (oder ein JDK samt Android SDK mit Plattform 37.2) und ein Gerät mit USB-Debugging.

Windows (PowerShell):

    $env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
    .\gradlew.bat :app:assembleDebug
    & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r app\build\outputs\apk\debug\app-debug.apk

Linux und macOS:

    ./gradlew :app:assembleDebug
    adb install -r app/build/outputs/apk/debug/app-debug.apk

Tests: `./gradlew :app:testDebugUnitTest`

## Erste Schritte

Ausführlich in der [Anleitung](docs/ANLEITUNG.md). Kurz:

1. Den Launcher öffnen und auf „Als Startbildschirm festlegen“ tippen.
2. Oben auf den Stift tippen, um Karten und Abschnitte hinzuzufügen.
3. Optional unter Einstellungen bei Home Assistant anmelden.
4. Optional unter Einstellungen → Konfigurationsdatei eine Datei in Drive anlegen.

## Konfiguration

Aufbau und Beispiele stehen in [KONFIGURATION.md](KONFIGURATION.md), das JSON-Schema für die Prüfung im Editor in [ha-launcher.schema.json](ha-launcher.schema.json). Auf dem Gerät liegt die Datei unter `files/layout.yaml`; bei einem Debug-Build lässt sie sich so ansehen:

    adb exec-out run-as io.github.jan1678.halauncher cat files/layout.yaml

## Berechtigungen und Datenschutz

Der Launcher enthält keine Werbung und keine Nutzungsanalyse.

| Berechtigung | Wofür |
|---|---|
| Startbildschirm | Betrieb als Launcher, App-Verknüpfungen |
| Widgets | Android-Widgets anzeigen |
| Benachrichtigungszugriff (freiwillig) | Zähler und Benachrichtigungsseite; die Inhalte bleiben auf dem Gerät |
| Internet und lokales Netzwerk | Verbindung zu Home Assistant |
| Deinstallation anfragen | Apps aus dem Launcher heraus entfernen; Android fragt jedes Mal nach |

Das Anmelde-Token von Home Assistant liegt verschlüsselt (Android-Keystore) auf dem Gerät und steht nie in der Konfigurationsdatei.

### Wichtig bei `http://`-Adressen

Eine Adresse im Heimnetz mit `http://` ist **unverschlüsselt**. Ist nur eine solche Adresse eingetragen, gehen beim Anmelden auch Passwort und Token unverschlüsselt durchs Netz.

Ist zusätzlich eine `https://`-Adresse eingetragen, läuft die Anmeldung ausschließlich darüber; der Launcher verbindet sich zuerst darüber und erneuert das Anmelde-Token nur dort. Die `http://`-Adresse ist dann der Ausweichweg; über sie geht höchstens ein kurzlebiges Zugriffstoken (etwa 30 Minuten). Ohne Internet hält die Verbindung im Heimnetz deshalb nur, solange dieses Token gilt.

Nur mit einer `http://`-Adresse geht auch das langlebige Token darüber. In einem fremden WLAN kann es dann ein Gerät abgreifen, das unter derselben Adresse antwortet.

## Lizenz

[Apache-2.0](LICENSE).

Enthalten sind die [Material Design Icons](https://pictogrammers.com/library/mdi/) (siehe [licenses/MDI.txt](licenses/MDI.txt)). Verwendet werden außerdem Jetpack Compose, OkHttp und SnakeYAML Engine (jeweils Apache-2.0).
