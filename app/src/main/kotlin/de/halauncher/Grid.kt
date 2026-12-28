package de.halauncher

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

private const val COLUMNS = 12

/** Die Karte wird so hoch, wie ihr Inhalt braucht; nur für Karten über die ganze Breite. */
const val CONTENT_HEIGHT = -1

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
        // Alle Karten einer Zeile werden so hoch wie die höchste.
        val lines = ArrayList<MutableList<Pair<Int, Int>>>()
        var column = COLUMNS
        spans.forEachIndexed { i, span ->
            if (column + span.columns > COLUMNS) {
                lines += mutableListOf<Pair<Int, Int>>()
                column = 0
            }
            lines.last() += i to column
            column += span.columns
        }
        fun heightOf(span: Span) = span.heightDp?.dp?.roundToPx() ?: (span.rows * rowHeight + (span.rows - 1) * gap)

        var top = 0
        val placed = ArrayList<Triple<androidx.compose.ui.layout.Placeable, Int, Int>>()
        lines.forEachIndexed { number, line ->
            if (number > 0) top += gap
            val own = line.singleOrNull()?.first?.takeIf { spans[it].heightDp == CONTENT_HEIGHT }
            if (own != null) {
                val width = x(spans[own].columns) - gap
                val placeable = measurables[own].measure(Constraints(minWidth = width, maxWidth = width))
                placed += Triple(placeable, x(0), top)
                top += placeable.height
                return@forEachIndexed
            }
            val lineHeight = line.maxOf { heightOf(spans[it.first]) }
            line.forEach { (i, start) ->
                val width = x(start + spans[i].columns) - gap - x(start)
                placed += Triple(measurables[i].measure(Constraints.fixed(width, lineHeight)), x(start), top)
            }
            top += lineHeight
        }
        val height = top
        layout(constraints.maxWidth, height) {
            placed.forEach { (placeable, px, py) -> placeable.placeRelative(px, py) }
        }
    }
}
