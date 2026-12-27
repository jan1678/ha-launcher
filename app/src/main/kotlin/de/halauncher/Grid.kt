package de.halauncher

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

private const val COLUMNS = 12

/** [heightDp] ersetzt die aus den Zeilen berechnete Höhe. */
data class Span(val columns: Int, val rows: Int, val heightDp: Int? = null)

/** Raster wie in der HA-Sections-Ansicht: 12 Spalten, einstellbare Zeilenhöhe, 8 dp Abstand. */
@Composable
fun SectionGrid(spans: List<Span>, rowHeightDp: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val gap = 8.dp.roundToPx()
        val rowHeight = rowHeightDp.dp.roundToPx()
        val cell = (constraints.maxWidth - gap * (COLUMNS - 1)) / COLUMNS.toFloat()
        fun x(column: Int) = (column * (cell + gap)).toInt()

        // Karten der Reihe nach setzen; eine neue Zeile beginnt, wenn die Breite nicht reicht.
        var column = 0
        var top = 0
        var lineHeight = 0
        val placed = measurables.mapIndexed { i, measurable ->
            val span = spans[i]
            if (column + span.columns > COLUMNS) {
                column = 0
                top += lineHeight + gap
                lineHeight = 0
            }
            val width = x(column + span.columns) - gap - x(column)
            val height = span.heightDp?.dp?.roundToPx() ?: (span.rows * rowHeight + (span.rows - 1) * gap)
            val result = Triple(measurable.measure(Constraints.fixed(width, height)), x(column), top)
            column += span.columns
            lineHeight = maxOf(lineHeight, height)
            result
        }
        val height = top + lineHeight
        layout(constraints.maxWidth, height) {
            placed.forEach { (placeable, px, py) -> placeable.placeRelative(px, py) }
        }
    }
}
