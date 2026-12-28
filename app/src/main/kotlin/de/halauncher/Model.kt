package de.halauncher

import java.util.UUID

/** Darstellung einer App oder eines Ordners: Icon mit Name darunter oder HA-Kachel. */
enum class CardStyle { ICON, TILE }

enum class ThemeMode(val yaml: String) {
    SYSTEM("auto"), LIGHT("light"), DARK("dark");

    val label get() = when (this) {
        SYSTEM -> "System"
        LIGHT -> tr("Hell", "Light")
        DARK -> tr("Dunkel", "Dark")
    }
}

sealed interface Card {
    val id: String

    data class App(override val id: String, val app: String, val style: CardStyle = CardStyle.ICON) : Card

    data class Folder(
        override val id: String,
        val title: String,
        val icon: String = "folder",
        val apps: List<String> = emptyList(),
        val style: CardStyle = CardStyle.ICON,
    ) : Card

    data class Shortcut(
        override val id: String,
        val packageName: String,
        val shortcutId: String,
        val user: Long,
        val label: String,
        val style: CardStyle = CardStyle.TILE,
    ) : Card

    /**
     * Nennt nur den Widget-Typ. Welche Android-Widget-Nummer dahintersteht, ist gerätespezifisch
     * und steht deshalb nicht in der Konfiguration.
     */
    data class Widget(
        override val id: String,
        val provider: String,
        val columns: Int,
        val rows: Int,
        val user: Long = 0,
    ) : Card

    /** Karte für eine Home-Assistant-Entität, in Lovelace-Schreibweise. */
    data class Entity(
        override val id: String,
        val kind: EntityKind,
        /** Leer bei einem Button, der nur eine Aktion auslöst. */
        val entity: String,
        val name: String? = null,
        val icon: String? = null,
        val min: Double = 0.0,
        val max: Double = 100.0,
        /** Bedienelemente einer Kachel, wie die „features“ in HA. */
        val features: List<String> = emptyList(),
        val tap: HaAction? = null,
        val severity: Severity? = null,
    ) : Card

    /** Überschrift innerhalb eines Abschnitts. */
    data class Heading(override val id: String, val text: String, val icon: String? = null) : Card

    /** Verlauf einer oder mehrerer Entitäten. */
    data class History(override val id: String, val title: String? = null, val rows: List<EntityRow> = emptyList(), val hours: Int = 24) : Card

    /** Mehrere Entitäten nebeneinander, wie die HA-„glance“-Karte. */
    data class Glance(override val id: String, val title: String? = null, val rows: List<EntityRow> = emptyList(), val columns: Int = 4) : Card

    data class Weather(override val id: String, val entity: String, val name: String? = null) : Card

    /** Eine Zeile kleiner Schaltflächen, wie die Mushroom-Chips. */
    data class Chips(override val id: String, val chips: List<Chip> = emptyList()) : Card

    /** Eine Karte mit Bedingungen für ihre Sichtbarkeit oder eigener Breite. */
    data class Placed(val inner: Card, val visibility: List<Condition> = emptyList(), val columns: Int? = null) : Card {
        override val id get() = inner.id
    }

    /** Liste mehrerer Entitäten, wie die HA-„entities“-Karte. */
    data class Entities(override val id: String, val title: String? = null, val rows: List<EntityRow> = emptyList()) : Card

    /** Öffnet eine Internetadresse. */
    data class Link(
        override val id: String,
        val url: String,
        val name: String,
        val icon: String = "open-in-new",
        val style: CardStyle = CardStyle.TILE,
    ) : Card

    /** Die neuesten Benachrichtigungen. */
    data class Latest(override val id: String) : Card
}

/** Die Karte ohne ihre Angaben zu Sichtbarkeit und Breite. */
val Card.content: Card get() = if (this is Card.Placed) inner else this

fun Card.withContent(card: Card): Card = if (this is Card.Placed && card !is Card.Placed) copy(inner = card) else card

enum class ActionKind(val yaml: String) {
    MORE_INFO("more-info"), TOGGLE("toggle"), PERFORM("perform-action"), NAVIGATE("navigate"), URL("url"), NONE("none")
}

/** Was ein Tippen auslöst, in der Schreibweise von „tap_action“. */
data class HaAction(
    val kind: ActionKind,
    val service: String? = null,
    val target: String? = null,
    val data: Map<String, Any> = emptyMap(),
    val path: String? = null,
    val confirm: Boolean = false,
)

data class Condition(val entity: String, val state: String, val negate: Boolean = false) {
    fun met(current: String?) = current != null && (current == state) != negate
}

data class Chip(
    val entity: String? = null,
    val name: String? = null,
    val icon: String? = null,
    val tap: HaAction? = null,
    val visibility: List<Condition> = emptyList(),
    /** Was neben dem Symbol steht: „state“ (ohne Angabe), „name“, „name-state“ oder „none“. */
    val content: String? = null,
)

/** Schwellen einer Messanzeige. */
data class Severity(val green: Double, val yellow: Double, val red: Double)

val CHIP_CONTENTS = listOf("state", "name", "name-state", "none")

val TILE_FEATURES = listOf("light-brightness", "cover-open-close", "cover-position", "fan-speed", "media-player-playback", "media-player-volume-slider", "target-temperature")

enum class EntityKind(val yaml: String) {
    TILE("tile"), BUTTON("button"), GAUGE("gauge"), ENTITY("entity");

    val label get() = when (this) {
        TILE -> tr("Kachel", "tile")
        BUTTON -> "Button"
        GAUGE -> tr("Messanzeige", "gauge")
        ENTITY -> tr("großer Wert", "large value")
    }
}

/** Nur Web-Adressen, keine Datei- oder Intent-Adressen. */
fun isWebUrl(text: String) = Regex("https?://[^\\s/]\\S*").matches(text)

/** Der Rechnername einer Adresse, für die zweite Zeile der Kachel. */
fun host(url: String) = url.substringAfter("://").substringBefore('/').substringBefore('?').removePrefix("www.")

data class EntityRow(val entity: String, val name: String? = null, val icon: String? = null)

/** Adressen der Home-Assistant-Instanz. Die Anmeldung selbst steht nie in der Konfiguration. */
data class HaConfig(val internalUrl: String? = null, val externalUrl: String? = null) {
    val urls get() = listOfNotNull(internalUrl, externalUrl)
}

data class Section(val id: String, val title: String, val icon: String = "star", val cards: List<Card> = emptyList())
data class ViewDef(
    val id: String,
    val title: String,
    val sections: List<Section> = emptyList(),
    /** Adresse der HA-Ansicht, aus der diese importiert wurde; „navigate“ führt dann hierher. */
    val path: String? = null,
)
/** Eine Seite hat entweder eigene Ansichten oder zeigt unter [path] eine Seite aus Home Assistant. */
data class Page(
    val id: String,
    val title: String,
    val icon: String,
    val views: List<ViewDef>,
    val path: String? = null,
    /** Nicht in der Seitenleiste zeigen. */
    val hidden: Boolean = false,
)

/** Alles, was sich in der Konfiguration unter „settings“ einstellen lässt. */
data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val title: String = "HA Launcher",
    val userName: String = tr("Benutzer", "User"),
    val primaryColor: String? = null,
    val accentColor: String? = null,
    val startPage: String? = null,
    val iconsPerRow: Int = 4,
    val rowHeight: Int = 56,
    val badges: Boolean = true,
    val swipeUpSearch: Boolean = true,
    val swipeRightSidebar: Boolean = true,
    val showApps: Boolean = true,
    val showNotifications: Boolean = true,
    val showUser: Boolean = true,
    val showAddPage: Boolean = true,
    val autoSync: Boolean = true,
)

/** Eigene Anpassungen einer App. */
data class AppConfig(val name: String? = null, val icon: String? = null, val hidden: Boolean = false)

fun newId(): String = UUID.randomUUID().toString().take(8)

/** Verschiebt ein Element um [by] Stellen, ohne über die Ränder hinauszugehen. */
fun <T> List<T>.shifted(item: T, by: Int): List<T> {
    val from = indexOf(item)
    if (from < 0) return this
    val to = (from + by).coerceIn(0, lastIndex)
    return toMutableList().apply { add(to, removeAt(from)) }
}

/**
 * Schreibweisen, unter denen eine App in der Konfiguration stehen kann. Die erste wird beim
 * Speichern verwendet: der Paketname, wenn er eindeutig ist, sonst Paket und Activity.
 */
fun appRefs(packageName: String, component: String, user: Long, onlyActivity: Boolean): List<String> {
    val suffix = if (user == 0L) "" else "#$user"
    val both = listOf(packageName + suffix, component + suffix)
    return if (onlyActivity) both else both.reversed()
}

/** Der gesamte Inhalt der Konfigurationsdatei. Alle Änderungen liefern eine neue Kopie. */
data class LayoutData(
    val pages: List<Page>,
    val apps: Map<String, AppConfig> = emptyMap(),
    val settings: Settings = Settings(),
    val homeAssistant: HaConfig = HaConfig(),
) {
    val views get() = pages.flatMap { it.views }
    val sections get() = views.flatMap { it.sections }
    val cards get() = sections.flatMap { it.cards }
    val entityIds get() = cards.flatMapTo(HashSet(), ::entitiesOf)

    private fun entitiesOf(card: Card): List<String> = when (card) {
        is Card.Placed -> card.visibility.map { it.entity } + entitiesOf(card.inner)
        is Card.Entity -> listOfNotNull(card.entity.ifEmpty { null }) + targetsOf(card.tap)
        is Card.Entities -> card.rows.map { it.entity }
        is Card.History -> card.rows.map { it.entity }
        is Card.Glance -> card.rows.map { it.entity }
        is Card.Weather -> listOf(card.entity)
        is Card.Chips -> card.chips.flatMap { chip -> listOfNotNull(chip.entity) + chip.visibility.map { it.entity } + targetsOf(chip.tap) }
        else -> emptyList()
    }
    private fun targetsOf(action: HaAction?): List<String> =
        action?.let { actionTargets(it).entities.filter { id -> '.' in id } }.orEmpty()

    val widgetCardIds get() = cards.map { it.content }.filterIsInstance<Card.Widget>().map { it.id }.toSet()
    val startPage get() = pages.firstOrNull { it.id == settings.startPage } ?: pages.first()

    fun appConfig(refs: List<String>): AppConfig = refs.firstNotNullOfOrNull { apps[it] } ?: AppConfig()

    fun updateApp(refs: List<String>, change: (AppConfig) -> AppConfig): LayoutData {
        val config = change(appConfig(refs))
        val rest = apps - refs.toSet()
        return copy(apps = if (config == AppConfig()) rest else rest + (refs.first() to config))
    }

    fun mapPages(change: (Page) -> Page) = copy(pages = pages.map(change))
    fun mapViews(change: (ViewDef) -> ViewDef) = mapPages { it.copy(views = it.views.map(change)) }
    fun mapSections(change: (Section) -> Section) = mapViews { it.copy(sections = it.sections.map(change)) }

    fun updatePage(id: String, change: (Page) -> Page) = mapPages { if (it.id == id) change(it) else it }
    fun updateView(id: String, change: (ViewDef) -> ViewDef) = mapViews { if (it.id == id) change(it) else it }
    fun updateSection(id: String, change: (Section) -> Section) = mapSections { if (it.id == id) change(it) else it }

    fun updateCard(card: Card) = mapSections { s -> s.copy(cards = s.cards.map { if (it.id == card.id) it.withContent(card) else it }) }
    fun removeCard(cardId: String) = mapSections { s -> s.copy(cards = s.cards.filterNot { it.id == cardId }) }
    fun addCard(sectionId: String, card: Card) = updateSection(sectionId) { it.copy(cards = it.cards + card) }
    fun card(cardId: String) = stored(cardId)?.content

    /** Die Karte samt Sichtbarkeit und Breite, etwa zum Verschieben. */
    private fun stored(cardId: String) = cards.firstOrNull { it.id == cardId }

    fun shiftCard(cardId: String, by: Int) = mapSections { s ->
        val card = s.cards.firstOrNull { it.id == cardId }
        if (card == null) s else s.copy(cards = s.cards.shifted(card, by))
    }

    /** Setzt die Karte an die Stelle von [targetCardId], auch in einem anderen Abschnitt. */
    fun dropOnCard(cardId: String, targetCardId: String): LayoutData {
        val card = stored(cardId) ?: return this
        val from = sections.first { s -> s.cards.any { it.id == cardId } }
        val to = sections.firstOrNull { s -> s.cards.any { it.id == targetCardId } } ?: return this
        if (cardId == targetCardId) return this
        val index = to.cards.indexOfFirst { it.id == targetCardId }
        return removeCard(cardId).updateSection(to.id) { s ->
            // Nach vorn gezogen landet die Karte vor dem Ziel, nach hinten dahinter.
            val position = if (from.id == to.id) index else index.coerceAtMost(s.cards.size)
            s.copy(cards = s.cards.toMutableList().apply { add(position.coerceAtMost(size), card) })
        }
    }

    /** Zieht in einem Ordner die App [dragged] an die Stelle von [target]. */
    fun moveInFolder(cardId: String, dragged: String, target: String): LayoutData {
        val folder = card(cardId) as? Card.Folder ?: return this
        val from = folder.apps.indexOf(dragged)
        val to = folder.apps.indexOf(target)
        if (from < 0 || to < 0) return this
        return updateCard(folder.copy(apps = folder.apps.shifted(dragged, to - from)))
    }

    fun moveCardToSection(cardId: String, sectionId: String): LayoutData {
        val card = stored(cardId) ?: return this
        return removeCard(cardId).addCard(sectionId, card)
    }

    fun removeSection(id: String) = mapViews { v -> v.copy(sections = v.sections.filterNot { it.id == id }) }

    /** Die letzte Ansicht einer Seite und die letzte Seite bleiben immer erhalten. */
    fun removeView(id: String) = mapPages { p ->
        if (p.views.size > 1) p.copy(views = p.views.filterNot { it.id == id }) else p
    }

    /** Übernimmt Reihenfolge und Sichtbarkeit aus [edited]; Seiteninhalte bleiben die aktuellen. */
    fun arrangePages(edited: List<Page>): LayoutData {
        val position = edited.withIndex().associate { (index, page) -> page.id to index }
        val hidden = edited.filter { it.hidden }.map { it.id }.toSet()
        val sorted = pages.sortedBy { position[it.id] ?: edited.size }.map { it.copy(hidden = it.id in hidden) }
        // Ohne Angabe ist die erste Seite die Startseite: beim Umsortieren soll sie dieselbe bleiben.
        val start = startPage.id.takeIf { it != sorted.first().id } ?: settings.startPage
        return copy(pages = sorted, settings = settings.copy(startPage = start))
    }

    fun removePage(id: String) = if (pages.size > 1) copy(pages = pages.filterNot { it.id == id }) else this

    companion object {
        fun default(favorites: List<String> = emptyList()) = LayoutData(
            listOf(
                Page(
                    "zuhause", tr("Zuhause", "Home"), "home",
                    listOf(
                        ViewDef(
                            "start", "Start",
                            listOf(Section("favoriten", tr("Favoriten", "Favorites"), "star", favorites.map { Card.App(newId(), it) })),
                        ),
                    ),
                ),
            ),
        )
    }
}
