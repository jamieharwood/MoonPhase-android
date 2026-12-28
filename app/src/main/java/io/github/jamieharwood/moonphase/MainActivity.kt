package io.github.jamieharwood.moonphase

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.text.KeyboardOptions
import io.github.jamieharwood.moonphase.data.Alerts
import io.github.jamieharwood.moonphase.data.METRICS
import io.github.jamieharwood.moonphase.data.Pro
import io.github.jamieharwood.moonphase.data.RefreshWorker
import io.github.jamieharwood.moonphase.ui.Dashboard
import io.github.jamieharwood.moonphase.ui.HamburgerButton
import io.github.jamieharwood.moonphase.ui.HamburgerPanel
import io.github.jamieharwood.moonphase.ui.LocalNightMode
import io.github.jamieharwood.moonphase.ui.LocalPalette
import io.github.jamieharwood.moonphase.ui.Themes
import io.github.jamieharwood.moonphase.ui.NightColorScheme
import io.github.jamieharwood.moonphase.ui.ProDialog
import io.github.jamieharwood.moonphase.ui.SettingsScreen
import io.github.jamieharwood.moonphase.ui.cardTitle
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Alerts.ensureChannel(this)
        RefreshWorker.schedule(this)
        Pro.init(this)
        if (Pro.offersPurchases && intent?.getBooleanExtra(EXTRA_SHOW_PRO, false) == true) showPro.value = true
        setContent {
            val night by vm.state.collectAsState()
            val pro by Pro.state.collectAsState()
            MoonPhaseTheme(night.settings.nightMode && pro.owned, night.settings.theme) { App(vm, showPro) }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (Pro.offersPurchases && intent.getBooleanExtra(EXTRA_SHOW_PRO, false)) showPro.value = true
    }

    /** Opens the Orbitly Pro dialog; widgets that are locked set it when tapped. */
    private val showPro = mutableStateOf(false)

    companion object {
        const val EXTRA_SHOW_PRO = "show_pro"
    }
}

@Composable
fun MoonPhaseTheme(night: Boolean = false, theme: String = Themes.SYSTEM, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    // Night mode (red light) always wins: it protects dark-adapted eyes.
    val palette = if (night) null else Themes.get(theme)
    val scheme = when {
        night -> NightColorScheme
        palette != null -> Themes.colorScheme(palette)
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> darkColorScheme(primary = Color(0xFFE8CD78), secondary = Color(0xFF9DB7E8))
        else -> lightColorScheme(primary = Color(0xFF1B4F8F), secondary = Color(0xFF8A6D1E))
    }
    val typography = palette?.let(Themes::typography) ?: androidx.compose.material3.Typography()
    // Status-bar icons must stay readable over a coloured header (e.g. Mission Blue's blue bar).
    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) {
        val lightIcons = palette?.let { it.headerBg.luminance() > 0.5f } ?: (!dark && !night)
        androidx.compose.runtime.SideEffect {
            (view.context as? android.app.Activity)?.window?.let { w ->
                androidx.core.view.WindowCompat.getInsetsController(w, view).isAppearanceLightStatusBars = lightIcons
            }
        }
    }
    CompositionLocalProvider(LocalNightMode provides night, LocalPalette provides palette) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(vm: MainViewModel, showProState: androidx.compose.runtime.MutableState<Boolean>) {
    val state by vm.state.collectAsState()
    val pro by Pro.state.collectAsState()
    var showPro by showProState
    val activity = LocalContext.current as android.app.Activity
    val snackbar = remember { SnackbarHostState() }
    var showSettings by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var populate by remember { mutableStateOf(false) }
    val palette = LocalPalette.current

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(Unit) {
        Pro.events.collect { e ->
            val msg = when (e) {
                Pro.Event.UNLOCKED -> R.string.pro_msg_unlocked
                Pro.Event.RESTORED -> R.string.pro_msg_restored
                Pro.Event.NOT_FOUND -> R.string.pro_msg_not_found
                Pro.Event.PENDING -> R.string.pro_pending
                Pro.Event.UNAVAILABLE -> R.string.pro_unavailable
                Pro.Event.ERROR -> R.string.pro_msg_error
            }
            if (e == Pro.Event.UNLOCKED || e == Pro.Event.RESTORED) showPro = false
            snackbar.showSnackbar(activity.getString(msg))
        }
    }
    /** Runs [action] if Pro is unlocked, otherwise offers Pro. */
    fun proOnly(action: () -> Unit) { if (pro.owned) action() else showPro = true }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(state.settings.notifications) {
        if (state.settings.notifications && Build.VERSION.SDK_INT >= 33) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let(vm::exportCsv)
    }
    val exportCsv = { proOnly { csv.launch("moonphase-${METRICS[state.metricIndex].key}.csv") } }

    BackHandler(showSettings) { showSettings = false }
    BackHandler(menu) { menu = false }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
          androidx.compose.foundation.layout.Column {
            TopAppBar(
                colors = palette?.let {
                    androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
                        containerColor = it.headerBg, titleContentColor = it.headerFg,
                        actionIconContentColor = it.headerFg, navigationIconContentColor = it.headerFg,
                    )
                } ?: androidx.compose.material3.TopAppBarDefaults.topAppBarColors(),
                title = {
                    // Never wrap the title: on narrow phones the actions take most of the bar.
                    Text(if (showSettings) stringResource(R.string.title_settings) else stringResource(R.string.app_name), maxLines = 1, softWrap = false)
                },
                navigationIcon = {
                    if (showSettings) IconButton(onClick = { showSettings = false }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cd_back))
                    }
                },
                actions = {
                    if (!showSettings) {
                        // Two short lines keep the action area narrow enough for small screens.
                        Text(
                            stringResource(
                                R.string.updated_at,
                                state.snapshot.timestamp.withZoneSameInstant(ZoneId.systemDefault())
                                    .format(DateTimeFormatter.ofPattern("HH:mm")),
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            textAlign = TextAlign.Center,
                        )
                        IconButton(onClick = { vm.refresh(force = true) }) { Icon(Icons.Default.Refresh, stringResource(R.string.cd_refresh)) }
                        Box {
                            HamburgerButton(menu, { menu = !menu }, androidx.compose.material3.LocalContentColor.current)
                            if (menu) {
                                // A Popup sizes to its content. DropdownMenu inherited the 40dp button width,
                                // so the panel opened as a clipped sliver and looked like the menu did nothing.
                                androidx.compose.ui.window.Popup(
                                    alignment = androidx.compose.ui.Alignment.TopEnd,
                                    onDismissRequest = { menu = false },
                                    properties = androidx.compose.ui.window.PopupProperties(focusable = true),
                                ) {
                                    HamburgerPanel(
                                        settings = state.settings,
                                        nightOn = state.settings.nightMode && pro.owned,
                                        proNight = pro.owned,
                                        cardTitle = { id -> activity.getString(cardTitle(id)) },
                                        onTheme = { key -> vm.updateSettings { it.copy(theme = key) } },
                                        onNight = { on -> proOnly { vm.updateSettings { it.copy(nightMode = on) } } },
                                        onUnits = { u -> vm.updateSettings { it.copy(units = u) } },
                                        onLayout = { order, hidden -> vm.updateSettings { it.copy(cardOrder = order, hiddenCards = hidden) } },
                                        onNotifyMeteors = { on -> vm.updateSettings { it.copy(notifyMeteors = on) } },
                                        onSettings = { menu = false; showSettings = true },
                                        onPopulate = { menu = false; proOnly { populate = true } },
                                        onExport = { menu = false; exportCsv() },
                                        onReset = { menu = false; confirmReset = true },
                                        onPro = { menu = false; showPro = true },
                                        proOwned = pro.owned,
                                        showProMenu = Pro.offersPurchases,
                                    )
                                }
                            }
                        }
                    }
                },
            )
            palette?.let { androidx.compose.material3.HorizontalDivider(thickness = it.ruleWidth, color = it.rule) }
          }
        },
    ) { padding ->
        if (showSettings) {
            SettingsScreen(state.settings, padding) { new -> vm.updateSettings { new.copy(units = it.units, asciiMoon = it.asciiMoon) } }
        } else {
            PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = { vm.refresh(force = true) }) {
                Dashboard(
                    state, padding,
                    onToggleAscii = { vm.updateSettings { it.copy(asciiMoon = !it.asciiMoon) } },
                    onMetric = vm::selectMetric,
                    onRange = vm::selectRange,
                    onExport = exportCsv,
                    pro = pro.owned,
                    onUnlock = { showPro = true },
                    onReorder = { order -> vm.updateSettings { it.copy(cardOrder = order) } },
                )
            }
        }
    }

    if (showPro && Pro.offersPurchases) {
        ProDialog(
            pro,
            onBuy = { Pro.buy(activity) },
            onRestore = Pro::restore,
            onDebugToggle = { Pro.setDebugOverride(!pro.owned) },
            onDismiss = { showPro = false },
        )
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.dlg_reset_title)) },
            text = { Text(stringResource(R.string.dlg_reset_text)) },
            confirmButton = {
                TextButton(onClick = { confirmReset = false; vm.resetHistory() }) {
                    Text(stringResource(R.string.dlg_delete_all), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (populate) {
        var days by remember { mutableStateOf("30") }
        AlertDialog(
            onDismissRequest = { populate = false },
            title = { Text(stringResource(R.string.dlg_populate_title)) },
            text = {
                androidx.compose.foundation.layout.Column {
                    Text(stringResource(R.string.dlg_populate_text))
                    OutlinedTextField(days, { days = it.filter(Char::isDigit).take(3) }, label = { Text(stringResource(R.string.dlg_days)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.padding(top = androidx.compose.ui.unit.Dp(12f)))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    populate = false
                    vm.populate((days.toIntOrNull() ?: 30).coerceIn(1, 365))
                }) { Text(stringResource(R.string.dlg_populate_btn)) }
            },
            dismissButton = { TextButton(onClick = { populate = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
