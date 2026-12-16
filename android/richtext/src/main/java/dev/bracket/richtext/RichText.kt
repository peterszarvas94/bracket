package dev.bracket.richtext

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.mohamedrejeb.richeditor.annotation.ExperimentalRichTextApi
import com.mohamedrejeb.richeditor.model.HeadingStyle
import com.mohamedrejeb.richeditor.model.RichTextState
import com.mohamedrejeb.richeditor.ui.BasicRichTextEditor
import com.mohamedrejeb.richeditor.ui.material3.RichText
import dev.bracket.renderer.Element
import dev.bracket.renderer.Registry
import org.jsoup.Jsoup

private const val RICH = "urn:bracket:rich-text"

private fun Element.label(key: String, fallback: String) = this["$key-label"].ifEmpty { fallback }

@OptIn(ExperimentalRichTextApi::class)
fun Registry.installRichText() {
    element(RICH, "text") { node ->
        val html = attribute(node, "value")
        val handler = LocalUriHandler.current
        val active = enabled
        CompositionLocalProvider(LocalUriHandler provides object : UriHandler {
            override fun openUri(uri: String) {
                if (active && allowedLink(uri)) handler.openUri(uri)
            }
        }) {
            RichText(document(html), style = MaterialTheme.typography.bodyLarge)
        }
    }
    field(RICH, "editor") { node, value, edit ->
        val title = attribute(node, "label").ifBlank { node["name"] }
        val hint = attribute(node, "placeholder")
        var open by rememberSaveable(node["name"], value) { mutableStateOf(false) }
        val preview = document(value)
        Surface(
            onClick = { open = true }, enabled = enabled, modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    Icon(Icons.Outlined.Edit, node.label("edit", "Edit"), Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                }
                if (preview.annotatedString.isEmpty()) {
                    Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text(preview.annotatedString, maxLines = 6, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
        }
        if (open && enabled) {
            Editor(title, hint, value, node, { open = false }) {
                open = false
                edit(it)
            }
        }
    }
}

@Composable
private fun document(html: String): RichTextState {
    val accent = MaterialTheme.colorScheme.primary
    return remember(html, accent) {
        parseDocument(html).apply { config.linkColor = accent }
    }
}

// Keep the editor's undo stack and selection local. Only Done touches the form.
@Composable
private fun Editor(title: String, hint: String, html: String, node: Element, cancel: () -> Unit, done: (String) -> Unit) {
    val draft = rememberSaveable(html, saver = draftSaver) { parseDocument(html) }
    val original = remember(html) { parseDocument(html).toHtml() }
    val accent = MaterialTheme.colorScheme.primary
    LaunchedEffect(accent) { draft.config.linkColor = accent }
    Dialog(onDismissRequest = cancel, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val focus = remember { FocusRequester() }
        val view = LocalView.current
        val light = MaterialTheme.colorScheme.surface.luminance() > 0.5f
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let {
                WindowCompat.getInsetsController(it, view).isAppearanceLightStatusBars = light
            }
        }
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = cancel) { Icon(Icons.Outlined.Close, node.label("cancel", "Cancel")) }
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    IconButton({ draft.history.undo() }, enabled = draft.history.canUndo) {
                        Icon(Icons.AutoMirrored.Outlined.Undo, node.label("undo", "Undo"))
                    }
                    IconButton({ draft.history.redo() }, enabled = draft.history.canRedo) {
                        Icon(Icons.AutoMirrored.Outlined.Redo, node.label("redo", "Redo"))
                    }
                    TextButton(onClick = {
                        val output = draft.toHtml()
                        done(when {
                            output == original -> html
                            draft.annotatedString.isEmpty() -> ""
                            else -> fragment(output).html()
                        })
                    }) { Text(node.label("done", "Done")) }
                }
                HorizontalDivider()
                BasicRichTextEditor(
                    state = draft,
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(20.dp).focusRequester(focus),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(accent),
                    decorationBox = { input ->
                        Box {
                            if (draft.annotatedString.isEmpty()) Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            input()
                        }
                    }
                )
                FormatBar(draft, node)
            }
        }
        LaunchedEffect(Unit) { focus.requestFocus() }
    }
}

// RC14 exports punctuation as HTML5 names like &period; that the Swift reader
// doesn't know. Serialize as UTF-8 without adding whitespace between marks.
private fun fragment(html: String) = Jsoup.parseBodyFragment(html).apply {
    outputSettings().prettyPrint(false)
}.body()

private fun parseDocument(html: String): RichTextState {
    val body = fragment(html)
    // Compose uses one textDecoration property. A nested tag otherwise
    // overwrites the outer decoration on the next edit.
    for (mark in body.select("u s, s u")) {
        mark.tagName("span").attr("style", "text-decoration: underline line-through")
    }
    return RichTextState().apply {
        // Otherwise Enter after a heading copies its size and weight into body text.
        config.preserveStyleOnEmptyLine = false
        setHtml(body.html())
    }
}

private val draftSaver = listSaver<RichTextState, Any>(
    save = { listOf(it.toHtml(), it.selection.start, it.selection.end) },
    restore = { saved ->
        parseDocument(saved[0] as String).apply {
            selection = TextRange(saved[1] as Int, saved[2] as Int)
        }
    }
)

// Adapted from Compose Rich Editor's RichTextStyleRow (Apache-2.0).
@Composable
private fun FormatBar(state: RichTextState, node: Element) {
    val compact = node["toolbar"] == "compact"
    var headings by remember { mutableStateOf(false) }
    var link by remember { mutableStateOf(false) }
    val style = state.currentSpanStyle
    BoxWithConstraints(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer)) {
        Row(Modifier.horizontalScroll(rememberScrollState()).widthIn(min = maxWidth),
            horizontalArrangement = Arrangement.SpaceEvenly) {
            if (!compact) {
                Box {
                    Tool(node.label("style", "Paragraph style"), Icons.Outlined.TextFields, state.currentHeadingStyle != HeadingStyle.Normal) { headings = true }
                    DropdownMenu(headings, { headings = false }) {
                        for ((label, level) in listOf(
                            node.label("paragraph", "Paragraph") to HeadingStyle.Normal,
                            node.label("heading", "Heading") to HeadingStyle.H2,
                            node.label("subheading", "Subheading") to HeadingStyle.H3
                        )) {
                            DropdownMenuItem(text = { Text(label) }, onClick = {
                                headings = false
                                state.setHeadingStyle(level)
                            })
                        }
                    }
                }
            }
            Tool(node.label("bold", "Bold"), Icons.Outlined.FormatBold, style.fontWeight == FontWeight.Bold) {
                state.toggleSpanStyle(SpanStyle(fontWeight = FontWeight.Bold))
            }
            Tool(node.label("italic", "Italic"), Icons.Outlined.FormatItalic, style.fontStyle == FontStyle.Italic) {
                state.toggleSpanStyle(SpanStyle(fontStyle = FontStyle.Italic))
            }
            if (!compact) {
                Tool(node.label("underline", "Underline"), Icons.Outlined.FormatUnderlined, style.textDecoration?.contains(TextDecoration.Underline) == true) {
                    state.toggleSpanStyle(SpanStyle(textDecoration = TextDecoration.Underline))
                }
                Tool(node.label("strike", "Strikethrough"), Icons.Outlined.StrikethroughS, style.textDecoration?.contains(TextDecoration.LineThrough) == true) {
                    state.toggleSpanStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                }
                Tool(node.label("bullets", "Bullets"), Icons.AutoMirrored.Outlined.FormatListBulleted, state.isUnorderedList) { state.toggleUnorderedList() }
                Tool(node.label("numbered", "Numbered list"), Icons.Outlined.FormatListNumbered, state.isOrderedList) { state.toggleOrderedList() }
            }
            Tool(node.label("link", "Link"), Icons.Outlined.Link, state.isLink) { link = true }
        }
    }
    if (link) LinkDialog(state, node) { link = false }
}

@Composable
private fun Tool(label: String, icon: ImageVector, active: Boolean, click: () -> Unit) {
    IconButton(onClick = click, modifier = Modifier.semantics { selected = active },
        colors = if (active) IconButtonDefaults.filledTonalIconButtonColors() else IconButtonDefaults.iconButtonColors()
    ) { Icon(icon, label) }
}

private fun allowedLink(url: String) = Uri.parse(url).scheme?.lowercase() in setOf("https", "http", "mailto", "tel")

@Composable
private fun LinkDialog(state: RichTextState, node: Element, close: () -> Unit) {
    var address by rememberSaveable { mutableStateOf(state.selectedLinkUrl.orEmpty()) }
    val url = address.trim()
    AlertDialog(
        onDismissRequest = close, title = { Text(node.label("link", "Link")) },
        text = { OutlinedTextField(address, { address = it }, singleLine = true, label = { Text(node.label("address", "Address")) }) },
        confirmButton = {
            TextButton(enabled = allowedLink(url), onClick = {
                when {
                    state.isLink -> state.updateLink(url)
                    state.selection.collapsed -> state.addLink(url, url)
                    else -> state.addLinkToSelection(url)
                }
                close()
            }) { Text(node.label("apply", "Apply")) }
        },
        dismissButton = {
            if (state.isLink) TextButton({ state.removeLink(); close() }) { Text(node.label("remove", "Remove")) }
            TextButton(close) { Text(node.label("cancel", "Cancel")) }
        }
    )
}
