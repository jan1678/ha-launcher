package de.halauncher

import org.json.JSONArray
import org.json.JSONObject

/**
 * Wandelt ein HA-Dashboard in native Karten um, einschließlich der gängigen Mushroom-Karten.
 * Was sich nicht darstellen lässt, wird gezählt statt stillschweigend übergangen.
 */
class HaImport(private val dashboard: String) {
    val skipped = sortedMapOf<String, Int>()
    private val entityId = Regex("[a-z0-9_]+\\.[a-z0-9_]+")
    private val serviceName = entityId

    /** Titel aller Ansichten, in der Reihenfolge des Dashboards. */
    fun viewTitles(config: JSONObject): List<String> = config.optJSONArray("views").objects()
        .mapIndexed { i, view -> view.text("title") ?: view.text("path") ?: tr("Ansicht ${i + 1}", "View ${i + 1}") }

    /** [only] wählt eine einzelne Ansicht, sonst kommen alle. */
    fun views(config: JSONObject, only: Int? = null): List<ViewDef> {
        val titles = viewTitles(config)
        return config.optJSONArray("views").objects().mapIndexedNotNull { i, view ->
            if (only != null && i != only) null else view(view, titles[i], view.text("path") ?: i.toString())
        }
    }

    private fun view(view: JSONObject, title: String, path: String): ViewDef {
        val sections = mutableListOf<Section>()
        fun section(name: String, all: List<Card>) {
            // Eine Überschrift, unter der nichts übrig blieb, wäre nur eine leere Zeile.
            val cards = all.filterIndexed { i, card -> card !is Card.Heading || all.getOrNull(i + 1)?.let { it !is Card.Heading } == true }
            // Eine führende Überschrift wird zum Titel des Abschnitts.
            val heading = cards.firstOrNull() as? Card.Heading
            val rest = if (heading == null) cards else cards.drop(1)
            if (rest.isNotEmpty()) sections += Section(newId(), heading?.text ?: name, heading?.icon ?: "view-dashboard-outline", rest)
        }

        val badges = view.optJSONArray("badges").items().mapNotNull { badge ->
            when (badge) {
                is String -> badge.takeIf(entityId::matches)?.let { Chip(it) }
                is JSONObject -> badge.entity()?.let { entity ->
                    val visibility = conditions(badge.optJSONArray("visibility")) ?: return@let null
                    val content = "name-state".takeIf { badge.optBoolean("show_name") }
                    Chip(entity, badge.text("name"), badge.icon(), action(badge, entity), visibility, content)
                }
                else -> null
            }
        }

        view.optJSONArray("sections").objects().forEach { part ->
            section(part.text("title").orEmpty(), part.optJSONArray("cards").objects().flatMap { cards(it) })
        }
        // Ansichten ohne „sections“: Jeder Stapel mit eigener Überschrift bildet einen Abschnitt.
        val loose = mutableListOf<Card>()
        view.optJSONArray("cards").objects().forEach { card ->
            val converted = cards(card)
            if (converted.firstOrNull() is Card.Heading && converted.size > 1) {
                section("", loose.toList())
                loose.clear()
                section("", converted)
            } else {
                loose += converted
            }
        }
        section("", loose)
        // Die Abzeichen der Ansicht stehen ganz oben, ohne eigenen Abschnitt.
        if (badges.isNotEmpty()) {
            val chips = Card.Chips(newId(), badges)
            val first = sections.firstOrNull()
            if (first == null) sections += Section(newId(), "", "view-dashboard-outline", listOf(chips))
            else sections[0] = first.copy(cards = listOf(chips) + first.cards)
        }
        return ViewDef(newId(), title, sections, "/$dashboard/$path")
    }

    private fun skip(type: String): List<Card> {
        skipped.merge(type, 1, Int::plus)
        return emptyList()
    }

    /** Eine Karte mit ihren Kindern als flache Liste nativer Karten. */
    private fun cards(card: JSONObject, width: Int? = null): List<Card> {
        val type = card.optString("type").removePrefix("custom:")
        val visibility = conditions(card.optJSONArray("visibility")) ?: return skip(tr("$type (Bedingung)", "$type (condition)"))
        val converted: List<Card> = when (type) {
            "vertical-stack" -> card.children(width)
            "horizontal-stack" -> card.children(columnsFor(card.optJSONArray("cards")?.length() ?: 1, width))
            "grid" -> card.children(columnsFor(card.optInt("columns", 3), width))
            "stack-in-card" -> card.children(
                if (card.optString("mode") == "horizontal") columnsFor(card.optJSONArray("cards")?.length() ?: 1, width) else width,
            )
            "conditional" -> {
                val own = conditions(card.optJSONArray("conditions")) ?: return skip(tr("$type (Bedingung)", "$type (condition)"))
                val inner = card.optJSONObject("card") ?: return skip(type)
                return cards(inner, width).map { place(it, visibility + own, null) }
            }
            else -> listOfNotNull(single(type, card)).ifEmpty { if (type in SILENT) emptyList() else skip(type) }
        }
        val columns = width.takeUnless { type in CONTAINERS }
            ?: card.optJSONObject("grid_options")?.optInt("columns")?.takeIf { it in 1..12 }
        return converted.map { place(it, visibility, columns) }
    }

    private fun JSONObject.children(width: Int?) = optJSONArray("cards").objects().flatMap { cards(it, width) }

    /** Breite im 12er-Raster für [perRow] Karten nebeneinander, mindestens ein Viertel. */
    private fun columnsFor(perRow: Int, outer: Int?) = ((outer ?: 12) / perRow.coerceAtLeast(1)).coerceAtLeast(3)

    private fun place(card: Card, visibility: List<Condition>, columns: Int?): Card {
        // Überschriften und Listen behalten die volle Breite.
        val width = columns.takeUnless { card is Card.Heading || card is Card.Chips || card is Card.Entities }
        val old = card as? Card.Placed
        val allVisibility = old?.visibility.orEmpty() + visibility
        val allColumns = old?.columns ?: width
        return if (allVisibility.isEmpty() && allColumns == null) card else Card.Placed(card.content, allVisibility, allColumns)
    }

    private fun single(type: String, card: JSONObject): Card? {
        val entity = card.entity()
        val name = card.text("name")
        fun tile(features: List<String> = emptyList()) = entity?.let {
            Card.Entity(newId(), EntityKind.TILE, it, name, card.icon(), features = features, tap = action(card, it))
        }
        return when (type) {
            "tile" -> tile(card.optJSONArray("features").objects().map { it.optString("type") }.filter { it in TILE_FEATURES })
            "button" -> {
                val tap = action(card, entity)
                if (entity == null && tap == null) null
                else Card.Entity(newId(), EntityKind.BUTTON, entity.orEmpty(), name, card.icon(), tap = tap)
            }
            "gauge" -> entity?.let {
                val severity = card.optJSONObject("severity")?.let { s ->
                    Severity(s.optDouble("green"), s.optDouble("yellow"), s.optDouble("red"))
                        .takeIf { !it.green.isNaN() && !it.yellow.isNaN() && !it.red.isNaN() }
                }
                Card.Entity(
                    newId(), EntityKind.GAUGE, it, name, null, card.optDouble("min", 0.0), card.optDouble("max", 100.0),
                    tap = action(card, it), severity = severity,
                )
            }
            "entity", "sensor" -> entity?.let { Card.Entity(newId(), EntityKind.ENTITY, it, name, card.icon(), tap = action(card, it)) }
            "light" -> tile(listOf("light-brightness"))
            "thermostat" -> tile(listOf("target-temperature"))
            "media-control" -> tile(listOf("media-player-playback"))
            "mushroom-light-card" -> tile(listOfNotNull("light-brightness".takeIf { card.optBoolean("show_brightness_control") }))
            "mushroom-cover-card" -> tile(
                listOfNotNull(
                    "cover-open-close".takeIf { card.optBoolean("show_buttons_control") },
                    "cover-position".takeIf { card.optBoolean("show_position_control") },
                ),
            )
            "mushroom-fan-card" -> tile(listOfNotNull("fan-speed".takeIf { card.optBoolean("show_percentage_control") }))
            "mushroom-media-player-card" -> tile(
                listOfNotNull(
                    "media-player-playback".takeIf { card.has("media_controls") },
                    "media-player-volume-slider".takeIf { card.has("volume_controls") },
                ),
            )
            "mushroom-climate-card" -> tile(listOf("target-temperature"))
            "mushroom-entity-card", "mushroom-person-card", "mushroom-lock-card", "mushroom-vacuum-card",
            "mushroom-alarm-control-panel-card", "mushroom-select-card", "mushroom-number-card", "mushroom-update-card",
            -> tile()
            "mushroom-title-card" -> (card.text("title") ?: card.text("subtitle"))?.let { Card.Heading(newId(), it) }
            // Vorlagen rechnet der Launcher nicht aus; feste Texte übernimmt er.
            "mushroom-template-card" -> {
                val primary = card.text("primary")
                when {
                    entity != null -> Card.Entity(newId(), EntityKind.TILE, entity, primary, card.icon(), tap = action(card, entity))
                    primary != null && !card.has("secondary") -> Card.Heading(newId(), primary, card.icon())
                    else -> null
                }
            }
            "mushroom-chips-card" -> card.optJSONArray("chips").objects().mapNotNull(::chip)
                .takeIf { it.isNotEmpty() }?.let { Card.Chips(newId(), it) }
            "heading" -> card.text("heading")?.let { Card.Heading(newId(), it, card.icon()) }
            "entities" -> rows(card.optJSONArray("entities")).takeIf { it.isNotEmpty() }
                ?.let { Card.Entities(newId(), card.text("title"), it) }
            "glance" -> rows(card.optJSONArray("entities")).takeIf { it.isNotEmpty() }
                ?.let { Card.Glance(newId(), card.text("title"), it, card.optInt("columns", minOf(it.size, 4)).coerceIn(1, 6)) }
            "history-graph", "mini-graph-card" -> history(card, rows(card.optJSONArray("entities")), card.optInt("hours_to_show", 24))
            "apexcharts-card" -> {
                val span = card.text("graph_span").orEmpty()
                val number = span.dropLast(1).toIntOrNull()
                val hours = when {
                    number == null -> 24
                    span.endsWith("h") -> number
                    span.endsWith("d") -> number * 24
                    else -> 24
                }
                history(card, rows(card.optJSONArray("series")), hours)
            }
            "weather-forecast" -> entity?.let { Card.Weather(newId(), it, name) }
            else -> null
        }
    }

    private fun history(card: JSONObject, rows: List<EntityRow>, hours: Int) =
        rows.takeIf { it.isNotEmpty() }?.let { Card.History(newId(), card.text("title"), it, hours.coerceIn(1, 168)) }

    private fun rows(items: JSONArray?) = items.items().mapNotNull { item ->
        when (item) {
            is String -> item.takeIf(entityId::matches)?.let { EntityRow(it) }
            is JSONObject -> item.entity()?.let { EntityRow(it, item.text("name"), item.icon()) }
            else -> null
        }
    }

    private fun chip(chip: JSONObject): Chip? {
        val entity = chip.entity()
        return when (chip.optString("type")) {
            "entity", "light", "alarm-control-panel", "weather" -> entity?.let {
                val content = chip.text("content_info")?.takeIf { info -> info == "name" || info == "none" }
                Chip(it, chip.text("name"), chip.icon(), action(chip, it), content = content)
            }
            "template" -> {
                val content = chip.text("content")
                val icon = chip.icon()
                if (content == null && icon == null) null
                else Chip(entity, content, icon, action(chip, entity))
            }
            "action" -> chip.icon()?.let { Chip(entity, chip.text("name"), it, action(chip, entity)) }
            "conditional" -> {
                val own = conditions(chip.optJSONArray("conditions")) ?: return null
                chip.optJSONObject("chip")?.let(::chip)?.let { it.copy(visibility = it.visibility + own) }
            }
            // „back“, „menu“ und „spacer“ haben hier keine Aufgabe.
            else -> null
        }
    }

    /** null, wenn eine Bedingung dabei ist, die sich nicht prüfen lässt. */
    private fun conditions(items: JSONArray?): List<Condition>? = items.items().map { item ->
        val c = item as? JSONObject ?: return null
        if (c.optString("condition", "state") != "state") return null
        val entity = c.entity() ?: return null
        val not = c.opt("state_not") as? String
        Condition(entity, not ?: c.opt("state") as? String ?: return null, not != null)
    }

    private fun action(card: JSONObject, entity: String?): HaAction? {
        val tap = card.optJSONObject("tap_action") ?: return null
        val confirm = tap.has("confirmation") && tap.opt("confirmation") != false
        return when (tap.optString("action")) {
            "toggle" -> entity?.let { HaAction(ActionKind.TOGGLE, confirm = confirm) }
            "more-info" -> HaAction(ActionKind.MORE_INFO)
            "none" -> HaAction(ActionKind.NONE)
            "url" -> tap.text("url_path")?.takeIf(::isWebUrl)?.let { HaAction(ActionKind.URL, path = it, confirm = confirm) }
            "navigate" -> tap.text("navigation_path")?.let {
                // Ohne „/“ ist eine Ansicht desselben Dashboards gemeint.
                HaAction(ActionKind.NAVIGATE, path = if (it.startsWith("/")) it else "/$dashboard/$it", confirm = confirm)
            }?.takeIf { !it.path!!.startsWith("//") }
            "perform-action", "call-service" -> {
                val service = (tap.text("perform_action") ?: tap.text("service"))?.takeIf(serviceName::matches) ?: return null
                val data = tap.optJSONObject("data") ?: tap.optJSONObject("service_data")
                val target = (tap.optJSONObject("target")?.opt("entity_id") ?: data?.opt("entity_id"))
                    // Mehrere Ziele oder ein Bereich: lieber keine Aktion als eine halbe.
                    .let { if (it is JSONArray && it.length() == 1) it.opt(0) else it }
                if (target != null && (target !is String || !entityId.matches(target))) return null
                if (target == null && tap.optJSONObject("target")?.length()?.let { it > 0 } == true) return null
                HaAction(
                    ActionKind.PERFORM, service, target as String?,
                    data?.toMap().orEmpty() - "entity_id", confirm = confirm,
                )
            }
            else -> null
        }
    }

    private fun JSONObject.entity() = text("entity")?.takeIf(entityId::matches)

    /** Nur echte, feste Texte: keine Vorlagen und keine Namensbausteine wie {"type": "entity"}. */
    private fun JSONObject.text(key: String) = (opt(key) as? String)?.trim()?.takeIf { it.isNotEmpty() && "{{" !in it && "{%" !in it }

    private fun JSONObject.icon() = text("icon")?.removePrefix("mdi:")

    private fun JSONArray?.items(): List<Any> = if (this == null) emptyList() else (0 until length()).map { get(it) }

    private fun JSONArray?.objects() = items().filterIsInstance<JSONObject>()

    private fun JSONObject.toMap(): Map<String, Any> = keys().asSequence().associateWith { plain(get(it)) }

    private fun plain(value: Any): Any = when (value) {
        is JSONObject -> value.toMap()
        is JSONArray -> value.items().map(::plain)
        is Int -> value.toLong()
        is java.math.BigDecimal -> value.toDouble()
        else -> value
    }

    private companion object {
        val CONTAINERS = setOf("vertical-stack", "horizontal-stack", "grid", "stack-in-card")
        /** Fehlt ohne Verlust. */
        val SILENT = setOf("spacer")
    }
}
