package dev.bracket.controls

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.compose.ui.MotionDurationScale

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.CallMade
import androidx.compose.material.icons.automirrored.outlined.CallReceived
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import dev.bracket.renderer.Element
import dev.bracket.renderer.qualified
import dev.bracket.runtime.RemoteScreen
import dev.bracket.runtime.Runtime
import dev.bracket.runtime.RuntimeLabels
import kotlinx.coroutines.launch

private fun Element.child(tag: String) = children.firstOrNull { it.tag == tag }

class ScreenMotion(private val context: android.content.Context) : MotionDurationScale {
    internal var reduced by mutableStateOf(false)
    override val scaleFactor: Float
        get() = if (reduced) 0f else android.provider.Settings.Global.getFloat(
            context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f
        ).coerceAtLeast(0f)
}

val LocalScreenMotion = staticCompositionLocalOf<ScreenMotion?> { null }

/** Use in onCreate to let NativeScreen honor reduce-motion and system bar appearance. */
fun ComponentActivity.setNativeContent(content: @Composable () -> Unit) {
    enableEdgeToEdge()
    val motion = ScreenMotion(applicationContext)
    val recomposer = window.decorView.createLifecycleAwareWindowRecomposer(motion, lifecycle)
    setContent(parent = recomposer) {
        CompositionLocalProvider(LocalScreenMotion provides motion, content = content)
    }
}

/**
 * Renders the direct screen header as native app chrome and its body as
 * independently scrolling content.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NativeScreen(
    runtime: Runtime,
    labels: RuntimeLabels = RuntimeLabels(),
    rootAction: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val screen = runtime.screen
    val motion = LocalScreenMotion.current
    if (motion != null && screen != null) {
        SideEffect { motion.reduced = screen["reduce-motion"] == "true" }
    }
    val header = screen?.child("header")
    val tabs = header?.child(qualified(CONTROLS, "bottom-bar"))?.children.orEmpty()
        .filter { it.tag == "item" }
    val drawer = header?.child(qualified(CONTROLS, "drawer"))
    val menu = header?.child(qualified(CONTROLS, "menu"))
    val selectedFromDocument = header?.child(qualified(CONTROLS, "bottom-bar"))?.get("selected").orEmpty()
    val current = tabs.firstOrNull { it["name"] == selectedFromDocument }?.get("name")
        ?: tabs.firstOrNull()?.get("name").orEmpty()
    var menuOpen by remember { mutableStateOf(false) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val notifications = remember(runtime) { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboard.current

    LaunchedEffect(drawer != null) {
        if (drawer == null && drawerState.isOpen) drawerState.close()
    }

    fun dispatch(item: Element, isTab: Boolean = false) {
        if (runtime.loading || runtime.saving || runtime.registry.properties(item).disabled) return
        if (isTab && item["name"] == current && item["action"] != "tab") return
        when (item.tag) {
            qualified(CONTROLS, "copy") -> scope.launch { clipboard.setClipEntry(item.clipEntry()) }
            qualified(CONTROLS, "share") -> when {
                item["href"].isNotBlank() -> runtime.shareFile(item["href"], item["label"], context)
                item["text"].isNotBlank() -> context.startActivity(item.shareIntent())
            }
            else -> if (item["action"] == "root") rootAction() else runtime.follow(item)
        }
    }

    runtime.presented?.let { child ->
        if (child.isSheet) key(child) {
            val sheetState = rememberModalBottomSheetState(
                skipPartiallyExpanded = true,
                confirmValueChange = { value ->
                    when {
                        value != SheetValue.Hidden -> true
                        child.saving -> false
                        child.canGoBack || child.discardForm != null -> {
                            child.back()
                            false
                        }
                        else -> true
                    }
                }
            )
            ModalBottomSheet(
                onDismissRequest = child::back,
                sheetState = sheetState,
                sheetGesturesEnabled = !child.saving,
                properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !child.saving),
            ) {
                NativeScreen(child, labels, rootAction, Modifier.fillMaxWidth().fillMaxHeight(0.85f))
                BackHandler(enabled = child.saving) {}
            }
        } else Dialog(onDismissRequest = { if (!child.saving) child.back() },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            val view = LocalView.current
            val light = MaterialTheme.colorScheme.surface.luminance() > 0.5f
            SideEffect {
                (view.parent as? DialogWindowProvider)?.window?.let { window ->
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = light
                    controller.isAppearanceLightNavigationBars = light
                }
            }
            NativeScreen(child, labels, rootAction, Modifier.fillMaxSize())
        }
    }
    runtime.discardConfirmation?.let { form ->
        AlertDialog(
            onDismissRequest = runtime::cancelDiscard,
            title = { Text(form["discard-title"]) },
            confirmButton = {
                TextButton(onClick = runtime::confirmDiscard) {
                    Text(form["discard-label"].ifEmpty { "Discard" })
                }
            },
            dismissButton = {
                TextButton(onClick = runtime::cancelDiscard) {
                    Text(form["cancel-label"].ifEmpty { "Cancel" })
                }
            }
        )
    }

    ModalNavigationDrawer(
        modifier = modifier,
        drawerState = drawerState,
        gesturesEnabled = drawer != null && !runtime.loading && !runtime.saving,
        drawerContent = {
            ModalDrawerSheet(
                drawerState = drawerState,
                modifier = Modifier.fillMaxWidth(0.82f)
            ) {
                if (drawer != null) {
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)) {
                        Text(header?.get("title").orEmpty(), style = MaterialTheme.typography.titleLarge)
                        header?.get("subtitle")?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            IconButton(onClick = { scope.launch { drawerState.close() } }) {
                                Icon(Icons.Outlined.Close, contentDescription = drawer["close-label"])
                            }
                        }
                        tabs.forEach { item ->
                            NavigationDrawerItem(
                                label = { Text(item["label"]) },
                                icon = { Icon(item.icon(), contentDescription = null) },
                                selected = item["name"] == current,
                                onClick = {
                                    if (!runtime.loading && !runtime.saving &&
                                        !runtime.registry.properties(item).disabled) {
                                        scope.launch {
                                            drawerState.close()
                                            dispatch(item, isTab = true)
                                        }
                                    }
                                }
                            )
                        }
                        drawer.children.filter { it.tag == "item" }.forEach { item ->
                            NavigationDrawerItem(
                                label = { Text(item["label"]) },
                                icon = { Icon(item.icon(), contentDescription = null) },
                                selected = item["name"].isNotEmpty() && item["name"] == current,
                                onClick = {
                                    if (!runtime.loading && !runtime.saving &&
                                        !runtime.registry.properties(item).disabled) {
                                        scope.launch {
                                            drawerState.close()
                                            dispatch(item)
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    ) {
        Scaffold(
            snackbarHost = {
                SnackbarHost(notifications, Modifier.imePadding().padding(horizontal = 24.dp).padding(bottom = 76.dp)) { data ->
                    Surface(
                        onClick = data::dismiss,
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.inverseSurface,
                        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                        shadowElevation = 6.dp
                    ) {
                        Text(data.visuals.message, Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                            style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            topBar = {
                if (header != null || runtime.isPresented || runtime.canGoBack) {
                    TopAppBar(
                        navigationIcon = {
                            if (runtime.canGoBack || runtime.isPresented) {
                                IconButton(onClick = runtime::back, enabled = !runtime.saving) {
                                    if (runtime.canGoBack) {
                                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, header?.get("back-label").orEmpty().ifEmpty { "Back" })
                                    } else Icon(Icons.Outlined.Close, header?.get("close-label").orEmpty().ifEmpty { labels.dismiss })
                                }
                            }
                        },
                        title = {
                            Box {
                                if (menu != null) {
                                    TextButton(onClick = { menuOpen = true }, enabled = !runtime.loading && !runtime.saving) {
                                        Text(header["title"], Modifier.weight(1f, fill = false),
                                            style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Icon(Icons.Outlined.ArrowDropDown, null)
                                    }
                                } else {
                                    Text(header?.get("title").orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                    menu?.children?.forEach { item ->
                                        DropdownMenuItem(
                                            text = { Text(item.text.ifEmpty { item["label"] }) },
                                            trailingIcon = { if (item["selected"] == "true") Icon(Icons.Outlined.Check, null) },
                                            enabled = !runtime.loading && !runtime.saving &&
                                                !runtime.registry.properties(item).disabled,
                                            onClick = {
                                                menuOpen = false
                                                dispatch(item)
                                            }
                                        )
                                    }
                                }
                            }
                        },
                        actions = {
                            header?.child(qualified(CONTROLS, "actions"))?.children?.forEach { item ->
                                val enabled = !runtime.loading && !runtime.saving && !runtime.registry.properties(item).disabled
                                if (item.tag == "item" && item["icon"].isEmpty() && item["form"].isNotEmpty()) {
                                    TextButton(onClick = { dispatch(item) }, enabled = enabled) {
                                        Text(item["label"])
                                    }
                                } else if (item.tag == "item") {
                                    IconButton(onClick = { dispatch(item) }, enabled = enabled) {
                                        Icon(item.icon(), contentDescription = item["label"])
                                    }
                                } else if (item.tag == qualified(CONTROLS, "menu")) {
                                    var expanded by remember(item) { mutableStateOf(false) }
                                    Box {
                                        IconButton(onClick = { expanded = true }, enabled = enabled) {
                                            Icon(symbol(item["icon"]) ?: Icons.Outlined.MoreVert, contentDescription = item["label"])
                                        }
                                        DropdownMenu(expanded, { expanded = false }) {
                                            item.children.forEach option@{ option ->
                                                if (option.tag == "divider") {
                                                    HorizontalDivider()
                                                    return@option
                                                }
                                                val icon = when (option.tag) {
                                                    qualified(CONTROLS, "copy") -> Icons.Outlined.ContentCopy
                                                    qualified(CONTROLS, "share") -> Icons.Outlined.Share
                                                    else -> symbol(option["icon"])
                                                }
                                                val colors = if (option["destructive"] == "true") {
                                                    val error = MaterialTheme.colorScheme.error
                                                    MenuDefaults.itemColors(textColor = error, leadingIconColor = error)
                                                } else MenuDefaults.itemColors()
                                                DropdownMenuItem(
                                                    text = { Text(option.text.ifEmpty { option["label"] }) },
                                                    leadingIcon = icon?.let { { Icon(it, null) } },
                                                    colors = colors,
                                                    enabled = enabled && !runtime.registry.properties(option).disabled,
                                                    onClick = { expanded = false; dispatch(option) })
                                            }
                                        }
                                    }
                                }
                            }
                            if (drawer != null) {
                                IconButton(onClick = { scope.launch { drawerState.open() } },
                                    enabled = !runtime.loading && !runtime.saving) {
                                    Icon(Icons.Outlined.Menu, contentDescription = drawer["label"])
                                }
                            }
                        }
                    )
                }
            },
            bottomBar = {
                if (tabs.isNotEmpty()) {
                    NavigationBar {
                        tabs.forEach { item ->
                            NavigationBarItem(
                                selected = item["name"] == current,
                                enabled = !runtime.loading && !runtime.saving &&
                                    !runtime.registry.properties(item).disabled,
                                onClick = { dispatch(item, isTab = true) },
                                icon = { Icon(item.icon(), contentDescription = null) },
                                label = {
                                    BasicText(item["label"], maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        style = LocalTextStyle.current.copy(color = LocalContentColor.current),
                                        autoSize = TextAutoSize.StepBased(8.sp, LocalTextStyle.current.fontSize))
                                }
                            )
                        }
                    }
                }
            }
        ) { insets ->
            CompositionLocalProvider(LocalSnackbarHost provides notifications) {
                RemoteScreen(
                    runtime,
                    modifier = Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets).imePadding(),
                    labels = labels,
                    excludingTopLevel = setOf("header")
                )
            }
        }
    }
}

private fun Element.icon() = symbol(this["icon"]) ?: Icons.Outlined.Circle

internal fun symbol(name: String): ImageVector? = when (name) {
    "home" -> Icons.Outlined.Home
    "calendar" -> Icons.Outlined.CalendarToday
    "grid" -> Icons.Outlined.GridView
    "receipt" -> Icons.AutoMirrored.Outlined.ReceiptLong
    "avatar" -> Icons.Outlined.AccountCircle
    "plus" -> Icons.Outlined.Add
    "filter" -> Icons.Outlined.FilterList
    "edit" -> Icons.Outlined.Edit
    "share" -> Icons.Outlined.Share
    "link" -> Icons.Outlined.Link
    "delete" -> Icons.Outlined.Delete
    "status" -> Icons.Outlined.CheckCircle
    "unlink" -> Icons.Outlined.LinkOff
    "car" -> Icons.Outlined.DirectionsCar
    "history" -> Icons.Outlined.History
    "business" -> Icons.Outlined.Business
    "settings" -> Icons.Outlined.Settings
    "privacy" -> Icons.Outlined.Lock
    "key" -> Icons.Outlined.Key
    "help" -> Icons.AutoMirrored.Outlined.HelpOutline
    "music" -> Icons.Outlined.MusicNote
    "next" -> Icons.AutoMirrored.Outlined.KeyboardArrowRight
    "wallet" -> Icons.Outlined.AccountBalanceWallet
    "book" -> Icons.Outlined.Book
    "heart" -> Icons.Outlined.Favorite
    "person" -> Icons.Outlined.Person
    "arrow-down-left" -> Icons.AutoMirrored.Outlined.CallReceived
    "arrow-up-right" -> Icons.AutoMirrored.Outlined.CallMade
    "people" -> Icons.Outlined.People
    "list" -> Icons.AutoMirrored.Outlined.List
    "logout" -> Icons.AutoMirrored.Outlined.ExitToApp
    else -> null
}
