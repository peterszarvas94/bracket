package demo.sessions

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.bracket.datastar.Datastar
import dev.bracket.renderer.Registry
import dev.bracket.runtime.RemoteScreen
import dev.bracket.runtime.Runtime
import java.net.CookieHandler
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.*
import org.json.JSONObject

class Account(app: Application) : AndroidViewModel(app) {
    private val cookies = Cookies(app)
    var runtime by mutableStateOf<Runtime?>(null)
        private set
    var busy by mutableStateOf(true)
        private set
    var denied by mutableStateOf(false)
        private set
    var message by mutableStateOf("")
        private set
    var email by mutableStateOf("admin2@bandcash.local")
    var code by mutableStateOf("")
    var verifying by mutableStateOf(false)
        private set

    init {
        // HttpURLConnection uses the process-wide handler. Install it once
        // before opening any connections in this single-origin example.
        CookieHandler.setDefault(cookies)
        viewModelScope.launch {
            withContext(Dispatchers.IO) { cookies.restore() }
            openGroups()
            busy = false
        }
    }

    fun openGroups() {
        denied = false
        val plugin = Datastar()
        val registry = Registry().apply {
            installEditors(plugin.signals)
            installFiles(cookies::writeHeaders)
        }
        runtime = Runtime("$ORIGIN/groups", registry = registry, plugin = plugin,
            headers = { _, method -> if (method == "GET") emptyMap() else cookies.writeHeaders() },
            onResponse = { response ->
                when {
                    response.status == 401 || response.redirect?.path == "/login" -> {
                        retire()
                        cookies.forget()
                    }
                    response.status == 403 || response.redirect?.path == "/groups" -> {
                        retire()
                        denied = true
                    }
                }
            })
    }

    private fun retire() {
        runtime?.close()
        runtime = null
    }

    override fun onCleared() = retire()

    fun resetForm() {
        message = ""
        code = ""
        verifying = false
    }

    enum class Action { SendCode, Verify, SignOut }

    fun perform(action: Action) {
        if (busy) return
        busy = true
        denied = false
        message = ""
        retire()
        viewModelScope.launch {
            try {
                when (action) {
                    Action.SendCode -> {
                        withContext(Dispatchers.IO) {
                            request("/login", "GET")
                            check(request("/login", "POST", signals("email", email)).startsWith("/verify?"))
                        }
                        verifying = true
                    }
                    Action.Verify -> {
                        withContext(Dispatchers.IO) {
                            check(request("/verify", "POST", signals("code", code)) == "/groups")
                            cookies.remember()
                        }
                        resetForm()
                        email = ""
                        openGroups()
                    }
                    Action.SignOut -> withContext(Dispatchers.IO) {
                        check(request("/session", "DELETE") == "/login")
                    }
                }
            } catch (e: Exception) {
                ensureActive()
                message = when (action) {
                    Action.SendCode -> "Couldn’t request a code."
                    Action.Verify -> "Couldn’t verify the code."
                    Action.SignOut -> "Signed out here. Server sign-out unconfirmed."
                }
            } finally {
                if (action == Action.SignOut) cookies.forget()
                busy = false
            }
        }
    }

    private fun signals(name: String, value: String) = JSONObject()
        .put("inputs", JSONObject().put(name, JSONObject().put("value", value)))
        .put("purpose", "login").put("email", email).put("returnTo", "/groups")

    private fun request(path: String, method: String, signals: JSONObject? = null): String {
        val connection = URL(ORIGIN + path).openConnection() as HttpURLConnection
        with(connection) {
            try {
                instanceFollowRedirects = false
                useCaches = false
                connectTimeout = 10_000
                readTimeout = 10_000
                requestMethod = method
                if (method != "GET") cookies.writeHeaders().forEach { (k, v) -> setRequestProperty(k, v) }
                if (signals != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    val body = signals.toString().toByteArray()
                    setFixedLengthStreamingMode(body.size)
                    outputStream.use { it.write(body) }
                }
                check(responseCode == if (method == "GET") 200 else 303)
                return getHeaderField("Location").orEmpty()
            } finally {
                disconnect()
            }
        }
    }
}

class Sessions : ComponentActivity() {
    private val account by viewModels<Account>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val colors = if (isSystemInDarkTheme()) darkColorScheme(primary = Color(0xFFFFB86A), onPrimary = Color.Black)
                else lightColorScheme(primary = Color(0xFFAC4500))
            MaterialTheme(colorScheme = colors) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().padding(20.dp)) {
                        val runtime = account.runtime
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Bandcash", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                            if (runtime != null || account.denied) {
                                TextButton(onClick = { account.perform(Account.Action.SignOut) }) { Text("Sign out") }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        if (runtime != null) key(runtime) {
                            BackHandler(runtime.canGoBack) { runtime.back() }
                            RemoteScreen(runtime)
                        }
                        else Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            if (account.message.isNotEmpty()) Text(account.message)
                            when {
                                account.busy -> CircularProgressIndicator()
                                account.denied -> {
                                    Text("Access denied.")
                                    TextButton(onClick = account::openGroups) { Text("Bands") }
                                }
                                account.verifying -> {
                                    Text(account.email)
                                    OutlinedTextField(account.code, { account.code = it }, singleLine = true,
                                        label = { Text("Email code") }, visualTransformation = PasswordVisualTransformation(),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                                    Button(onClick = { account.perform(Account.Action.Verify) },
                                        enabled = account.code.length == 6) { Text("Sign in") }
                                    TextButton(onClick = account::resetForm) { Text("Start over") }
                                }
                                else -> {
                                    OutlinedTextField(account.email, { account.email = it }, singleLine = true,
                                        label = { Text("Email") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                                    Button(onClick = { account.perform(Account.Action.SendCode) },
                                        enabled = account.email.isNotBlank()) { Text("Send code") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
