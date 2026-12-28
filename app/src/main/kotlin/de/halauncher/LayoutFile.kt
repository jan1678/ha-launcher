package de.halauncher

import org.snakeyaml.engine.v2.api.Dump
import org.snakeyaml.engine.v2.api.DumpSettings
import org.snakeyaml.engine.v2.common.FlowStyle

/** Liest und schreibt die Konfigurationsdatei (Version 3) und übernimmt Dateien der Version 2. */
object LayoutFile {
    /** [widgetIds] enthält Widget-Nummern aus einer alten Datei, je Karten-Kennung. */
    class Decoded(val layout: LayoutData, val version: Int, val widgetIds: Map<String, Int> = emptyMap())

    val HEADER get() = "# yaml-language-server: \$schema=./ha-launcher.schema.json\n" +
        tr(
            "# HA Launcher. Änderungen in der App schreiben diese Datei neu; eigene Kommentare gehen dabei verloren.\n",
            "# HA Launcher. Changes made in the app rewrite this file; your own comments are lost.\n",
        )

    private val styles = mapOf("icon" to CardStyle.ICON, "tile" to CardStyle.TILE)
    private val themes = ThemeMode.entries.associateBy { it.yaml }
    private val color = Regex("#[0-9a-fA-F]{6}")
    private val url = Regex("https?://[^/\\s?#@]+")
    private val entityId = Regex("[a-z0-9_]+\\.[a-z0-9_]+")
    private val entityKinds = EntityKind.entries.associateBy { it.yaml }

    // ---- Schreiben ----

    fun encode(layout: LayoutData): String {
        val root = linkedMapOf<String, Any>("version" to 3, "settings" to encodeSettings(layout.settings))
        if (layout.homeAssistant != HaConfig()) {
            root["homeassistant"] = linkedMapOf<String, Any>().apply {
                layout.homeAssistant.internalUrl?.let { put("internal_url", it) }
                layout.homeAssistant.externalUrl?.let { put("external_url", it) }
            }
        }
        if (layout.apps.isNotEmpty()) {
            root["apps"] = layout.apps.mapValues { (_, config) ->
                linkedMapOf<String, Any>().apply {
                    config.name?.let { put("name", it) }
                    config.icon?.let { put("icon", "mdi:$it") }
                    if (config.hidden) put("hidden", true)
                }
            }
        }
        fun content(page: Page): Map<String, Any> =
            if (page.path != null) linkedMapOf("path" to page.path)
            else linkedMapOf(
                "views" to page.views.map { view ->
                    linkedMapOf<String, Any>("title" to view.title).apply {
                        view.path?.let { put("path", it) }
                        put(
                            "sections",
                            view.sections.map { section ->
                                linkedMapOf(
                                    "title" to section.title,
                                    "icon" to "mdi:${section.icon}",
                                    "cards" to section.cards.map(::encodeCard),
                                )
                            },
                        )
                    }
                },
            )
        root["pages"] = layout.pages.map { page ->
            linkedMapOf<String, Any>("id" to page.id, "title" to page.title, "icon" to "mdi:${page.icon}").apply {
                if (page.hidden) put("hidden", true)
                putAll(content(page))
            }
        }
        val settings = DumpSettings.builder()
            .setDefaultFlowStyle(FlowStyle.BLOCK)
            .setIndent(2)
            .setIndicatorIndent(2)
            .setIndentWithIndicator(true)
            .setWidth(200)
            .build()
        return HEADER + Dump(settings).dumpToString(root)
    }

    private fun encodeSettings(s: Settings) = linkedMapOf<String, Any>().apply {
        put("theme", s.theme.yaml)
        put("title", s.title)
        put("user_name", s.userName)
        s.primaryColor?.let { put("primary_color", it) }
        s.accentColor?.let { put("accent_color", it) }
        s.startPage?.let { put("start_page", it) }
        put("icons_per_row", s.iconsPerRow)
        put("row_height", s.rowHeight)
        put("badges", s.badges)
        put("gestures", linkedMapOf("swipe_up_search" to s.swipeUpSearch, "swipe_right_sidebar" to s.swipeRightSidebar))
        put(
            "sidebar",
            linkedMapOf("apps" to s.showApps, "notifications" to s.showNotifications, "user" to s.showUser, "add_page" to s.showAddPage),
        )
        put("auto_sync", s.autoSync)
    }

    private fun encodeCard(card: Card): Any = when (card) {
        // Die häufigste Karte hat eine Kurzform: nur der Name der App.
        is Card.App -> if (card.style == CardStyle.ICON) card.app else linkedMapOf("type" to "app", "app" to card.app, "style" to "tile")
        is Card.Folder -> linkedMapOf(
            "type" to "folder", "title" to card.title, "icon" to "mdi:${card.icon}",
            "style" to card.style.name.lowercase(), "apps" to card.apps,
        )
        is Card.Shortcut -> linkedMapOf<String, Any>(
            "type" to "shortcut", "package" to card.packageName, "shortcut" to card.shortcutId, "label" to card.label,
            "style" to card.style.name.lowercase(),
        ).apply { if (card.user != 0L) put("profile", card.user) }
        is Card.Widget -> linkedMapOf<String, Any>(
            "type" to "widget", "id" to card.id, "provider" to card.provider, "columns" to card.columns, "rows" to card.rows,
        ).apply { if (card.user != 0L) put("profile", card.user) }
        is Card.Link -> linkedMapOf(
            "type" to "link", "name" to card.name, "url" to card.url, "icon" to "mdi:${card.icon}",
            "style" to card.style.name.lowercase(),
        )
        is Card.Latest -> linkedMapOf("type" to "notifications")
        is Card.Entity -> linkedMapOf<String, Any>("type" to card.kind.yaml, "entity" to card.entity).apply {
            card.name?.let { put("name", it) }
            card.icon?.let { put("icon", "mdi:$it") }
            if (card.entity.isEmpty()) remove("entity")
            if (card.kind == EntityKind.GAUGE) {
                put("min", number(card.min))
                put("max", number(card.max))
                card.severity?.let { put("severity", linkedMapOf("green" to number(it.green), "yellow" to number(it.yellow), "red" to number(it.red))) }
            }
            if (card.features.isNotEmpty()) put("features", card.features)
            card.tap?.let { put("tap_action", encodeAction(it)) }
        }
        is Card.Heading -> linkedMapOf<String, Any>("type" to "heading", "heading" to card.text).apply {
            card.icon?.let { put("icon", "mdi:$it") }
        }
        is Card.History -> linkedMapOf<String, Any>("type" to "history-graph").apply {
            card.title?.let { put("title", it) }
            put("hours_to_show", card.hours)
            put("entities", card.rows.map(::encodeRow))
        }
        is Card.Glance -> linkedMapOf<String, Any>("type" to "glance").apply {
            card.title?.let { put("title", it) }
            put("columns", card.columns)
            put("entities", card.rows.map(::encodeRow))
        }
        is Card.Weather -> linkedMapOf<String, Any>("type" to "weather-forecast", "entity" to card.entity).apply {
            card.name?.let { put("name", it) }
        }
        is Card.Chips -> linkedMapOf("type" to "chips", "chips" to card.chips.map(::encodeChip))
        is Card.Placed -> {
            val inner = encodeCard(card.inner)
            // Aus der Kurzform einer App wird dafür wieder die lange.
            val map = LinkedHashMap<Any?, Any?>(if (inner is Map<*, *>) inner else linkedMapOf("type" to "app", "app" to inner))
            if (card.visibility.isNotEmpty()) map["visibility"] = card.visibility.map(::encodeCondition)
            card.columns?.let { map["grid_options"] = linkedMapOf("columns" to it) }
            map
        }
        is Card.Entities -> linkedMapOf<String, Any>("type" to "entities").apply {
            card.title?.let { put("title", it) }
            put("entities", card.rows.map(::encodeRow))
        }
    }

    private fun encodeAction(action: HaAction) = linkedMapOf<String, Any>("action" to action.kind.yaml).apply {
        action.service?.let { put("perform_action", it) }
        action.target?.let { put("target", linkedMapOf("entity_id" to it)) }
        if (action.data.isNotEmpty()) put("data", action.data)
        action.path?.let { put(if (action.kind == ActionKind.URL) "url_path" else "navigation_path", it) }
        if (action.confirm) put("confirmation", true)
    }

    private fun encodeCondition(c: Condition) =
        linkedMapOf("condition" to "state", "entity" to c.entity, (if (c.negate) "state_not" else "state") to c.state)

    private fun encodeChip(chip: Chip) = linkedMapOf<String, Any>().apply {
        chip.entity?.let { put("entity", it) }
        chip.name?.let { put("name", it) }
        chip.icon?.let { put("icon", "mdi:$it") }
        chip.content?.let { put("content_info", it) }
        chip.tap?.let { put("tap_action", encodeAction(it)) }
        if (chip.visibility.isNotEmpty()) put("visibility", chip.visibility.map(::encodeCondition))
    }

    private fun number(value: Double): Any = if (value == value.toLong().toDouble()) value.toLong() else value

    private fun encodeRow(row: EntityRow): Any = if (row.name == null && row.icon == null) row.entity else {
        linkedMapOf<String, Any>("entity" to row.entity).apply {
            row.name?.let { put("name", it) }
            row.icon?.let { put("icon", "mdi:$it") }
        }
    }

    // ---- Lesen ----

    /**
     * Wirft [ConfigError], wenn der Text nicht als Konfiguration lesbar ist.
     * Für alte Dateien nennt [widgetProvider] zu einer Widget-Nummer den Widget-Typ und [appRef]
     * zu einer App-Angabe die heutige Schreibweise.
     */
    fun decode(
        text: String,
        widgetProvider: (Int) -> String? = { null },
        appRef: (String) -> String = { it },
    ): Decoded {
        val yaml = Yaml.parse(text)
        val version = yaml.entries().firstOrNull { it.first == "version" }?.second?.number()
            ?: yaml.fail(tr("Das Feld „version“ fehlt", "The field “version” is missing"))
        return when (version) {
            2 -> migrate(yaml, widgetProvider, appRef)
            3 -> decode3(yaml)
            else -> yaml.fail(tr("Unbekannte Version $version", "Unknown version $version"))
        }
    }

    private fun decode3(yaml: Yaml): Decoded {
        val root = yaml.fields("version", "settings", "homeassistant", "apps", "pages")
        val pageIds = HashSet<String>()
        val widgetIds = HashSet<String>()
        val pagesNode = root.need("pages")
        // Fehlende Kennungen werden aus der Position gebildet, damit gleicher Text gleiche Daten ergibt.
        val pages = pagesNode.list().mapIndexed { p, pageNode ->
            val page = pageNode.fields("id", "title", "icon", "views", "path", "hidden")
            val pageId = page["id"]?.text() ?: "seite-${p + 1}"
            if (!pageIds.add(pageId)) pageNode.fail(tr("Die Seiten-Kennung „$pageId“ kommt doppelt vor", "The page id “$pageId” appears twice"))
            val hidden = page["hidden"]?.bool() ?: false
            page["path"]?.let { node ->
                if (page["views"] != null) node.fail(tr("Eine Seite hat entweder „path“ oder „views“", "A page has either “path” or “views”"))
                val path = node.text()
                if (!path.startsWith("/") || path.startsWith("//")) node.fail(tr("Der Pfad beginnt mit einem /, z. B. /lovelace/0", "The path starts with a /, e.g. /lovelace/0"))
                return@mapIndexed Page(pageId, page.need("title").text(), page["icon"]?.icon() ?: "view-dashboard", emptyList(), path, hidden)
            }
            val viewsNode = page.need("views")
            val views = viewsNode.list().mapIndexed { v, viewNode ->
                val view = viewNode.fields("title", "sections", "path")
                val viewId = "$pageId/$v"
                val sections = view["sections"]?.list().orEmpty().mapIndexed { s, sectionNode ->
                    val section = sectionNode.fields("title", "icon", "cards")
                    val sectionId = "$viewId/$s"
                    val cards = section["cards"]?.list().orEmpty().mapIndexed { c, node ->
                        decodeCard(node, "$sectionId/$c", widgetIds)
                    }
                    Section(sectionId, section.need("title").text(), section["icon"]?.icon() ?: "star", cards)
                }
                ViewDef(viewId, view.need("title").text(), sections, view["path"]?.text())
            }
            if (views.isEmpty()) viewsNode.fail(tr("Jede Seite braucht mindestens eine Ansicht", "Every page needs at least one view"))
            Page(pageId, page.need("title").text(), page["icon"]?.icon() ?: "view-dashboard", views, hidden = hidden)
        }
        if (pages.isEmpty()) pagesNode.fail(tr("Es braucht mindestens eine Seite", "At least one page is required"))

        val apps = root["apps"]?.entries().orEmpty().associate { (ref, node) ->
            val app = node.fields("name", "icon", "hidden")
            ref to AppConfig(app["name"]?.text(), app["icon"]?.icon(), app["hidden"]?.bool() ?: false)
        }
        val settings = root["settings"]?.let { decodeSettings(it, pageIds) } ?: Settings()
        val ha = root["homeassistant"]?.fields("internal_url", "external_url")
        fun url(name: String) = ha?.get(name)?.let { node ->
            node.text().trim().trimEnd('/').also {
                if (!url.matches(it)) node.fail(tr("Adresse in der Form http://host:8123 angeben", "Enter the address as http://host:8123"))
            }
        }
        ha?.get("external_url")?.let { if (!it.text().startsWith("https://")) it.fail(tr("external_url muss mit https:// beginnen", "external_url must start with https://")) }
        return Decoded(LayoutData(pages, apps, settings, HaConfig(url("internal_url"), url("external_url"))), 3)
    }

    private fun Yaml.icon() = text().removePrefix("mdi:")

    private fun Yaml.entityId() = text().also { if (!entityId.matches(it)) fail(tr("Entität in der Form light.kueche angeben", "Enter the entity as light.kitchen")) }

    private fun Yaml.color() = text().also { if (!color.matches(it)) fail(tr("Farben in der Form \"#009ac7\" angeben", "Enter colors as \"#009ac7\"")) }

    private fun decodeSettings(yaml: Yaml, pageIds: Set<String>): Settings {
        val s = yaml.fields(
            "theme", "title", "user_name", "primary_color", "accent_color", "start_page", "icons_per_row",
            "row_height", "badges", "gestures", "sidebar", "auto_sync",
        )
        val gestures = s["gestures"]?.fields("swipe_up_search", "swipe_right_sidebar")
        val sidebar = s["sidebar"]?.fields("apps", "notifications", "user", "add_page")
        val default = Settings()
        return Settings(
            theme = s["theme"]?.oneOf(themes) ?: default.theme,
            title = s["title"]?.text() ?: default.title,
            userName = s["user_name"]?.text() ?: default.userName,
            primaryColor = s["primary_color"]?.color(),
            accentColor = s["accent_color"]?.color(),
            startPage = s["start_page"]?.let { node ->
                node.text().also { if (it !in pageIds) node.fail(tr("Es gibt keine Seite mit der Kennung „$it“", "There is no page with the id “$it”")) }
            },
            iconsPerRow = s["icons_per_row"]?.let { node ->
                node.number().also { if (it !in listOf(3, 4, 6)) node.fail(tr("Erlaubt sind 3, 4 oder 6", "Allowed are 3, 4 or 6")) }
            } ?: default.iconsPerRow,
            rowHeight = s["row_height"]?.number(48..80) ?: default.rowHeight,
            badges = s["badges"]?.bool() ?: default.badges,
            swipeUpSearch = gestures?.get("swipe_up_search")?.bool() ?: default.swipeUpSearch,
            swipeRightSidebar = gestures?.get("swipe_right_sidebar")?.bool() ?: default.swipeRightSidebar,
            showApps = sidebar?.get("apps")?.bool() ?: default.showApps,
            showNotifications = sidebar?.get("notifications")?.bool() ?: default.showNotifications,
            showUser = sidebar?.get("user")?.bool() ?: default.showUser,
            showAddPage = sidebar?.get("add_page")?.bool() ?: default.showAddPage,
            autoSync = s["auto_sync"]?.bool() ?: default.autoSync,
        )
    }

    private fun decodeAction(node: Yaml): HaAction {
        val f = node.fields("action", "perform_action", "service", "target", "data", "service_data", "navigation_path", "url_path", "confirmation")
        val kinds = ActionKind.entries.associateBy { it.yaml } + ("call-service" to ActionKind.PERFORM)
        val kind = f.need("action").oneOf(kinds)
        val service = (f["perform_action"] ?: f["service"])?.let { s -> s.text().also { if (!entityId.matches(it)) s.fail(tr("Dienst in der Form light.turn_on angeben", "Enter the action as light.turn_on")) } }
        if (kind == ActionKind.PERFORM && service == null) node.fail(tr("Das Feld „perform_action“ fehlt", "The field “perform_action” is missing"))
        val path = when (kind) {
            ActionKind.URL -> f.need("url_path").text().also { if (!isWebUrl(it)) f.need("url_path").fail(tr("Adresse mit http:// oder https:// angeben", "Enter an address with http:// or https://")) }
            ActionKind.NAVIGATE -> f.need("navigation_path").text().also { if (!it.startsWith("/") || it.startsWith("//")) f.need("navigation_path").fail(tr("Der Pfad beginnt mit einem /, z. B. /lovelace/0", "The path starts with a /, e.g. /lovelace/0")) }
            else -> null
        }
        @Suppress("UNCHECKED_CAST")
        val data = ((f["data"] ?: f["service_data"])?.let { it.entries(); it.value() } as Map<String, Any>?).orEmpty()
        return HaAction(
            kind, service, f["target"]?.fields("entity_id")?.need("entity_id")?.entityId(), data, path,
            f["confirmation"]?.bool() ?: false,
        )
    }

    private fun decodeConditions(node: Yaml) = node.list().map { item ->
        val f = item.fields("condition", "entity", "state", "state_not")
        f["condition"]?.let { if (it.text() != "state") it.fail(tr("Nur die Bedingung „state“ wird unterstützt", "Only the condition “state” is supported")) }
        val not = f["state_not"]
        Condition(f.need("entity").entityId(), (not ?: f.need("state")).text(), not != null)
    }

    private fun decodeRows(node: Yaml) = node.list().map { row ->
        if (row.isText) EntityRow(row.entityId()) else {
            val r = row.fields("entity", "name", "icon")
            EntityRow(r.need("entity").entityId(), r["name"]?.text(), r["icon"]?.icon())
        }
    }

    private fun decodeCard(node: Yaml, position: String, widgetIds: MutableSet<String>): Card {
        if (node.isText) return Card.App(position, node.text())
        val entries = node.entries().toMap()
        val visibility = entries["visibility"]?.let(::decodeConditions).orEmpty()
        val columns = entries["grid_options"]?.fields("columns")?.get("columns")?.number(1..12)
        val card = decodeContent(node.without(setOf("visibility", "grid_options")), position, widgetIds)
        return if (visibility.isEmpty() && columns == null) card else Card.Placed(card, visibility, columns)
    }

    private fun decodeContent(node: Yaml, position: String, widgetIds: MutableSet<String>): Card {
        val type = node.entries().firstOrNull { it.first == "type" }?.second ?: node.fail(tr("Das Feld „type“ fehlt", "The field “type” is missing"))
        return when (type.text()) {
            "app" -> {
                val f = node.fields("type", "app", "style")
                Card.App(position, f.need("app").text(), f["style"]?.oneOf(styles) ?: CardStyle.ICON)
            }
            "folder" -> {
                val f = node.fields("type", "title", "icon", "style", "apps")
                Card.Folder(
                    position, f.need("title").text(), f["icon"]?.icon() ?: "folder",
                    f["apps"]?.list().orEmpty().map { it.text() }, f["style"]?.oneOf(styles) ?: CardStyle.ICON,
                )
            }
            "shortcut" -> {
                val f = node.fields("type", "package", "shortcut", "label", "style", "profile")
                Card.Shortcut(
                    position, f.need("package").text(), f.need("shortcut").text(), f["profile"]?.number()?.toLong() ?: 0,
                    f.need("label").text(), f["style"]?.oneOf(styles) ?: CardStyle.TILE,
                )
            }
            "link" -> {
                val f = node.fields("type", "name", "url", "icon", "style")
                val url = f.need("url").text()
                if (!isWebUrl(url)) f.need("url").fail(tr("Adresse mit http:// oder https:// angeben", "Enter an address with http:// or https://"))
                Card.Link(position, url, f.need("name").text(), f["icon"]?.icon() ?: "open-in-new", f["style"]?.oneOf(styles) ?: CardStyle.TILE)
            }
            "widget" -> {
                val f = node.fields("type", "id", "provider", "columns", "rows", "profile")
                val id = f["id"]?.text() ?: "widget@$position"
                if (!widgetIds.add(id)) node.fail(tr("Die Widget-Kennung „$id“ kommt doppelt vor", "The widget id “$id” appears twice"))
                Card.Widget(
                    id, f.need("provider").text(), f["columns"]?.number(1..12) ?: 12, f["rows"]?.number(1..9) ?: 3,
                    f["profile"]?.number()?.toLong() ?: 0,
                )
            }
            "notifications" -> {
                node.fields("type")
                Card.Latest(position)
            }
            "tile", "button", "gauge", "entity" -> {
                val kind = type.oneOf(entityKinds)
                val common = arrayOf("type", "entity", "name", "icon", "tap_action")
                val f = when (kind) {
                    EntityKind.GAUGE -> node.fields(*common, "min", "max", "severity")
                    EntityKind.TILE -> node.fields(*common, "features")
                    else -> node.fields(*common)
                }
                val tap = f["tap_action"]?.let(::decodeAction)
                // Ein Button darf auch nur eine Aktion auslösen.
                val entity = if (kind == EntityKind.BUTTON && tap != null) f["entity"]?.entityId().orEmpty() else f.need("entity").entityId()
                val features = f["features"]?.list().orEmpty().map { item ->
                    val name = if (item.isText) item.text() else item.fields("type").need("type").text()
                    if (name !in TILE_FEATURES) item.fail(tr("Erlaubt sind: ${TILE_FEATURES.joinToString()}", "Allowed: ${TILE_FEATURES.joinToString()}"))
                    name
                }
                val severity = f["severity"]?.fields("green", "yellow", "red")?.let {
                    Severity(it.need("green").decimal(), it.need("yellow").decimal(), it.need("red").decimal())
                }
                Card.Entity(
                    position, kind, entity, f["name"]?.text(), f["icon"]?.icon(),
                    f["min"]?.decimal() ?: 0.0, f["max"]?.decimal() ?: 100.0, features, tap, severity,
                )
            }
            "entities" -> {
                val f = node.fields("type", "title", "entities")
                Card.Entities(position, f["title"]?.text(), decodeRows(f.need("entities")))
            }
            "heading" -> {
                val f = node.fields("type", "heading", "icon")
                Card.Heading(position, f.need("heading").text(), f["icon"]?.icon())
            }
            "history-graph" -> {
                val f = node.fields("type", "title", "entities", "hours_to_show")
                Card.History(position, f["title"]?.text(), decodeRows(f.need("entities")), f["hours_to_show"]?.number(1..168) ?: 24)
            }
            "glance" -> {
                val f = node.fields("type", "title", "entities", "columns")
                Card.Glance(position, f["title"]?.text(), decodeRows(f.need("entities")), f["columns"]?.number(1..6) ?: 4)
            }
            "weather-forecast" -> {
                val f = node.fields("type", "entity", "name")
                Card.Weather(position, f.need("entity").entityId(), f["name"]?.text())
            }
            "chips" -> {
                val f = node.fields("type", "chips")
                Card.Chips(
                    position,
                    f.need("chips").list().map { item ->
                        val c = item.fields("entity", "name", "icon", "content_info", "tap_action", "visibility")
                        val content = c["content_info"]?.let { node -> node.oneOf(CHIP_CONTENTS.associateWith { it }) }
                        val entity = c["entity"]?.entityId()
                        val name = c["name"]?.text()
                        val icon = c["icon"]?.icon()
                        if (entity == null && name == null && icon == null) item.fail(tr("Ein Chip braucht „entity“, „name“ oder „icon“", "A chip needs “entity”, “name” or “icon”"))
                        Chip(entity, name, icon, c["tap_action"]?.let(::decodeAction), c["visibility"]?.let(::decodeConditions).orEmpty(), content)
                    },
                )
            }
            else -> type.fail(tr("Unbekannter Kartentyp. Erlaubt: $CARD_TYPES", "Unknown card type. Allowed: $CARD_TYPES"))
        }
    }

    private const val CARD_TYPES = "app, folder, shortcut, link, widget, notifications, tile, button, gauge, entity, entities, glance, heading, history-graph, weather-forecast, chips"

    /** Version 2 speicherte Widget-Nummern und getrennte Listen für Namen, Symbole und Ausgeblendetes. */
    private fun migrate(yaml: Yaml, widgetProvider: (Int) -> String?, appRef: (String) -> String): Decoded {
        val root = yaml.fields("version", "pages", "hidden", "names", "icons")
        val widgetIds = LinkedHashMap<String, Int>()
        fun ref(old: String) = appRef(old.removeSuffix("#0"))

        val pages = root.need("pages").list().map { pageNode ->
            val page = pageNode.fields("id", "title", "icon", "views")
            val views = page.need("views").list().map { viewNode ->
                val view = viewNode.fields("id", "title", "sections")
                val sections = view["sections"]?.list().orEmpty().map { sectionNode ->
                    val section = sectionNode.fields("id", "title", "icon", "cards")
                    val cards = section["cards"]?.list().orEmpty().mapNotNull { node ->
                        val c = node.entries().toMap()
                        fun text(name: String) = c[name]?.text() ?: node.fail(tr("Das Feld „$name“ fehlt", "The field “$name” is missing"))
                        val id = c["id"]?.text() ?: newId()
                        val style = c["style"]?.oneOf(styles)
                        when (text("type")) {
                            "app" -> Card.App(id, ref(text("app")), style ?: CardStyle.ICON)
                            "folder" -> Card.Folder(
                                id, text("title"), text("icon"), c["apps"]?.list().orEmpty().map { ref(it.text()) },
                                style ?: CardStyle.ICON,
                            )
                            "shortcut" -> Card.Shortcut(
                                id, text("package"), text("shortcut"), text("user").toLong(), text("label"), style ?: CardStyle.TILE,
                            )
                            "widget" -> {
                                val number = text("widget_id").toInt()
                                widgetProvider(number)?.let { provider ->
                                    widgetIds[id] = number
                                    Card.Widget(id, provider, text("columns").toInt(), text("rows").toInt())
                                }
                            }
                            "notifications" -> Card.Latest(id)
                            else -> null
                        }
                    }
                    Section(section.need("id").text(), section.need("title").text(), section.need("icon").text(), cards)
                }
                ViewDef(view.need("id").text(), view.need("title").text(), sections)
            }
            Page(page.need("id").text(), page.need("title").text(), page.need("icon").text(), views)
        }

        val hidden = root["hidden"]?.list().orEmpty().map { ref(it.text()) }.toSet()
        val names = root["names"]?.entries().orEmpty().associate { ref(it.first) to it.second.text() }
        val icons = root["icons"]?.entries().orEmpty().associate { ref(it.first) to it.second.text() }
        val apps = (hidden + names.keys + icons.keys).associateWith { AppConfig(names[it], icons[it], it in hidden) }
        return Decoded(LayoutData(pages, apps), 2, widgetIds)
    }
}
