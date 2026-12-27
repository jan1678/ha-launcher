# HA Launcher (Phase 1.4)

- Apps suchen, starten, deinstallieren; umbenennen, Symbol ändern, ausblenden; App-Verknüpfungen
- Seiten, Ansichten und Abschnitte frei anlegen; Karten ziehen; Ordner; Icon- oder Kachel-Darstellung
- Android-Widgets
- Benachrichtigungen: Zähler, eigene Seite, Karte für die Startseite (braucht Benachrichtigungszugriff)
- Gespeichert in files/layout.yaml (Version 2). Ansehen: adb exec-out run-as de.halauncher cat files/layout.yaml

Offen: angeheftete Verknüpfungen/Widgets anderer Apps, privater Bereich, archivierte Apps (1.5).

## Bauen und installieren (PowerShell)

    $env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
    .\gradlew.bat :app:assembleDebug
    & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r app\build\outputs\apk\debug\app-debug.apk

Plan: C:\Users\jan\OneDrive\Desktop\HomeAssistant\HA_Launcher_Plan_Teil1_Launcher.md
