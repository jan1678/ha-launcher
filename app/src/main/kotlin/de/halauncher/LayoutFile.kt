package de.halauncher

import org.snakeyaml.engine.v2.api.Dump
import org.snakeyaml.engine.v2.api.DumpSettings
import org.snakeyaml.engine.v2.api.Load
import org.snakeyaml.engine.v2.api.LoadSettings
import org.snakeyaml.engine.v2.common.FlowStyle

/** Liest und schreibt die layout.yaml (Version 2) und übernimmt Dateien der Version 1. */
object LayoutFile {
    fun encode(layout: LayoutData): String {
        val root = linkedMapOf<String, Any>(
            "version" to 2,
            "pages" to layout.pages.map { page ->
                linkedMapOf(
                    "id" to page.id,
                    "title" to page.title,
                    "icon" to page.icon,
                    "views" to page.views.map { view ->
                        linkedMapOf(
                            "id" to view.id,
                            "title" to view.title,
                            "sections" to view.sections.map { section ->
                                linkedMapOf(
                                    "id" to section.id,
                                    "title" to section.title,
                                    "icon" to section.icon,
                                    "cards" to section.cards.map(::encodeCard),
                                )
                            },
                        )
                    },
                )
            },
            "hidden" to layout.hidden.toList(),
            // Kopien, damit zwei leere Listen nicht als YAML-Verweis (&id001) geschrieben werden.
            "names" to LinkedHashMap(layout.names),
            "icons" to LinkedHashMap(layout.icons),
        )
        val settings = DumpSettings.builder().setDefaultFlowStyle(FlowStyle.BLOCK).build()
        return Dump(settings).dumpToString(root)
    }

    private fun encodeCard(card: Card): Map<String, Any> = when (card) {
        is Card.App -> linkedMapOf("type" to "app", "id" to card.id, "app" to card.app, "style" to card.style.name.lowercase())
        is Card.Folder -> linkedMapOf(
            "type" to "folder", "id" to card.id, "title" to card.title, "icon" to card.icon,
            "style" to card.style.name.lowercase(), "apps" to card.apps,
        )
        is Card.Shortcut -> linkedMapOf(
            "type" to "shortcut", "id" to card.id, "package" to card.packageName, "shortcut" to card.shortcutId,
            "user" to card.user, "label" to card.label, "style" to card.style.name.lowercase(),
        )
        is Card.Latest -> linkedMapOf("type" to "notifications", "id" to card.id)
        is Card.Widget -> linkedMapOf(
            "type" to "widget", "id" to card.id, "widget_id" to card.widgetId, "columns" to card.columns, "rows" to card.rows,
        )
    }

    /** Wirft eine Ausnahme, wenn der Text nicht als Layout lesbar ist. */
    fun decode(text: String): LayoutData {
        val root = Load(LoadSettings.builder().build()).loadFromString(text).asMap()
        return when (val version = root["version"]) {
            1 -> migrate(root)
            2 -> LayoutData(
                pages = root.list("pages").map { p ->
                    val page = p.asMap()
                    Page(
                        page.text("id"), page.text("title"), page.text("icon"),
                        page.list("views").map { v ->
                            val view = v.asMap()
                            ViewDef(
                                view.text("id"), view.text("title"),
                                view.list("sections").map { s ->
                                    val section = s.asMap()
                                    Section(
                                        section.text("id"), section.text("title"), section.text("icon"),
                                        section.list("cards").map { decodeCard(it.asMap()) },
                                    )
                                },
                            )
                        },
                    )
                },
                hidden = root.list("hidden").map { it.toString() }.toSet(),
                names = root.strings("names"),
                icons = root.strings("icons"),
            ).also { require(it.pages.isNotEmpty() && it.pages.all { p -> p.views.isNotEmpty() }) { "Seite ohne Ansicht" } }
            else -> error("Unbekannte Version $version")
        }
    }

    private fun decodeCard(card: Map<*, *>): Card {
        fun style(default: CardStyle) = CardStyle.entries.firstOrNull { it.name.equals(card["style"]?.toString(), true) } ?: default
        val id = card["id"]?.toString() ?: newId()
        return when (val type = card.text("type")) {
            "app" -> Card.App(id, card.text("app"), style(CardStyle.ICON))
            "folder" -> Card.Folder(id, card.text("title"), card.text("icon"), card.list("apps").map { it.toString() }, style(CardStyle.ICON))
            "shortcut" -> Card.Shortcut(
                id, card.text("package"), card.text("shortcut"), card.number("user"), card.text("label"), style(CardStyle.TILE),
            )
            "notifications" -> Card.Latest(id)
            "widget" -> Card.Widget(id, card.number("widget_id").toInt(), card.number("columns").toInt(), card.number("rows").toInt())
            else -> error("Unbekannter Kartentyp $type")
        }
    }

    /** Version 1 hatte feste Seiten mit je einer App- und Widgetliste pro Ansicht. */
    private fun migrate(root: Map<*, *>): LayoutData {
        val apps = root["views"] as? Map<*, *> ?: emptyMap<Any, Any>()
        val widgets = root["widgets"] as? Map<*, *> ?: emptyMap<Any, Any>()
        fun view(oldId: String, title: String): ViewDef {
            val id = oldId.substringAfter('/')
            val widgetCards = widgets.list(oldId).map {
                val widget = it.asMap()
                Card.Widget(newId(), widget.number("id").toInt(), widget.number("columns").toInt(), widget.number("rows").toInt())
            }
            val appCards = apps.list(oldId).map { Card.App(newId(), it.toString()) }
            val sections = listOfNotNull(
                widgetCards.takeIf { it.isNotEmpty() }?.let { Section("$id-widgets", "Widgets", "widgets-outline", it) },
                Section("$id-favoriten", "Favoriten", "star", appCards),
            )
            return ViewDef(id, title, sections)
        }
        return LayoutData(
            listOf(
                Page(
                    "zuhause", "Zuhause", "home",
                    listOf(view("zuhause/start", "Start"), view("zuhause/medien", "Medien"), view("zuhause/unterwegs", "Unterwegs")),
                ),
                Page("arbeit", "Arbeit", "briefcase", listOf(view("arbeit/buero", "Büro"))),
            ),
        )
    }

    private fun Any?.asMap(): Map<*, *> = this as? Map<*, *> ?: error("Abschnitt erwartet, gefunden: $this")
    private fun Map<*, *>.list(key: String): List<Any?> = this[key] as? List<Any?> ?: emptyList()
    private fun Map<*, *>.text(key: String): String = this[key]?.toString() ?: error("Feld '$key' fehlt")
    private fun Map<*, *>.number(key: String): Long = (this[key] as? Number)?.toLong() ?: error("Zahl '$key' fehlt")
    private fun Map<*, *>.strings(key: String): Map<String, String> =
        (this[key] as? Map<*, *>).orEmpty().entries.associate { it.key.toString() to it.value.toString() }
}
