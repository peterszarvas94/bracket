package demo.reading

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.bracket.renderer.*
import kotlin.math.roundToInt

private const val READER = "urn:example:reader"
private val seafoam = Color(0xFF87F0DB)

private fun Registry.installReader() {
    element(READER, "title") { node ->
        Text(node.text, Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall,
            fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
    }
    element(READER, "book") { Book(it) }
    field(READER, "progress") { node, value, edit ->
        val total = (node["pages"].toIntOrNull() ?: 1).coerceAtLeast(1)
        val page = (value.toIntOrNull() ?: 0).coerceIn(0, total)
        Slider(page.toFloat(), { edit(it.roundToInt().toString()) }, Modifier.semantics {
            contentDescription = "Page"
            stateDescription = "$page of $total"
        }, enabled = enabled, valueRange = 0f..total.toFloat(),
            colors = SliderDefaults.colors(thumbColor = seafoam, activeTrackColor = seafoam,
                inactiveTrackColor = Color.White.copy(alpha = 0.25f)))
        Text("Page $page of $total", style = MaterialTheme.typography.labelMedium)
    }
    field(READER, "favorite") { node, value, edit ->
        val saved = value == "on"
        IconToggleButton(saved, { edit(if (it) "on" else "off") }, enabled = enabled) {
            Icon(if (saved) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                "Favorite ${node["label"]}", tint = if (saved) Color(0xFFE84968) else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    element(READER, "journal") { node ->
        Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Edit, null, tint = MaterialTheme.colorScheme.primary)
                    Text(node["label"], style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Children(node)
            }
        }
    }
}

@Composable
private fun RenderContext.Book(node: Element) {
    val current = node["label"].isNotEmpty()
    val ocean = Brush.linearGradient(listOf(Color(0xFF15535D), Color(0xFF0A1F3B)))
    val card = if (current) Modifier.background(ocean, RoundedCornerShape(24.dp)).padding(16.dp) else Modifier
    Row(Modifier.fillMaxWidth().then(card), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        node.children.find { it.tag == "image" }?.let {
            Box(Modifier.shadow(6.dp, RoundedCornerShape(6.dp))) { Render(it) }
        }
        val ink = if (current) Color.White else MaterialTheme.colorScheme.onSurface
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (current) Text(node["label"].uppercase(), color = seafoam, letterSpacing = 1.6.sp,
                style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            Text(node["title"], color = ink, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge)
            Text(node["author"], color = ink.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium)
            CompositionLocalProvider(LocalContentColor provides ink) {
                for (child in node.children) {
                    if (child.tag == "text" || child.tag == qualified(READER, "progress")) Render(child)
                }
            }
        }
        node.children.find { it.tag == qualified(READER, "favorite") }?.let { Render(it) }
    }
}

class Reading : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val document = parseDocument(assets.open("reading.hxml").bufferedReader().use { it.readText() })
        val registry = Registry().apply { installReader() }
        enableEdgeToEdge()
        setContent {
            val colors = if (isSystemInDarkTheme()) darkColorScheme(primary = seafoam, onPrimary = Color(0xFF003833),
                surface = Color(0xFF101A1E), surfaceContainer = Color(0xFF1E2C31))
                else lightColorScheme(primary = Color(0xFF086962), surfaceContainer = Color(0xFFEEF5F4))
            MaterialTheme(colorScheme = colors) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 12.dp)) {
                        HXMLView(document, registry)
                    }
                }
            }
        }
    }
}
