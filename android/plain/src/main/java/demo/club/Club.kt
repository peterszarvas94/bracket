package demo.club

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import demo.fields.installDateField
import dev.bracket.controls.installControls
import dev.bracket.renderer.Registry
import dev.bracket.runtime.RemoteScreen
import dev.bracket.runtime.Runtime

class ClubRuntime(omit: String?) : Runtime("http://10.0.2.2:8790/", Registry().apply {
    installDateField()
    if (omit != "controls") installControls()
    if (omit != "featured") element("urn:example:shelf", "featured") { node ->
        Card {
            Column(Modifier.fillMaxWidth().padding(20.dp)) {
                Text("This month", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(12.dp))
                Children(node)
            }
        }
    }
})

class Club : ComponentActivity() {
    private val runtime by viewModels<ClubRuntime> {
        viewModelFactory { initializer { ClubRuntime(intent.getStringExtra("omit")) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                BackHandler(runtime.canGoBack) { runtime.back() }
                Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.safeDrawingPadding().padding(20.dp)) { RemoteScreen(runtime) }
                }
            }
        }
    }
}
