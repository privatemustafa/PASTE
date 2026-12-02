@file:OptIn(ExperimentalMaterial3Api::class)

package com.mustafagumus.klip

import android.annotation.SuppressLint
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
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.em
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FabPosition
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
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
    data class Similar(val id: String) : Screen()
    data class Filtered(val title: String, val filters: Filters) : Screen()
}

const val ACTION_OPEN_LINK = "com.mustafagumus.klip.OPEN_LINK"

fun extractUrl(t: String): String? = Regex("https?://\\S+").find(t)?.value

@Suppress("DEPRECATION")
fun parseShareIntent(i: Intent?): Incoming? {
    if (i == null) return null
    return when (i.action) {
        ACTION_OPEN_LINK -> i.getStringExtra("url")?.let { Incoming.Link(it) }
        Intent.ACTION_SEND -> {
            if (i.type?.startsWith("image/") == true || i.type?.startsWith("video/") == true) {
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

class MainActivity : ComponentActivity() {
    private val incoming = mutableStateOf<Incoming?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        incoming.value = parseShareIntent(intent)
        val store = Store(this)
        setContent {
            KlipTheme {
                Surface(Modifier.fillMaxSize(), color = Color.White) { App(store, incoming) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        incoming.value = parseShareIntent(intent)
    }
}

@Composable
fun App(store: Store, incoming: MutableState<Incoming?>) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var boards by remember { mutableStateOf(store.load()) }
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    var homeTab by remember { mutableIntStateOf(0) }
    var viewingId by remember { mutableStateOf<String?>(null) }
    var viewDraw by remember { mutableStateOf(false) }
    var analyzeTick by remember { mutableIntStateOf(1) }
    var pending by remember { mutableIntStateOf(0) }
    var newVersion by remember { mutableStateOf<Updater.Info?>(null) }
    var updating by remember { mutableStateOf<Int?>(null) }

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
        update(Store.merge(boards, boardId, clips))
        analyzeTick++
    }

    fun updateClip(c: Clip) {
        update(boards.map { b -> b.copy(clips = b.clips.map { if (it.id == c.id) c else it }) })
    }

    fun deleteClip(c: Clip) {
        store.deleteFiles(c)
        update(boards.map { b -> b.copy(clips = b.clips.filter { it.id != c.id }) })
    }

    // Share popup writes straight to disk: reload whenever the app comes back.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        boards = store.load()
        analyzeTick++
    }

    // Tag anything not analysed yet (older images, or added while the app was closed).
    LaunchedEffect(analyzeTick) {
        while (true) {
            val todo = boards.flatMap { it.clips }.filter { needsTag(it) }
            pending = todo.size
            val next = todo.firstOrNull() ?: break
            val tagged = withContext(Dispatchers.IO) { tag(store, next) }
            updateClip(tagged)
        }
        pending = 0
    }

    LaunchedEffect(Unit) {
        newVersion = withContext(Dispatchers.IO) { Updater.check(ctx) }
    }

    LaunchedEffect(incoming.value) {
        when (val inc = incoming.value) {
            is Incoming.Link -> screen = Screen.Capture(inc.url)
            is Incoming.Images -> screen = Screen.Import(inc.uris)
            null -> {}
        }
        incoming.value = null
    }

    fun afterSave(boardId: String) {
        if (boardId == INBOX) {
            homeTab = 0; screen = Screen.Home
        } else screen = Screen.BoardView(boardId)
    }

    when (val s = screen) {
        is Screen.Home -> HomeScreen(
            boards = boards, store = store,
            pending = pending, update = newVersion, updating = updating,
            onUpdate = {
                val info = newVersion ?: return@HomeScreen
                updating = 0
                scope.launch {
                    val apk = withContext(Dispatchers.IO) {
                        var last = -1
                        Updater.download(ctx, info) { p -> if (p != last) { last = p; scope.launch { updating = p } } }
                    }
                    updating = null
                    if (apk != null) Updater.install(ctx, apk)
                    else Toast.makeText(ctx, "İndirilemedi, internetini kontrol et", Toast.LENGTH_SHORT).show()
                }
            },
            onOpenBoard = { screen = Screen.BoardView(it) },
            onOpenClip = { viewDraw = false; viewingId = it },
            onCreate = { createBoard(it) },
            onCapture = { screen = Screen.Capture(it) },
            onOpenFiltered = { title, f -> screen = Screen.Filtered(title, f) }
        )

        is Screen.Filtered -> {
            BackHandler { screen = Screen.Home }
            FilteredScreen(
                title = s.title, clips = boards.flatMap { it.clips }.distinctBy { it.id }, store = store, preset = s.filters,
                onBack = { screen = Screen.Home },
                onOpenClip = { viewDraw = false; viewingId = it },
                onDrawClip = { viewDraw = true; viewingId = it }
            )
        }

        is Screen.BoardView -> {
            val board = boards.firstOrNull { it.id == s.id }
            if (board == null) {
                LaunchedEffect(Unit) { screen = Screen.Home }
            } else {
                BackHandler { screen = Screen.Home }
                BoardScreen(
                    board = board, store = store,
                    onBack = { screen = Screen.Home },
                    onOpenClip = { viewDraw = false; viewingId = it },
                    onDrawClip = { viewDraw = true; viewingId = it },
                    onRename = { name -> update(boards.map { if (it.id == board.id) it.copy(name = name) else it }) },
                    onDeleteBoard = {
                        board.clips.forEach { store.deleteFiles(it) }
                        update(boards.filter { it.id != board.id })
                        screen = Screen.Home
                    }
                )
            }
        }

        is Screen.Capture -> CaptureScreen(
            startUrl = s.url, store = store, boards = boards,
            onCreateBoard = { createBoard(it) },
            onSave = { id, clips -> addClips(id, clips); afterSave(id) },
            onBack = { screen = Screen.Home }
        )

        is Screen.Similar -> {
            BackHandler { screen = Screen.Home }
            val all = boards.flatMap { it.clips }
            val base = all.firstOrNull { it.id == s.id }
            if (base == null) LaunchedEffect(Unit) { screen = Screen.Home }
            else SimilarScreen(
                base = base, all = all, store = store,
                onBack = { screen = Screen.Home },
                onOpenClip = { viewDraw = false; viewingId = it },
                onDrawClip = { viewDraw = true; viewingId = it }
            )
        }

        is Screen.Import -> {
            BackHandler { screen = Screen.Home }
            ImportScreen(
                uris = s.uris, store = store, boards = boards,
                onCreateBoard = { createBoard(it) },
                onSave = { id, clips -> addClips(id, clips); afterSave(id) },
                onBack = { screen = Screen.Home }
            )
        }
    }

    viewingId?.let { id ->
        val owner = boards.firstOrNull { b -> b.clips.any { it.id == id } }
        val clip = owner?.clips?.firstOrNull { it.id == id }
        if (clip == null) {
            LaunchedEffect(id) { viewingId = null }
        } else key(clip.id, viewDraw) {
            ClipViewer(
                c = clip, store = store, boardName = if (owner.id == INBOX) "Klip" else owner.name,
                startDrawing = viewDraw,
                onClose = { viewingId = null },
                onDelete = { deleteClip(it); viewingId = null },
                onUpdate = { updateClip(it) },
                onSimilar = { viewingId = null; screen = Screen.Similar(it.id) }
            )
        }
    }
}

@Composable
fun HomeScreen(
    boards: List<Board>, store: Store,
    pending: Int, update: Updater.Info?, updating: Int?, onUpdate: () -> Unit,
    onOpenBoard: (String) -> Unit, onOpenClip: (String) -> Unit,
    onCreate: (String) -> Unit, onCapture: (String) -> Unit, onOpenFiltered: (String, Filters) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val ctx = LocalContext.current
    val wide = isWide()
    var naming by remember { mutableStateOf(false) }
    val all = remember(boards) { boards.flatMap { it.clips }.distinctBy { it.id }.sortedByDescending { it.added } }
    val myBoards = remember(boards) { boards.filter { it.id != INBOX } }

    Scaffold(
        containerColor = Paper,
        floatingActionButtonPosition = FabPosition.Center,
        floatingActionButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.shadow(16.dp, RoundedCornerShape(50), ambientColor = Color(0x40000000), spotColor = Color(0x40000000))
                        .clip(RoundedCornerShape(50)).background(Ink)
                        .pressable {
                            val u = clipboard.getText()?.text?.let { extractUrl(it) }
                            if (u != null) onCapture(u)
                            else Toast.makeText(ctx, "Önce bir link kopyala", Toast.LENGTH_SHORT).show()
                        }
                        .padding(horizontal = 30.dp, vertical = 17.dp)
                ) { Text("Link yapıştır", color = Color.White, fontWeight = FontWeight.Medium, fontSize = 15.sp) }
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier.shadow(16.dp, CircleShape, ambientColor = Color(0x26000000), spotColor = Color(0x26000000))
                        .size(54.dp).clip(CircleShape).background(Color.White).pressable { naming = true },
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Filled.Add, contentDescription = "Yeni pano", tint = Ink) }
            }
        }
    ) { pad ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(if (wide) 340.dp else 300.dp),
            modifier = Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(bottom = 120.dp)
        ) {
            if (update != null) item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(16.dp)).background(Ink)
                        .padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (updating != null) "İndiriliyor… %$updating" else "Yeni sürüm hazır",
                        color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f)
                    )
                    if (updating == null) TextButton(onClick = onUpdate) { Text("Güncelle", color = Color.White, fontWeight = FontWeight.SemiBold) }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 12.dp, top = 22.dp, bottom = 22.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("Arşiv", fontSize = 20.sp, color = Color(0xFF6E6C69), letterSpacing = (-0.02).em)
                        Text(
                            "Klip", fontSize = if (wide) 72.sp else 60.sp, fontWeight = FontWeight.Medium,
                            color = Color(0xFF3A3937), letterSpacing = (-0.035).em, lineHeight = if (wide) 74.sp else 62.sp
                        )
                        if (pending > 0) Text("$pending görsel etiketleniyor…", fontSize = 12.sp, color = Muted)
                    }
                    Box(
                        Modifier.padding(top = 6.dp).clip(RoundedCornerShape(50)).background(Chip)
                            .pressable { onCapture("https://archive.vogue.com") }.padding(horizontal = 14.dp, vertical = 9.dp)
                    ) { Text("Tarayıcı", fontSize = 13.sp, color = Ink, fontWeight = FontWeight.Medium) }
                }
            }
            if (all.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 40.dp)) {
                        Text("Henüz görsel yok.", fontSize = 18.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(6.dp))
                        Text("Bir sayfada Paylaş → Klip'e ekle'yi seç ya da bir link kopyalayıp aşağıdaki butona bas.", color = Muted, fontSize = 14.sp)
                    }
                }
            } else {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    SectionHeader("Son eklenenler", "${all.size} görsel") { onOpenFiltered("Tüm arşiv", Filters()) }
                }
                item(span = { GridItemSpan(maxLineSpan) }) { RecentStrip(all.take(20), store, wide, onOpenClip) }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 40.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text("Panolar", fontSize = 30.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.03).em, color = Ink)
                    Spacer(Modifier.width(10.dp))
                    Text("${myBoards.size}", fontSize = 15.sp, color = Muted, modifier = Modifier.padding(bottom = 5.dp))
                }
            }
            if (myBoards.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(
                        Modifier.fillMaxWidth().padding(22.dp).clip(RoundedCornerShape(20.dp))
                            .border(1.dp, Color(0x1A000000), RoundedCornerShape(20.dp)).pressable { naming = true }.padding(24.dp)
                    ) {
                        Text("İlk panonu oluştur", fontWeight = FontWeight.Medium, fontSize = 16.sp)
                        Text("Bir çekim, müşteri ya da his için. Görselleri kaydederken seçersin.", color = Muted, fontSize = 13.sp)
                    }
                }
            } else {
                items(myBoards, key = { it.id }) { b -> BoardStack(b, store) { onOpenBoard(b.id) } }
            }
        }
    }
    if (naming) NameDialog("Yeni pano", "", onDismiss = { naming = false }) { naming = false; onCreate(it) }
}

@Composable
fun SectionHeader(title: String, meta: String, onSeeAll: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 22.dp, end = 16.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 30.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.03).em, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(meta, fontSize = 13.sp, color = Muted)
        }
        SeeAll(onClick = onSeeAll)
    }
}

@Composable
fun FilteredScreen(
    title: String, clips: List<Clip>, store: Store, preset: Filters,
    onBack: () -> Unit, onOpenClip: (String) -> Unit, onDrawClip: (String) -> Unit
) {
    var filters by remember { mutableStateOf(preset) }
    Scaffold(
        containerColor = Paper,
        topBar = {
            TopAppBar(
                title = { Text(title, fontSize = 26.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.03).em) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Paper)
            )
        }
    ) { pad ->
        ClipGrid(
            clips = clips, store = store, filters = filters, onFilters = { filters = it },
            onOpen = onOpenClip, onLongPress = onDrawClip,
            empty = "Bu filtrede görsel yok.", modifier = Modifier.padding(pad)
        )
    }
}

@Composable
fun BoardScreen(
    board: Board, store: Store,
    onBack: () -> Unit, onOpenClip: (String) -> Unit, onDrawClip: (String) -> Unit,
    onRename: (String) -> Unit, onDeleteBoard: () -> Unit
) {
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var filters by remember { mutableStateOf(Filters()) }

    Scaffold(
        containerColor = Paper,
        topBar = {
            TopAppBar(
                title = { Text(board.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 26.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.03).em) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Paper),
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri") }
                },
                actions = {
                    TextButton(onClick = { shareClips(ctx, store, applyFilters(board.clips, filters), board.name) }) {
                        Text("Drive'a yedekle", color = Ink)
                    }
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
        ClipGrid(
            clips = board.clips, store = store, filters = filters, onFilters = { filters = it },
            onOpen = onOpenClip, onLongPress = onDrawClip,
            empty = if (board.clips.isEmpty()) "Bu pano boş." else "Bu filtrede görsel yok.",
            modifier = Modifier.padding(pad)
        )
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

@Composable
fun SimilarScreen(
    base: Clip, all: List<Clip>, store: Store,
    onBack: () -> Unit, onOpenClip: (String) -> Unit, onDrawClip: (String) -> Unit
) {
    var filters by remember { mutableStateOf(Filters(sort = "benzer")) }
    val ranked = remember(base, all) {
        all.filter { it.id != base.id }.sortedBy { Analyzer.score(base, it) }.take(40)
    }
    Scaffold(
        containerColor = Paper,
        topBar = {
            TopAppBar(
                title = { Text("Benzerler", fontSize = 26.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.03).em) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Paper),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri") } }
            )
        }
    ) { pad ->
        ClipGrid(
            clips = ranked, store = store, filters = filters, onFilters = { filters = it },
            onOpen = onOpenClip, onLongPress = onDrawClip,
            empty = "Benzer görsel bulunamadı.",
            modifier = Modifier.padding(pad),
            header = {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                    AsyncImage(
                        model = store.fileOf(base), contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.height(90.dp).aspectRatio(ratioOf(base))
                    )
                    Spacer(Modifier.width(12.dp))
                    Text("Buna en çok benzeyenler: renk, kompozisyon ve kadraja göre.", fontSize = 13.sp, color = Color.DarkGray)
                }
            }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
fun makeWebView(ctx: android.content.Context, onStarted: (String?) -> Unit, onFinished: (String?) -> Unit): WebView =
    WebView(ctx).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.loadWithOverviewMode = true
        settings.useWideViewPort = true
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
        webChromeClient = android.webkit.WebChromeClient()
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val scheme = request?.url?.scheme ?: return false
                return scheme != "http" && scheme != "https"
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) = onStarted(url)

            override fun onPageFinished(view: WebView?, url: String?) {
                CookieManager.getInstance().flush()
                onFinished(url)
            }
        }
    }

@Composable
fun CaptureScreen(
    startUrl: String, store: Store, boards: List<Board>,
    onCreateBoard: (String) -> String, onSave: (String, List<Clip>) -> Unit, onBack: () -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val scan = remember { ScanState(scope, ctx.cacheDir) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var urlField by remember { mutableStateOf(startUrl) }
    var pageUrl by remember { mutableStateOf(startUrl) }
    var loading by remember { mutableStateOf(true) }
    var scanTrigger by remember { mutableIntStateOf(0) }
    var boardId by remember { mutableStateOf(INBOX) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(scanTrigger) {
        if (scanTrigger > 0) {
            delay(1500)
            webView?.let { scan.scan(it) }
        }
    }

    BackHandler {
        val wv = webView
        if (wv != null && wv.canGoBack()) wv.goBack() else onBack()
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri") }
            OutlinedTextField(
                value = urlField, onValueChange = { urlField = it }, singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = {
                    webView?.loadUrl(if (urlField.startsWith("http")) urlField else "https://$urlField")
                }),
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Color.Black)

        AndroidView(
            factory = { c ->
                makeWebView(
                    c,
                    onStarted = { u -> loading = true; u?.let { urlField = it } },
                    onFinished = { u -> loading = false; u?.let { pageUrl = it; urlField = it }; scanTrigger++ }
                ).also { it.loadUrl(startUrl); webView = it }
            },
            modifier = Modifier.weight(1f).fillMaxWidth()
        )

        Column(Modifier.fillMaxWidth().background(Color(0xFFF7F7F7)).padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(scan.status, fontSize = 12.sp, color = Color.DarkGray, modifier = Modifier.weight(1f))
                TextButton(enabled = !scan.scanning, onClick = { webView?.let { scan.scan(it) } }) {
                    Text(if (scan.found.isEmpty()) "Tara" else "Tekrar tara")
                }
            }
            if (scan.found.isNotEmpty()) {
                FoundRow(scan)
                TextButton(onClick = {
                    if (scan.selected.size == scan.found.size) scan.selected.clear()
                    else { scan.selected.clear(); scan.selected.addAll(scan.found.map { it.candidate }) }
                }) { Text(if (scan.selected.size == scan.found.size) "Seçimi kaldır" else "Tümünü seç") }
                BoardPicker(boards, boardId, onSelect = { boardId = it }, onCreate = onCreateBoard)
                Spacer(Modifier.height(8.dp))
                Button(
                    enabled = scan.selected.isNotEmpty() && !saving,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Black),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val toSave = scan.found.filter { it.candidate in scan.selected }
                        val source = pageUrl
                        val target = boardId
                        saving = true
                        scope.launch {
                            val clips = withContext(Dispatchers.IO) {
                                toSave.map { store.importFile(it.file, it.ext, source, it.w, it.h) }.map { tag(store, it) }
                            }
                            Toast.makeText(ctx, "${clips.size} görsel kaydedildi", Toast.LENGTH_SHORT).show()
                            onSave(target, clips)
                        }
                    }
                ) { Text("Kaydet (${scan.selected.size})") }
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
    var boardId by remember { mutableStateOf(INBOX) }
    var saving by remember { mutableStateOf(false) }
    Scaffold(
        containerColor = Paper,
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
                    AsyncImage(model = u, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.height(260.dp).width(200.dp))
                }
            }
            Spacer(Modifier.height(20.dp))
            BoardPicker(boards, boardId, onSelect = { boardId = it }, onCreate = onCreateBoard)
            Spacer(Modifier.height(16.dp))
            Button(
                enabled = !saving,
                colors = ButtonDefaults.buttonColors(containerColor = Color.Black),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val target = boardId
                    saving = true
                    scope.launch {
                        val clips = withContext(Dispatchers.IO) { uris.mapNotNull { store.importUri(it) }.map { tag(store, it) } }
                        Toast.makeText(ctx, "${clips.size} görsel kaydedildi", Toast.LENGTH_SHORT).show()
                        onSave(target, clips)
                    }
                }
            ) { Text("Kaydet") }
        }
    }
}
