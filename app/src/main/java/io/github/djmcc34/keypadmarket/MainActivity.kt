package io.github.djmcc34.keypadmarket

import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.format.Formatter
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.djmcc34.keypadmarket.ui.theme.KeypadMarketTheme

class MainActivity : ComponentActivity() {
    /** 0 when search is closed. Goes up each time it is asked for, which also brings the cursor back to the box. */
    private var searches by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        searches = savedInstanceState?.getInt("searches") ?: 0
        if (Catalog.apps.isEmpty() && !Installer.busy) Catalog.loadSaved(this)
        setContent {
            KeypadMarketTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    StoreScreen(::onSelect, ::onUninstall, searches, { searches = 0 }, Modifier.padding(innerPadding))
                }
            }
        }
        // TCL adds an empty soft-key bar to every window; with the status bar it takes 48 of the 320 pixels.
        window.insetsController?.hide(WindowInsets.Type.systemBars())
        val softKeys = resources.getIdentifier("decor_menu_bar", "id", "android")
        window.decorView.findViewById<View>(softKeys)?.visibility = View.GONE
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("searches", searches)
    }

    override fun onStart() {
        super.onStart()
        if (!Installer.busy) Catalog.refreshOnOpen(this)
    }

    override fun onResume() {
        super.onResume()
        Catalog.reloadInstalled(this)
        if (Installer.askingUninstall) {
            // Android sends no result when its dialog is dismissed with Back.
            Installer.askingUninstall = false
            Installer.message = ""
        }
        if (Installer.needsPermission && packageManager.canRequestPackageInstalls()) {
            Installer.needsPermission = false
            Installer.message = "Installs are now allowed. Press OK to install."
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val action: () -> Unit = when (keyCode) {
            KeyEvent.KEYCODE_STAR -> ::refresh
            KeyEvent.KEYCODE_POUND -> ::openSearch
            KeyEvent.KEYCODE_SOFT_LEFT, KeyEvent.KEYCODE_SOFT_RIGHT, KeyEvent.KEYCODE_MENU -> ::showMenu
            else -> return super.onKeyDown(keyCode, event)
        }
        if (event.repeatCount == 0) action()
        return true
    }

    private fun refresh() {
        if (!Installer.busy) Catalog.refresh(this)
    }

    private fun openSearch() {
        searches++
    }

    private fun showMenu() {
        AlertDialog.Builder(this).setItems(arrayOf("Search", "Refresh the list", "Help")) { _, item ->
            when (item) {
                0 -> openSearch()
                1 -> refresh()
                else -> showHelp()
            }
        }.show().listView.requestFocus()
    }

    private fun showHelp() {
        AlertDialog.Builder(this)
            .setMessage("Up / Down: choose an app\nLeft / Right: category\nOK or 5: install, update, open\n#: search\n*: refresh the list\n0: uninstall (deletes its data)")
            .setPositiveButton("OK", null)
            .show()
            .getButton(AlertDialog.BUTTON_POSITIVE).requestFocus()
    }

    private fun onSelect(app: StoreApp) {
        if (Installer.busy) return
        val isCurrent = Installer.current == app.packageName
        val confirm = Installer.confirm
        when {
            actionFor(app, Catalog.installed[app.packageName]) == Action.OPEN -> {
                val launch = packageManager.getLaunchIntentForPackage(app.packageName)
                if (launch != null) startActivity(launch) else Installer.message = "${app.name} can't be opened."
            }
            isCurrent && confirm != null -> open(confirm)
            isCurrent && Installer.needsPermission ->
                open(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            else -> Installer.start(this, app)
        }
    }

    private fun onUninstall(app: StoreApp) {
        if (!Installer.busy && app.packageName != packageName) Installer.uninstall(this, app)
    }

    private fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Installer.confirm = null
            Installer.needsPermission = false
            Installer.message = "Installing is blocked: this phone has no screen to allow it."
        }
    }
}

@Composable
fun StoreScreen(
    onSelect: (StoreApp) -> Unit,
    onUninstall: (StoreApp) -> Unit,
    searches: Int,
    onSearchDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    val apps = visible(Catalog.apps, Catalog.installed, LocalContext.current.packageName)
    val hasApps = apps.isNotEmpty()
    val categories = categories(apps)
    var chosen by rememberSaveable { mutableStateOf(ALL) }
    // A refreshed list may no longer have the chosen category.
    val category = if (chosen in categories) chosen else ALL
    val shown = if (category == ALL) apps else apps.filter { it.category == category }
    val scroll = rememberScrollState()
    // Where the list was when search opened.
    var last by rememberSaveable { mutableStateOf("") }
    if (searches > 0) {
        SearchScreen(apps, searches, onSelect, onUninstall, onSearchDone, modifier)
        return
    }
    val back = remember { FocusRequester() }
    LaunchedEffect(hasApps, category) {
        if (shown.any { it.packageName == last }) {
            back.requestFocus()
        } else if (hasApps) {
            first.requestFocus()
            scroll.scrollTo(0)
        }
    }

    Column(
        modifier.fillMaxSize().padding(8.dp).onPreviewKeyEvent {
            val step = when (it.key) {
                Key.DirectionLeft -> -1
                Key.DirectionRight -> 1
                else -> return@onPreviewKeyEvent false
            }
            if (it.type == KeyEventType.KeyDown && it.nativeKeyEvent.repeatCount == 0) {
                last = ""
                chosen = categories[(categories.indexOf(category) + step).mod(categories.size)]
            }
            true
        },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (categories.size > 1) {
            Row {
                Text("◀", fontWeight = FontWeight.Bold)
                Text(
                    "$category (${shown.size})",
                    Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Bold,
                )
                Text("▶", fontWeight = FontWeight.Bold)
            }
        }
        if (Installer.message.isNotEmpty()) {
            Text(
                Installer.message,
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        // shortcut: every row is built at once, switch to LazyColumn if the list grows past ~50 apps
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            shown.forEachIndexed { i, app ->
                key(app.packageName) {
                    AppRow(
                        app,
                        { onSelect(app) },
                        (if (i == 0) Modifier.focusRequester(first) else Modifier)
                            .then(if (app.packageName == last) Modifier.focusRequester(back) else Modifier)
                            .onFocusChanged { if (it.isFocused) last = app.packageName }
                            .rowKeys({ onSelect(app) }, { onUninstall(app) }),
                    )
                }
            }
        }
        Text(if (shown.isEmpty()) "*: get the list" else "OK: select  #: search  0: uninstall", style = MaterialTheme.typography.labelMedium)
    }
}

/** 5 is the same as OK, 0 uninstalls. */
fun Modifier.rowKeys(onSelect: () -> Unit, onUninstall: () -> Unit) = onKeyEvent {
    val action = when (it.key) {
        Key.Five -> onSelect
        Key.Zero -> onUninstall
        else -> return@onKeyEvent false
    }
    if (it.type == KeyEventType.KeyDown && it.nativeKeyEvent.repeatCount == 0) action()
    true
}

/** What OK does on this app, or what the install is waiting for. */
fun rowLabel(app: StoreApp): String {
    val action = actionFor(app, Catalog.installed[app.packageName])
    return when {
        action == Action.OPEN || Installer.current != app.packageName -> action.label
        Installer.busy -> "Wait…"
        Installer.confirm != null -> "Confirm"
        Installer.needsPermission -> "Allow"
        else -> action.label
    }
}

@Composable
private fun AppRow(app: StoreApp, onClick: () -> Unit, modifier: Modifier) {
    var focused by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .border(if (focused) BorderStroke(3.dp, colors.primary) else BorderStroke(1.dp, colors.outlineVariant))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(8.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(app.name, Modifier.weight(1f), fontWeight = FontWeight.Bold)
            Text(rowLabel(app), color = colors.primary, fontWeight = FontWeight.Bold)
        }
        Text(
            app.description,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            Formatter.formatShortFileSize(LocalContext.current, app.size),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}
