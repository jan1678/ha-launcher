# HA Launcher – User guide

*[Deutsche Fassung](ANLEITUNG.md)* · [Back to the README](../README.en.md)

- [Install and set up](#install-and-set-up)
- [Layout and controls](#layout-and-controls)
- [Apps, folders and links](#apps-folders-and-links)
- [Widgets and notifications](#widgets-and-notifications)
- [Home Assistant](#home-assistant)
- [Action buttons](#action-buttons)
- [Using your dashboards](#using-your-dashboards)
- [Configuration and Google Drive](#configuration-and-google-drive)
- [Troubleshooting](#troubleshooting)

## Install and set up

Android 15 or newer is required.

1. Download the APK from [Releases](https://github.com/jan1678/ha-launcher/releases) on your phone and open it. Allow your browser or file manager once to install unknown apps.
2. Open HA Launcher and tap “Set as home screen”.
3. Optionally, in the **settings**: sign in to Home Assistant and create a configuration file in Google Drive.

Install an update the same way over the existing app; your setup is kept.

## Layout and controls

The structure follows the Home Assistant interface:

| Level | Meaning |
|---|---|
| **Page** | an entry in the sidebar |
| **View** | a tab at the top; swipe to switch views |
| **Section** | a group with a heading and an icon |
| **Card** | app, folder, widget, link or a Home Assistant element |

| Gesture | Effect |
|---|---|
| Menu button, or swipe right on the first view | open the sidebar |
| Swipe up | all apps with search (can be turned off) |
| Long-press a card | card menu |
| Long-press the sidebar title | reorder pages by dragging |
| Long-press a page name in the sidebar | rename, change icon, move or delete the page |

### Editing

The **pencil** at the top right starts edit mode, the **check mark** ends it.

- Drag cards to move them; the view scrolls along.
- **Add card** below every section.
- The pencil next to a heading opens the section menu.
- The ⋮ menu adds sections, views and pages and opens their edit menus.

Icons come from the [Material Design Icons](https://pictogrammers.com/library/mdi/), the same set Home Assistant uses.

## Apps, folders and links

**All apps** are on the “Apps” page. The magnifier or a swipe up opens it with a search field; the enter key starts the first match.

Long-pressing an app offers:

- app shortcuts; the **+** next to one puts it on a view
- put the app on a view
- rename, change icon, hide (show it again in the settings)
- app info and uninstall

Apps appear as an **icon** or a **tile**; switch in the card menu.

**Folders:** Add card → Folder, then tick the apps. Drag to reorder inside a folder. To move an app to another folder, change the selection of both folders; dragging between folders is not supported yet.

**Links:** Add card → Link, then enter address and name. The link opens in the browser.

**Shortcuts from other apps** (“Add to home screen”) are accepted, and the launcher asks which section they belong to.

**Private space:** if you have set one up in Android, it is at the bottom of the “Apps” page. Its apps are never written to the configuration.

## Widgets and notifications

**Widgets:** Add card → Android widget. In edit mode you set the height and half or full width. What a widget shows is stored by its app, not by the launcher.

**Notifications:** once you grant notification access you get badges on app icons, a page where you can reply, snooze and dismiss, and a “Latest notifications” card. The contents stay on the device.

## Home Assistant

### Sign in

Settings → Home Assistant: enter the address in your home network (`http://…:8123`), the address for on the go (`https://…`) or both, then sign in. If there is an `https://` address, signing in uses only that one. Please read the [notes on `http://`](../README.en.md#important-for-http-addresses).

### Adding cards

| Add card → | Result |
|---|---|
| Home Assistant entity | a tile with the state; a weather card for weather entities |
| Action button | a button that does something, see below |
| History graph | chart of the last 24 hours |
| Heading | a sub-heading within the section |

The card menu shows an entity card as a **tile**, **button**, **gauge** or **large value**, and lets you rename it or give it another icon.

On a tile, tapping the **icon** toggles, tapping the **card** opens the details: depending on the entity, brightness, cover controls, temperature, media playback, locking, helper values and the history of 24 hours or 7 days.

Cards with several entities, chips, more tile controls and visibility conditions come from importing a dashboard or from the [YAML file](../KONFIGURATION.md) (in German).

### Safety

A plain tap never operates locks, garage doors, gates or door openers. Action buttons for them always ask first, as do those for alarm panels. This also applies when the target is given in `data` or cannot be determined (such as a whole area). The launcher cannot tell what a script, scene or automation does inside Home Assistant; turn on “Ask before running” for those where needed.

## Action buttons

They replace the action widget of the Home Assistant app, look like the other cards and are part of your configuration file.

1. Pencil → **Add card** → **Action button**
2. Choose what the button controls
3. Choose the action

| Kind | Actions |
|---|---|
| Script | run, cancel |
| Scene | activate |
| Automation | trigger, toggle, on, off |
| `button`, `input_button` | press |
| Light, switch, fan, humidifier, siren, remote, toggle helper | toggle, on, off |
| Cover, gate | toggle, open, close, stop |
| Valve | toggle, open, close |
| Lock | lock, unlock |
| Media player | play/pause, next track, volume up/down, on, off |
| Vacuum | start, pause, return to base |
| Climate | on, off |
| Counter | reset, increment, decrement |
| Timer | start, pause, cancel, finish |
| Number helper | increase, decrease |
| Select | next, previous option |

Long-press the button to change **name**, **icon** and **action** or to turn on **Ask before running**. When shown as a tile, tapping the icon runs the same action.

Actions with extra values (a certain brightness, a TV channel) go into the YAML file:

```yaml
- type: button
  entity: light.example
  name: Dimmed
  tap_action:
    action: perform-action
    perform_action: light.turn_on
    target: { entity_id: light.example }
    data: { brightness_pct: 30 }
```

## Using your dashboards

There are two ways, both under Settings → Home Assistant:

| | Add as a page | Convert into native cards |
|---|---|---|
| Looks like | the HA interface itself | launcher cards |
| Custom cards | all | common Mushroom cards |
| Later changes in HA | appear automatically | only after importing again |
| Editable in the launcher | no | yes |

When converting you choose a dashboard and one view (or all). This creates a new page; the app then lists what it could not show, such as camera images, templates or other custom cards.

## Configuration and Google Drive

Everything is in one YAML file. Under Settings → **Configuration file** you can edit it directly or sync it with a file in Google Drive, to back up your setup, move it to another device or edit it on a computer. Colours, grid and title are set there too.

Structure and examples: [KONFIGURATION.md](../KONFIGURATION.md) (in German).

Android permissions, widget contents, the sign-in and the link to the Drive file are set up per device.

## Troubleshooting

| Problem | What to do |
|---|---|
| “Signed in, not connected” | Check network and address. On the go an `https://` address is needed. |
| A card shows “Unavailable” | The entity cannot be reached in Home Assistant. |
| An imported page is outdated | Convert the dashboard again and delete the old page. |
| YAML is rejected | The message names the line. The last valid version stays active. |
| You want another home screen | Settings → “Choose another home screen”. |

Report bugs and wishes as an [issue](https://github.com/jan1678/ha-launcher/issues).
