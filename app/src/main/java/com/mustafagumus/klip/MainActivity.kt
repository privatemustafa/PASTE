@file:OptIn(ExperimentalMaterial3Api::class)

package com.mustafagumus.klip

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class Incoming {
    data class Link(val url: String) : Incoming()
    data class Images(val uris: List<Uri>) : Incoming()
}

sealed class Screen {
    object Home : Screen()
    data class BoardView(val id: String) : Screen()
    data class Capture(val url: String) : Screen()
    data class Import(val uris: List<Uri>) : Screen()
}

fun extractUrl(t: String): String? = Regex("https?://\\S+").find(t)?.value

class MainActivity : ComponentActivity() {
    private val incoming = mutableStateOf<Incoming?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        incoming.value = parseIntent(intent)
        val store = Store(this)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Color.Black, onPrimary = Color.White,
                    secondaryContainer = Color(0xFFE8E8E8), onSecondaryContainer = Color.Black,
                    background = Color.White, surface = Color.White
                )
            ) {
                Surface(Modifier.fillMaxSize(), color = Color.White) { App(store, incoming) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        incoming.value = parseIntent(intent)
    }

    @Suppress("DEPRECATION")
    private fun parseIntent(i: Intent?): Incoming? {
        if (i == null) return null
        return when (i.action) {
            Intent.ACTION_SEND -> {
                if (i.type?.startsWith("image/") == true) {
                    val u: Uri? = i.getParcelableExtra(Intent.EXTRA_STREAM)
                    u?.let { Incoming.Images(listOf(it)) }
                } else {
                    val t = i.getStringExtra(Intent.EXTRA_TEXT) ?: return null
                    extractUrl(t)?.let { Incoming.Link(it) }
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val list: ArrayList<Uri>? = i.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                list?.let { Incoming.Images(it.toList()) }
            }
            else -> null
        }
    }
}

@Composable
fun App(store: Store, incoming: MutableState<Incoming?>) {
    var boards by remember { mutableStateOf(store.load()) }
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }

    fun update(nb: List<Board>) {
        boards = nb
        store.save(nb)
    }

    fun createBoard(name: String): String {
        val b = Board(store.newId(), name, emptyList())
        update(listOf(b) + boards)
        return b.id
    }

    fun addClips(boardId: String, clips: List<Clip>) {
        update(boards.map { if (it.id == boardId) it.copy(clips = clips + it.clips) else it })
    }

    LaunchedEffect(incoming.value) {
        when (val inc = incoming.value) {
            is Incoming.Link -> screen = Screen.Capture(inc.url)
            is Incoming.Images -> screen = Screen.Import(inc.uris)
            null -> {}
        }
        incoming.value = null
    }

    when (val s = screen) {
        is Screen.Home -> HomeScreen(
            boards = boards, store = store,
            onOpen = { screen = Screen.BoardView(it) },
            onCreate = { createBoard(it) },
            onCapture = { screen = Screen.Capture(it) }
        )

        is Screen.BoardView -> {
            val board = boards.firstOrNull { it.id == s.id }
            if (board == null) {
                screen = Screen.Home
            } else {
                BackHandler { screen = Screen.Home }
                BoardScreen(
                    board = board, store = store,
                    onBack = { screen = Screen.Home },
                    onRename = { name -> update(boards.map { if (it.id == board.id) it.copy(name = name) else it }) },
                    onDeleteBoard = {
                        board.clips.forEach { store.fileOf(it).delete() }
                        update(boards.filter { it.id != board.id })
                        screen = Screen.Home
                    },
                    onDeleteClip = { c ->
                        store.fileOf(c).delete()
                        update(boards.map { if (it.id == board.id) it.copy(clips = it.clips.filter { x -> x.id != c.id }) else it })
                    }
                )
            }
        }

        is Screen.Capture -> CaptureScreen(
            startUrl = s.url, store = store, boards = boards,
            onCreateBoard = { createBoard(it) },
            onSave = { id, clips -> addClips(id, clips); screen = Screen.BoardView(id) },
            onBack = { screen = Screen.Home }
        )

        is Screen.Import -> {
            BackHandler { screen = Screen.Home }
            ImportScreen(
                uris = s.uris, store = store, boards = boards,
                onCreateBoard = { createBoard(it) },
                onSave = { id, clips -> addClips(id, clips); screen = Screen.BoardView(id) },
                onBack = { screen = Screen.Home }
            )
        }
    }
}

@Composable
fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true) },
        confirmButton = {
            TextButton(enabled = text.isNotBlank(), onClick = { onOk(text.trim()) }) { Text("Tamam") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } }
    )
}

@Composable
fun BoardPicker(boards: List<Board>, selected: String?, onSelect: (String) -> Unit, onCreate: (String) -> String) {
    var naming by remember { mutableStateOf(false) }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { AssistChip(onClick = { naming = true }, label = { Text("+ Yeni pano") }) }
        items(boards, key = { it.id }) { b ->
            FilterChip(selected = b.id == selected, onClick = { onSelect(b.id) }, label = { Text(b.name) })
        }
    }
    if (naming) {
        NameDialog("Yeni pano", "", onDismiss = { naming = false }) { name ->
            naming = false
            onSelect(onCreate(name))
        }
    }
}

@Composable
fun HomeScreen(
    boards: List<Board>, store: Store,
    onOpen: (String) -> Unit, onCreate: (String) -> Unit, onCapture: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val ctx = LocalContext.current
    var naming by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Klip", fontWeight = FontWeight.Bold) },
                actions = {
                    TextButton(onClick = {
                        val u = clipboard.getText()?.text?.let { extractUrl(it) }
                        if (u != null) onCapture(u)
                        else Toast.makeText(ctx, "Panoda link yok", Toast.LENGTH_SHORT).show()
                    }) { Text("Link yapıştır") }
                    TextButton(onClick = { onCapture("https://archive.vogue.com") }) { Text("Tarayıcı") }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { naming = true },
                containerColor = Color.Black, contentColor = Color.White
            ) { Icon(Icons.Filled.Add, contentDescription = "Yeni pano") }
        }
    ) { pad ->
        if (boards.isEmpty()) {
            Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "Henüz pano yok.\nBir sayfada Paylaş → Klip'e ekle'yi seç\nya da linki kopyalayıp \"Link yapıştır\"a bas.",
                    textAlign = TextAlign.Center, color = Color.Gray
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.padding(pad),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(boards, key = { it.id }) { b ->
                    Column(Modifier.clickable { onOpen(b.id) }) {
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(0.8f).background(Color(0xFFF0F0F0))
                        ) {
                            b.clips.firstOrNull()?.let {
                                AsyncImage(
                                    model = store.fileOf(it), contentDescription = null,
                                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        Text(b.name, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 6.dp))
                        Text("${b.clips.size} görsel", color = Color.Gray, fontSize = 12.sp)
                    }
                }
            }
        }
    }
    if (naming) NameDialog("Yeni pano", "", onDismiss = { naming = false }) { naming = false; onCreate(it) }
}

fun shareClips(ctx: Context, store: Store, clips: List<Clip>, boardName: String) {
    if (clips.isEmpty()) {
        Toast.makeText(ctx, "Panoda görsel yok", Toast.LENGTH_SHORT).show(); return
    }
    val files = store.shareCopies(clips, boardName)
    val uris = ArrayList(files.map { FileProvider.getUriForFile(ctx, "com.mustafagumus.klip.files", it) })
    val i = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
    }
    i.type = "image/*"
    i.putExtra(Intent.EXTRA_SUBJECT, boardName)
    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    val cd = ClipData.newUri(ctx.contentResolver, boardName, uris[0])
    uris.drop(1).forEach { cd.addItem(ClipData.Item(it)) }
    i.clipData = cd
    ctx.startActivity(Intent.createChooser(i, "Drive'a ya da başka yere gönder"))
}

@Composable
fun BoardScreen(
    board: Board, store: Store,
    onBack: () -> Unit, onRename: (String) -> Unit, onDeleteBoard: () -> Unit, onDeleteClip: (Clip) -> Unit
) {
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<Clip?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(board.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri") }
                },
                actions = {
                    TextButton(onClick = { shareClips(ctx, store, board.clips, board.name) }) { Text("Drive'a yedekle") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Menü") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Adını değiştir") }, onClick = { menu = false; renaming = true })
                            DropdownMenuItem(text = { Text("Panoyu sil") }, onClick = { menu = false; confirmDelete = true })
                        }
                    }
                }
            )
        }
    ) { pad ->
        if (board.clips.isEmpty()) {
            Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Bu pano boş.", color = Color.Gray)
            }
        } else {
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(2),
                modifier = Modifier.padding(pad),
                contentPadding = PaddingValues(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalItemSpacing = 8.dp
            ) {
                items(board.clips, key = { it.id }) { c ->
                    val ratio = if (c.w > 0 && c.h > 0) c.w.toFloat() / c.h else 1f
                    AsyncImage(
                        model = store.fileOf(c), contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().aspectRatio(ratio).clickable { viewing = c }
                    )
                }
            }
        }
    }

    viewing?.let { c ->
        Dialog(onDismissRequest = { viewing = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(Modifier.fillMaxSize().background(Color.Black)) {
                AsyncImage(
                    model = store.fileOf(c), contentDescription = null, contentScale = ContentScale.Fit,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
                val host = if (c.source.startsWith("http")) (Uri.parse(c.source).host ?: "") else ""
                Text(
                    "${c.w}×${c.h}" + if (host.isNotEmpty()) "  ·  $host" else "",
                    color = Color.LightGray, fontSize = 12.sp, modifier = Modifier.padding(12.dp)
                )
                Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    TextButton(onClick = { shareClips(ctx, store, listOf(c), board.name) }) { Text("Paylaş", color = Color.White) }
                    if (host.isNotEmpty()) {
                        TextButton(onClick = {
                            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(c.source)))
                        }) { Text("Kaynak", color = Color.White) }
                    }
                    TextButton(onClick = { onDeleteClip(c); viewing = null }) { Text("Sil", color = Color(0xFFFF6B6B)) }
                    TextButton(onClick = { viewing = null }) { Text("Kapat", color = Color.White) }
                }
            }
        }
    }
    if (renaming) NameDialog("Pano adı", board.name, onDismiss = { renaming = false }) { renaming = false; onRename(it) }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Pano silinsin mi?") },
            text = { Text("\"${board.name}\" ve içindeki ${board.clips.size} görsel telefondan silinecek.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDeleteBoard() }) { Text("Sil") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Vazgeç") } }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CaptureScreen(
    startUrl: String, store: Store, boards: List<Board>,
    onCreateBoard: (String) -> String, onSave: (String, List<Clip>) -> Unit, onBack: () -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var webView by remember { mutableStateOf<WebView?>(null) }
    var urlField by remember { mutableStateOf(startUrl) }
    var pageUrl by remember { mutableStateOf(startUrl) }
    var loading by remember { mutableStateOf(true) }
    var scanning by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Sayfa yükleniyor…") }
    var scanTrigger by remember { mutableIntStateOf(0) }
    val found = remember { mutableStateListOf<Fetcher.Found>() }
    val selected = remember { mutableStateListOf<String>() }
    var boardId by remember { mutableStateOf(boards.firstOrNull()?.id) }
    var saving by remember { mutableStateOf(false) }

    fun scan() {
        val wv = webView ?: return
        if (scanning) return
        scanning = true
        status = "Görseller aranıyor…"
        val ua = wv.settings.userAgentString
        val ref = wv.url
        wv.evaluateJavascript(Fetcher.JS) { raw ->
            val known = found.map { it.candidate }.toSet()
            val urls = Fetcher.parseJs(raw).filter { it !in known }
            scope.launch {
                for (chunk in urls.chunked(6)) {
                    val res = withContext(Dispatchers.IO) {
                        coroutineScope {
                            chunk.map { u -> async { Fetcher.fetchBest(u, ref, ua, ctx.cacheDir) } }.awaitAll()
                        }
                    }
                    res.filterNotNull().forEach { r ->
                        val big = maxOf(r.w, r.h) >= 500 && minOf(r.w, r.h) >= 250
                        if (big && found.none { it.url == r.url }) found.add(r) else r.file.delete()
                    }
                    status = "${found.size} görsel bulundu…"
                }
                val sorted = found.sortedByDescending { it.w.toLong() * it.h }
                found.clear()
                found.addAll(sorted)
                if (selected.isEmpty() && found.isNotEmpty()) selected.add(found[0].candidate)
                status = if (found.isEmpty())
                    "Görsel bulunamadı. Sayfayı kaydırıp Tekrar tara'ya bas, olmazsa ekran görüntüsünü Klip'e paylaş."
                else "${found.size} görsel · seçip panoya ekle"
                scanning = false
            }
        }
    }

    LaunchedEffect(scanTrigger) {
        if (scanTrigger > 0) {
            delay(1500)
            scan()
        }
    }

    BackHandler {
        val wv = webView
        if (wv != null && wv.canGoBack()) wv.goBack() else onBack()
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri") }
            OutlinedTextField(
                value = urlField, onValueChange = { urlField = it }, singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = {
                    val u = if (urlField.startsWith("http")) urlField else "https://$urlField"
                    webView?.loadUrl(u)
                }),
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Color.Black)

        AndroidView(
            factory = { c ->
                WebView(c).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            val scheme = request?.url?.scheme ?: return false
                            return scheme != "http" && scheme != "https"
                        }

                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            loading = true
                            url?.let { urlField = it }
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            loading = false
                            url?.let { pageUrl = it; urlField = it }
                            CookieManager.getInstance().flush()
                            scanTrigger++
                        }
                    }
                    loadUrl(startUrl)
                    webView = this
                }
            },
            modifier = Modifier.weight(1f).fillMaxWidth()
        )

        Column(
            Modifier.fillMaxWidth().background(Color(0xFFF7F7F7)).padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(status, fontSize = 12.sp, color = Color.DarkGray, modifier = Modifier.weight(1f))
                TextButton(enabled = !scanning, onClick = { scan() }) { Text(if (found.isEmpty()) "Tara" else "Tekrar tara") }
            }
            if (found.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                    items(found, key = { it.candidate }) { f ->
                        val on = f.candidate in selected
                        Box(
                            Modifier.height(120.dp)
                                .aspectRatio(if (f.h > 0) (f.w.toFloat() / f.h).coerceIn(0.4f, 2.5f) else 1f)
                                .border(if (on) 3.dp else 0.dp, Color.Black)
                                .clickable { if (on) selected.remove(f.candidate) else selected.add(f.candidate) }
                        ) {
                            AsyncImage(
                                model = f.file, contentDescription = null, contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (on) {
                                Box(
                                    Modifier.align(Alignment.TopEnd).padding(4.dp).size(22.dp).background(Color.Black),
                                    contentAlignment = Alignment.Center
                                ) { Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
                            }
                            Text(
                                "${f.w}×${f.h}", color = Color.White, fontSize = 10.sp,
                                modifier = Modifier.align(Alignment.BottomStart).background(Color(0x99000000)).padding(horizontal = 4.dp)
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        if (selected.size == found.size) selected.clear()
                        else { selected.clear(); selected.addAll(found.map { it.candidate }) }
                    }) { Text(if (selected.size == found.size) "Seçimi kaldır" else "Tümünü seç") }
                }
                BoardPicker(boards, boardId, onSelect = { boardId = it }, onCreate = onCreateBoard)
                Spacer(Modifier.height(8.dp))
                Button(
                    enabled = selected.isNotEmpty() && boardId != null && !saving,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Black),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val target = boardId ?: return@Button
                        val toSave = found.filter { it.candidate in selected }
                        val source = pageUrl
                        saving = true
                        scope.launch {
                            val clips = withContext(Dispatchers.IO) {
                                toSave.map { store.importFile(it.file, it.ext, source, it.w, it.h) }
                            }
                            Toast.makeText(ctx, "${clips.size} görsel eklendi", Toast.LENGTH_SHORT).show()
                            onSave(target, clips)
                        }
                    }
                ) {
                    Text(
                        when {
                            boardId == null -> "Önce bir pano seç"
                            else -> "Panoya ekle (${selected.size})"
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun ImportScreen(
    uris: List<Uri>, store: Store, boards: List<Board>,
    onCreateBoard: (String) -> String, onSave: (String, List<Clip>) -> Unit, onBack: () -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var boardId by remember { mutableStateOf(boards.firstOrNull()?.id) }
    var saving by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("${uris.size} görsel ekle") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri") }
                }
            )
        }
    ) { pad ->
        Column(Modifier.padding(pad).padding(16.dp)) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(uris) { u ->
                    AsyncImage(
                        model = u, contentDescription = null, contentScale = ContentScale.Fit,
                        modifier = Modifier.height(260.dp).width(200.dp)
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Text("Pano", fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            BoardPicker(boards, boardId, onSelect = { boardId = it }, onCreate = onCreateBoard)
            Spacer(Modifier.height(16.dp))
            Button(
                enabled = boardId != null && !saving,
                colors = ButtonDefaults.buttonColors(containerColor = Color.Black),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val target = boardId ?: return@Button
                    saving = true
                    scope.launch {
                        val clips = withContext(Dispatchers.IO) { uris.mapNotNull { store.importUri(it) } }
                        Toast.makeText(ctx, "${clips.size} görsel eklendi", Toast.LENGTH_SHORT).show()
                        onSave(target, clips)
                    }
                }
            ) { Text(if (boardId == null) "Önce bir pano seç" else "Ekle") }
        }
    }
}
