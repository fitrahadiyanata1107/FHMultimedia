package com.fh.multimedia.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.fh.multimedia.data.remote.AdBlocker
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.delay
import java.util.UUID

data class BrowserPlugin(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val urlPattern: String = "*",
    val scriptJs: String,
    val enabled: Boolean = true
)

data class BrowserTabState(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Home",
    val url: String = "about:home"
)

private data class SpeedDialItem(
    val title: String,
    val url: String,
    val badge: String
)

private object BrowserPluginStore {
    private const val PREF_NAME = "fh_browser_plugins"
    private const val KEY_LIST = "plugins_json"
    private val gson = Gson()

    fun load(context: Context): List<BrowserPlugin> {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LIST, null) ?: return defaultPlugins()
        return runCatching {
            val type = object : TypeToken<List<BrowserPlugin>>() {}.type
            gson.fromJson<List<BrowserPlugin>>(raw, type) ?: defaultPlugins()
        }.getOrDefault(defaultPlugins())
    }

    fun save(context: Context, list: List<BrowserPlugin>) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LIST, gson.toJson(list))
            .apply()
    }

    private fun defaultPlugins(): List<BrowserPlugin> = listOf(
        BrowserPlugin(
            id = "builtin_popup_cleaner",
            name = "Popup Cleaner",
            urlPattern = "*",
            scriptJs = "document.querySelectorAll('[id*=\"popup\"],[class*=\"popup-overlay\"]').forEach(e => e.remove());",
            enabled = true
        ),
        BrowserPlugin(
            id = "builtin_auto_viewport",
            name = "Smooth Scroll Helper",
            urlPattern = "*",
            scriptJs = "document.documentElement.style.scrollBehavior='smooth';",
            enabled = true
        )
    )
}

private const val MOBILE_UA =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
private const val DESKTOP_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

private val SPEED_DIALS = listOf(
    SpeedDialItem("Google", "https://www.google.com", "G"),
    SpeedDialItem("YouTube", "https://m.youtube.com", "YT"),
    SpeedDialItem("GitHub", "https://github.com", "GH"),
    SpeedDialItem("IDLIX", "https://z4.idlixku.com", "IX"),
    SpeedDialItem("LK21", "https://tv14.lk21official.cc", "LK"),
    SpeedDialItem("AnimeKu", "https://animeku.im", "AK")
)

/**
 * Stable, lightweight Quetta-style built-in browser using Android WebView:
 * - Zero native crash on Android 16 / HyperOS 3
 * - Unified auto-hide bottom toolbar (Home, URL bar, Reload, Back, Forward, Mobile/Desktop, Tabs, Extensions)
 * - Open-in-Chrome external fallback button
 * - Custom JS Plugin / Extension manager with .js file import & AdBlock/Shield switch
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tabs = remember { mutableStateListOf(BrowserTabState(title = "Home", url = "about:home")) }
    var activeTabIndex by remember { mutableIntStateOf(0) }
    val activeTab = tabs.getOrElse(activeTabIndex) { tabs.first() }

    var addressText by remember(activeTab.id) {
        mutableStateOf(if (activeTab.url == "about:home") "" else activeTab.url)
    }
    var isDesktopMode by remember { mutableStateOf(false) }
    var loadProgress by remember { mutableIntStateOf(100) }
    var adBlockEnabled by remember { mutableStateOf(true) }
    var showPluginsDialog by remember { mutableStateOf(false) }
    var showTabsDialog by remember { mutableStateOf(false) }
    var barsVisible by remember { mutableStateOf(true) }
    var plugins by remember { mutableStateOf(BrowserPluginStore.load(context)) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(barsVisible, activeTab.url, showPluginsDialog, showTabsDialog) {
        if (barsVisible && !showPluginsDialog && !showTabsDialog) {
            delay(4500)
            barsVisible = false
        }
    }

    fun updateActiveTab(url: String? = null, title: String? = null) {
        val idx = activeTabIndex.coerceIn(0, tabs.lastIndex)
        val cur = tabs[idx]
        tabs[idx] = cur.copy(url = url ?: cur.url, title = title ?: cur.title)
    }

    fun navigateTo(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return
        if (trimmed == "about:home") {
            updateActiveTab(url = "about:home", title = "Home")
            addressText = ""
            return
        }
        val target = when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> "https://www.google.com/search?q=${java.net.URLEncoder.encode(trimmed, "UTF-8")}"
        }
        addressText = target
        updateActiveTab(url = target, title = target.removePrefix("https://").removePrefix("http://").substringBefore("/"))
        webViewRef?.loadUrl(target)
    }

    fun applyUserAgentAndReload(desktop: Boolean) {
        isDesktopMode = desktop
        webViewRef?.settings?.apply {
            userAgentString = if (desktop) DESKTOP_UA else MOBILE_UA
            useWideViewPort = desktop
            loadWithOverviewMode = desktop
        }
        if (activeTab.url != "about:home") {
            webViewRef?.reload()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (activeTab.url != "about:home" && loadProgress in 1..99) {
            LinearProgressIndicator(
                progress = { loadProgress / 100f },
                modifier = Modifier.fillMaxWidth().height(2.dp)
            )
        }

        // Main Viewport: Speed Dial Home OR Live WebView
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() }
                ) { barsVisible = !barsVisible }
        ) {
            if (activeTab.url == "about:home") {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "FH Browser",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "AdBlock • Extensions • Desktop/Mobile",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(24.dp))
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        gridItems(SPEED_DIALS) { item ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { navigateTo(item.url) }
                                    .padding(vertical = 8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = item.badge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontSize = 16.sp
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = item.title,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            } else {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                javaScriptCanOpenWindowsAutomatically = true
                                setSupportMultipleWindows(false)
                                allowFileAccess = false
                                allowContentAccess = true
                                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                setSupportZoom(true)
                                builtInZoomControls = true
                                displayZoomControls = false
                                userAgentString = if (isDesktopMode) DESKTOP_UA else MOBILE_UA
                                useWideViewPort = isDesktopMode
                                loadWithOverviewMode = isDesktopMode
                            }
                            val webViewInstance = this
                            CookieManager.getInstance().apply {
                                setAcceptCookie(true)
                                setAcceptThirdPartyCookies(webViewInstance, true)
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    loadProgress = newProgress
                                }

                                override fun onReceivedTitle(view: WebView?, title: String?) {
                                    if (!title.isNullOrBlank()) {
                                        updateActiveTab(title = title)
                                    }
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ) = run {
                                    val u = request?.url?.toString().orEmpty()
                                    if (adBlockEnabled && u.isNotBlank() && AdBlocker.isAdRequest(u)) {
                                        AdBlocker.emptyResponseForUrl(u)
                                    } else {
                                        super.shouldInterceptRequest(view, request)
                                    }
                                }

                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    if (!url.isNullOrBlank()) {
                                        addressText = url
                                        updateActiveTab(url = url)
                                    }
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    if (url.isNullOrBlank() || view == null) return
                                    addressText = url
                                    updateActiveTab(url = url)
                                    plugins.filter { it.enabled }.forEach { plugin ->
                                        val pattern = plugin.urlPattern.trim()
                                        val matches = pattern.isBlank() || pattern == "*" ||
                                            url.contains(pattern, ignoreCase = true)
                                        if (matches && plugin.scriptJs.isNotBlank()) {
                                            view.evaluateJavascript(
                                                "(function(){try{${plugin.scriptJs}}catch(e){}})();",
                                                null
                                            )
                                        }
                                    }
                                }
                            }
                            setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
                                if (scrollY == 0 || scrollY < oldScrollY - 12) {
                                    barsVisible = true
                                } else if (scrollY > oldScrollY + 12) {
                                    barsVisible = false
                                }
                            }
                            webViewRef = this
                            loadUrl(activeTab.url)
                        }
                    },
                    update = { wv ->
                        webViewRef = wv
                        if (activeTab.url != "about:home" && wv.url != activeTab.url) {
                            wv.loadUrl(activeTab.url)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Unified auto-hide bottom address bar & navigation toolbar
        AnimatedVisibility(
            visible = barsVisible,
            enter = slideInVertically { it },
            exit = slideOutVertically { it }
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IconButton(onClick = { navigateTo("about:home") }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.Home, contentDescription = "Home", modifier = Modifier.size(19.dp))
                        }
                        OutlinedTextField(
                            value = addressText,
                            onValueChange = { addressText = it },
                            singleLine = true,
                            leadingIcon = {
                                Icon(
                                    imageVector = if (activeTab.url.startsWith("https")) Icons.Default.Lock else Icons.Default.Public,
                                    contentDescription = null,
                                    tint = if (activeTab.url.startsWith("https")) Color(0xFF22C55E) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            placeholder = { Text("Cari atau ketik URL...", fontSize = 12.sp) },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { navigateTo(addressText) }),
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp)
                        )
                        IconButton(
                            onClick = { if (activeTab.url != "about:home") webViewRef?.reload() },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Reload", modifier = Modifier.size(19.dp))
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { webViewRef?.goBack() }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = { webViewRef?.goForward() }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Forward", modifier = Modifier.size(20.dp))
                        }
                        IconButton(
                            onClick = { applyUserAgentAndReload(!isDesktopMode) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = if (isDesktopMode) Icons.Default.DesktopWindows else Icons.Default.PhoneAndroid,
                                contentDescription = if (isDesktopMode) "Desktop Mode" else "Mobile Mode",
                                tint = if (isDesktopMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .size(24.dp)
                                .clickable { showTabsDialog = true }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = tabs.size.toString(),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        IconButton(onClick = { showPluginsDialog = true }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Default.Extension, contentDescription = "Extensions", modifier = Modifier.size(20.dp))
                        }
                        if (activeTab.url.startsWith("http")) {
                            IconButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(activeTab.url)))
                                    }
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Default.OpenInBrowser, contentDescription = "Buka di Chrome", modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTabsDialog) {
        AlertDialog(
            onDismissRequest = { showTabsDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Tab Terbuka (${tabs.size})", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = {
                        tabs.add(BrowserTabState(title = "Home", url = "about:home"))
                        activeTabIndex = tabs.lastIndex
                        addressText = ""
                        showTabsDialog = false
                    }) {
                        Icon(Icons.Default.Add, contentDescription = "Tab Baru")
                    }
                }
            },
            text = {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(220.dp)
                ) {
                    items(tabs.indices.toList()) { idx ->
                        val t = tabs[idx]
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (idx == activeTabIndex) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    activeTabIndex = idx
                                    addressText = if (t.url == "about:home") "" else t.url
                                    showTabsDialog = false
                                }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(t.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(t.url, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (tabs.size > 1) {
                                    IconButton(
                                        onClick = {
                                            tabs.removeAt(idx)
                                            if (activeTabIndex >= tabs.size) activeTabIndex = tabs.lastIndex
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Tutup Tab", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTabsDialog = false }) { Text("Selesai") }
            }
        )
    }

    if (showPluginsDialog) {
        BrowserPluginsDialog(
            plugins = plugins,
            adBlockEnabled = adBlockEnabled,
            onToggleAdBlock = { adBlockEnabled = it },
            onUpdate = { updated ->
                plugins = updated
                BrowserPluginStore.save(context, updated)
            },
            onDismiss = { showPluginsDialog = false }
        )
    }
}

@Composable
private fun BrowserPluginsDialog(
    plugins: List<BrowserPlugin>,
    adBlockEnabled: Boolean,
    onToggleAdBlock: (Boolean) -> Unit,
    onUpdate: (List<BrowserPlugin>) -> Unit,
    onDismiss: () -> Unit
) {
    var showAddForm by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newPattern by remember { mutableStateOf("*") }
    var newScript by remember { mutableStateOf("") }
    val ctx = LocalContext.current
    val importPluginLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val content = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (content.isNotBlank()) {
                    val fileName = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')
                        ?.takeIf { it.isNotBlank() } ?: "Plugin File"
                    val next = plugins + BrowserPlugin(
                        name = fileName,
                        urlPattern = "*",
                        scriptJs = content,
                        enabled = true
                    )
                    onUpdate(next)
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Extension, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Extensions / Plugin", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = { showAddForm = !showAddForm }, modifier = Modifier.size(28.dp)) {
                    Icon(if (showAddForm) Icons.Default.Close else Icons.Default.Add, contentDescription = "Tambah Plugin")
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("AdBlock / Shield", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Switch(checked = adBlockEnabled, onCheckedChange = onToggleAdBlock)
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { importPluginLauncher.launch(arrayOf("text/*", "application/javascript", "*/*")) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Import Plugin dari File (.js)")
                }
                Spacer(Modifier.height(8.dp))
                if (showAddForm) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Nama Extension / Plugin") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = newPattern,
                        onValueChange = { newPattern = it },
                        label = { Text("Host / URL (* untuk semua)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = newScript,
                        onValueChange = { newScript = it },
                        label = { Text("Kode JavaScript") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            if (newName.isNotBlank() && newScript.isNotBlank()) {
                                val next = plugins + BrowserPlugin(
                                    name = newName.trim(),
                                    urlPattern = newPattern.trim().ifBlank { "*" },
                                    scriptJs = newScript.trim(),
                                    enabled = true
                                )
                                onUpdate(next)
                                newName = ""
                                newPattern = "*"
                                newScript = ""
                                showAddForm = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Pasang Extension")
                    }
                    Spacer(Modifier.height(8.dp))
                }
                if (plugins.isEmpty()) {
                    Text("Belum ada extension terpasang.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(230.dp)
                    ) {
                        items(plugins, key = { it.id }) { p ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(p.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("Host: ${p.urlPattern}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Switch(
                                        checked = p.enabled,
                                        onCheckedChange = { checked ->
                                            onUpdate(plugins.map { if (it.id == p.id) it.copy(enabled = checked) else it })
                                        }
                                    )
                                    IconButton(
                                        onClick = { onUpdate(plugins.filterNot { it.id == p.id }) },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Hapus", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Selesai") }
        }
    )
}
