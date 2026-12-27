package de.halauncher

import android.content.res.AssetManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Material Design Icons mit denselben Namen wie in Home Assistant (ohne "mdi:"). */
object Mdi {
    private var family: FontFamily? = null
    private var codepoints: Map<String, String> = emptyMap()

    fun load(assets: AssetManager): FontFamily = family ?: run {
        codepoints = assets.open("mdi_codepoints.txt").bufferedReader().useLines { lines ->
            lines.associate {
                val (name, hex) = it.split(' ')
                name to String(Character.toChars(hex.toInt(16)))
            }
        }
        FontFamily(Font("mdi.ttf", assets)).also { family = it }
    }

    val names: List<String> get() = codepoints.keys.toList()

    fun glyph(name: String): String =
        codepoints[name.removePrefix("mdi:")] ?: codepoints.getValue("help-circle-outline")
}

@Composable
fun MdiIcon(name: String, modifier: Modifier = Modifier, size: Dp = 24.dp, tint: Color = LocalHaColors.current.text) {
    val assets = LocalContext.current.assets
    val family = remember { Mdi.load(assets) }
    // Icongröße soll nicht mit der Systemschriftgröße wachsen.
    val fontSize = with(LocalDensity.current) { size.toSp() }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Text(
            text = Mdi.glyph(name),
            style = TextStyle(fontFamily = family, fontSize = fontSize, lineHeight = fontSize, color = tint),
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

@Composable
fun MdiButton(name: String, label: String, onClick: () -> Unit, tint: Color = LocalHaColors.current.text) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { MdiIcon(name, tint = tint) }
}
