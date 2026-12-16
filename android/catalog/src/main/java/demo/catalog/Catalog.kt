package demo.catalog

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.bracket.controls.installControls
import dev.bracket.controls.installDeviceControls
import dev.bracket.renderer.Registry
import dev.bracket.richtext.installRichText
import dev.bracket.controls.NativeScreen
import dev.bracket.runtime.Runtime

class Catalog : ComponentActivity() {
    private val runtime by viewModels<Runtime> {
        viewModelFactory {
            initializer {
                val screen = intent.getStringExtra("screen")?.takeIf { it.matches(Regex("[a-z-]+")) }.orEmpty()
                val origin = intent.getStringExtra("origin") ?: "http://10.0.2.2:8793/"
                Runtime(origin.trimEnd('/') + "/$screen", Registry().apply {
                    installControls()
                    installRichText()
                    installDeviceControls()
                })
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    NativeScreen(runtime, rootAction = runtime::back)
                }
            }
        }
    }
}
