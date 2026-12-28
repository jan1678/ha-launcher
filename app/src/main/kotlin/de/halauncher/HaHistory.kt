package de.halauncher

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private val SeriesColors = listOf(0xFF4269D0, 0xFFF4BD4A, 0xFFFF725C, 0xFF6CC5B0, 0xFFA463F2, 0xFFFF8AB7, 0xFF9C6B4E, 0xFF3CA951, 0xFF17BECF, 0xFF6B6ECF, 0xFFBCBD22, 0xFF8C2D2D).map { Color(it) }

/**
 * Verlauf der Entitäten: Zahlen als Linien, andere Zustände als farbige Balken.
 * [modifier] bestimmt die Höhe; die Grafik füllt, was die Beschriftung übrig lässt.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryGraph(ha: HaClient, rows: List<EntityRow>, hours: Int, modifier: Modifier = Modifier) {
    val colors = LocalHaColors.current
    val ids = rows.map { it.entity }
    var data by remember(ids, hours) { mutableStateOf<Map<String, List<HistoryPoint>>?>(null) }
    var end by remember(ids, hours) { mutableStateOf(0.0) }
    var error by remember(ids, hours) { mutableStateOf<String?>(null) }
    val connected = ha.activeUrl != null
    LaunchedEffect(ids, hours, connected) {
        while (connected) {
            try {
                data = ha.history(ids, hours)
                end = System.currentTimeMillis() / 1000.0
                error = null
            } catch (e: CancellationException) {
                // Ein Zeitablauf der Anfrage soll das Nachladen nicht beenden.
                if (e !is kotlinx.coroutines.TimeoutCancellationException) throw e
                error = tr("Home Assistant antwortet nicht.", "Home Assistant is not responding.")
            } catch (e: Exception) {
                error = "Home Assistant: ${e.message}"
            }
            delay(300_000)
        }
    }

    Column(modifier) {
        val loaded = data
        if (loaded == null || loaded.values.all { it.isEmpty() }) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    error ?: if (!connected) tr("Keine Verbindung", "No connection") else if (loaded == null) tr("Verlauf wird geladen …", "Loading history …") else tr("Kein Verlauf vorhanden", "No history"),
                    color = colors.secondaryText, fontSize = 12.sp,
                )
            }
            return@Column
        }
        val start = end - hours * 3600.0
        val numeric = rows.filter { row -> loaded[row.entity].orEmpty().any { it.state.toDoubleOrNull() != null } }
        // Entitäten, die im ganzen Zeitraum nicht verfügbar waren, bekommen keinen leeren Balken.
        val other = (rows - numeric.toSet()).filter { row ->
            rows.size == 1 || loaded[row.entity].orEmpty().any { it.state != "unavailable" && it.state != "unknown" }
        }
        val values = numeric.flatMap { row -> loaded[row.entity].orEmpty().mapNotNull { it.state.toDoubleOrNull() } }
        var low = values.minOrNull() ?: 0.0
        var high = values.maxOrNull() ?: 1.0
        if (high - low < 1e-9) {
            low -= 1
            high += 1
        }
        fun name(row: EntityRow) = row.name ?: ha.states[row.entity]?.name ?: row.entity
        fun format(value: Double) = String.format("%.${if (high - low < 10) 1 else 0}f", value)

        if (numeric.isNotEmpty()) {
            val units = numeric.mapNotNull { ha.states[it.entity]?.attributes?.optString("unit_of_measurement")?.ifEmpty { null } }.distinct()
            Text("${format(high)} ${units.singleOrNull().orEmpty()}", color = colors.secondaryText, fontSize = 11.sp)
            val divider = colors.divider
            Canvas(Modifier.weight(1f).fillMaxWidth()) {
                drawLine(divider, Offset(0f, 0f), Offset(size.width, 0f))
                drawLine(divider, Offset(0f, size.height), Offset(size.width, size.height))
                numeric.forEach { row ->
                    val color = SeriesColors[rows.indexOf(row) % SeriesColors.size]
                    val path = Path()
                    var drawing = false
                    var lastY = 0f
                    fun x(time: Double) = ((time - start) / (end - start)).toFloat().coerceIn(0f, 1f) * size.width
                    loaded[row.entity].orEmpty().forEach { point ->
                        val value = point.state.toDoubleOrNull()
                        val px = x(point.time)
                        // Stufen: Ein Wert gilt, bis der nächste kommt. Nicht verfügbare Zeiten bleiben leer.
                        if (drawing) path.lineTo(px, lastY)
                        if (value == null) drawing = false else {
                            lastY = (size.height * (1 - (value - low) / (high - low))).toFloat()
                            if (drawing) path.lineTo(px, lastY) else path.moveTo(px, lastY)
                            drawing = true
                        }
                    }
                    if (drawing) path.lineTo(size.width, lastY)
                    drawPath(path, color, style = Stroke(1.5.dp.toPx()))
                }
            }
            Text(format(low), color = colors.secondaryText, fontSize = 11.sp)
        }
        other.forEach { row ->
            val points = loaded[row.entity].orEmpty()
            if (other.size > 1 || numeric.isNotEmpty()) Text(name(row), color = colors.secondaryText, fontSize = 11.sp, maxLines = 1)
            val states = points.map { it.state }.distinct()
            val domain = row.entity.substringBefore('.')
            fun color(state: String) = when (state) {
                "off", "closed", "locked", "not_home", "idle", "unavailable", "unknown", "disarmed" -> colors.divider
                "on", "open", "unlocked", "home", "playing" -> if (domain == "light" || domain == "switch" || domain == "input_boolean") Color(0xFFFFA000) else colors.primary
                else -> SeriesColors[states.indexOf(state) % SeriesColors.size]
            }
            // Der aktuelle Zustand steht über dem Balken, sonst sagt die Farbe allein nichts.
            if (numeric.isEmpty()) ha.states[row.entity]?.let { Text(it.display(), color = colors.text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Canvas(Modifier.height(if (numeric.isEmpty()) 24.dp else 12.dp).fillMaxWidth().padding(vertical = 2.dp)) {
                points.forEachIndexed { i, point ->
                    val from = ((point.time - start) / (end - start)).toFloat().coerceIn(0f, 1f)
                    val to = (((points.getOrNull(i + 1)?.time ?: end) - start) / (end - start)).toFloat().coerceIn(0f, 1f)
                    drawRect(color(point.state), Offset(from * size.width, 0f), Size((to - from) * size.width, size.height))
                }
            }
        }
        // Reine Balken stehen oben; die Zeitachse folgt direkt darunter.
        Row(Modifier.fillMaxWidth()) {
            Text(if (hours % 24 == 0 && hours > 24) tr("vor ${hours / 24} Tagen", "${hours / 24} days ago") else tr("vor $hours Std.", "$hours h ago"), Modifier.weight(1f), color = colors.secondaryText, fontSize = 11.sp)
            Text(tr("jetzt", "now"), color = colors.secondaryText, fontSize = 11.sp)
        }
        if (numeric.size > 1) {
            FlowRow(Modifier.fillMaxWidth(), maxLines = 3) {
                numeric.forEach { row ->
                    Row(Modifier.padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(SeriesColors[rows.indexOf(row) % SeriesColors.size]))
                        Spacer(Modifier.width(4.dp))
                        Text(name(row), color = colors.secondaryText, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
