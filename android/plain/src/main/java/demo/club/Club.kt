package demo.club

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import demo.fields.installDateField
import dev.bracket.controls.installControls
import dev.bracket.controls.CONTROLS
import dev.bracket.renderer.*
import dev.bracket.runtime.RemoteScreen
import dev.bracket.runtime.Runtime

private const val BOOKS = "urn:example:shelf"

private fun Registry.installClub(omitFeatured: Boolean) {
    element(BOOKS, "bar") { node ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { node.children.find { it.tag == "text" }?.let { Render(it) } }
            node.children.find { it.tag == qualified(CONTROLS, "menu") }?.let { Render(it) }
        }
    }
    if (!omitFeatured) element(BOOKS, "featured") { Spotlight(it) }
    element(BOOKS, "meeting") { node ->
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.background(Color(0xFF5856CE), RoundedCornerShape(14.dp)).padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(node["month"].uppercase(), color = Color.White, style = MaterialTheme.typography.labelSmall)
                Text(node["day"], color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f)) {
                Text(node["time"], style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(node["place"], style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Children(node)
        }
    }
    element(BOOKS, "prompt") { node ->
        Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(node["label"], color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
                Children(node)
            }
        }
    }
    element(BOOKS, "invite") { node ->
        Button(onClick = { send(node) }, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp), enabled = enabled) {
            Text(node.text, style = MaterialTheme.typography.titleMedium)
        }
    }
    for (name in listOf("panel", "summary")) {
        element(BOOKS, name) { node ->
            val colors = MaterialTheme.colorScheme
            Surface(shape = RoundedCornerShape(20.dp),
                color = if (name == "summary") colors.primaryContainer else colors.surfaceContainer) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Children(node)
                }
            }
        }
    }
}

@Composable
private fun RenderContext.Spotlight(node: Element) {
    val violet = node["palette"] == "violet"
    val glow = if (violet) Color(0xFF9966DE) else Color(0xFFEB6E3D)
    val edge = if (violet) Color(0xFF29195E) else Color(0xFF4A1229)
    Card(shape = RoundedCornerShape(28.dp)) {
        Column(Modifier.fillMaxWidth().drawBehind {
            val origin = Offset(center.x, size.height * 0.38f)
            drawRect(Brush.radialGradient(listOf(glow, edge), origin, 235.dp.toPx()))
            for (radius in listOf(105, 134, 163)) {
                drawCircle(Color.White.copy(alpha = 0.18f), radius.dp.toPx(), origin, style = Stroke(1.dp.toPx()))
            }
            val r = 11.dp.toPx()
            val star = Path().apply {
                moveTo(0f, -r)
                quadraticTo(0f, 0f, r, 0f)
                quadraticTo(0f, 0f, 0f, r)
                quadraticTo(0f, 0f, -r, 0f)
                quadraticTo(0f, 0f, 0f, -r)
            }
            for (sign in listOf(-1, 1)) {
                translate(origin.x + sign * 120.dp.toPx(), origin.y - sign * 47.dp.toPx()) {
                    drawPath(star, Color.White)
                }
            }
        }.padding(vertical = 22.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(node["label"].uppercase(), color = Color.White, style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold, letterSpacing = 2.5.sp)
            for (child in node.children) {
                if (child.tag == "image") {
                    Box(Modifier.padding(vertical = 16.dp).rotate(if (violet) 6f else -6f)
                        .shadow(14.dp, RoundedCornerShape(7.dp))) { Render(child) }
                } else Render(child)
            }
        }
    }
}

class ClubRuntime(omit: String?) : Runtime("http://10.0.2.2:8790/", Registry().apply {
    installDateField()
    if (omit != "controls") installControls()
    installClub(omit == "featured")
})

class Club : ComponentActivity() {
    private val runtime by viewModels<ClubRuntime> {
        viewModelFactory { initializer { ClubRuntime(intent.getStringExtra("omit")) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val colors = if (isSystemInDarkTheme()) darkColorScheme(primary = Color(0xFFBDBBFF),
                onPrimary = Color(0xFF231E60), surface = Color(0xFF13121B), surfaceContainer = Color(0xFF211F2D))
                else lightColorScheme(primary = Color(0xFF5146BE))
            MaterialTheme(colorScheme = colors) {
                Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.safeDrawingPadding().padding(20.dp)) { RemoteScreen(runtime) }
                }
            }
        }
    }
}
