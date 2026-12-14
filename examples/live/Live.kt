package demo.live

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.bracket.datastar.Datastar
import dev.bracket.runtime.RemoteScreen
import dev.bracket.runtime.Runtime

class LiveRuntime : Runtime("http://10.0.2.2:8791/books/a", plugin = Datastar())

class Live : ComponentActivity() {
    private val runtime by viewModels<LiveRuntime>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.safeDrawingPadding().imePadding().padding(20.dp)) {
                        RemoteScreen(runtime)
                    }
                }
            }
        }
    }
}
