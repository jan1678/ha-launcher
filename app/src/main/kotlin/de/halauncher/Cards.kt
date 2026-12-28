package de.halauncher

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val CardShape = RoundedCornerShape(12.dp)

@Composable
fun HaCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val ha = LocalHaColors.current
    Surface(modifier, shape = CardShape, color = ha.card, border = BorderStroke(1.dp, ha.divider), content = content)
}

/** Gestrichelter Rahmen für den Bearbeiten-Modus. */
@Composable
fun Modifier.editOutline(enabled: Boolean): Modifier {
    if (!enabled) return this
    val color = LocalHaColors.current.primary
    return drawWithContent {
        drawContent()
        drawRoundRect(
            color = color,
            cornerRadius = CornerRadius(12.dp.toPx()),
            style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
        )
    }
}

/** Bild einer Karte: ein App-Icon oder ein MDI-Symbol im farbigen Kreis. */
data class CardImage(val bitmap: ImageBitmap? = null, val mdi: String = "help-circle-outline")

/** Zähler in der Akzentfarbe, wie die Badges in der HA-Seitenleiste. */
@Composable
fun Badge(count: Int, modifier: Modifier = Modifier) {
    Box(
        modifier.widthIn(min = 20.dp).height(20.dp).clip(CircleShape).background(LocalHaColors.current.accent).padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) { Text(if (count > 99) "99+" else "$count", color = Color.White, fontSize = 11.sp, lineHeight = 11.sp) }
}

@Composable
fun CardIcon(image: CardImage, size: Dp) {
    if (image.bitmap != null) {
        Image(image.bitmap, contentDescription = null, modifier = Modifier.size(size))
    } else {
        val ha = LocalHaColors.current
        Box(Modifier.size(size).clip(CircleShape).background(ha.primary.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            MdiIcon(image.mdi, size = size * 0.55f, tint = ha.primary)
        }
    }
}

/** Höhe einer Zelle mit Icon und Name, gleich auf Startseite, im Ordner und in „Apps“. */
val IconCellHeight = 92.dp

/** Icon mit Name darunter. Bei sechs je Zeile sind Icon und Schrift etwas kleiner. */
@Composable
fun IconCell(image: CardImage, label: String, perRow: Int, modifier: Modifier = Modifier, badge: Int = 0) {
    val dense = perRow >= 6
    Column(modifier.fillMaxSize().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            CardIcon(image, if (dense) 48.dp else 56.dp)
            if (badge > 0) Badge(badge, Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            fontSize = if (dense) 11.sp else 12.sp,
            color = LocalHaColors.current.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
        )
    }
}

/** Kachel wie die HA-„tile“-Karte. */
@Composable
fun TileCell(image: CardImage, label: String, detail: String, badge: Int = 0) {
    val ha = LocalHaColors.current
    HaCard(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            CardIcon(image, 36.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(label, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = ha.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(detail, fontSize = 12.sp, lineHeight = 16.sp, color = ha.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (badge > 0) Badge(badge)
        }
    }
}

@Composable
fun OutlineButton(icon: String, label: String, onClick: () -> Unit) {
    val ha = LocalHaColors.current
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).height(56.dp).clip(CardShape)
            .border(1.dp, ha.primary, CardShape).clickable(onClick = onClick).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MdiIcon(icon, tint = ha.primary)
        Spacer(Modifier.width(8.dp))
        Text(label, color = ha.primary, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, lineHeight = 18.sp)
    }
}
