package demo.catalog

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.bracket.controls.installControls
import dev.bracket.controls.installDeviceControls
import dev.bracket.renderer.Registry
import dev.bracket.runtime.RemoteScreen
import dev.bracket.runtime.Runtime

class Catalog : ComponentActivity() {
    private val runtime by viewModels<Runtime> {
        viewModelFactory {
            initializer {
                val screen = intent.getStringExtra("screen")?.takeIf { it.matches(Regex("[a-z-]+")) }.orEmpty()
                Runtime("http://10.0.2.2:8792/$screen", Registry().apply {
                    installControls()
                    installDeviceControls()
                })
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    RemoteScreen(runtime, Modifier.safeDrawingPadding().padding(20.dp))
                }
            }
        }
    }
}
