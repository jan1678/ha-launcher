package de.halauncher

import androidx.compose.ui.semantics.onLongClick
import androidx.compose.foundation.clickable
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.toSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
    /** Führt eine „tap_action“ aus; die zweite Angabe ist die Entität der Karte. */
    val action: (HaAction, String?) -> Unit,
    val hint: (String) -> Unit,
)

internal class DragState {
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
    val scroll = rememberScrollState()
    var viewport = remember { Rect.Zero }
    val edge = with(LocalDensity.current) { 72.dp.toPx() }

    // Beim Ziehen an den oberen oder unteren Rand scrollt die Ansicht mit.
    LaunchedEffect(drag.card) {
        val card = drag.card ?: return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            val start = drag.bounds[card]?.center ?: continue
            if (drag.offset.getDistance() < edge / 4) continue
            val y = start.y + drag.offset.y
            val pull = when {
                y < viewport.top + edge -> (y - viewport.top - edge) / edge
                y > viewport.bottom - edge -> (y - viewport.bottom + edge) / edge
                else -> 0f
            }
            if (pull != 0f) {
                // Die Karte bleibt unter dem Finger, obwohl ihr Platz mitwandert.
                val moved = scroll.scrollBy(pull.coerceIn(-1f, 1f) * edge / 5)
                drag.offset += Offset(0f, moved)
            }
        }
    }

    // Kein Overscroll-Effekt, damit die Wischgeste nach oben ankommt.
    // Keine „lazy“-Liste: Die gezogene Karte muss beim Mitscrollen erhalten bleiben.
    Column(
        modifier.fillMaxSize()
            .onGloballyPositioned { viewport = Rect(it.positionInRoot(), it.size.toSize()) }
            .verticalScroll(scroll, overscrollEffect = null)
            .padding(12.dp),
    ) {
        if (showHomeHint) {
            HaCard(Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text(tr("HA Launcher ist noch nicht dein Startbildschirm.", "HA Launcher is not your home screen yet."), color = colors.text)
                    OutlineButton("home-switch", tr("Als Startbildschirm festlegen", "Set as home screen"), actions.requestHome)
                }
            }
        }
        if (notice != null) {
            HaCard(Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text(notice, color = colors.accent)
                    OutlineButton("cog", tr("Zu den Einstellungen", "Go to settings"), actions.openSettings)
                }
            }
        }
        view.sections.forEach { section -> key(section.id) {
            val holdsDragged = section.cards.any { it.id == drag.card }
            Column(Modifier.zIndex(if (holdsDragged) 1f else 0f).padding(bottom = 20.dp)) {
                // Ohne Titel entfällt die Kopfzeile, außer beim Bearbeiten.
                if (edit || empty || section.cards.isNotEmpty() && section.title.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        MdiIcon(section.icon, size = 20.dp, tint = colors.secondaryText)
                        Spacer(Modifier.width(8.dp))
                        Text(section.title, Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Medium, color = colors.text)
                        if (edit) MdiButton("pencil", tr("Abschnitt ${section.title} bearbeiten", "Edit section ${section.title}"), { actions.editSection(section) }, colors.primary)
                    }
                }
                // Beim Bearbeiten sind auch die Karten zu sehen, deren Bedingung gerade nicht zutrifft.
                val shown = section.cards.filter { card ->
                    edit || card !is Card.Placed || card.visibility.all { it.met(ha.states[it.entity]?.state) }
                }
                val spans = shown.map { card ->
                    val content = card.content
                    // Ein Verlauf nur aus Zuständen braucht keine Höhe für Kurven.
                    val span = if (content is Card.History && content.rows.all { row -> ha.states[row.entity]?.let { it.state.toDoubleOrNull() == null && it.attributes.optString("unit_of_measurement").isEmpty() } == true }) {
                        Span(12, 1 + content.rows.size)
                    } else {
                        span(content, layout.settings.iconsPerRow)
                    }
                    val columns = (card as? Card.Placed)?.columns
                    if (columns == null) span else resized(card.content, span, columns)
                }
                SectionGrid(spans, layout.settings.rowHeight, Modifier.fillMaxWidth()) {
                    shown.map { it.content }.forEach { card ->
                        key(card.id) {
                            CardSlot(card, layout, apps, repository, widgets, widgetIds[card.id], notifications, ha, edit, drag, actions)
                        }
                    }
                }
                if (edit || empty) OutlineButton("plus", tr("Karte hinzufügen", "Add card")) { actions.addCard(section) }
            }
        } }
        if (edit || view.sections.isEmpty()) OutlineButton("view-dashboard-outline", tr("Abschnitt hinzufügen", "Add section"), actions.addSection)
    }
}

private const val NARROW_HEIGHT = 96

/** Die Höhe zu einer abweichenden Breite: Schmale Kacheln werden höher, schmale Messanzeigen niedriger. */
private fun resized(card: Card, span: Span, columns: Int): Span {
    return when {
        card !is Card.Entity || columns > 4 -> span.copy(columns = columns)
        card.kind == EntityKind.GAUGE -> Span(columns, 2)
        // Niedriger als zwei Zeilen; neben höheren Karten wird die Kachel mitgestreckt.
        card.kind == EntityKind.TILE && card.features.isEmpty() -> Span(columns, 2, NARROW_HEIGHT)
        card.kind == EntityKind.TILE -> Span(columns, 2 + card.features.size)
        card.kind == EntityKind.BUTTON -> Span(columns, 2, NARROW_HEIGHT)
        else -> span.copy(columns = columns)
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
            EntityKind.TILE -> Span(6, 1 + card.features.size)
            EntityKind.ENTITY -> Span(6, 2)
            EntityKind.BUTTON -> Span(4, 2, NARROW_HEIGHT)
            EntityKind.GAUGE -> Span(4, 2)
        }
        is Card.Entities -> return Span(12, (card.rows.size + if (card.title != null) 1 else 0).coerceAtLeast(1))
        is Card.Heading -> return Span(12, 1, 40)
        is Card.Chips -> return Span(12, 1, CONTENT_HEIGHT)
        is Card.History -> return Span(12, 4)
        is Card.Weather -> return Span(12, 3)
        is Card.Glance -> return Span(12, (card.rows.size + card.columns - 1) / card.columns * 2 + if (card.title != null) 1 else 0)
        is Card.Placed -> return span(card.inner, iconsPerRow)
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
            // Ungekürzt, damit auch halb aus dem Bild gescrollte Karten richtig liegen.
            .onGloballyPositioned { drag.bounds[card.id] = Rect(it.positionInRoot(), it.size.toSize()) }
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
                .semantics { onLongClick(tr("Menü", "Menu")) { currentActions.menu(current); true } }
            Box(Modifier.fillMaxSize().then(click)) {
                if (card is Card.Latest) NotificationsCard(notifications, repository.apps, layout)
                else if (card is Card.Entity) EntityCard(card, ha, actions.hint)
                else if (card is Card.Heading) HeadingCard(card)
                else if (card is Card.History) HistoryCard(card, ha)
                else if (card is Card.Weather) WeatherCard(card, ha)
                else if (card is Card.Glance) GlanceCard(card, ha, actions.entity, { actions.menu(card) })
                else if (card is Card.Chips) ChipsCard(
                    card, ha,
                    { chip -> chip.tap?.let { actions.action(it, chip.entity) } ?: chip.entity?.let(actions.entity) ?: Unit },
                    { actions.menu(card) },
                )
                else if (card is Card.Entities) EntitiesCard(card, ha, actions.entity, { actions.menu(card) }, actions.hint)
                else CardContent(card, layout, apps, repository, if (layout.settings.badges) notifications.badges else emptyMap(), edit)
            }
            if (edit) {
                // Eine Schicht darüber übernimmt Antippen und Ziehen.
                Box(
                    Modifier.fillMaxSize().editOutline(true)
                        .then(dragModifier)
                        .pointerInput(card.id) { detectTapGestures { actions.edit(current) } }
                        .semantics { onClick(tr("Karte bearbeiten", "Edit card")) { actions.edit(current); true } },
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
                label = tr("Nicht verfügbar", "Not available")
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
            detail = tr("Verknüpfung", "Shortcut")
        }
        is Card.Link -> {
            style = card.style
            label = card.name
            image = CardImage(mdi = card.icon)
            detail = host(card.url)
        }
        else -> return
    }
    if (style == CardStyle.ICON) IconCell(image, label, layout.settings.iconsPerRow, badge = badge) else TileCell(image, label, detail, badge)
}

/** Name und Bild einer App, mit den eigenen Anpassungen. */
fun LayoutData.label(app: AppEntry): String = appConfig(app.refs).name ?: app.label

fun LayoutData.image(app: AppEntry): CardImage =
    appConfig(app.refs).icon?.let { CardImage(mdi = it) } ?: CardImage(app.icon)
