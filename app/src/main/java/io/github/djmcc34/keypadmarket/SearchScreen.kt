package io.github.djmcc34.keypadmarket

import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap

private fun prefs(context: Context) = context.getSharedPreferences("search", Context.MODE_PRIVATE)

private fun loadRecent(context: Context) = prefs(context).getString("recent", null)?.split("\n") ?: emptyList()

private fun saveRecent(context: Context, recent: List<String>) =
    prefs(context).edit().putString("recent", recent.joinToString("\n").ifEmpty { null }).apply()

/** Searches the list that is already on the phone, so nothing typed here leaves it. */
@Composable
fun SearchScreen(
    apps: List<StoreApp>,
    asked: Int,
    onSelect: (StoreApp) -> Unit,
    onUninstall: (StoreApp) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var typed by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var recent by remember { mutableStateOf(loadRecent(context)) }
    val results = remember(apps, typed.text) { search(apps, typed.text) }
    val showRecent = typed.text.isBlank()
    val rows = if (showRecent) recent.size else results.size
    val box = remember { FocusRequester() }
    val first = remember { FocusRequester() }
    val scroll = rememberScrollState()
    var oldMessage by remember { mutableStateOf(Installer.message) } // already read, in the list or in the search before

    fun keepRecent() {
        if (results.isEmpty()) return
        recent = addRecent(recent, typed.text)
        saveRecent(context, recent)
    }

    fun toRows() {
        if (rows > 0) first.requestFocus()
        if (!showRecent) keepRecent()
    }

    BackHandler(onBack = onBack)
    LaunchedEffect(asked) { box.requestFocus() }
    LaunchedEffect(typed.text) {
        oldMessage = Installer.message
        scroll.scrollTo(0)
    }

    Column(modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        var focused by remember { mutableStateOf(false) }
        BasicTextField(
            typed,
            { typed = it },
            Modifier
                .fillMaxWidth()
                .focusRequester(box)
                .onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = "Search" }
                .onPreviewKeyEvent {
                    val down = it.key == Key.DirectionDown || it.key == Key.DirectionCenter || it.key == Key.Enter
                    if (down && it.type == KeyEventType.KeyDown && it.nativeKeyEvent.repeatCount == 0) toRows()
                    down || it.key == Key.DirectionUp // would jump to the front of the text
                },
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { toRows() }),
            singleLine = true,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            decorationBox = { field ->
                Box(Modifier.border(rowBorder(focused)).padding(8.dp)) {
                    if (typed.text.isEmpty()) Text("Search apps", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    field()
                }
            },
        )
        if (Installer.message.isNotEmpty() && Installer.message != oldMessage) {
            Text(
                Installer.message,
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (showRecent) {
                if (recent.isEmpty()) Text("Type a name, or what you are looking for, such as chess or tools.")
                else Text("Recent searches", style = MaterialTheme.typography.labelMedium)
                recent.forEachIndexed { i, text ->
                    PlainRow(text, if (i == 0) Modifier.focusRequester(first) else Modifier) {
                        typed = TextFieldValue(text, TextRange(text.length))
                        box.requestFocus()
                    }
                }
                if (recent.isNotEmpty()) PlainRow("Clear recent searches") {
                    box.requestFocus()
                    recent = emptyList()
                    saveRecent(context, recent)
                }
            } else {
                if (results.isEmpty()) {
                    Text(
                        "Nothing found for \"${typed.text.trim()}\".\nTry a shorter word, or a kind of app: " +
                            categories(apps).drop(1).joinToString() + ".",
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                results.forEachIndexed { i, app ->
                    key(app.packageName) {
                        ResultRow(
                            app,
                            { onSelect(app) },
                            (if (i == 0) Modifier.focusRequester(first) else Modifier)
                                .rowKeys({ onSelect(app) }, { onUninstall(app) }),
                        )
                    }
                }
            }
        }
        Text(
            when {
                !focused -> "OK: select  Back: the list"
                rows > 0 && showRecent -> "Down: recent  Back: the list"
                rows > 0 -> "OK: to the results  Back: erase"
                typed.text.isEmpty() -> "Back: the list"
                else -> "Back: erase"
            },
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
private fun rowBorder(focused: Boolean) =
    if (focused) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun PlainRow(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Text(
        text,
        modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .border(rowBorder(focused))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(8.dp),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun ResultRow(app: StoreApp, onClick: () -> Unit, modifier: Modifier) {
    var focused by remember { mutableStateOf(false) }
    val label = rowLabel(app)
    Row(
        modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .border(rowBorder(focused))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(app)
        Column {
            Text(app.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (label == Action.OPEN.label) "Installed" else label,
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** The phone's own icon for an installed app, a letter for the others: the list has no pictures. */
@Composable
private fun AppIcon(app: StoreApp) {
    val context = LocalContext.current
    val icon = remember(app.packageName, Catalog.installed) {
        try {
            context.packageManager.getApplicationIcon(app.packageName).toBitmap(96, 96).asImageBitmap()
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
    }
    if (icon != null) {
        Image(icon, null, Modifier.size(32.dp))
    } else {
        Box(Modifier.size(32.dp).background(MaterialTheme.colorScheme.primaryContainer), Alignment.Center) {
            Text(app.name.take(1), color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold)
        }
    }
}
