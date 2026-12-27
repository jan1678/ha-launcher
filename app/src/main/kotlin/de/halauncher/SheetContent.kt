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
                            MdiButton("plus", "${entry.label} auf eine Ansicht legen", {
                                chooseSection(entry.label) { section ->
                                    val serial = env.repository.userSerial(entry.info.userHandle)
                                    change { it.addCard(section, Card.Shortcut(newId(), entry.info.`package`, entry.info.id, serial, entry.label)) }
                                    env.hint("Verknüpfung hinzugefügt")
                                }
                            })
                        },
                    ) { close(); env.repository.launchShortcut(entry.info) }
                }
                SheetAction("information-outline", "App-Info") { close(); env.repository.showInfo(app) }
                SheetAction("view-dashboard-edit", "Auf eine Ansicht legen") {
                    chooseSection(name) { section ->
                        change { it.addCard(section, Card.App(newId(), app.ref)) }
                        env.hint("$name hinzugefügt")
                    }
                }
                SheetAction("pencil", "Umbenennen") {
                    close()
                    env.ask(Dialog.Name("App umbenennen (leer = Originalname)", name) { text ->
                        change { it.updateApp(app.refs) { c -> c.copy(name = text.takeIf { t -> t.isNotBlank() && t != app.label }) } }
                    })
                }
                SheetAction("emoticon-outline", "Symbol ändern") {
                    env.show(Sheet.PickIcon { icon -> change { it.updateApp(app.refs) { c -> c.copy(icon = icon) } } })
                }
                val config = data.appConfig(app.refs)
                if (config.icon != null) {
                    SheetAction("restore", "Original-Symbol") { close(); change { it.updateApp(app.refs) { c -> c.copy(icon = null) } } }
                }
                val hidden = config.hidden
                SheetAction(if (hidden) "eye-outline" else "eye-off-outline", if (hidden) "Einblenden" else "Ausblenden") {
                    close()
                    change { it.updateApp(app.refs) { c -> c.copy(hidden = !hidden) } }
                    if (!hidden) env.hint("Ausgeblendet. Wieder einblenden in den Einstellungen.")
                }
                sheet.cardId?.let { cardId ->
                    SheetAction("close", "Aus dieser Ansicht entfernen") { close(); change { it.removeCard(cardId) } }
                }
                if (!app.isSystem) SheetAction("delete-outline", "Deinstallieren") { close(); env.repository.uninstall(app) }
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
                is Card.Latest -> "Neueste Benachrichtigungen" to null
                is Card.Entity -> (card.name ?: env.ha.states[card.entity]?.name ?: card.entity) to null
                is Card.Entities -> (card.title ?: "Entitäten") to null
            }
            SheetMenu(title) {
                if (card is Card.Folder) {
                    SheetAction("apps", "Apps auswählen") { env.show(Sheet.FolderApps(card.id)) }
                    SheetAction("pencil", "Umbenennen") {
                        close()
                        env.ask(Dialog.Name("Ordner umbenennen", card.title) { text ->
                            if (text.isNotEmpty()) change { it.updateCard(card.copy(title = text)) }
                        })
                    }
                    SheetAction("emoticon-outline", "Symbol ändern") {
                        env.show(Sheet.PickIcon { icon -> change { it.updateCard(card.copy(icon = icon)) } })
                    }
                }
                if (card is Card.Link) {
                    SheetAction("pencil", "Umbenennen") {
                        close()
                        env.ask(Dialog.Name("Link umbenennen", card.name) { text ->
                            if (text.isNotEmpty()) change { it.updateCard(card.copy(name = text)) }
                        })
                    }
                    SheetAction("open-in-new", "Adresse ändern") {
                        close()
                        env.ask(Dialog.Name("Adresse", card.url) { text ->
                            if (isWebUrl(text)) change { it.updateCard(card.copy(url = text)) }
                            else env.hint("Adresse mit http:// oder https:// angeben")
                        })
                    }
                    SheetAction("emoticon-outline", "Symbol ändern") {
                        env.show(Sheet.PickIcon { icon -> change { it.updateCard(card.copy(icon = icon)) } })
                    }
                }
                if (card is Card.Entity) {
                    SheetAction("information-outline", "Details") { env.show(Sheet.Entity(card.entity)) }
                    EntityKind.entries.filter { it != card.kind }.forEach { kind ->
                        SheetAction("view-grid-outline", "Als ${kind.label} darstellen") { close(); change { it.updateCard(card.copy(kind = kind)) } }
                    }
                    SheetAction("pencil", "Umbenennen") {
                        close()
                        env.ask(Dialog.Name("Name (leer = aus Home Assistant)", card.name.orEmpty()) { text ->
                            change { it.updateCard(card.copy(name = text.ifEmpty { null })) }
                        })
                    }
                    SheetAction("emoticon-outline", "Symbol ändern") {
                        env.show(Sheet.PickIcon { icon -> change { it.updateCard(card.copy(icon = icon)) } })
                    }
                }
                if (style != null) {
                    val other = if (style == CardStyle.ICON) CardStyle.TILE else CardStyle.ICON
                    SheetAction("view-grid-outline", if (other == CardStyle.TILE) "Als Kachel darstellen" else "Als Icon darstellen") {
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
                SheetAction("arrow-left", "Nach vorn") { change { it.shiftCard(card.id, -1) } }
                SheetAction("arrow-right", "Nach hinten") { change { it.shiftCard(card.id, 1) } }
                SheetAction("folder-move-outline", "In anderen Abschnitt") {
                    chooseSection("Verschieben nach") { section -> change { it.moveCardToSection(card.id, section) } }
                }
                SheetAction("delete-outline", "Von der Ansicht entfernen") { close(); change { it.removeCard(card.id) } }
            }
        }

        is Sheet.OpenFolder -> {
            val folder = data.card(sheet.cardId) as? Card.Folder ?: return
            val content = folder.apps.mapNotNull { byKey[it] }
            SheetTitle(folder.title)
            if (content.isEmpty()) {
                SheetAction("plus", "Apps auswählen") { env.show(Sheet.FolderApps(folder.id)) }
                Box(Modifier.height(32.dp))
            } else {
                LazyVerticalGrid(GridCells.Fixed(data.settings.iconsPerRow), Modifier.padding(horizontal = 12.dp).padding(bottom = 24.dp)) {
                    items(content, key = { it.key }) { app ->
                        IconCell(
                            data.image(app), data.label(app), data.settings.iconsPerRow,
                            badge = env.badges[app.owner()] ?: 0,
                            modifier = Modifier.height(IconCellHeight).clip(CardShape).combinedClickable(
                                onClick = { close(); env.repository.launch(app) },
                                onLongClick = { env.show(Sheet.AppMenu(app.ref, null)) },
                            ),
                        )
                    }
                }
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

        is Sheet.AddCard -> SheetMenu("Karte hinzufügen") {
            SheetAction("apps", "App") { env.show(Sheet.PickApp(sheet.sectionId)) }
            SheetAction("home-assistant", "Home-Assistant-Entität") { env.show(Sheet.PickEntity(sheet.sectionId)) }
            SheetAction("widgets-outline", "Android-Widget") { env.show(Sheet.PickWidget(sheet.sectionId)) }
            SheetAction("bell-outline", "Neueste Benachrichtigungen") {
                close()
                change { it.addCard(sheet.sectionId, Card.Latest(newId())) }
            }
            SheetAction("open-in-new", "Link") {
                close()
                env.ask(Dialog.Name("Adresse des Links", "https://") { url ->
                    if (!isWebUrl(url)) env.hint("Adresse mit http:// oder https:// angeben")
                    else env.ask(Dialog.Name("Name des Links", host(url)) { name ->
                        change { it.addCard(sheet.sectionId, Card.Link(newId(), url, name.ifEmpty { host(url) })) }
                    })
                })
            }
            SheetAction("folder-outline", "Ordner") {
                close()
                env.ask(Dialog.Name("Neuer Ordner", "Ordner") { text ->
                    val folder = Card.Folder(newId(), text.ifEmpty { "Ordner" })
                    change { it.addCard(sheet.sectionId, folder) }
                    env.show(Sheet.FolderApps(folder.id))
                })
            }
            Text(
                "Verknüpfungen: App lange drücken und bei der Verknüpfung auf + tippen.",
                Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                color = LocalHaColors.current.secondaryText,
            )
        }

        is Sheet.Entity -> EntityDetail(env.ha, sheet.entity, env.hint)

        is Sheet.PickEntity -> HaPicker("Entität suchen", env.ha::entities) { choice ->
            close()
            change { it.addCard(sheet.sectionId, Card.Entity(newId(), EntityKind.TILE, choice.id)) }
        }

        Sheet.PickDashboard -> HaPicker("Dashboard suchen", env.ha::dashboards) { choice ->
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
            SheetMenu("Abschnitt ${section.title}") {
                SheetAction("pencil", "Umbenennen") {
                    close()
                    env.ask(Dialog.Name("Abschnitt umbenennen", section.title) { text ->
                        change { it.updateSection(section.id) { s -> s.copy(title = text) } }
                    })
                }
                SheetAction("emoticon-outline", "Symbol ändern") {
                    env.show(Sheet.PickIcon { icon -> change { it.updateSection(section.id) { s -> s.copy(icon = icon) } } })
                }
                SheetAction("arrow-up", "Nach oben") { shift(-1) }
                SheetAction("arrow-down", "Nach unten") { shift(1) }
                SheetAction("delete-outline", "Abschnitt löschen") {
                    close()
                    if (section.cards.isEmpty()) {
                        change { it.removeSection(section.id) }
                    } else {
                        env.ask(Dialog.Confirm("Abschnitt löschen?", "Alle Karten darin werden von der Ansicht entfernt, auch Widgets.") {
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
            SheetMenu("Ansicht ${view.title}") {
                SheetAction("pencil", "Umbenennen") {
                    close()
                    env.ask(Dialog.Name("Ansicht umbenennen", view.title) { text ->
                        if (text.isNotEmpty()) change { it.updateView(view.id) { v -> v.copy(title = text) } }
                    })
                }
                SheetAction("arrow-left", "Nach links") { shift(-1) }
                SheetAction("arrow-right", "Nach rechts") { shift(1) }
                if (page.views.size > 1) {
                    SheetAction("delete-outline", "Ansicht löschen") {
                        close()
                        env.ask(Dialog.Confirm("Ansicht „${view.title}“ löschen?", "Abschnitte, Karten und Widgets darin werden entfernt.") {
                            change { it.removeView(view.id) }
                        })
                    }
                }
            }
        }

        is Sheet.PageMenu -> {
            val page = data.pages.firstOrNull { it.id == sheet.pageId } ?: return
            fun shift(by: Int) = change { it.copy(pages = it.pages.shifted(page, by)) }
            SheetMenu("Seite ${page.title}") {
                SheetAction("pencil", "Umbenennen") {
                    close()
                    env.ask(Dialog.Name("Seite umbenennen", page.title) { text ->
                        if (text.isNotEmpty()) change { it.updatePage(page.id) { p -> p.copy(title = text) } }
                    })
                }
                SheetAction("emoticon-outline", "Symbol ändern") {
                    env.show(Sheet.PickIcon { icon -> change { it.updatePage(page.id) { p -> p.copy(icon = icon) } } })
                }
                SheetAction("arrow-up", "In der Seitenleiste nach oben") { shift(-1) }
                SheetAction("arrow-down", "In der Seitenleiste nach unten") { shift(1) }
                if (data.pages.size > 1) {
                    SheetAction("delete-outline", "Seite löschen") {
                        close()
                        env.ask(Dialog.Confirm("Seite „${page.title}“ löschen?", "Alle Ansichten, Karten und Widgets darin werden entfernt.") {
                            change { it.removePage(page.id) }
                        })
                    }
                }
            }
        }
    }
}
