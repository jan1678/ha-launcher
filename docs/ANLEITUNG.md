# HA Launcher – Anleitung

*[English version](GUIDE.en.md)* · [Zurück zum README](../README.md)

- [Installieren und einrichten](#installieren-und-einrichten)
- [Aufbau und Bedienung](#aufbau-und-bedienung)
- [Apps, Ordner und Links](#apps-ordner-und-links)
- [Widgets und Benachrichtigungen](#widgets-und-benachrichtigungen)
- [Home Assistant](#home-assistant)
- [Aktionsknöpfe](#aktionsknöpfe)
- [Dashboards übernehmen](#dashboards-übernehmen)
- [Konfiguration und Google Drive](#konfiguration-und-google-drive)
- [Wenn etwas nicht klappt](#wenn-etwas-nicht-klappt)

## Installieren und einrichten

Nötig ist Android 15 oder neuer.

1. Die APK von der Seite [Releases](https://github.com/jan1678/ha-launcher/releases) auf dem Handy herunterladen und öffnen. Dem Browser oder Dateimanager einmalig das Installieren unbekannter Apps erlauben.
2. Den HA Launcher öffnen und auf „Als Startbildschirm festlegen“ tippen.
3. Optional in den **Einstellungen**: bei Home Assistant anmelden und eine Konfigurationsdatei in Google Drive anlegen.

Ein Update installierst du genauso über die vorhandene App, die Einrichtung bleibt erhalten.

## Aufbau und Bedienung

Der Aufbau entspricht der Oberfläche von Home Assistant:

| Ebene | Bedeutung |
|---|---|
| **Seite** | ein Eintrag in der Seitenleiste |
| **Ansicht** | ein Reiter oben; wischen wechselt die Ansicht |
| **Abschnitt** | eine Gruppe mit Überschrift und Symbol |
| **Karte** | App, Ordner, Widget, Link oder ein Home-Assistant-Element |

| Geste | Wirkung |
|---|---|
| Menüknopf oder auf der ersten Ansicht nach rechts wischen | Seitenleiste öffnen |
| Nach oben wischen | alle Apps mit Suche (abschaltbar) |
| Karte lange drücken | Menü der Karte |
| Titel der Seitenleiste lange drücken | Seiten per Ziehen sortieren |
| Seitenname in der Seitenleiste lange drücken | Seite umbenennen, Symbol ändern, verschieben, löschen |

### Bearbeiten

Der **Stift** oben rechts schaltet den Bearbeitungsmodus ein, der **Haken** beendet ihn.

- Karten durch Ziehen verschieben; die Ansicht scrollt mit.
- **Karte hinzufügen** unter jedem Abschnitt.
- Der Stift neben einer Überschrift öffnet das Menü des Abschnitts.
- Das Menü ⋮ enthält „Abschnitt hinzufügen“, „Ansicht hinzufügen“, „Seite hinzufügen“ und die zugehörigen Bearbeiten-Menüs.

Symbole wählst du aus den [Material Design Icons](https://pictogrammers.com/library/mdi/), denselben wie in Home Assistant. Die Suche arbeitet mit den englischen Namen.

## Apps, Ordner und Links

**Alle Apps** stehen auf der Seite „Apps“. Die Lupe oder ein Wisch nach oben öffnet sie mit Suchfeld; die Eingabetaste startet den ersten Treffer.

Langes Drücken auf eine App bietet:

- App-Verknüpfungen; das **+** daneben legt eine Verknüpfung auf eine Ansicht
- „Auf eine Ansicht legen“
- umbenennen, Symbol ändern, ausblenden (wieder einblenden in den Einstellungen)
- App-Info und Deinstallieren

Apps erscheinen als **Icon** oder als **Kachel**; umschalten im Kartenmenü.

**Ordner:** Karte hinzufügen → Ordner, dann die Apps ankreuzen. Innerhalb eines Ordners sortierst du per Ziehen. Um eine App in einen anderen Ordner zu bringen, änderst du die Auswahl beider Ordner; per Ziehen geht das noch nicht.

**Links:** Karte hinzufügen → Link, Adresse und Name eingeben. Der Link öffnet im Browser.

**Verknüpfungen aus anderen Apps** („Zum Startbildschirm hinzufügen“) nimmt der Launcher an und fragt, in welchen Abschnitt sie sollen.

**Privater Bereich:** Hast du in Android einen privaten Bereich eingerichtet, steht er unten auf der Seite „Apps“. Seine Apps landen nie in der Konfiguration.

## Widgets und Benachrichtigungen

**Widgets:** Karte hinzufügen → Android-Widget. Im Bearbeitungsmodus stellst du Höhe und halbe oder ganze Breite ein. Was ein Widget anzeigt, speichert die jeweilige App, nicht der Launcher.

**Benachrichtigungen:** Nach der Freigabe des Benachrichtigungszugriffs gibt es Zähler an den App-Symbolen, eine eigene Seite mit Antworten, Zurückstellen und Entfernen sowie die Karte „Neueste Benachrichtigungen“. Die Inhalte bleiben auf dem Gerät.

## Home Assistant

### Anmelden

Einstellungen → Home Assistant: die Adresse im Heimnetz (`http://…:8123`), die Adresse von unterwegs (`https://…`) oder beide eintragen und anmelden. Ist eine `https://`-Adresse dabei, läuft die Anmeldung nur darüber. Bitte die [Hinweise zu `http://`](../README.md#wichtig-bei-http-adressen) lesen.

### Karten anlegen

| Karte hinzufügen → | Ergebnis |
|---|---|
| Home-Assistant-Entität | Kachel mit Zustand; bei Wetter-Entitäten eine Wetterkarte |
| Aktionsknopf | ein Knopf, der etwas ausführt, siehe unten |
| Verlauf | Diagramm der letzten 24 Stunden |
| Überschrift | Zwischenüberschrift im Abschnitt |

Eine Entitätskarte lässt sich im Menü anders darstellen: als **Kachel**, **Button**, **Messanzeige** oder **großer Wert**. Sie kann dort auch umbenannt werden und ein eigenes Symbol bekommen.

Bei einer Kachel schaltet ein Tipp auf das **Symbol**, ein Tipp auf die **Karte** öffnet die Details. Dort gibt es je nach Art die Helligkeit, Rollo-Steuerung, Temperatur, Medienwiedergabe, Verriegeln, Helferwerte und den Verlauf über 24 Stunden oder 7 Tage.

Sammelkarten mit mehreren Entitäten, Chips, weitere Bedienelemente in Kacheln und Sichtbarkeitsbedingungen entstehen durch den Import eines Dashboards oder in der [YAML-Datei](../KONFIGURATION.md).

### Zur Sicherheit

Schlösser, Garagen- und Hoftore sowie Türantriebe schaltet ein bloßes Antippen nie. Aktionsknöpfe dafür fragen immer nach, ebenso solche für Alarmanlagen. Das gilt auch, wenn das Ziel in `data` steht oder sich nicht eindeutig bestimmen lässt (etwa ein ganzer Bereich). Was ein Skript, eine Szene oder eine Automation in Home Assistant auslöst, kann der Launcher nicht erkennen; schalte dafür bei Bedarf „Vor dem Ausführen nachfragen“ ein.

## Aktionsknöpfe

Sie ersetzen das Aktions-Widget der Home-Assistant-App, sehen aus wie die übrigen Karten und stehen in deiner Konfigurationsdatei.

1. Stift → **Karte hinzufügen** → **Aktionsknopf**
2. Auswählen, was der Knopf steuern soll
3. Aktion wählen

| Art | Aktionen |
|---|---|
| Skript | Ausführen, Abbrechen |
| Szene | Aktivieren |
| Automation | Auslösen, Umschalten, Ein, Aus |
| Taster (`button`, `input_button`) | Drücken |
| Licht, Schalter, Ventilator, Luftbefeuchter, Sirene, Fernbedienung, Schalter-Helfer | Umschalten, Ein, Aus |
| Rollo, Tor | Umschalten, Öffnen, Schließen, Anhalten |
| Ventil | Umschalten, Öffnen, Schließen |
| Schloss | Verriegeln, Entriegeln |
| Mediaplayer | Wiedergabe/Pause, nächster Titel, lauter, leiser, Ein, Aus |
| Saugroboter | Starten, Pause, zur Station |
| Klima | Ein, Aus |
| Zähler | Zurücksetzen, Hochzählen, Herunterzählen |
| Timer | Starten, Pause, Abbrechen, Beenden |
| Zahlen-Helfer | Erhöhen, Verringern |
| Auswahl | nächste, vorherige Option |

Nach langem Drücken auf den Knopf änderst du **Name**, **Symbol** und **Aktion** und schaltest **Vor dem Ausführen nachfragen** ein. Als Kachel dargestellt, führt auch ein Tipp auf das Symbol die eingestellte Aktion aus.

Aktionen mit zusätzlichen Werten (etwa eine bestimmte Helligkeit oder ein TV-Sender) trägst du in der YAML-Datei ein:

```yaml
- type: button
  entity: light.beispiel
  name: Gedimmt
  tap_action:
    action: perform-action
    perform_action: light.turn_on
    target: { entity_id: light.beispiel }
    data: { brightness_pct: 30 }
```

## Dashboards übernehmen

Es gibt zwei Wege, beide unter Einstellungen → Home Assistant:

| | Als Seite hinzufügen | In native Karten umwandeln |
|---|---|---|
| Darstellung | die HA-Oberfläche selbst | Karten des Launchers |
| Custom Cards | alle | gängige Mushroom-Karten |
| Spätere Änderungen in HA | erscheinen von selbst | erst durch erneuten Import |
| Bearbeiten im Launcher | nein | ja |

Beim Umwandeln wählst du Dashboard und Ansicht (oder alle). Daraus entsteht eine neue Seite; danach nennt die App, was sie nicht darstellen konnte, etwa Kamerabilder, Vorlagen oder andere Custom Cards.

## Konfiguration und Google Drive

Alles steht in einer YAML-Datei. Unter Einstellungen → **Konfigurationsdatei** kannst du sie direkt bearbeiten oder mit einer Datei in Google Drive abgleichen. So sicherst du deine Einrichtung, überträgst sie auf ein anderes Gerät oder bearbeitest sie am Rechner. Farben, Raster und Titel stellst du ebenfalls dort ein.

Aufbau und Beispiele: [KONFIGURATION.md](../KONFIGURATION.md).

Android-Berechtigungen, Widget-Inhalte, die Anmeldung und die Verknüpfung zur Drive-Datei richtest du je Gerät ein.

## Wenn etwas nicht klappt

| Problem | Abhilfe |
|---|---|
| „Angemeldet, nicht verbunden“ | Netz und Adresse prüfen. Unterwegs wird eine `https://`-Adresse gebraucht. |
| Karte zeigt „Nicht verfügbar“ | Die Entität ist in Home Assistant nicht erreichbar. |
| Importierte Seite ist veraltet | Dashboard erneut umwandeln und die alte Seite löschen. |
| YAML wird abgelehnt | Die Meldung nennt die Zeile. Bis zur Korrektur gilt der letzte gültige Stand. |
| Anderer Startbildschirm gewünscht | Einstellungen → „Anderen Startbildschirm wählen“. |

Fehler und Wünsche gern als [Issue](https://github.com/jan1678/ha-launcher/issues) melden.
