# HA Launcher (Version 0.7)

- Apps suchen, starten, deinstallieren; umbenennen, Symbol ändern, ausblenden; App-Verknüpfungen
- Seiten, Ansichten und Abschnitte frei anlegen; Karten ziehen; Ordner; Icon- oder Kachel-Darstellung
- Android-Widgets
- Benachrichtigungen: Zähler, eigene Seite, Karte für die Startseite (braucht Benachrichtigungszugriff)
- Home Assistant: Anmeldung, Karten tile/button/entities/gauge mit Live-Zuständen, Dashboards als Seite
- Alles in einer YAML-Datei, Abgleich mit Google Drive, YAML-Editor in der App
- Gespeichert in files/layout.yaml (Version 3, Aufbau in KONFIGURATION.md, Schema in ha-launcher.schema.json). Ansehen: adb exec-out run-as de.halauncher cat files/layout.yaml

Offen: angeheftete Verknüpfungen/Widgets anderer Apps, privater Bereich, archivierte Apps (1.5).

## Bauen und installieren (PowerShell)

    $env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
    .\gradlew.bat :app:assembleDebug
    & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r app\build\outputs\apk\debug\app-debug.apk

Plan: C:\Users\jan\OneDrive\Desktop\HomeAssistant\HA_Launcher_Plan_Teil1_Launcher.md
