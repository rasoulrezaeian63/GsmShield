package com.v2ray.ang.ui.main

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.core.view.WindowCompat
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.alpha
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.AlertDialog
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.core.animateDpAsState
import android.content.ContextWrapper
import android.content.Context
import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Image
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.v2ray.ang.R
import com.v2ray.ang.core.PhonixProvisioner
import com.v2ray.ang.extension.toTrafficString
import com.v2ray.ang.handler.PhonixPolicy
import com.v2ray.ang.ui.compose.LocalDarkTheme
import com.v2ray.ang.util.Utils

/** The colors of the simplified screens: the dark purple look of the reference design. */
internal class UiColors(
    val background: Color,
    val backgroundTop: Color,
    val card: Color,
    val inner: Color,
    val field: Color,
    val text: Color,
    val subText: Color,
    val accent: Color,
    val idle: Color,
    val danger: Color,
)

@Composable
internal fun uiColors(): UiColors = UiColors(
    background = Color(0xFF0A1630),
    backgroundTop = Color(0xFF12254D),
    card = Color(0xFF16305F),
    inner = Color(0xFF1F3F78),
    field = Color(0xFF1B3669),
    text = Color(0xFFFFFFFF),
    subText = Color(0xFFE6D8A0),
    accent = Color(0xFF22C55E),
    idle = Color(0xFF8FA0C4),
    danger = Color(0xFFFF6B6B),
)

internal fun Modifier.phonixBackground(c: UiColors): Modifier =
    background(Brush.verticalGradient(listOf(c.backgroundTop, c.background)))

private const val BUY_SUB_URL = "https://t.me/GSMVPNFREE_BOT"

private fun Context.findActivity(): Activity? {
    var context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}

/** The screens are dark: the icons of the status and navigation bars are light. */
@Composable
internal fun PhonixSystemBars() {
    val view = LocalView.current
    SideEffect {
        val window = view.context.findActivity()?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
    }
}

/** First screen: nothing works before a key, a subscription link, is added by pasting it or scanning its QR code. */
@Composable
fun KeyEntryScreen(
    isLoading: Boolean,
    onActivate: (String) -> Unit,
    onTransfer: (String) -> Unit,
    onPaste: () -> String,
    onScanQr: () -> Unit,
) {
    val c = uiColors()
    var key by rememberSaveable { mutableStateOf("") }
    var freeBusy by remember { mutableStateOf(false) }
    var freeMsg by remember { mutableStateOf<String?>(null) }
    val ctx = LocalContext.current
    val freeScope = rememberCoroutineScope()
    PhonixSystemBars()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .phonixBackground(c)
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(R.mipmap.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier.size(140.dp).clip(RoundedCornerShape(32.dp)),
        )
        Spacer(Modifier.height(40.dp))
        Text(
            text = stringResource(R.string.ui_key_title),
            color = c.text,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.ui_key_subtitle),
            color = c.text,
            fontSize = 16.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(32.dp))

        val submit = { onActivate(key.trim()) }
        BasicTextField(
            value = key,
            onValueChange = { key = it },
            singleLine = true,
            textStyle = TextStyle(color = c.text, fontSize = 16.sp),
            cursorBrush = SolidColor(c.accent),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { innerField ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(c.field)
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (key.isEmpty()) {
                        Text(
                            text = stringResource(R.string.ui_key_hint),
                            color = c.subText,
                            fontSize = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerField()
                }
            },
        )
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { submit() },
            enabled = !isLoading,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(28.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = c.accent,
                contentColor = Color.White,
                disabledContainerColor = c.accent.copy(alpha = 0.6f),
                disabledContentColor = Color.White,
            ),
        ) {
            if (isLoading) {
                CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
            } else {
                Text(
                    text = stringResource(R.string.ui_key_activate),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        TextButton(
            onClick = { onTransfer(key.trim()) },
            enabled = !isLoading && !freeBusy && key.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.ui_transfer_device), color = c.accent)
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = {
                freeBusy = true
                freeMsg = ctx.getString(R.string.ui_free_fetching)
                freeScope.launch {
                    val r = requestFreeTest(ctx)
                    freeBusy = false
                    if (r.first != null) {
                        freeMsg = if (r.second) ctx.getString(R.string.ui_free_again) else null
                        onActivate(r.first!!)
                    } else freeMsg = ctx.getString(R.string.ui_free_error) + " (" + r.third + ")"
                }
            },
            enabled = !freeBusy && !isLoading,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(1.dp, c.accent),
        ) {
            if (freeBusy) CircularProgressIndicator(Modifier.size(22.dp), color = c.accent, strokeWidth = 2.dp)
            else Text(stringResource(R.string.ui_free_button), color = c.accent, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
        freeMsg?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = c.subText, fontSize = 14.sp, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = { key = onPaste().trim() }) {
                Text(stringResource(R.string.ui_key_paste), color = c.accent, fontSize = 15.sp)
            }
            Spacer(Modifier.size(8.dp))
            TextButton(onClick = onScanQr) {
                Icon(
                    painter = painterResource(R.drawable.ic_scan_24dp),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = c.accent,
                )
                Spacer(Modifier.size(6.dp))
                Text(stringResource(R.string.ui_key_scan_qr), color = c.accent, fontSize = 15.sp)
            }
        }
    }
}

/** Calls the free-test service. Returns (subscription link or null, alreadyReceived). */
private suspend fun requestFreeTest(ctx: Context): Triple<String?, Boolean, String> =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        try {
            val id = android.provider.Settings.Secure.getString(ctx.contentResolver, android.provider.Settings.Secure.ANDROID_ID) ?: "unknown"
            val conn = java.net.URL(com.v2ray.ang.FreeTestConfig.FREE_TEST_URL).openConnection() as java.net.HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 15000
            conn.readTimeout = 60000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("X-App-Secret", com.v2ray.ang.FreeTestConfig.APP_SECRET)
            conn.outputStream.use { it.write("{\"device_id\":\"$id\"}".toByteArray()) }
            if (conn.responseCode != 200) return@withContext Triple(null, false, "HTTP " + conn.responseCode)
            val body = conn.inputStream.bufferedReader().readText()
            val o = org.json.JSONObject(body)
            val sub = o.optString("sub")
            if (sub.isEmpty()) Triple(null, false, "empty") else Triple(sub, o.optBoolean("again", false), "")
        } catch (e: Exception) {
            Triple(null, false, e.javaClass.simpleName + ": " + (e.message ?: "").take(60))
        }
    }

/** The pages of the second screen, the icons of the bar at the bottom. */
internal enum class HomeTab { HOME, SERVERS, PROFILE, MENU }

/**
 * Second screen, in the look of the reference design: the connection with its speeds and the power switch, the
 * servers by name, the profile with the information of the subscription, and the menu with the language, the
 * "Get new IP" scan and the way out. Nothing else of the app is reachable from here.
 */
@Composable
internal fun SimpleHomeScreen(
    title: String,
    info: SubscriptionInfoUiModel?,
    statusText: String,
    isRunning: Boolean,
    isUpdating: Boolean,
    isScanning: Boolean,
    isStarting: Boolean,
    setupState: PhonixProvisioner.Setup,
    servers: List<PhonixPolicy.ServerRow>,
    selectedGuid: String?,
    manualSelection: Boolean,
    downloadSpeed: Long,
    uploadSpeed: Long,
    pingMs: Long,
    latencies: Map<String, Long>,
    onRePing: () -> Unit,
    onRefreshLatency: () -> Unit,
    isPersian: Boolean,
    onSelectServer: (String?) -> Unit,
    onToggle: () -> Unit,
    onUpdate: () -> Unit,
    onGetNewIp: () -> Unit,
    onSetLanguage: (String) -> Unit,
    onLogout: () -> Unit,
) {
    val c = uiColors()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    PhonixSystemBars()
    var tabIndex by rememberSaveable { mutableStateOf(0) }
    val tabs = HomeTab.values()
    val tab = tabs[tabIndex.coerceIn(0, tabs.size - 1)]
    val preparing = setupState == PhonixProvisioner.Setup.PREPARING
    // The time is over, or the traffic is used up
    val ended = info != null && (info.expired || (info.totalBytes > 0L && info.usedBytes >= info.totalBytes))
    var showEnded by rememberSaveable { mutableStateOf(false) }
    // Shown when the subscription ends; removed by itself once it is renewed (ended turns false)
    LaunchedEffect(ended) { showEnded = ended }
    val drawerState = androidx.compose.material3.rememberDrawerState(androidx.compose.material3.DrawerValue.Closed)
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    androidx.compose.material3.ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            androidx.compose.material3.ModalDrawerSheet(drawerContainerColor = c.background) {
                MenuTab(
                    c = c,
                    isPersian = isPersian,
                    isScanning = isScanning,
                    preparing = preparing,
                    onSetLanguage = onSetLanguage,
                    onGetNewIp = onGetNewIp,
                    onLogout = onLogout,
                )
            }
        },
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .phonixBackground(c)
            .systemBarsPadding(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                Text("\u2630", color = c.text, fontSize = 26.sp)
            }
            Spacer(Modifier.weight(1f))
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                HomeTab.HOME -> ConnectionTab(
                    c = c,
                    statusText = statusText,
                    isRunning = isRunning,
                    isStarting = isStarting,
                    isScanning = isScanning,
                    setupState = setupState,
                    ended = ended,
                    downloadSpeed = downloadSpeed,
                    uploadSpeed = uploadSpeed,
                    locationLabel = stringResource(if (manualSelection) R.string.ui_servers_manual else R.string.ui_servers_auto),
                    locationName = servers.firstOrNull { it.guid == selectedGuid }?.name ?: "\u2014",
                    pingMs = pingMs,
                    onToggle = {
                        // Ended and not renewed: show the popup again, never connect
                        if (ended && !isRunning) showEnded = true else onToggle()
                    },
                    onOpenServers = { tabIndex = HomeTab.SERVERS.ordinal },
                    onRePing = onRePing,
                    servers = servers,
                    selectedGuid = selectedGuid,
                    manualSelection = manualSelection,
                    latencies = latencies,
                    onSelectServer = onSelectServer,
                    onUpdate = onUpdate,
                    onRefreshLatency = onRefreshLatency,
                )

                HomeTab.SERVERS -> ServersTab(
                    c = c,
                    servers = servers,
                    selectedGuid = selectedGuid,
                    manualSelection = manualSelection,
                    latencies = latencies,
                    onSelect = {
                        onSelectServer(it)
                        tabIndex = HomeTab.HOME.ordinal
                    },
                )

                HomeTab.PROFILE -> ProfileTab(
                    c = c,
                    title = title,
                    info = info,
                    ended = ended,
                    isUpdating = isUpdating,
                    onUpdate = onUpdate,
                )

                HomeTab.MENU -> Unit
            }
        }
        BottomNav(c = c, selected = tab, onSelect = { tabIndex = it.ordinal })
    }
    }

    if (showEnded && ended) {
        EndedDialog(isPersian = isPersian, onClose = { showEnded = false }, onBuy = {
            try {
                ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(BUY_SUB_URL)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
            }
        })
    }
}

@Composable
private fun EndedDialog(isPersian: Boolean, onClose: () -> Unit, onBuy: () -> Unit) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
                val w = maxWidth
                val h = w * (1312f / 1199f)
                Box(Modifier.size(w, h)) {
                    Image(
                        painter = painterResource(R.drawable.ended_popup),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                    )
                    // close button
                    Box(
                        Modifier.offset(x = w * 0.83f, y = h * 0.11f).size(w * 0.14f, h * 0.10f)
                            .clip(CircleShape).clickable(onClick = onClose),
                    )
                    // buy button
                    Box(
                        Modifier.offset(x = w * 0.09f, y = h * 0.61f).size(w * 0.82f, h * 0.17f)
                            .clip(RoundedCornerShape(50)).clickable(onClick = onBuy),
                    )
                }
            }
        }
    }
}

@Composable
private fun ConnectionTab(
    c: UiColors,
    statusText: String,
    isRunning: Boolean,
    isStarting: Boolean,
    isScanning: Boolean,
    setupState: PhonixProvisioner.Setup,
    ended: Boolean,
    downloadSpeed: Long,
    uploadSpeed: Long,
    locationLabel: String,
    locationName: String,
    pingMs: Long,
    onToggle: () -> Unit,
    onOpenServers: () -> Unit,
    onRePing: () -> Unit,
    servers: List<PhonixPolicy.ServerRow>,
    selectedGuid: String?,
    manualSelection: Boolean,
    latencies: Map<String, Long>,
    onSelectServer: (String?) -> Unit,
    onUpdate: () -> Unit,
    onRefreshLatency: () -> Unit,
) {
    val preparing = setupState == PhonixProvisioner.Setup.PREPARING
    val shownStatus = when {
        isRunning || isScanning || isStarting -> statusText
        preparing -> stringResource(R.string.ui_setup_fetching)
        setupState == PhonixProvisioner.Setup.READY -> stringResource(R.string.ui_setup_ready)
        setupState == PhonixProvisioner.Setup.FAILED -> stringResource(R.string.ui_setup_failed)
        else -> statusText
    }
    val dotColor = when {
        isRunning -> Color(0xFF22C55E)
        setupState == PhonixProvisioner.Setup.FAILED -> c.danger
        preparing -> Color(0xFFF5A524)
        else -> Color(0xFF22C55E)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Completed (100%, green, "connected") only after a real ping has succeeded.
        val pingOk = isRunning && pingMs > 0L
        PowerButton(
            c = c,
            on = isRunning,
            ready = pingOk,
            busyIn = isRunning && !pingOk,
            enabled = !preparing,
            onClickIn = onToggle,
        )
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(dotColor))
            Spacer(Modifier.size(8.dp))
            Text(
                text = shownStatus,
                color = c.text,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (preparing) {
            Spacer(Modifier.height(8.dp))
            CircularProgressIndicator(Modifier.size(22.dp), color = c.accent, strokeWidth = 2.dp)
        }
        if (ended) {
            Spacer(Modifier.height(10.dp))
            AlertCard(c)
        }
        Spacer(Modifier.height(18.dp))

        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color(0xFF22C55E).copy(alpha = 0.18f))
                .clickable(onClick = onRePing)
                .padding(horizontal = 26.dp, vertical = 8.dp),
        ) {
            Text(
                text = "\u26A1  " + if (pingMs > 0L) "$pingMs ms" else "\u2014 ms",
                color = Color(0xFF7CF0A6),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.weight(1f))
        PromoBanner()
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            SpeedCard(c, R.drawable.ic_arrow_up_24dp, stringResource(R.string.ui_home_upload), uploadSpeed, Modifier.weight(1f))
            SpeedCard(c, R.drawable.ic_arrow_down_24dp, stringResource(R.string.ui_home_download), downloadSpeed, Modifier.weight(1f))
        }
        Spacer(Modifier.height(14.dp))
        ServerDropdown(c, locationLabel, locationName, servers, selectedGuid, manualSelection, latencies, onSelectServer, onUpdate, onRefreshLatency)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ServerDropdown(
    c: UiColors,
    label: String,
    name: String,
    servers: List<PhonixPolicy.ServerRow>,
    selectedGuid: String?,
    manualSelection: Boolean,
    latencies: Map<String, Long>,
    onSelect: (String?) -> Unit,
    onUpdate: () -> Unit,
    onRefreshLatency: () -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    var anchorWidthPx by remember { mutableStateOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val maxPanel = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp - 150).coerceAtLeast(240).dp
    Box(Modifier.fillMaxWidth().onSizeChanged { anchorWidthPx = it.width }) {
        Surface(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).clickable {
                open = !open
                if (open) onRefreshLatency()
            },
            shape = RoundedCornerShape(24.dp),
            color = c.card,
            shadowElevation = 4.dp,
        ) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(c.inner), contentAlignment = Alignment.Center) {
                    Text("\uD83C\uDF10", fontSize = 19.sp)
                }
                Spacer(Modifier.size(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(text = label, color = c.subText, fontSize = 12.sp)
                    Text(text = name, color = c.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(text = if (open) "\u2304" else "\u2303", color = c.text, fontSize = 22.sp)
            }
        }
        if (open) {
            val gapPx = with(density) { 8.dp.roundToPx() }
            val provider = remember(gapPx) {
                object : androidx.compose.ui.window.PopupPositionProvider {
                    override fun calculatePosition(
                        anchorBounds: androidx.compose.ui.unit.IntRect,
                        windowSize: androidx.compose.ui.unit.IntSize,
                        layoutDirection: LayoutDirection,
                        popupContentSize: androidx.compose.ui.unit.IntSize,
                    ): androidx.compose.ui.unit.IntOffset {
                        val y = (anchorBounds.top - popupContentSize.height - gapPx).coerceAtLeast(0)
                        return androidx.compose.ui.unit.IntOffset(anchorBounds.left, y)
                    }
                }
            }
            androidx.compose.ui.window.Popup(
                popupPositionProvider = provider,
                onDismissRequest = { open = false },
                properties = androidx.compose.ui.window.PopupProperties(focusable = true),
            ) {
                Surface(
                    modifier = Modifier.width(with(density) { anchorWidthPx.toDp() }),
                    shape = RoundedCornerShape(24.dp),
                    color = c.card,
                    shadowElevation = 8.dp,
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Box(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .background(c.accent.copy(alpha = 0.18f))
                                .border(BorderStroke(1.dp, c.accent), RoundedCornerShape(16.dp))
                                .clickable { onUpdate() }.padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("\u21BB  " + stringResource(R.string.ui_servers_update), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(8.dp))
                        Column(Modifier.heightIn(max = maxPanel).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ServerRowItem(c, stringResource(R.string.ui_servers_auto), !manualSelection, null) { onSelect(null); open = false }
                            servers.forEach { sv ->
                                ServerRowItem(c, sv.name, manualSelection && sv.guid == selectedGuid, latencies[sv.guid]) { onSelect(sv.guid); open = false }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedCard(c: UiColors, icon: Int, label: String, bytesPerSecond: Long, modifier: Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = c.card,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(painter = painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp), tint = c.accent)
            Spacer(Modifier.size(6.dp))
            Column {
                Text(
                    text = bytesPerSecond.coerceAtLeast(0L).toTrafficString() + "/s",
                    color = c.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(text = label, color = c.subText, fontSize = 10.sp)
            }
        }
    }
}

/** The big round power button with a purple-to-blue ring, as in the reference design. */
@Composable
private fun PowerButton(c: UiColors, on: Boolean, ready: Boolean, busyIn: Boolean, enabled: Boolean, onClickIn: () -> Unit) {
    // The ring starts at the tap, not when the service reports running; the real work runs in the background.
    var connecting by remember { mutableStateOf(false) }
    LaunchedEffect(connecting) {
        if (connecting) {
            kotlinx.coroutines.delay(45_000)
            connecting = false
        }
    }
    LaunchedEffect(ready) { if (ready) connecting = false }
    val busy = busyIn || connecting
    val onClick: () -> Unit = {
        connecting = !(on || connecting)
        onClickIn()
    }
    val ring = Brush.linearGradient(listOf(Color(0xFFE3C35A), Color(0xFF22C55E)))
    val greenRing = Brush.linearGradient(listOf(Color(0xFF22C55E), Color(0xFF16A34A)))
    val progress = remember { androidx.compose.animation.core.Animatable(0f) }
    val active = busy || on
    LaunchedEffect(active, ready) {
        when {
            // Only a real successful ping completes the ring: 100%, and it stays while connected.
            ready -> progress.animateTo(1f, androidx.compose.animation.core.tween(((1f - progress.value) * 1_500).toInt().coerceIn(300, 1_500), easing = androidx.compose.animation.core.LinearEasing))
            // Connecting or waiting for ping: climb slowly to 90% and hold. Never reach 100% by itself.
            active -> progress.animateTo(0.9f, androidx.compose.animation.core.tween(((0.9f - progress.value) * 14_000).toInt().coerceAtLeast(1), easing = androidx.compose.animation.core.LinearEasing))
            else -> {
                // Brief gap between "starting" and "running" must not reset the ring
                kotlinx.coroutines.delay(1_500)
                progress.snapTo(0f)
            }
        }
    }
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(200.dp)) {
        Box(Modifier.size(200.dp).clip(CircleShape).background(c.accent.copy(alpha = 0.06f)))
        Box(Modifier.size(170.dp).clip(CircleShape).background(c.accent.copy(alpha = 0.09f)))
        Box(
            modifier = Modifier
                .size(144.dp)
                .alpha(if (enabled) 1f else 0.5f)
                .clip(CircleShape)
                .background(
                    when {
                        ready -> greenRing
                        on -> ring
                        else -> Brush.linearGradient(listOf(Color(0xFF6C7FA8), Color(0xFF4A5C85)))
                    },
                )
                .clickable(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier.size(124.dp).clip(CircleShape).background(Color(0xFF0A1630)),
                contentAlignment = Alignment.Center,
            ) {
                if (busy || progress.value > 0f) {
                    CircularProgressIndicator(
                        progress = { progress.value },
                        modifier = Modifier.size(90.dp),
                        color = if (ready) Color(0xFF22C55E) else Color.White,
                        trackColor = Color.White.copy(alpha = 0.15f),
                        strokeWidth = 6.dp,
                    )
                    Text(if (ready) stringResource(R.string.ui_home_status_connected) else "${(progress.value * 100).toInt()}%", color = Color.White, fontSize = if (ready) 15.sp else 22.sp, fontWeight = FontWeight.Bold)
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_power_24dp),
                        contentDescription = null,
                        modifier = Modifier.size(56.dp),
                        tint = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun AlertCard(c: UiColors) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = c.danger.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, c.danger),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = "\u26A0", color = c.danger, fontSize = 22.sp)
            Spacer(Modifier.size(12.dp))
            Text(
                text = stringResource(R.string.ui_home_expired),
                color = c.danger,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun ServersTab(
    c: UiColors,
    servers: List<PhonixPolicy.ServerRow>,
    selectedGuid: String?,
    manualSelection: Boolean,
    latencies: Map<String, Long>,
    onSelect: (String?) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.ui_servers_title),
            color = c.text,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(14.dp))
        BasicTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            textStyle = TextStyle(color = c.text, fontSize = 16.sp),
            cursorBrush = SolidColor(c.accent),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { innerField ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(c.field)
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (query.isEmpty()) {
                        Text(
                            text = stringResource(R.string.ui_servers_search_hint),
                            color = c.subText,
                            fontSize = 15.sp,
                            maxLines = 1,
                        )
                    }
                    innerField()
                }
            },
        )
        Spacer(Modifier.height(12.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(c.card)
                .verticalScroll(rememberScrollState())
                .padding(8.dp),
        ) {
            if (servers.isEmpty()) {
                Text(
                    text = stringResource(R.string.ui_servers_empty),
                    modifier = Modifier.padding(12.dp),
                    color = c.subText,
                    fontSize = 15.sp,
                )
            } else {
                if (query.isBlank()) {
                    ServerRowItem(
                        colors = c,
                        name = stringResource(R.string.ui_servers_auto),
                        selected = !manualSelection,
                        latency = null,
                        onClick = { onSelect(null) },
                    )
                }
                servers.filter { it.name.contains(query.trim(), ignoreCase = true) }.forEach { server ->
                    ServerRowItem(
                        colors = c,
                        name = server.name,
                        selected = manualSelection && server.guid == selectedGuid,
                        latency = latencies[server.guid],
                        onClick = { onSelect(server.guid) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileTab(
    c: UiColors,
    title: String,
    info: SubscriptionInfoUiModel?,
    ended: Boolean,
    isUpdating: Boolean,
    onUpdate: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.ui_nav_profile),
            color = c.text,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
        )
        if (ended) AlertCard(c)
        Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = c.card) {
            Column(Modifier.padding(20.dp)) {
                Text(
                    text = title,
                    color = c.text,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (info != null) {
                    Spacer(Modifier.height(14.dp))
                    Text(text = stringResource(R.string.ui_home_traffic_used), color = c.subText, fontSize = 15.sp)
                    val total = if (info.totalBytes > 0L) info.totalBytes.toTrafficString() else "\u221E"
                    Text(
                        text = "${info.usedBytes.toTrafficString()} / $total",
                        color = if (info.trafficLow) c.danger else c.text,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    info.trafficFraction?.let { fraction ->
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp)),
                            color = if (info.trafficLow) c.danger else c.accent,
                            trackColor = c.field,
                        )
                    }
                    if (info.totalBytes > 0L) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.ui_profile_remaining) + ": " +
                                (info.totalBytes - info.usedBytes).coerceAtLeast(0L).toTrafficString(),
                            color = c.subText,
                            fontSize = 15.sp,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = info.expireMillis?.let {
                            stringResource(R.string.ui_home_expires) + ": " + Utils.formatTimestamp(it, "yyyy-MM-dd")
                        } ?: stringResource(R.string.ui_home_no_expiry),
                        color = if (info.expired) c.danger else c.subText,
                        fontSize = 15.sp,
                    )
                    info.expireMillis?.takeIf { !info.expired }?.let {
                        val days = ((it - System.currentTimeMillis()) / 86_400_000L).coerceAtLeast(0L)
                        Text(
                            text = stringResource(R.string.ui_profile_days_left, days),
                            color = c.subText,
                            fontSize = 15.sp,
                        )
                    }
                }
            }
        }
        Button(
            onClick = onUpdate,
            enabled = !isUpdating,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(27.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = c.accent,
                contentColor = Color.White,
                disabledContainerColor = c.accent.copy(alpha = 0.6f),
                disabledContentColor = Color.White,
            ),
        ) {
            if (isUpdating) {
                CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
            } else {
                Text(stringResource(R.string.ui_home_update_sub), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        val profileCtx = androidx.compose.ui.platform.LocalContext.current
        OutlinedButton(
            onClick = {
                try {
                    profileCtx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(BUY_SUB_URL)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) {
                }
            },
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(27.dp),
            border = BorderStroke(1.5.dp, c.accent),
        ) {
            Text(stringResource(R.string.ui_menu_buy_sub), color = c.accent, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun MenuTab(
    c: UiColors,
    isPersian: Boolean,
    isScanning: Boolean,
    preparing: Boolean,
    onSetLanguage: (String) -> Unit,
    onGetNewIp: () -> Unit,
    onLogout: () -> Unit,
) {
    var confirmLogout by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.ui_nav_menu),
            color = c.text,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .clickable(enabled = !isScanning && !preparing, onClick = onGetNewIp),
            shape = RoundedCornerShape(24.dp),
            color = c.card,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isScanning) {
                    CircularProgressIndicator(Modifier.size(20.dp), color = c.accent, strokeWidth = 2.dp)
                    Spacer(Modifier.size(12.dp))
                }
                Text(
                    text = stringResource(if (isScanning) R.string.ui_home_scanning else R.string.ui_home_get_new_ip),
                    color = if (preparing) c.subText else c.text,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        val menuContext = androidx.compose.ui.platform.LocalContext.current
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = c.card,
        ) {
            Column(Modifier.padding(vertical = 12.dp)) {
                Text(
                    text = stringResource(R.string.ui_settings_language),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    color = c.subText,
                    fontSize = 14.sp,
                )
                listOf("fa" to "فارسی", "en" to "English").forEach { (code, label) ->
                    val selected = (code == "fa") == isPersian
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { if (!selected) onSetLanguage(code) }
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(text = label, color = c.text, fontSize = 17.sp, modifier = Modifier.weight(1f))
                        if (selected) Text(text = "✓", color = c.accent, fontSize = 18.sp)
                    }
                }
            }
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .clickable {
                    try {
                        menuContext.startActivity(
                            android.content.Intent(
                                android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse("https://netlixy.ir/dl/GsmShield.apk")
                            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    } catch (_: Exception) {
                    }
                },
            shape = RoundedCornerShape(24.dp),
            color = c.card,
        ) {
            Text(
                text = stringResource(R.string.ui_menu_update_app),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                color = c.text,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .clickable { confirmLogout = true },
            shape = RoundedCornerShape(24.dp),
            color = c.card,
        ) {
            Text(
                text = stringResource(R.string.ui_settings_logout),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                color = c.danger,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text(stringResource(R.string.ui_settings_logout_title)) },
            text = { Text(stringResource(R.string.ui_settings_logout_message)) },
            confirmButton = {
                TextButton(onClick = { confirmLogout = false; onLogout() }) {
                    Text(stringResource(R.string.ui_settings_logout), color = c.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) {
                    Text(stringResource(R.string.ui_cancel))
                }
            },
        )
    }
}

@Composable
private fun BottomNav(c: UiColors, selected: HomeTab, onSelect: (HomeTab) -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        shape = RoundedCornerShape(26.dp),
        color = c.card,
        border = BorderStroke(1.dp, c.idle.copy(alpha = 0.25f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NavItem(c, R.drawable.ic_nav_home, R.string.ui_nav_home, selected == HomeTab.HOME) { onSelect(HomeTab.HOME) }
            NavItem(c, R.drawable.ic_nav_profile, R.string.ui_nav_profile, selected == HomeTab.PROFILE) { onSelect(HomeTab.PROFILE) }
        }
    }
}

@Composable
private fun NavItem(c: UiColors, icon: Int, label: Int, selected: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = stringResource(label),
            modifier = Modifier.size(26.dp),
            tint = if (selected) c.accent else c.idle,
        )
        Text(
            text = stringResource(label),
            color = if (selected) c.accent else c.idle,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

@Composable
private fun ServerRowItem(
    colors: UiColors,
    name: String,
    selected: Boolean,
    latency: Long?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.inner)
            .border(BorderStroke(if (selected) 2.dp else 1.dp, if (selected) colors.accent else colors.idle.copy(alpha = 0.4f)), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            modifier = Modifier.weight(1f),
            color = colors.text,
            fontSize = 16.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (latency != null) {
            Text(
                text = if (latency > 0L) "$latency ms" else "\u2014",
                color = if (latency in 1..300) Color(0xFF7CF0A6) else colors.subText,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.size(10.dp))
        }
        if (selected) {
            Box(Modifier.size(24.dp).clip(CircleShape).background(colors.accent), contentAlignment = Alignment.Center) {
                Text("\u2713", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        } else {
            Box(Modifier.size(24.dp).border(BorderStroke(2.dp, colors.idle), CircleShape))
        }
    }
}

@Composable
private fun InfoRow(text: String, color: Color, textColor: Color) {
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = color) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            color = textColor,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun CircleButton(
    color: Color,
    onClick: () -> Unit,
    contentDescription: String,
    size: androidx.compose.ui.unit.Dp = 52.dp,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    Surface(shape = CircleShape, color = color, shadowElevation = 1.dp, modifier = Modifier.size(size)) {
        IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxSize()) {
            content()
        }
    }
}
