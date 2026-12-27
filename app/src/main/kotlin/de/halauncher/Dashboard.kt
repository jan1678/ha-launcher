package de.halauncher

import androidx.compose.ui.semantics.onLongClick
import androidx.compose.foundation.clickable
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex

/** Was eine Ansicht auslösen kann. */
class DashboardActions(
    val open: (Card) -> Unit,
    val menu: (Card) -> Unit,
    val edit: (Card) -> Unit,
    val change: (Card) -> Unit,
    val remove: (Card) -> Unit,
    val shift: (Card, Int) -> Unit,
    val drop: (dragged: String, target: String) -> Unit,
    val addCard: (Section) -> Unit,
    val editSection: (Section) -> Unit,
    val addSection: () -> Unit,
    val requestHome: () -> Unit,
    val setupWidget: (Card.Widget) -> Unit,
    val openSettings: () -> Unit,
    val entity: (String) -> Unit,
    val hint: (String) -> Unit,
)

private class DragState {
    var card by mutableStateOf<String?>(null)
    var offset by mutableStateOf(Offset.Zero)
    val bounds = HashMap<String, Rect>()

    /** Karte unter der Mitte der gezogenen Karte. */
    fun target(): String? {
        val dragged = card ?: return null
        val center = (bounds[dragged] ?: return null).center + offset
        return bounds.entries.firstOrNull { it.key != dragged && it.value.contains(center) }?.key
    }

    fun reset() {
        card = null
        offset = Offset.Zero
    }
}

@Composable
fun DashboardView(
    view: ViewDef,
    layout: LayoutData,
    apps: Map<String, AppEntry>,
    repository: AppRepository,
    widgets: Widgets,
    widgetIds: Map<String, Int>,
    notifications: Notifications,
    ha: HaClient,
    notice: String?,
    edit: Boolean,
    showHomeHint: Boolean,
    actions: DashboardActions,
    modifier: Modifier = Modifier,
) {
    val colors = LocalHaColors.current
    val drag = remember(view.id) { DragState() }
    val empty = view.sections.all { it.cards.isEmpty() }

    // Kein Overscroll-Effekt, damit die Wischgeste nach oben ankommt.
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), overscrollEffect = null) {
        if (showHomeHint) item {
            HaCard(Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text("HA Launcher ist noch nicht dein Startbildschirm.", color = colors.text)
                    OutlineButton("home-switch", "Als Startbildschirm festlegen", actions.requestHome)
                }
            }
        }
        if (notice != null) item {
            HaCard(Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text(notice, color = colors.accent)
                    OutlineButton("cog", "Zu den Einstellungen", actions.openSettings)
                }
            }
        }
        items(view.sections, key = { it.id }) { section ->
            val holdsDragged = section.cards.any { it.id == drag.card }
            Column(Modifier.zIndex(if (holdsDragged) 1f else 0f).padding(bottom = 20.dp)) {
                if (section.cards.isNotEmpty() || edit || empty) {
                    Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        MdiIcon(section.icon, size = 20.dp, tint = colors.secondaryText)
                        Spacer(Modifier.width(8.dp))
                        Text(section.title, Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Medium, color = colors.text)
                        if (edit) MdiButton("pencil", "Abschnitt ${section.title} bearbeiten", { actions.editSection(section) }, colors.primary)
                    }
                }
                SectionGrid(section.cards.map { span(it, layout.settings.iconsPerRow) }, layout.settings.rowHeight, Modifier.fillMaxWidth()) {
                    section.cards.forEach { card ->
                        key(card.id) {
                            CardSlot(card, layout, apps, repository, widgets, widgetIds[card.id], notifications, ha, edit, drag, actions)
                        }
                    }
                }
                if (edit || empty) OutlineButton("plus", "Karte hinzufügen") { actions.addCard(section) }
            }
        }
        if (edit || view.sections.isEmpty()) item { OutlineButton("view-dashboard-outline", "Abschnitt hinzufügen", actions.addSection) }
    }
}

private fun span(card: Card, iconsPerRow: Int): Span {
    val style = when (card) {
        is Card.App -> card.style
        is Card.Folder -> card.style
        is Card.Shortcut -> card.style
        is Card.Link -> card.style
        is Card.Widget -> return Span(card.columns, card.rows)
        is Card.Latest -> return Span(12, 3)
        is Card.Entity -> return when (card.kind) {
            EntityKind.TILE -> Span(6, 1)
            EntityKind.BUTTON -> Span(4, 2)
            EntityKind.GAUGE -> Span(6, 3)
        }
        is Card.Entities -> return Span(12, (card.rows.size + if (card.title != null) 1 else 0).coerceAtLeast(1))
    }
    return if (style == CardStyle.ICON) Span(12 / iconsPerRow, 2, IconCellHeight.value.toInt()) else Span(6, 1)
}

@Composable
private fun CardSlot(
    card: Card,
    layout: LayoutData,
    apps: Map<String, AppEntry>,
    repository: AppRepository,
    widgets: Widgets,
    widgetId: Int?,
    notifications: Notifications,
    ha: HaClient,
    edit: Boolean,
    drag: DragState,
    actions: DashboardActions,
) {
    val dragged = drag.card == card.id
    val current by rememberUpdatedState(card)
    val currentActions by rememberUpdatedState(actions)
    val haptic = LocalHapticFeedback.current
    // Lange drücken und ziehen verschiebt die Karte. [onRelease] gilt, wenn sie dabei liegen bleibt.
    fun longPressDrag(onRelease: (Card) -> Unit) = Modifier.pointerInput(card.id) {
        detectDragGesturesAfterLongPress(
            onDragStart = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                drag.card = current.id
                drag.offset = Offset.Zero
            },
            onDrag = { change, amount -> change.consume(); drag.offset += amount },
            onDragEnd = {
                if (drag.offset.getDistance() < viewConfiguration.touchSlop) onRelease(current)
                else drag.target()?.let { currentActions.drop(current.id, it) }
                drag.reset()
            },
            onDragCancel = { drag.reset() },
        )
    }
    val dragModifier = longPressDrag {}

    // Entfernte oder weggescrollte Karten sind kein Ziel mehr.
    DisposableEffect(card.id) { onDispose { drag.bounds.remove(card.id) } }

    Box(
        Modifier
            .onGloballyPositioned { drag.bounds[card.id] = it.boundsInRoot() }
            .zIndex(if (dragged) 1f else 0f)
            .graphicsLayer {
                if (dragged) {
                    translationX = drag.offset.x
                    translationY = drag.offset.y
                    alpha = 0.85f
                }
            },
    ) {
        if (card is Card.Widget) {
            WidgetCell(widgets, card, widgetId, edit, { actions.setupWidget(card) }, dragModifier, actions.change, { actions.shift(card, it) }, { actions.remove(card) })
        } else {
            // Das Ziehen steht hinter dem Antippen, damit es die Berührung zuerst bekommt.
            val click = if (edit) Modifier else Modifier.clip(CardShape)
                .clickable { actions.open(card) }
                .then(longPressDrag { currentActions.menu(it) })
                .semantics { onLongClick("Menü") { currentActions.menu(current); true } }
            Box(Modifier.fillMaxSize().then(click)) {
                if (card is Card.Latest) NotificationsCard(notifications, repository.apps, layout)
                else if (card is Card.Entity) EntityCard(card, ha, actions.hint)
                else if (card is Card.Entities) EntitiesCard(card, ha, actions.entity, { actions.menu(card) }, actions.hint)
                else CardContent(card, layout, apps, repository, if (layout.settings.badges) notifications.badges else emptyMap(), edit)
            }
            if (edit) {
                // Eine Schicht darüber übernimmt Antippen und Ziehen.
                Box(
                    Modifier.fillMaxSize().editOutline(true)
                        .then(dragModifier)
                        .pointerInput(card.id) { detectTapGestures { actions.edit(current) } }
                        .semantics { onClick("Karte bearbeiten") { actions.edit(current); true } },
                )
            }
        }
    }
}

@Composable
private fun CardContent(
    card: Card,
    layout: LayoutData,
    apps: Map<String, AppEntry>,
    repository: AppRepository,
    badges: Map<String, Int>,
    edit: Boolean,
) {
    var badge = 0
    var label = ""
    var detail = ""
    var image = CardImage()
    var style = CardStyle.ICON
    when (card) {
        is Card.App -> {
            val app = apps[card.app]
            style = card.style
            if (app != null) {
                label = layout.label(app)
                badge = badges[app.owner()] ?: 0
                image = layout.image(app)
                detail = "App"
            } else if (edit) {
                label = "Nicht verfügbar"
            } else {
                return
            }
        }
        is Card.Folder -> {
            style = card.style
            label = card.title
            image = CardImage(mdi = card.icon)
            val count = card.apps.count { it in apps }
            badge = card.apps.mapNotNull { apps[it]?.owner() }.distinct().sumOf { badges[it] ?: 0 }
            detail = if (count == 1) "1 App" else "$count Apps"
        }
        is Card.Shortcut -> {
            val entry = remember(card.packageName, card.shortcutId, card.user, apps) { repository.shortcut(card) }
            style = card.style
            label = card.label
            image = CardImage(entry?.icon, "open-in-new")
            detail = "Verknüpfung"
        }
        is Card.Link -> {
            style = card.style
            label = card.name
            image = CardImage(mdi = card.icon)
            detail = host(card.url)
        }
        is Card.Widget, is Card.Latest, is Card.Entity, is Card.Entities -> return
    }
    if (style == CardStyle.ICON) IconCell(image, label, layout.settings.iconsPerRow, badge = badge) else TileCell(image, label, detail, badge)
}

/** Name und Bild einer App, mit den eigenen Anpassungen. */
fun LayoutData.label(app: AppEntry): String = appConfig(app.refs).name ?: app.label

fun LayoutData.image(app: AppEntry): CardImage =
    appConfig(app.refs).icon?.let { CardImage(mdi = it) } ?: CardImage(app.icon)
