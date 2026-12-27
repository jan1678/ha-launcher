package de.halauncher

import java.util.UUID

/** Darstellung einer App oder eines Ordners: Icon mit Name darunter oder HA-Kachel. */
enum class CardStyle { ICON, TILE }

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

    data class Widget(override val id: String, val widgetId: Int, val columns: Int, val rows: Int) : Card

    /** Die neuesten Benachrichtigungen. */
    data class Latest(override val id: String) : Card
}

data class Section(val id: String, val title: String, val icon: String = "star", val cards: List<Card> = emptyList())
data class ViewDef(val id: String, val title: String, val sections: List<Section> = emptyList())
data class Page(val id: String, val title: String, val icon: String, val views: List<ViewDef>)

fun newId(): String = UUID.randomUUID().toString().take(8)

/** Verschiebt ein Element um [by] Stellen, ohne über die Ränder hinauszugehen. */
fun <T> List<T>.shifted(item: T, by: Int): List<T> {
    val from = indexOf(item)
    if (from < 0) return this
    val to = (from + by).coerceIn(0, lastIndex)
    return toMutableList().apply { add(to, removeAt(from)) }
}

/** Der gesamte Inhalt der layout.yaml. Alle Änderungen liefern eine neue Kopie. */
data class LayoutData(
    val pages: List<Page>,
    val hidden: Set<String> = emptySet(),
    val names: Map<String, String> = emptyMap(),
    val icons: Map<String, String> = emptyMap(),
) {
    val views get() = pages.flatMap { it.views }
    val sections get() = views.flatMap { it.sections }
    val cards get() = sections.flatMap { it.cards }
    val widgetIds get() = cards.filterIsInstance<Card.Widget>().map { it.widgetId }.toSet()

    fun mapPages(change: (Page) -> Page) = copy(pages = pages.map(change))
    fun mapViews(change: (ViewDef) -> ViewDef) = mapPages { it.copy(views = it.views.map(change)) }
    fun mapSections(change: (Section) -> Section) = mapViews { it.copy(sections = it.sections.map(change)) }

    fun updatePage(id: String, change: (Page) -> Page) = mapPages { if (it.id == id) change(it) else it }
    fun updateView(id: String, change: (ViewDef) -> ViewDef) = mapViews { if (it.id == id) change(it) else it }
    fun updateSection(id: String, change: (Section) -> Section) = mapSections { if (it.id == id) change(it) else it }

    fun updateCard(card: Card) = mapSections { s -> s.copy(cards = s.cards.map { if (it.id == card.id) card else it }) }
    fun removeCard(cardId: String) = mapSections { s -> s.copy(cards = s.cards.filterNot { it.id == cardId }) }
    fun addCard(sectionId: String, card: Card) = updateSection(sectionId) { it.copy(cards = it.cards + card) }
    fun card(cardId: String) = cards.firstOrNull { it.id == cardId }

    fun shiftCard(cardId: String, by: Int) = mapSections { s ->
        val card = s.cards.firstOrNull { it.id == cardId }
        if (card == null) s else s.copy(cards = s.cards.shifted(card, by))
    }

    /** Setzt die Karte an die Stelle von [targetCardId], auch in einem anderen Abschnitt. */
    fun dropOnCard(cardId: String, targetCardId: String): LayoutData {
        val card = card(cardId) ?: return this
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

    fun moveCardToSection(cardId: String, sectionId: String): LayoutData {
        val card = card(cardId) ?: return this
        return removeCard(cardId).addCard(sectionId, card)
    }

    fun removeSection(id: String) = mapViews { v -> v.copy(sections = v.sections.filterNot { it.id == id }) }

    /** Die letzte Ansicht einer Seite und die letzte Seite bleiben immer erhalten. */
    fun removeView(id: String) = mapPages { p ->
        if (p.views.size > 1) p.copy(views = p.views.filterNot { it.id == id }) else p
    }

    fun removePage(id: String) = if (pages.size > 1) copy(pages = pages.filterNot { it.id == id }) else this

    fun rename(app: String, name: String) = copy(names = if (name.isBlank()) names - app else names + (app to name.trim()))

    companion object {
        fun default(favorites: List<String> = emptyList()) = LayoutData(
            listOf(
                Page(
                    "zuhause", "Zuhause", "home",
                    listOf(
                        ViewDef(
                            "start", "Start",
                            listOf(Section("favoriten", "Favoriten", "star", favorites.map { Card.App(newId(), it) })),
                        ),
                    ),
                ),
            ),
        )
    }
}
