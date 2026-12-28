package de.halauncher

import android.appwidget.AppWidgetProviderInfo
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/** Alles, was die Blätter am unteren Rand brauchen. */
class SheetEnvironment(
    val store: LayoutStore,
    val badges: Map<String, Int>,
    val repository: AppRepository,
    val widgets: Widgets,
    val show: (Sheet?) -> Unit,
    val ask: (Dialog) -> Unit,
    val hint: (String) -> Unit,
    val addWidget: (String, AppWidgetProviderInfo) -> Unit,
    val ha: HaClient,
    val open: (String) -> Unit,
)

@Composable
fun SheetContent(sheet: Sheet, env: SheetEnvironment) {
    val data = env.store.data
    val apps = env.repository.apps
    val byKey = remember(apps) { env.repository.index(apps) }
    fun change(edit: (LayoutData) -> LayoutData) = env.store.update(edit)
    fun close() = env.show(null)

    /** Abschnitt wählen und dort etwas ablegen. */
    fun chooseSection(title: String, onPick: (String) -> Unit) = env.show(Sheet.ChooseSection(title, onPick))

    when (sheet) {
        is Sheet.AppMenu -> {
            val app = byKey[sheet.app] ?: return
            val name = data.label(app)
            val shortcuts = remember(app.key) { env.repository.shortcuts(app) }
            SheetMenu(name) {
                shortcuts.forEach { entry ->
                    SheetAction(
                        "arrow-top-right", entry.label,
                        trailing = {
                            MdiButton("plus", tr("${entry.label} auf eine Ansicht legen", "Put ${entry.label} on a view"), {
                                chooseSection(entry.label) { section ->
                                    val serial = env.repository.userSerial(entry.info.userHandle)
                                    change { it.addCard(section, Card.Shortcut(newId(), entry.info.`package`, entry.info.id, serial, entry.label)) }
                                    env.hint(tr("Verknüpfung hinzugefügt", "Shortcut added"))
                                }
                            })
                        },
                    ) { close(); env.repository.launchShortcut(entry.info) }
                }
                SheetAction("information-outline", tr("App-Info", "App info")) { close(); env.repository.showInfo(app) }
                SheetAction("view-dashboard-edit", tr("Auf eine Ansicht legen", "Put on a view")) {
                    chooseSection(name) { section ->
                        change { it.addCard(section, Card.App(newId(), app.ref)) }
                        env.hint(tr("$name hinzugefügt", "$name added"))
                    }
                }
                SheetAction("pencil", tr("Umbenennen", "Rename")) {
                    close()
                    env.ask(Dialog.Name(tr("App umbenennen (leer = Originalname)", "Rename app (empty = original name)"), name) { text ->
                        change { it.updateApp(app.refs) { c -> c.copy(name = text.takeIf { t -> t.isNotBlank() && t != app.label }) } }
                    })
                }
                SheetAction("emoticon-outline", tr("Symbol ändern", "Change icon")) {
                    env.show(Sheet.PickIcon { icon -> change { it.updateApp(app.refs) { c -> c.copy(icon = icon) } } })
                }
                val config = data.appConfig(app.refs)
                if (config.icon != null) {
                    SheetAction("restore", tr("Original-Symbol", "Original icon")) { close(); change { it.updateApp(app.refs) { c -> c.copy(icon = null) } } }
                }
                val hidden = config.hidden
                SheetAction(if (hidden) "eye-outline" else "eye-off-outline", if (hidden) tr("Einblenden", "Show") else tr("Ausblenden", "Hide")) {
                    close()
                    change { it.updateApp(app.refs) { c -> c.copy(hidden = !hidden) } }
                    if (!hidden) env.hint(tr("Ausgeblendet. Wieder einblenden in den Einstellungen.", "Hidden. You can show it again in the settings."))
                }
                sheet.cardId?.let { cardId ->
                    SheetAction("close", tr("Aus dieser Ansicht entfernen", "Remove from this view")) { close(); change { it.removeCard(cardId) } }
                }
                if (!app.isSystem) SheetAction("delete-outline", tr("Deinstallieren", "Uninstall")) { close(); env.repository.uninstall(app) }
            }
        }

        is Sheet.CardMenu -> {
            val card = data.card(sheet.cardId) ?: return
            val (title, style) = when (card) {
                is Card.App -> (byKey[card.app]?.let(data::label) ?: "App") to card.style
                is Card.Folder -> card.title to card.style
                is Card.Shortcut -> card.label to card.style
                is Card.Link -> card.name to card.style
                is Card.Widget -> "Widget" to null
                is Card.Latest -> tr("Neueste Benachrichtigungen", "Latest notifications") to null
                is Card.Entity -> (card.name ?: env.ha.states[card.entity]?.name ?: card.entity) to null
                is Card.Entities -> (card.title ?: tr("Entitäten", "Entities")) to null
            }
            SheetMenu(title) {
                if (card is Card.Folder) {
                    SheetAction("apps", tr("Apps auswählen", "Choose apps")) { env.show(Sheet.FolderApps(card.id)) }
                    SheetAction("pencil", tr("Umbenennen", "Rename")) {
                        close()
                        env.ask(Dialog.Name(tr("Ordner umbenennen", "Rename folder"), card.title) { text ->
                            if (text.isNotEmpty()) change { it.updateCard(card.copy(title = text)) }
                        })
                    }
                    SheetAction("emoticon-outline", tr("Symbol ändern", "Change icon")) {
                        env.show(Sheet.PickIcon { icon -> change { it.updateCard(card.copy(icon = icon)) } })
                    }
                }
                if (card is Card.Link) {
                    SheetAction("pencil", tr("Umbenennen", "Rename")) {
                        close()
                        env.ask(Dialog.Name(tr("Link umbenennen", "Rename link"), card.name) { text ->
                            if (text.isNotEmpty()) change { it.updateCard(card.copy(name = text)) }
                        })
                    }
                    SheetAction("open-in-new", tr("Adresse ändern", "Change address")) {
                        close()
                        env.ask(Dialog.Name(tr("Adresse", "Address"), card.url) { text ->
                            if (isWebUrl(text)) change { it.updateCard(card.copy(url = text)) }
                            else env.hint(tr("Adresse mit http:// oder https:// angeben", "Enter an address with http:// or https://"))
                        })
                    }
                    SheetAction("emoticon-outline", tr("Symbol ändern", "Change icon")) {
                        env.show(Sheet.PickIcon { icon -> change { it.updateCard(card.copy(icon = icon)) } })
                    }
                }
                if (card is Card.Entity) {
                    SheetAction("information-outline", tr("Details", "Details")) { env.show(Sheet.Entity(card.entity)) }
                    EntityKind.entries.filter { it != card.kind }.forEach { kind ->
                        SheetAction("view-grid-outline", tr("Als ${kind.label} darstellen", "Show as ${kind.label}")) { close(); change { it.updateCard(card.copy(kind = kind)) } }
                    }
                    SheetAction("pencil", tr("Umbenennen", "Rename")) {
                        close()
                        env.ask(Dialog.Name(tr("Name (leer = aus Home Assistant)", "Name (empty = from Home Assistant)"), card.name.orEmpty()) { text ->
                            change { it.updateCard(card.copy(name = text.ifEmpty { null })) }
                        })
                    }
                    SheetAction("emoticon-outline", tr("Symbol ändern", "Change icon")) {
                        env.show(Sheet.PickIcon { icon -> change { it.updateCard(card.copy(icon = icon)) } })
                    }
                }
                if (style != null) {
                    val other = if (style == CardStyle.ICON) CardStyle.TILE else CardStyle.ICON
                    SheetAction("view-grid-outline", if (other == CardStyle.TILE) tr("Als Kachel darstellen", "Show as tile") else tr("Als Icon darstellen", "Show as icon")) {
                        close()
                        change {
                            it.updateCard(
                                when (card) {
                                    is Card.App -> card.copy(style = other)
                                    is Card.Folder -> card.copy(style = other)
                                    is Card.Shortcut -> card.copy(style = other)
                                    is Card.Link -> card.copy(style = other)
                                    else -> card
                                },
                            )
                        }
                    }
                }
                SheetAction("arrow-left", tr("Nach vorn", "Move forward")) { change { it.shiftCard(card.id, -1) } }
                SheetAction("arrow-right", tr("Nach hinten", "Move back")) { change { it.shiftCard(card.id, 1) } }
                SheetAction("folder-move-outline", tr("In anderen Abschnitt", "Move to another section")) {
                    chooseSection(tr("Verschieben nach", "Move to")) { section -> change { it.moveCardToSection(card.id, section) } }
                }
                SheetAction("delete-outline", tr("Von der Ansicht entfernen", "Remove from the view")) { close(); change { it.removeCard(card.id) } }
            }
        }

        is Sheet.OpenFolder -> {
            val folder = data.card(sheet.cardId) as? Card.Folder ?: return
            val content = folder.apps.mapNotNull { byKey[it] }
            SheetTitle(folder.title)
            if (content.isEmpty()) {
                SheetAction("plus", tr("Apps auswählen", "Choose apps")) { env.show(Sheet.FolderApps(folder.id)) }
                Box(Modifier.height(32.dp))
            } else {
                FolderGrid(folder, content, data, env)
            }
        }

        is Sheet.FolderApps -> {
            val folder = data.card(sheet.cardId) as? Card.Folder ?: return
            val chosen = folder.apps.mapNotNull { byKey[it]?.key }.toSet()
            AppPicker(apps, data, chosen) { app ->
                val selected = if (app.key in chosen) folder.apps.filterNot { byKey[it]?.key == app.key } else folder.apps + app.ref
                change { it.updateCard(folder.copy(apps = selected)) }
            }
        }

        is Sheet.AddCard -> SheetMenu(tr("Karte hinzufügen", "Add card")) {
            SheetAction("apps", "App") { env.show(Sheet.PickApp(sheet.sectionId)) }
            SheetAction("home-assistant", tr("Home-Assistant-Entität", "Home Assistant entity")) { env.show(Sheet.PickEntity(sheet.sectionId)) }
            SheetAction("widgets-outline", tr("Android-Widget", "Android widget")) { env.show(Sheet.PickWidget(sheet.sectionId)) }
            SheetAction("bell-outline", tr("Neueste Benachrichtigungen", "Latest notifications")) {
                close()
                change { it.addCard(sheet.sectionId, Card.Latest(newId())) }
            }
            SheetAction("open-in-new", "Link") {
                close()
                env.ask(Dialog.Name(tr("Adresse des Links", "Link address"), "https://") { url ->
                    if (!isWebUrl(url)) env.hint(tr("Adresse mit http:// oder https:// angeben", "Enter an address with http:// or https://"))
                    else env.ask(Dialog.Name(tr("Name des Links", "Link name"), host(url)) { name ->
                        change { it.addCard(sheet.sectionId, Card.Link(newId(), url, name.ifEmpty { host(url) })) }
                    })
                })
            }
            SheetAction("folder-outline", tr("Ordner", "Folder")) {
                close()
                env.ask(Dialog.Name(tr("Neuer Ordner", "New folder"), tr("Ordner", "Folder")) { text ->
                    val folder = Card.Folder(newId(), text.ifEmpty { tr("Ordner", "Folder") })
                    change { it.addCard(sheet.sectionId, folder) }
                    env.show(Sheet.FolderApps(folder.id))
                })
            }
            Text(
                tr("Verknüpfungen: App lange drücken und bei der Verknüpfung auf + tippen.", "Shortcuts: long-press an app and tap + next to the shortcut."),
                Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                color = LocalHaColors.current.secondaryText,
            )
        }

        is Sheet.Entity -> EntityDetail(env.ha, sheet.entity, env.hint)

        is Sheet.PickEntity -> HaPicker(tr("Entität suchen", "Search entities"), env.ha::entities) { choice ->
            close()
            change { it.addCard(sheet.sectionId, Card.Entity(newId(), EntityKind.TILE, choice.id)) }
        }

        Sheet.PickDashboard -> HaPicker(tr("Dashboard suchen", "Search dashboards"), env.ha::dashboards) { choice ->
            close()
            val page = Page(newId(), choice.title, choice.icon, emptyList(), choice.id)
            change { it.copy(pages = it.pages + page) }
            env.open(page.id)
        }

        is Sheet.PickApp -> AppPicker(apps, data) { app -> close(); change { it.addCard(sheet.sectionId, Card.App(newId(), app.ref)) } }

        is Sheet.PickWidget -> WidgetPicker(env.widgets) { close(); env.addWidget(sheet.sectionId, it.info) }

        is Sheet.PickIcon -> IconPicker { close(); sheet.onPick(it) }

        is Sheet.ChooseSection -> SheetMenu(sheet.title) {
            data.pages.forEach { page ->
                page.views.forEach { view ->
                    view.sections.forEach { section ->
                        SheetAction(page.icon, "${page.title} › ${view.title} › ${section.title}") { close(); sheet.onPick(section.id) }
                    }
                }
            }
        }

        is Sheet.SectionMenu -> {
            val section = data.sections.firstOrNull { it.id == sheet.sectionId } ?: return
            val view = data.views.first { section in it.sections }
            fun shift(by: Int) = change { it.updateView(view.id) { v -> v.copy(sections = v.sections.shifted(section, by)) } }
            SheetMenu(tr("Abschnitt ${section.title}", "Section ${section.title}")) {
                SheetAction("pencil", tr("Umbenennen", "Rename")) {
                    close()
                    env.ask(Dialog.Name(tr("Abschnitt umbenennen", "Rename section"), section.title) { text ->
                        change { it.updateSection(section.id) { s -> s.copy(title = text) } }
                    })
                }
                SheetAction("emoticon-outline", tr("Symbol ändern", "Change icon")) {
                    env.show(Sheet.PickIcon { icon -> change { it.updateSection(section.id) { s -> s.copy(icon = icon) } } })
                }
                SheetAction("arrow-up", tr("Nach oben", "Move up")) { shift(-1) }
                SheetAction("arrow-down", tr("Nach unten", "Move down")) { shift(1) }
                SheetAction("delete-outline", tr("Abschnitt löschen", "Delete section")) {
                    close()
                    if (section.cards.isEmpty()) {
                        change { it.removeSection(section.id) }
                    } else {
                        env.ask(Dialog.Confirm(tr("Abschnitt löschen?", "Delete section?"), tr("Alle Karten darin werden von der Ansicht entfernt, auch Widgets.", "All its cards will be removed from the view, including widgets.")) {
                            change { it.removeSection(section.id) }
                        })
                    }
                }
            }
        }

        is Sheet.ViewMenu -> {
            val view = data.views.firstOrNull { it.id == sheet.viewId } ?: return
            val page = data.pages.first { view in it.views }
            fun shift(by: Int) = change { it.updatePage(page.id) { p -> p.copy(views = p.views.shifted(view, by)) } }
            SheetMenu(tr("Ansicht ${view.title}", "View ${view.title}")) {
                SheetAction("pencil", tr("Umbenennen", "Rename")) {
                    close()
                    env.ask(Dialog.Name(tr("Ansicht umbenennen", "Rename view"), view.title) { text ->
                        if (text.isNotEmpty()) change { it.updateView(view.id) { v -> v.copy(title = text) } }
                    })
                }
                SheetAction("arrow-left", tr("Nach links", "Move left")) { shift(-1) }
                SheetAction("arrow-right", tr("Nach rechts", "Move right")) { shift(1) }
                if (page.views.size > 1) {
                    SheetAction("delete-outline", tr("Ansicht löschen", "Delete view")) {
                        close()
                        env.ask(Dialog.Confirm(tr("Ansicht „${view.title}“ löschen?", "Delete view “${view.title}”?"), tr("Abschnitte, Karten und Widgets darin werden entfernt.", "Its sections, cards and widgets will be removed.")) {
                            change { it.removeView(view.id) }
                        })
                    }
                }
            }
        }

        is Sheet.PageMenu -> {
            val page = data.pages.firstOrNull { it.id == sheet.pageId } ?: return
            fun shift(by: Int) = change { it.copy(pages = it.pages.shifted(page, by)) }
            SheetMenu(tr("Seite ${page.title}", "Page ${page.title}")) {
                SheetAction("pencil", tr("Umbenennen", "Rename")) {
                    close()
                    env.ask(Dialog.Name(tr("Seite umbenennen", "Rename page"), page.title) { text ->
                        if (text.isNotEmpty()) change { it.updatePage(page.id) { p -> p.copy(title = text) } }
                    })
                }
                SheetAction("emoticon-outline", tr("Symbol ändern", "Change icon")) {
                    env.show(Sheet.PickIcon { icon -> change { it.updatePage(page.id) { p -> p.copy(icon = icon) } } })
                }
                SheetAction("arrow-up", tr("In der Seitenleiste nach oben", "Move up in the sidebar")) { shift(-1) }
                SheetAction("arrow-down", tr("In der Seitenleiste nach unten", "Move down in the sidebar")) { shift(1) }
                if (data.pages.size > 1) {
                    SheetAction("delete-outline", tr("Seite löschen", "Delete page")) {
                        close()
                        env.ask(Dialog.Confirm(tr("Seite „${page.title}“ löschen?", "Delete page “${page.title}”?"), tr("Alle Ansichten, Karten und Widgets darin werden entfernt.", "All its views, cards and widgets will be removed.")) {
                            change { it.removePage(page.id) }
                        })
                    }
                }
            }
        }
    }
}
