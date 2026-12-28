package de.halauncher

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Amber = Color(0xFFFFA000)

/** Was eine Entitätskarte anzeigt, auch wenn (noch) kein Zustand da ist. */
private class Shown(val state: EntityState?, val name: String, val icon: String, val detail: String)

@Composable
private fun shown(ha: HaClient, entity: String, name: String?, icon: String?): Shown {
    val state = ha.states[entity]
    return Shown(
        state,
        name ?: state?.name ?: entity,
        icon ?: state?.icon() ?: "bookmark",
        state?.display() ?: if (!ha.signedIn) tr("Nicht angemeldet", "Not signed in") else if (ha.activeUrl == null) tr("Keine Verbindung", "No connection") else tr("Unbekannte Entität", "Unknown entity"),
    )
}

/** Rundes Symbol in der Farbe des Zustands; tippt man darauf, wird geschaltet. */
@Composable
private fun StateIcon(shown: Shown, size: Dp, onToggle: (() -> Unit)?) {
    val colors = LocalHaColors.current
    val tint = when {
        shown.state?.active != true -> colors.secondaryText
        shown.state.domain in listOf("light", "switch", "input_boolean") -> Amber
        else -> colors.primary
    }
    Box(
        Modifier.size(size).clip(CircleShape).background(tint.copy(alpha = 0.18f))
            .then(if (onToggle == null) Modifier else Modifier.clickable(onClickLabel = tr("${shown.name} schalten", "Toggle ${shown.name}"), onClick = onToggle)),
        contentAlignment = Alignment.Center,
    ) { MdiIcon(shown.icon, size = size * 0.6f, tint = tint) }
}

private fun toggleAction(ha: HaClient, state: EntityState?, failed: (String) -> Unit): (() -> Unit)? {
    val (domain, service) = state?.toggle() ?: return null
    return { ha.call(domain, service, state.id, failed = failed) }
}

@Composable
fun EntityCard(card: Card.Entity, ha: HaClient, failed: (String) -> Unit) {
    val colors = LocalHaColors.current
    val shown = shown(ha, card.entity, card.name, card.icon)
    HaCard(Modifier.fillMaxSize()) {
        when (card.kind) {
            EntityKind.TILE -> Row(Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                StateIcon(shown, 36.dp, toggleAction(ha, shown.state, failed))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Title(shown.name)
                    Text(shown.detail, fontSize = 12.sp, lineHeight = 16.sp, color = colors.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            EntityKind.BUTTON -> Column(
                Modifier.fillMaxSize().padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                StateIcon(shown, 56.dp, null)
                Spacer(Modifier.height(8.dp))
                Title(shown.name)
            }
            EntityKind.GAUGE -> Column(Modifier.fillMaxSize().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val value = shown.state?.state?.toDoubleOrNull()
                val part = if (value == null || card.max <= card.min) 0f else ((value - card.min) / (card.max - card.min)).toFloat().coerceIn(0f, 1f)
                Box(
                    Modifier.fillMaxWidth().weight(1f).drawBehind {
                        val stroke = 14.dp.toPx()
                        val radius = minOf(size.width / 2, size.height) - stroke
                        val topLeft = Offset(size.width / 2 - radius, size.height - radius - stroke / 2)
                        val arc = Size(radius * 2, radius * 2)
                        val style = Stroke(stroke, cap = StrokeCap.Butt)
                        drawArc(colors.divider, 180f, 180f, false, topLeft, arc, style = style)
                        drawArc(colors.primary, 180f, 180f * part, false, topLeft, arc, style = style)
                    },
                    contentAlignment = Alignment.BottomCenter,
                ) { Text(shown.detail, fontSize = 20.sp, color = colors.text) }
                Title(shown.name)
            }
        }
    }
}

@Composable
private fun Title(text: String) = Text(
    text, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = LocalHaColors.current.text,
    maxLines = 1, overflow = TextOverflow.Ellipsis,
)

@Composable
fun EntitiesCard(
    card: Card.Entities,
    ha: HaClient,
    onDetail: (String) -> Unit,
    onMenu: () -> Unit,
    failed: (String) -> Unit,
) {
    val colors = LocalHaColors.current
    HaCard(Modifier.fillMaxSize()) {
        Column(Modifier.padding(vertical = 4.dp)) {
            card.title?.let { Box(Modifier.weight(1f).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) { Text(it, fontSize = 18.sp, color = colors.text) } }
            card.rows.forEach { row ->
                val shown = shown(ha, row.entity, row.name, row.icon)
                Row(
                    Modifier.weight(1f).fillMaxWidth()
                        .combinedClickable(onClick = { onDetail(row.entity) }, onLongClick = onMenu)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StateIcon(shown, 32.dp, toggleAction(ha, shown.state, failed))
                    Spacer(Modifier.width(12.dp))
                    Text(shown.name, Modifier.weight(1f), fontSize = 14.sp, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(shown.detail, fontSize = 14.sp, color = colors.secondaryText, maxLines = 1)
                }
            }
        }
    }
}
