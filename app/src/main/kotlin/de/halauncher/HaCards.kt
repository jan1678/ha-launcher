package de.halauncher

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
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

@Composable
private fun hyphenated() = LocalTextStyle.current.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph)

/** Darunter steht in einer Kachel alles untereinander. */
private val NarrowTile = 150.dp

private val SensitiveCovers = listOf("garage", "gate", "door")

/** Bedienelement in einer Kachel, wie die „features“ in HA. */
@Composable
private fun TileFeature(feature: String, ha: HaClient, state: EntityState?, failed: (String) -> Unit) {
    if (state == null || !state.available) return
    val attributes = state.attributes
    fun call(service: String, data: JSONObject = JSONObject()) = ha.call(state.domain, service, state.id, data, failed)

    @Composable
    fun slider(value: Float, range: ClosedFloatingPointRange<Float>, onSet: (Float) -> Unit) {
        var position by remember(value) { mutableFloatStateOf(value.coerceIn(range)) }
        Slider(position, { position = it }, Modifier.fillMaxWidth(), valueRange = range, onValueChangeFinished = { onSet(position) })
    }

    @Composable
    fun buttons(vararg items: Triple<String, String, () -> Unit>) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        items.forEach { (icon, label, action) -> MdiButton(icon, label, action) }
    }

    when (feature) {
        "light-brightness" -> slider(attributes.optDouble("brightness", 0.0).toFloat() / 2.55f, 1f..100f) {
            call("turn_on", JSONObject().put("brightness_pct", it.toInt()))
        }
        // Tore und Türen bewegen sich nur über den Detaildialog.
        "cover-open-close" -> if (state.deviceClass !in SensitiveCovers) buttons(
            Triple("arrow-up", tr("Öffnen", "Open")) { call("open_cover") },
            Triple("stop", tr("Anhalten", "Stop")) { call("stop_cover") },
            Triple("arrow-down", tr("Schließen", "Close")) { call("close_cover") },
        )
        "cover-position" -> if (state.deviceClass !in SensitiveCovers) slider(attributes.optInt("current_position").toFloat(), 0f..100f) {
            call("set_cover_position", JSONObject().put("position", it.toInt()))
        }
        "fan-speed" -> slider(attributes.optInt("percentage").toFloat(), 0f..100f) {
            call("set_percentage", JSONObject().put("percentage", it.toInt()))
        }
        "media-player-playback" -> buttons(
            Triple("skip-previous", tr("Zurück", "Previous")) { call("media_previous_track") },
            Triple("play-pause", tr("Wiedergabe/Pause", "Play/pause")) { call("media_play_pause") },
            Triple("skip-next", tr("Weiter", "Next")) { call("media_next_track") },
        )
        "media-player-volume-slider" -> slider(attributes.optDouble("volume_level", 0.0).toFloat() * 100, 0f..100f) {
            call("volume_set", JSONObject().put("volume_level", it / 100.0))
        }
        "target-temperature" -> {
            val target = attributes.optDouble("temperature")
            val step = attributes.optDouble("target_temp_step", 0.5)
            if (!target.isNaN()) Row(verticalAlignment = Alignment.CenterVertically) {
                MdiButton("minus", tr("Kühler", "Cooler"), { call("set_temperature", JSONObject().put("temperature", target - step)) })
                Text("$target °", color = LocalHaColors.current.text)
                MdiButton("plus", tr("Wärmer", "Warmer"), { call("set_temperature", JSONObject().put("temperature", target + step)) })
            }
        }
    }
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
    val shown = if (card.entity.isEmpty()) Shown(null, card.name.orEmpty(), card.icon ?: "gesture-tap-button", "") else shown(ha, card.entity, card.name, card.icon)
    // Hat die Karte eine eigene Aktion, löst auch das Symbol nur sie aus, samt Rückfrage.
    val ownAction = card.tap?.let { it.kind == ActionKind.PERFORM || it.confirm } == true
    val iconToggle = if (ownAction) null else toggleAction(ha, shown.state, failed)
    HaCard(Modifier.fillMaxSize()) {
        when (card.kind) {
            EntityKind.TILE -> Column(Modifier.fillMaxSize()) {
                BoxWithConstraints(Modifier.weight(if (card.features.isEmpty()) 1f else 2f).fillMaxWidth()) {
                    if (maxWidth < NarrowTile) Column(
                        Modifier.fillMaxSize().padding(horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        StateIcon(shown, 36.dp, iconToggle)
                        Spacer(Modifier.height(4.dp))
                        Text(shown.name, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium, color = colors.text, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, style = hyphenated())
                        Text(shown.detail, fontSize = 11.sp, lineHeight = 14.sp, color = colors.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } else Row(Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        StateIcon(shown, 36.dp, iconToggle)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Title(shown.name)
                            Text(shown.detail, fontSize = 12.sp, lineHeight = 16.sp, color = colors.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                card.features.forEach { feature ->
                    Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                        TileFeature(feature, ha, shown.state, failed)
                    }
                }
            }
            EntityKind.ENTITY -> Column(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Title(shown.name) }
                    MdiIcon(shown.icon, size = 20.dp, tint = colors.secondaryText)
                }
                Text(shown.detail, fontSize = 24.sp, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            EntityKind.BUTTON -> Column(
                Modifier.fillMaxSize().padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                StateIcon(shown, 40.dp, null)
                Spacer(Modifier.height(6.dp))
                Text(shown.name, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium, color = colors.text, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, style = hyphenated())
            }
            EntityKind.GAUGE -> Gauge(card, shown)
        }
    }
}

/** Halbrunde Messanzeige wie in HA; Bogen und Schrift richten sich nach dem Platz. */
@Composable
private fun Gauge(card: Card.Entity, shown: Shown) {
    val colors = LocalHaColors.current
    val state = shown.state
    val value = state?.state?.toDoubleOrNull()
    val part = if (value == null || card.max <= card.min) 0f else ((value - card.min) / (card.max - card.min)).toFloat().coerceIn(0f, 1f)
    val level = card.severity?.takeIf { value != null }?.let { severity ->
        // Die höchste erreichte Schwelle bestimmt die Farbe.
        listOf(severity.green to Color(0xFF43A047), severity.yellow to Color(0xFFFFA000), severity.red to Color(0xFFDB4437))
            .filter { value!! >= it.first }.maxByOrNull { it.first }?.second
    }
    val color = level ?: colors.primary
    val unit = state?.attributes?.optString("unit_of_measurement").orEmpty()
    // Ohne Zahl reicht ein Strich; der Grund steht im Detaildialog.
    val number = value?.let { gaugeNumber(it) } ?: "–"

    Column(Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val radius = minOf(maxWidth / 2, maxHeight).coerceAtMost(96.dp)
            val stroke = radius * 0.24f
            val inner = (radius - stroke) * 2
            // Lange Zahlen werden kleiner, damit sie im Bogen bleiben.
            val size = with(LocalDensity.current) { minOf(radius * 0.34f, inner / (number.length.coerceAtLeast(3) * 0.62f)).toSp() }
            Box(Modifier.size(radius * 2, radius), contentAlignment = Alignment.BottomCenter) {
                Canvas(Modifier.fillMaxSize()) {
                    val width = stroke.toPx()
                    val topLeft = Offset(width / 2, width / 2)
                    val arc = Size(this.size.width - width, this.size.width - width)
                    drawArc(colors.divider, 180f, 180f, false, topLeft, arc, style = Stroke(width))
                    drawArc(color, 180f, 180f * part, false, topLeft, arc, style = Stroke(width))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(number, fontSize = size, lineHeight = size, color = colors.text, maxLines = 1)
                    if (unit.isNotEmpty() && value != null) {
                        Text(unit, fontSize = size * 0.6f, lineHeight = size * 0.7f, color = colors.secondaryText, maxLines = 1)
                    }
                }
            }
        }
        Text(
            // Immer zwei Zeilen hoch, damit die Bögen nebeneinander auf einer Höhe liegen.
            shown.name, Modifier.padding(top = 4.dp), fontSize = 11.sp, lineHeight = 14.sp, color = colors.text,
            minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        )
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

@Composable
fun HeadingCard(card: Card.Heading) {
    val colors = LocalHaColors.current
    Row(Modifier.fillMaxSize().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        card.icon?.let {
            MdiIcon(it, size = 20.dp, tint = colors.secondaryText)
            Spacer(Modifier.width(8.dp))
        }
        Title(card.text)
    }
}

@Composable
fun HistoryCard(card: Card.History, ha: HaClient) {
    HaCard(Modifier.fillMaxSize()) {
        Column(Modifier.padding(12.dp)) {
            val title = card.title ?: card.rows.singleOrNull()?.let { it.name ?: ha.states[it.entity]?.name ?: it.entity }
            title?.let { Title(it) }
            HistoryGraph(ha, card.rows, card.hours, Modifier.weight(1f).fillMaxWidth())
        }
    }
}

@Composable
fun GlanceCard(card: Card.Glance, ha: HaClient, onDetail: (String) -> Unit, onMenu: () -> Unit) {
    val colors = LocalHaColors.current
    HaCard(Modifier.fillMaxSize()) {
        Column(Modifier.padding(4.dp)) {
            card.title?.let { Box(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) { Title(it) } }
            card.rows.chunked(card.columns).forEach { line ->
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    line.forEach { row ->
                        val shown = shown(ha, row.entity, row.name, row.icon)
                        Column(
                            Modifier.weight(1f).fillMaxHeight().combinedClickable(onClick = { onDetail(row.entity) }, onLongClick = onMenu),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(shown.name, fontSize = 11.sp, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            StateIcon(shown, 32.dp, null)
                            Text(shown.detail, fontSize = 11.sp, color = colors.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    repeat(card.columns - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
fun WeatherCard(card: Card.Weather, ha: HaClient) {
    val colors = LocalHaColors.current
    val state = ha.states[card.entity]
    var forecast by remember(card.entity) { mutableStateOf<List<Forecast>>(emptyList()) }
    val connected = ha.activeUrl != null
    LaunchedEffect(card.entity, connected) {
        while (connected) {
            try {
                forecast = ha.forecast(card.entity)
            } catch (e: TimeoutCancellationException) {
                // Beim nächsten Mal wieder.
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Ohne Vorhersage bleibt der aktuelle Stand sichtbar.
            }
            delay(1_800_000)
        }
    }
    HaCard(Modifier.fillMaxSize()) {
        Column(Modifier.padding(12.dp)) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                MdiIcon(weatherIcon(state?.state.orEmpty()), size = 40.dp, tint = colors.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Title(card.name ?: state?.name ?: card.entity)
                    Text(state?.let { weatherText(it.state) } ?: tr("Kein Zustand", "No state"), fontSize = 12.sp, color = colors.secondaryText)
                }
                state?.attributes?.opt("temperature")?.let {
                    Text("$it ${state.attributes.optString("temperature_unit", "°C")}", fontSize = 24.sp, color = colors.text)
                }
            }
            Row(Modifier.fillMaxWidth()) {
                forecast.take(6).forEach { day ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(weekday(day.time), fontSize = 11.sp, color = colors.secondaryText)
                        MdiIcon(weatherIcon(day.condition), size = 20.dp, tint = colors.secondaryText)
                        Text(day.high?.let { "${it.roundToInt()}°" }.orEmpty(), fontSize = 12.sp, color = colors.text)
                        Text(day.low?.let { "${it.roundToInt()}°" }.orEmpty(), fontSize = 11.sp, color = colors.secondaryText)
                    }
                }
            }
        }
    }
}

private fun weekday(time: String) = runCatching {
    OffsetDateTime.parse(time).atZoneSameInstant(ZoneId.systemDefault()).dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
}.getOrDefault("")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipsCard(card: Card.Chips, ha: HaClient, onChip: (Chip) -> Unit, onMenu: () -> Unit) {
    val colors = LocalHaColors.current
    val visible = card.chips.filter { chip -> chip.visibility.all { it.met(ha.states[it.entity]?.state) } }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        visible.forEach { chip ->
            val state = chip.entity?.let { ha.states[it] }
            val icon = chip.icon ?: state?.icon()
                val label = chip.name ?: state?.name
            val text = when {
                chip.entity == null -> chip.name
                chip.content == "none" -> null
                chip.content == "name" -> label
                chip.content == "name-state" || chip.name != null -> "$label ${state?.display().orEmpty()}"
                else -> state?.display()
            }
            Row(
                Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(colors.card)
                    .border(1.dp, colors.divider, RoundedCornerShape(18.dp))
                    .combinedClickable(onClick = { onChip(chip) }, onLongClick = onMenu, onClickLabel = chip.name ?: state?.name)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                icon?.let { MdiIcon(it, size = 18.dp, tint = if (state?.active == true) colors.primary else colors.secondaryText) }
                text?.let { Text(it, fontSize = 13.sp, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}
