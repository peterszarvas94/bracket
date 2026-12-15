package demo.kyoto

import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.bracket.renderer.*
import kotlinx.coroutines.launch

class Kyoto : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val document = parseDocument(assets.open("kyoto.hxml").bufferedReader().use { it.readText() })
        val registry = Registry().apply {
            element("urn:example:travel", "guide") { Guide(it) }
        }
        setContent {
            val colors = if (isSystemInDarkTheme()) darkColorScheme(
                primary = Color(0xFFFF796D), secondaryContainer = Color(0xFF722E29),
                onSecondaryContainer = Color(0xFFFFDAD6)
            ) else lightColorScheme(
                primary = Color(0xFFBF281E), secondaryContainer = Color(0xFFFFDAD6),
                onSecondaryContainer = Color(0xFF801C14)
            )
            MaterialTheme(colorScheme = colors) { HXMLView(document, registry) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun RenderContext.Guide(node: Element) {
    val places = node.children
    var saved by rememberSaveable { mutableStateOf(places.filter { it["saved"] == "true" }.map { it["id"] }) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var alphabetical by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf("Explore" to Icons.Default.Place, "Day plan" to Icons.Default.DateRange, "Saved" to Icons.Default.Favorite)
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val assets = LocalContext.current.assets
    val photos = remember(places) {
        places.associate { place ->
            place["id"] to assets.open("photos/${place["photo"]}").use { BitmapFactory.decodeStream(it).asImageBitmap() }
        }
    }

    @Composable fun Photo(place: Element, modifier: Modifier) {
        Image(photos.getValue(place["id"]), null, modifier, contentScale = ContentScale.Crop)
    }

    @Composable fun Heart(place: Element) {
        val id = place["id"]
        val active = id in saved
        val scale = remember(id) { Animatable(1f) }
        val animation = rememberCoroutineScope()
        IconButton(onClick = {
            saved = if (active) saved - id else saved + id
            animation.launch {
                scale.snapTo(1.45f)
                scale.animateTo(1f, spring(dampingRatio = 0.45f))
            }
        }) {
            Icon(if (active) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                (if (active) "Unsave " else "Save ") + place["title"],
                modifier = Modifier.scale(scale.value),
                tint = if (active) MaterialTheme.colorScheme.primary else LocalContentColor.current)
        }
    }

    @Composable fun Feature(place: Element, clickable: Boolean) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.42f).clip(RoundedCornerShape(26.dp))) {
            val tap = if (clickable) Modifier.clickable { selected = place["id"] } else Modifier
            Photo(place, Modifier.matchParentSize())
            Column(Modifier.matchParentSize().background(Brush.verticalGradient(
                0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f)
            )).then(tap).padding(20.dp), verticalArrangement = Arrangement.Bottom) {
                Text(place["title"], color = Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("${place["kind"]} · ${place["duration"]}", color = Color.White, style = MaterialTheme.typography.bodyMedium)
            }
            Surface(Modifier.align(Alignment.TopEnd).padding(14.dp), shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)) { Heart(place) }
        }
    }

    ModalNavigationDrawer(drawerState = drawer, drawerContent = {
        ModalDrawerSheet(drawerState = drawer, modifier = Modifier.fillMaxWidth(0.84f)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Places", Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                    IconButton(onClick = { scope.launch { drawer.close() } }) { Icon(Icons.Default.Close, "Close") }
                }
                for (place in places) {
                    NavigationDrawerItem(
                        label = { Text(place["title"], fontWeight = FontWeight.Bold) },
                        icon = { Photo(place, Modifier.size(48.dp).clip(RoundedCornerShape(12.dp))) },
                        selected = false,
                        onClick = { scope.launch { drawer.close(); selected = place["id"] } }
                    )
                }
            }
        }
    }) {
        Scaffold(bottomBar = {
            ShortNavigationBar(
                modifier = Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)
                    .clip(CircleShape),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                windowInsets = WindowInsets(0)
            ) {
                tabs.forEachIndexed { index, (title, icon) ->
                    ShortNavigationBarItem(selected = tab == index, onClick = { tab = index },
                        icon = {
                            BadgedBox(badge = {
                                if (index == 2 && saved.isNotEmpty()) {
                                    Badge(containerColor = MaterialTheme.colorScheme.primary) { Text("${saved.size}") }
                                }
                            }) { Icon(icon, null) }
                        }, label = { Text(title) })
                }
            }
        }) { insets ->
            Crossfade(tab, label = "Tab") { page ->
                Column(Modifier.padding(insets).verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    val rows = when (page) {
                        1 -> places.sortedBy { it["at"] }
                        2 -> places.filter { it["id"] in saved }
                        else -> places.drop(1).let { rest -> if (alphabetical) rest.sortedBy { it["title"] } else rest }
                    }
                    if (page == 0) {
                        Header(node, alphabetical, { scope.launch { drawer.open() } }) { alphabetical = it }
                        places.firstOrNull()?.let { Feature(it, true) }
                    }
                    Text(if (page == 0) "More to explore" else tabs[page].first,
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    if (page == 2 && rows.isEmpty()) Text("No saved places")
                    for (place in rows) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Row(Modifier.weight(1f).clickable { selected = place["id"] },
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Photo(place, Modifier.size(76.dp).clip(RoundedCornerShape(17.dp)))
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(place["title"], style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    val label = if (page == 1) place["at"] else place["kind"]
                                    Text("$label · ${place["duration"]}", style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Heart(place)
                        }
                    }
                }
            }
        }
    }
    places.find { it["id"] == selected }?.let { place ->
        ModalBottomSheet(onDismissRequest = { selected = null }) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Feature(place, false)
                Children(place)
            }
        }
    }
}

@Composable private fun Header(node: Element, alphabetical: Boolean, browse: () -> Unit, sort: (Boolean) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton(onClick = browse) { Icon(Icons.Default.Menu, "Browse places") }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(Modifier.size(11.dp).background(Color(0xFFFF493D), CircleShape))
                Text(node["country"].uppercase(), style = MaterialTheme.typography.labelMedium, letterSpacing = 2.sp)
            }
            Text(node["city"], style = MaterialTheme.typography.displaySmall,
                fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
        }
        Box {
            FilledTonalIconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Sort places") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                for ((name, value) in listOf("Guide order" to false, "Name" to true)) {
                    DropdownMenuItem(text = { Text(name) }, onClick = { sort(value); menu = false },
                        trailingIcon = { if (alphabetical == value) Icon(Icons.Default.Check, "Selected") })
                }
            }
        }
    }
}
