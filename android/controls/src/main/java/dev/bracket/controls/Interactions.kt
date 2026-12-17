package dev.bracket.controls

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import android.content.ClipData
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import kotlinx.coroutines.launch
import dev.bracket.renderer.Registry
import dev.bracket.renderer.Element
import kotlin.math.abs

internal fun Element.clipEntry() = ClipEntry(ClipData.newPlainText(this["label"], this["value"]))

internal fun Registry.installInteractions() {
    element(CONTROLS, "gesture") { node ->
        val action = node.children.firstOrNull { it.tag == "behavior" }
        val canAct = enabled
        Box(Modifier.pointerInput(node, canAct) {
            if (!canAct) return@pointerInput
            if (node["trigger"] == "swipe") {
                var total = 0f
                detectHorizontalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = { if (abs(total) > 48 * density) action?.let { send(it) } }
                ) { _, delta -> total += delta }
                return@pointerInput
            }
            detectTapGestures(
                onTap = if (node["trigger"] == "tap") { _ -> action?.let { send(it) } } else null,
                onDoubleTap = if (node["trigger"] == "double-tap") { _ -> action?.let { send(it) } } else null,
                onLongPress = if (node["trigger"] == "long-press") { _ -> action?.let { send(it) } } else null
            )
        }) { Column { Children(node) } }
    }
    element(CONTROLS, "haptic") { node ->
        val haptic = LocalHapticFeedback.current
        Button(enabled = enabled && !registry.properties(node).disabled, onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            node.children.firstOrNull()?.let { send(it) }
        }) { Text(node["label"]) }
    }
    element(CONTROLS, "copy") { node ->
        val clipboard = LocalClipboard.current
        val scope = rememberCoroutineScope()
        Button(enabled = enabled, onClick = {
            scope.launch { clipboard.setClipEntry(node.clipEntry()) }
        }) { Text(node["label"]) }
    }
    element(CONTROLS, "shortcut") { node ->
        val action = node.children.firstOrNull()
        val canAct = enabled && !registry.properties(node).disabled
        Button(enabled = canAct, onClick = { action?.let { send(it) } },
            modifier = Modifier.onPreviewKeyEvent {
                val wanted = node["key"].firstOrNull()?.lowercaseChar()
                if (canAct && it.type == KeyEventType.KeyUp && it.utf16CodePoint.toChar().lowercaseChar() == wanted) {
                    action?.let { send(it) }
                    true
                } else false
            }) { Text(node["label"]) }
    }
    field(CONTROLS, "focus") { node, value, edit ->
        val requester = remember { FocusRequester() }
        Column {
            Button(enabled = enabled && !registry.properties(node).disabled,
                onClick = { requester.requestFocus() }) { Text(node["label"]) }
            OutlinedTextField(value, edit, Modifier.focusRequester(requester), enabled = enabled,
                placeholder = { Text(node["placeholder"]) })
        }
    }
    element(CONTROLS, "announce") { node ->
        var announcement by remember { mutableIntStateOf(0) }
        Column {
            Button(enabled = enabled && !registry.properties(node).disabled,
                onClick = { announcement++ }) { Text(node["label"].ifEmpty { "Announce" }) }
            if (announcement != 0) key(announcement) {
                Text(node["message"], modifier = Modifier.semantics {
                    liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
                })
            }
        }
    }
    element(CONTROLS, "orientation") { node ->
        val config = LocalConfiguration.current
        val portrait = config.screenHeightDp >= config.screenWidthDp
        if (node["preferred"].isEmpty() ||
            (node["preferred"] == "portrait" && portrait) ||
            (node["preferred"] == "landscape" && !portrait)) Children(node)
    }
}
