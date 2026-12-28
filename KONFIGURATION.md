# Konfiguration

Der ganze Launcher steht in einer YAML-Datei: Einstellungen, App-Anpassungen, Seiten, Ansichten,
Abschnitte und Karten. Du bearbeitest sie in der App (Einstellungen → „Als YAML bearbeiten“) oder
als Datei in Google Drive.

## Beispiel

```yaml
# yaml-language-server: $schema=./ha-launcher.schema.json
version: 3
settings:
  theme: auto              # auto, light, dark
  title: Mein Zuhause      # oben in der Seitenleiste
  user_name: Ich           # unten in der Seitenleiste
  primary_color: "#009ac7"
  accent_color: "#ff9800"
  start_page: zuhause
  icons_per_row: 4         # 3, 4 oder 6; gilt für Startseite, Ordner und „Apps“
  row_height: 56           # 48 bis 80; für Kacheln und Widgets, Icons haben eine feste Höhe
  badges: true
  gestures:
    swipe_up_search: true
    swipe_right_sidebar: true
  sidebar:
    apps: true
    notifications: true
    user: true             # führt zu den Einstellungen
    add_page: true
  auto_sync: true

apps:                      # Anpassungen je App
  com.android.chrome:
    name: Browser
    icon: mdi:web
  com.example.unbenutzt:
    hidden: true

pages:
  - id: zuhause
    title: Zuhause
    icon: mdi:home
    views:
      - title: Start
        sections:
          - title: Favoriten
            icon: mdi:star
            cards:
              - com.android.chrome          # Kurzform für eine App als Icon
              - type: app
                app: com.whatsapp
                style: tile
              - type: folder
                title: Medien
                icon: mdi:folder-play
                apps: [com.spotify.music, com.google.android.youtube]
              - type: widget
                provider: com.google.android.deskclock/com.android.alarmclock.DigitalAppWidgetProvider
                columns: 12
                rows: 3
              - type: link                  # öffnet eine Internetadresse
                name: Uptime Kuma
                url: http://192.168.0.2:3001/
                icon: mdi:open-in-new       # optional
                style: tile                 # optional: tile oder icon
              - type: notifications
```

## Home Assistant

```yaml
homeassistant:
  internal_url: http://homeassistant.local:8123
  external_url: https://beispiel.ui.nabu.casa    # nur https

pages:
  - id: licht
    title: Licht
    icon: mdi:lightbulb
    views:
      - title: Start
        sections:
          - title: Wohnzimmer
            cards:
              - type: tile            # Symbol tippen schaltet, Karte tippen zeigt Details
                entity: light.wohnzimmer
                name: Decke           # optional
                icon: mdi:ceiling-light
              - type: button
                entity: scene.abend
              - type: gauge
                entity: sensor.batterie
                min: 0
                max: 100
              - type: entities
                title: Fenster
                entities:
                  - binary_sensor.fenster_kueche
                  - entity: cover.rollo_kueche
                    name: Rollo
              - type: heading
                heading: Klima
              - type: entity           # ein Wert in groß
                entity: sensor.wohnzimmer_temperatur
              - type: history-graph
                title: Temperaturen
                hours_to_show: 48      # 1 bis 168
                entities:
                  - sensor.wohnzimmer_temperatur
                  - entity: sensor.aussen_temperatur
                    name: Draußen
              - type: glance
                columns: 4
                entities: [light.decke, light.stehlampe]
              - type: weather-forecast
                entity: weather.zuhause
              - type: tile             # Kachel mit Bedienelement
                entity: light.decke
                features: [light-brightness]
                grid_options: { columns: 12 }      # Breite im Raster aus 12 Spalten
                visibility:                        # nur zeigen, wenn …
                  - { condition: state, entity: binary_sensor.anwesend, state: "on" }
              - type: button           # Button nur mit Aktion, ohne Entität
                name: ARD
                tap_action:
                  action: perform-action
                  perform_action: media_player.play_media
                  target: { entity_id: media_player.fernseher }
                  data: { media_content_type: channel, media_content_id: "1" }
              - type: chips
                chips:
                  - entity: sensor.aussen_temperatur
                  - icon: mdi:television
                    tap_action: { action: navigate, navigation_path: /dashboard-mobil/tv }
  - id: mobil                        # ganze Seite aus Home Assistant, auch mit Custom Cards
    title: Mobil
    icon: mdi:cellphone
    path: /dashboard-mobil
```

**Bedienelemente einer Kachel** (`features`): `light-brightness`, `cover-open-close`,
`cover-position`, `fan-speed`, `media-player-playback`, `media-player-volume-slider`,
`target-temperature`. Die Messanzeige kennt zusätzlich `severity: { green: 0, yellow: 45, red: 85 }`.

**Aktionen** (`tap_action`): `more-info`, `toggle`, `perform-action`, `navigate`, `url`, `none`,
auf Wunsch mit `confirmation: true`. Ein Chip zeigt mit `content_info` den Zustand (`state`, Vorgabe), den Namen
(`name`), beides (`name-state`) oder nur das Symbol (`none`). `navigate` führt zu einer Ansicht mit passendem `path`,
sonst öffnet sich die Seite in der HA-Oberfläche. Aktionen an Schlössern, Alarmanlagen und Toren
fragen immer nach.

### HA-Dashboard umwandeln

Einstellungen → Home Assistant → „HA-Dashboard in native Karten umwandeln“: Dashboard und Ansicht
(oder alle) wählen, daraus entsteht eine neue Seite. Die gängigen Mushroom-Karten werden auf
native Karten abgebildet. Was sich nicht darstellen lässt, etwa Kamerabilder, Vorlagen oder
andere Custom Cards, listet die App nach dem Import auf. Der Import ist eine Kopie: Spätere
Änderungen am Dashboard kommen nicht von selbst an.

Sind beide Adressen eingetragen, läuft die Anmeldung nur über `https`. Verbunden wird zuerst über
`https`; `http` ist der Ausweichweg.

Angemeldet wird in der App unter Einstellungen → Home Assistant. In der Datei stehen nur die
Adressen; das Token bleibt verschlüsselt auf dem Gerät. Ändert sich eine Adresse in der Datei,
musst du dich erneut anmelden, bevor die App das Token dorthin schickt.

Schlösser, Garagen- und Hoftore sowie Türantriebe schaltet ein Tippen auf die Karte nie; dafür
gibt es den Detaildialog.

## Seitenleiste

Die Reihenfolge unter `pages` ist die Reihenfolge in der Seitenleiste; `hidden: true` blendet eine
Seite aus (die Startseite bleibt sichtbar). In der App: lange auf den Titel drücken für
„Seitenleiste bearbeiten“, lange auf einen Seitennamen für „Seite bearbeiten“.

## Regeln

- Apps werden mit dem Paketnamen angegeben. Hat ein Paket mehrere Startsymbole, steht dort
  `paket/.Activity`; Apps aus einem zweiten Profil enden auf `#Nummer`.
- Unbekannte Felder und falsche Werte werden mit Zeilennummer abgelehnt. Die letzte gültige
  Konfiguration bleibt dann aktiv.
- Änderungen in der App schreiben die Datei neu. Eigene Kommentare gehen dabei verloren.
- Vor jedem Übernehmen wird der vorige Stand auf dem Gerät als `layout.vorher.yaml` gesichert.

## Was nicht in der Datei steht

- **Apps aus dem privaten Bereich:** Sie erscheinen nur auf der Seite „Apps“ und werden nie in die Datei
  geschrieben.
- **Inhalt von Android-Widgets** (etwa welche Liste ein Widget zeigt): Das speichert die
  jeweilige App. Ein Widget, das neu aus der Datei kommt, richtest du einmal durch Antippen ein.
- **Android-Berechtigungen** (Startbildschirm, Benachrichtigungszugriff, Widgets erlauben):
  Die vergibst nur du auf dem Gerät.
- **Verknüpfung mit der Drive-Datei:** Sie gilt je Gerät.

## Google Drive

Einstellungen → „Konfigurationsdatei“: entweder eine neue Datei in Drive anlegen (der aktuelle
Stand wird hineingeschrieben) oder eine vorhandene wählen. Beim Wählen einer vorhandenen Datei,
die vom Handy abweicht, fragt die App, welche Fassung gilt.

Abgeglichen wird beim Zurückkehren zum Launcher, kurz nach Änderungen in der App
(`auto_sync`) und über „Jetzt abgleichen“. Zum Bearbeiten am Rechner eignet sich Drive für
Desktop mit VS Code; lege `ha-launcher.schema.json` in denselben Ordner, dann prüft die
YAML-Erweiterung die Datei beim Tippen.
