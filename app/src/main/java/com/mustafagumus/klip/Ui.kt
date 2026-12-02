@file:OptIn(ExperimentalFoundationApi::class)

package com.mustafagumus.klip

import android.content.Context
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.webkit.WebView
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.filled.Edit
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.viewinterop.AndroidView
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.zIndex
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

@Composable
fun KlipTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Color.Black, onPrimary = Color.White,
            secondaryContainer = Color(0xFFE8E8E8), onSecondaryContainer = Color.Black,
            background = Color.White, surface = Color.White
        ),
        content = content
    )
}

@Composable
fun Pill(text: String, selected: Boolean, dark: Boolean = false, onClick: () -> Unit) {
    val fg = if (dark) Color.White else Color.Black
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.clip(shape)
            .border(1.dp, fg.copy(alpha = if (selected) 1f else 0.3f), shape)
            .background(if (selected) fg else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, color = if (selected) (if (dark) Color.Black else Color.White) else fg, fontSize = 13.sp)
    }
}

@Composable
fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true) },
        confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = { onOk(text.trim()) }) { Text("Tamam") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } }
    )
}

/** "Sadece kaydet" (inbox) first, then boards. */
@Composable
fun BoardPicker(boards: List<Board>, selected: String, onSelect: (String) -> Unit, onCreate: (String) -> String) {
    var naming by remember { mutableStateOf(false) }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Pill("Sadece kaydet", selected == INBOX) { onSelect(INBOX) } }
        item { Pill("+ Yeni pano", false) { naming = true } }
        items(boards.filter { it.id != INBOX }, key = { it.id }) { b ->
            Pill(b.name, b.id == selected) { onSelect(b.id) }
        }
    }
    if (naming) {
        NameDialog("Yeni pano", "", onDismiss = { naming = false }) { name ->
            naming = false
            onSelect(onCreate(name))
        }
    }
}

// ---------- sorting & filtering ----------

data class Filters(
    val sort: String = "yeni",        // yeni / eski / renk
    val color: String? = null,
    val framing: String? = null,
    val person: Int? = null,
    val media: Boolean = false
)

fun applyFilters(clips: List<Clip>, f: Filters): List<Clip> {
    var l = clips
    f.color?.let { col -> l = l.filter { Analyzer.family(it.color) == col } }
    f.framing?.let { fr -> l = l.filter { it.framing == fr } }
    f.person?.let { p -> l = l.filter { it.person == p } }
    if (f.media) l = l.filter { it.kind != "image" }
    return when (f.sort) {
        "eski" -> l.sortedBy { it.added }
        "renk" -> l.sortedWith(
            compareBy<Clip>({ Analyzer.familyIndex(it.color) }, { Analyzer.hue(it.color) }, { -Analyzer.value(it.color) })
        )
        "benzer" -> l
        else -> l.sortedByDescending { it.added }
    }
}

@Composable
fun FilterBar(f: Filters, onChange: (Filters) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item { Pill("Yeni", f.sort == "yeni") { onChange(f.copy(sort = "yeni")) } }
            item { Pill("Eski", f.sort == "eski") { onChange(f.copy(sort = "eski")) } }
            item { Pill("Renk", f.sort == "renk") { onChange(f.copy(sort = "renk")) } }
            item { Spacer(Modifier.width(6.dp)) }
            item { Pill("Modelli", f.person == 1) { onChange(f.copy(person = if (f.person == 1) null else 1)) } }
            item { Pill("Modelsiz", f.person == 0) { onChange(f.copy(person = if (f.person == 0) null else 0)) } }
        }
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(Analyzer.FRAMINGS) { (key, label) ->
                Pill(label, f.framing == key) { onChange(f.copy(framing = if (f.framing == key) null else key)) }
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(Analyzer.FAMILIES) { (key, swatch) ->
                val on = f.color == key
                Box(
                    Modifier.size(26.dp).clip(CircleShape).background(Color(swatch))
                        .border(if (on) 3.dp else 1.dp, if (on) Color.Black else Color(0x33000000), CircleShape)
                        .clickable { onChange(f.copy(color = if (on) null else key)) }
                )
            }
        }
    }
}

@Composable
fun ClipGrid(
    clips: List<Clip>, store: Store, filters: Filters, onFilters: (Filters) -> Unit,
    onOpen: (String) -> Unit, empty: String, modifier: Modifier = Modifier,
    onLongPress: (String) -> Unit = {}, header: (@Composable () -> Unit)? = null
) {
    val shown = remember(clips, filters) { applyFilters(clips, filters) }
    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Adaptive(165.dp),
        modifier = modifier,
        contentPadding = PaddingValues(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalItemSpacing = 8.dp
    ) {
        if (header != null) item(span = StaggeredGridItemSpan.FullLine) { header() }
        item(span = StaggeredGridItemSpan.FullLine) { FilterBar(filters, onFilters) }
        if (shown.isEmpty()) {
            item(span = StaggeredGridItemSpan.FullLine) {
                Text(empty, color = Color.Gray, modifier = Modifier.padding(24.dp))
            }
        }
        items(shown.size, key = { shown[it].id }) { i ->
            val c = shown[i]
            Box(
                Modifier.fillMaxWidth().aspectRatio(ratioOf(c))
                    .combinedClickable(onClick = { onOpen(c.id) }, onLongClick = { onLongPress(c.id) })
            ) {
                AsyncImage(model = store.fileOf(c), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                if (c.marks.isNotEmpty()) Canvas(Modifier.fillMaxSize()) { c.marks.forEach { drawMark(it) } }
                if (c.kind != "image") {
                    Box(
                        Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(4.dp))
                            .background(Color(0xAA000000)).padding(horizontal = 6.dp, vertical = 2.dp)
                    ) { Text(if (c.kind == "reel") "▶ Reel" else "▶ Video", color = Color.White, fontSize = 10.sp) }
                }
            }
        }
    }
}

fun ratioOf(c: Clip): Float = if (c.w > 0 && c.h > 0) (c.w.toFloat() / c.h).coerceIn(0.3f, 3f) else 1f

fun DrawScope.drawMark(m: Mark) {
    val w = size.width
    val h = size.height
    val col = Color(m.color)
    if (m.pts.size == 2) {
        drawCircle(col, radius = m.width * w / 2f, center = Offset(m.pts[0] * w, m.pts[1] * h))
        return
    }
    val path = Path()
    var k = 0
    while (k + 1 < m.pts.size) {
        val x = m.pts[k] * w
        val y = m.pts[k + 1] * h
        if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
        k += 2
    }
    drawPath(path, col, style = Stroke(width = m.width * w, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Image with its drawings; in drawing mode a finger drag adds a stroke. */
@Composable
fun DrawableImage(c: Clip, store: Store, drawing: Boolean, penColor: Int, penWidth: Float, onAdd: (Mark) -> Unit, modifier: Modifier) {
    val live = remember { mutableStateListOf<Float>() }
    Box(modifier) {
        AsyncImage(model = store.fileOf(c), contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        val input = if (drawing) Modifier.pointerInput(penColor, penWidth) {
            detectDragGestures(
                onDragStart = { o ->
                    live.clear(); live.add(o.x / size.width); live.add(o.y / size.height)
                },
                onDrag = { change, _ ->
                    change.consume()
                    live.add((change.position.x / size.width).coerceIn(0f, 1f))
                    live.add((change.position.y / size.height).coerceIn(0f, 1f))
                },
                onDragEnd = {
                    if (live.size >= 2) onAdd(Mark(penColor, penWidth, live.toList()))
                    live.clear()
                },
                onDragCancel = { live.clear() }
            )
        }.pointerInput(penColor, penWidth) {
            detectTapGestures { o -> onAdd(Mark(penColor, penWidth, listOf(o.x / size.width, o.y / size.height))) }
        } else Modifier
        Canvas(Modifier.fillMaxSize().then(input)) {
            c.marks.forEach { drawMark(it) }
            if (live.size >= 2) drawMark(Mark(penColor, penWidth, live.toList()))
        }
    }
}

private val INSTAGRAM_REEL = Regex("instagram\\.com/(?:[^/?#]+/)?(reel|reels|tv)/([A-Za-z0-9_-]+)")

fun reelCode(url: String): String? = INSTAGRAM_REEL.find(url)?.groupValues?.get(2)

fun reelEmbed(url: String): String? = reelCode(url)?.let { "https://www.instagram.com/reel/$it/embed/" }

@Composable
fun ReelPlayer(link: String, modifier: Modifier) {
    AndroidView(
        factory = { ctx ->
            makeWebView(ctx, onStarted = {}, onFinished = {}).apply {
                settings.mediaPlaybackRequiresUserGesture = false
                setBackgroundColor(android.graphics.Color.BLACK)
                loadUrl(reelEmbed(link) ?: link)
            }
        },
        onRelease = { it.destroy() },
        modifier = modifier
    )
}

@Composable
fun VideoPlayer(file: File, modifier: Modifier) {
    AndroidView(
        factory = { ctx ->
            VideoView(ctx).apply {
                setVideoPath(file.path)
                val mc = MediaController(ctx)
                mc.setAnchorView(this)
                setMediaController(mc)
                setOnPreparedListener { mp -> mp.isLooping = true; start() }
            }
        },
        onRelease = { it.stopPlayback() },
        modifier = modifier
    )
}

private val PEN_COLORS = listOf(0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFFE53935.toInt())

@Composable
fun ClipViewer(
    c: Clip, store: Store, boardName: String, startDrawing: Boolean,
    onClose: () -> Unit, onDelete: (Clip) -> Unit, onUpdate: (Clip) -> Unit, onSimilar: (Clip) -> Unit
) {
    val ctx = LocalContext.current
    var drawing by remember { mutableStateOf(startDrawing && c.kind == "image") }
    var penColor by remember { mutableStateOf(PEN_COLORS[0]) }
    var thick by remember { mutableStateOf(false) }
    Dialog(
        onDismissRequest = { if (drawing) drawing = false else onClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val wide = isWide()
        val media: @Composable (Modifier) -> Unit = { mod ->
            Box(mod, contentAlignment = Alignment.Center) {
                when {
                    c.kind == "reel" && c.link.isNotEmpty() -> ReelPlayer(c.link, Modifier.fillMaxSize())
                    c.kind == "video" && c.media.isNotEmpty() -> VideoPlayer(store.mediaOf(c), Modifier.fillMaxSize())
                    else -> Box(Modifier.aspectRatio(ratioOf(c))) {
                        DrawableImage(
                            c, store, drawing, penColor, if (thick) 0.018f else 0.008f,
                            onAdd = { m -> onUpdate(c.copy(marks = c.marks + m)) },
                            modifier = Modifier.fillMaxSize()
                        )
                        if (!drawing) {
                            Box(
                                Modifier.align(Alignment.TopEnd).padding(8.dp).size(36.dp).clip(CircleShape)
                                    .background(Color(0x99000000)).clickable { drawing = true },
                                contentAlignment = Alignment.Center
                            ) { Icon(Icons.Filled.Edit, contentDescription = "Çiz", tint = Color.White, modifier = Modifier.size(18.dp)) }
                        }
                    }
                }
            }
        }
        val controls: @Composable () -> Unit = {
            if (drawing) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PEN_COLORS.forEach { col ->
                        Box(
                            Modifier.size(28.dp).clip(CircleShape).background(Color(col))
                                .border(if (penColor == col) 3.dp else 1.dp, if (penColor == col) Color(0xFF4FC3F7) else Color.Gray, CircleShape)
                                .clickable { penColor = col }
                        )
                    }
                    Pill(if (thick) "Kalın" else "İnce", true, dark = true) { thick = !thick }
                    Spacer(Modifier.weight(1f))
                    TextButton(enabled = c.marks.isNotEmpty(), onClick = { onUpdate(c.copy(marks = c.marks.dropLast(1))) }) { Text("Geri al", color = Color.White) }
                    TextButton(enabled = c.marks.isNotEmpty(), onClick = { onUpdate(c.copy(marks = emptyList())) }) { Text("Temizle", color = Color(0xFFFF6B6B)) }
                    TextButton(onClick = { drawing = false }) { Text("Bitti", color = Color.White, fontWeight = FontWeight.Bold) }
                }
            } else {
                val host = if (c.source.startsWith("http")) (Uri.parse(c.source).host ?: "") else ""
                Text(
                    (if (c.kind == "reel") "Instagram reel" else "${c.w}×${c.h}") +
                        (if (host.isNotEmpty() && c.kind != "reel") "  ·  $host" else "") +
                        (if (!c.analyzed) "  ·  etiketleniyor" else ""),
                    color = Color.LightGray, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(horizontal = 12.dp)) {
                    item { Pill("Modelli", c.person == 1, dark = true) { onUpdate(c.copy(person = 1, analyzed = true)) } }
                    item { Pill("Modelsiz", c.person == 0, dark = true) { onUpdate(c.copy(person = 0, framing = "", analyzed = true)) } }
                    items(Analyzer.FRAMINGS) { (key, label) ->
                        Pill(label, c.framing == key, dark = true) { onUpdate(c.copy(framing = key, person = 1, analyzed = true)) }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    TextButton(onClick = { onSimilar(c) }) { Text("Benzer", color = Color.White, fontWeight = FontWeight.Bold) }
                    TextButton(onClick = { shareClips(ctx, store, listOf(c), boardName) }) { Text("Paylaş", color = Color.White) }
                    val open = if (c.kind == "reel") c.link else if (host.isNotEmpty()) c.source else ""
                    if (open.isNotEmpty()) {
                        TextButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(open))) }) {
                            Text(if (c.kind == "reel") "Instagram" else "Kaynak", color = Color.White)
                        }
                    }
                    TextButton(onClick = { onDelete(c) }) { Text("Sil", color = Color(0xFFFF6B6B)) }
                    TextButton(onClick = onClose) { Text("Kapat", color = Color.White) }
                }
            }
        }
        if (wide) {
            Row(Modifier.fillMaxSize().background(Color.Black)) {
                media(Modifier.weight(1f).fillMaxHeight())
                Column(Modifier.width(380.dp).fillMaxHeight(), verticalArrangement = Arrangement.Center) { controls() }
            }
        } else {
            Column(Modifier.fillMaxSize().background(Color.Black)) {
                media(Modifier.weight(1f).fillMaxWidth())
                controls()
            }
        }
    }
}

fun shareClips(ctx: Context, store: Store, clips: List<Clip>, boardName: String) {
    if (clips.isEmpty()) {
        Toast.makeText(ctx, "Görsel yok", Toast.LENGTH_SHORT).show(); return
    }
    val files = store.shareCopies(clips, boardName)
    val uris = ArrayList(files.map { FileProvider.getUriForFile(ctx, "com.mustafagumus.klip.files", it) })
    val i = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
    }
    i.type = if (clips.any { it.kind == "video" }) "*/*" else "image/*"
    i.putExtra(Intent.EXTRA_SUBJECT, boardName)
    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    val cd = ClipData.newUri(ctx.contentResolver, boardName, uris[0])
    uris.drop(1).forEach { cd.addItem(ClipData.Item(it)) }
    i.clipData = cd
    ctx.startActivity(Intent.createChooser(i, "Drive'a ya da başka yere gönder"))
}

// ---------- page scanning (used by the in-app browser and the share popup) ----------

class ScanState(private val scope: CoroutineScope, private val cacheDir: File) {
    val found = mutableStateListOf<Fetcher.Found>()
    val selected = mutableStateListOf<String>()
    var status by mutableStateOf("Sayfa yükleniyor…")
    var scanning by mutableStateOf(false)
    var done by mutableStateOf(false)

    fun scan(wv: WebView, prescroll: Boolean = false) {
        if (scanning) return
        scanning = true
        status = "Görseller aranıyor…"
        val ua = wv.settings.userAgentString
        val ref = wv.url
        scope.launch {
            if (prescroll) {
                for (f in listOf("0.33", "0.66", "1")) {
                    wv.evaluateJavascript("window.scrollTo(0, document.body.scrollHeight*$f)", null)
                    delay(600)
                }
                wv.evaluateJavascript("window.scrollTo(0,0)", null)
                delay(300)
            }
            val raw = suspendCancellableCoroutine<String?> { cont ->
                wv.evaluateJavascript(Fetcher.JS) { if (cont.isActive) cont.resume(it) }
            }
            val known = found.map { it.candidate }.toSet()
            val urls = Fetcher.parseJs(raw).filter { it !in known }
            for (chunk in urls.chunked(6)) {
                val res = withContext(Dispatchers.IO) {
                    coroutineScope { chunk.map { u -> async { Fetcher.fetchBest(u, ref, ua, cacheDir) } }.awaitAll() }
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
                "Görsel bulunamadı. Sayfayı kaydırıp Tekrar tara'ya bas ya da ekran görüntüsünü Klip'e paylaş."
            else "${found.size} görsel · seç ve kaydet"
            scanning = false
            done = true
        }
    }
}

@Composable
fun FoundRow(scan: ScanState, height: Int = 120) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
        items(scan.found, key = { it.candidate }) { f ->
            val on = f.candidate in scan.selected
            Box(
                Modifier.height(height.dp)
                    .aspectRatio(if (f.h > 0) (f.w.toFloat() / f.h).coerceIn(0.4f, 2.5f) else 1f)
                    .border(if (on) 3.dp else 0.dp, Color.Black)
                    .clickable { if (on) scan.selected.remove(f.candidate) else scan.selected.add(f.candidate) }
            ) {
                AsyncImage(model = f.file, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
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
}

/** Saves finds, tags them on-device, writes them to the board. Call on IO with a list taken on Main. */
fun saveFinds(store: Store, toSave: List<Fetcher.Found>, boardId: String, source: String): Int {
    val clips = toSave.map { store.importFile(it.file, it.ext, source, it.w, it.h) }.map { tag(store, it) }
    store.addClips(boardId, clips)
    return clips.size
}

/** Full tagging for new clips; for already-tagged ones only adds the similarity fingerprint (keeps manual edits). */
fun tag(store: Store, c: Clip): Clip {
    if (c.analyzed) return c.copy(sig = Analyzer.signature(store.fileOf(c)).ifEmpty { "-" })
    val r = Analyzer.analyze(store.fileOf(c)) ?: return c.copy(analyzed = true, sig = "-")
    return c.copy(color = r.color, framing = r.framing, person = r.person, analyzed = true, sig = r.sig.ifEmpty { "-" })
}

fun needsTag(c: Clip) = !c.analyzed || c.sig.isEmpty()

// ---------- editorial home: cover flow + shelves ----------

data class Shelf(val key: String, val title: String, val clips: List<Clip>, val filters: Filters?, val boardId: String?)

fun buildShelves(boards: List<Board>): List<Shelf> {
    val all = boards.flatMap { it.clips }.sortedByDescending { it.added }
    val out = mutableListOf<Shelf>()
    boards.filter { it.id != INBOX && it.clips.isNotEmpty() }.forEach {
        out += Shelf("b:" + it.id, it.name, it.clips.sortedByDescending { c -> c.added }, null, it.id)
    }
    all.filter { it.kind != "image" }.let { if (it.isNotEmpty()) out += Shelf("media", "Reels & video", it, Filters(media = true), null) }
    Analyzer.FRAMINGS.forEach { (k, label) ->
        val l = all.filter { it.framing == k }
        if (l.isNotEmpty()) out += Shelf("f:$k", label, l, Filters(framing = k), null)
    }
    all.filter { it.person == 0 }.let { if (it.isNotEmpty()) out += Shelf("p0", "Modelsiz", it, Filters(person = 0), null) }
    Analyzer.FAMILIES.forEach { (k, _) ->
        val l = all.filter { Analyzer.family(it.color) == k }
        if (l.size >= 2) out += Shelf("c:$k", Analyzer.familyLabel(k), l, Filters(color = k), null)
    }
    return out
}

fun shelfColor(clips: List<Clip>): Color {
    val top = clips.map { Analyzer.family(it.color) }.filter { it.isNotEmpty() }
        .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
    val sw = Analyzer.FAMILIES.firstOrNull { it.first == top }?.second ?: 0xFFBDBDBD.toInt()
    return Color(sw)
}

@Composable
fun CoverFlow(clips: List<Clip>, store: Store, wide: Boolean, onOpen: (String) -> Unit) {
    if (clips.isEmpty()) return
    val scope = rememberCoroutineScope()
    val cardW = if (wide) 270.dp else 200.dp
    val cardH = cardW * 1.25f
    val state = rememberPagerState(pageCount = { clips.size })
    BoxWithConstraints(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(32.dp)).background(Color(0xFF0E0E0E))
    ) {
        val side = ((maxWidth - cardW) / 2).coerceAtLeast(0.dp)
        Column {
            HorizontalPager(
                state = state,
                pageSize = PageSize.Fixed(cardW),
                contentPadding = PaddingValues(horizontal = side),
                modifier = Modifier.fillMaxWidth().padding(top = 26.dp).height(cardH)
            ) { page ->
                val c = clips[page]
                val off = (state.currentPage - page) + state.currentPageOffsetFraction
                val a = kotlin.math.abs(off)
                Box(
                    Modifier.zIndex(-a)
                        .graphicsLayer {
                            rotationY = (off * 42f).coerceIn(-62f, 62f)
                            translationX = off * size.width * 0.42f
                            val sc = 1f - (a * 0.13f).coerceAtMost(0.32f)
                            scaleX = sc
                            scaleY = sc
                            alpha = (1f - a * 0.16f).coerceIn(0.3f, 1f)
                            cameraDistance = 16f * density
                        }
                        .fillMaxSize()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable {
                            if (page == state.currentPage) onOpen(c.id)
                            else scope.launch { state.animateScrollToPage(page) }
                        }
                ) {
                    AsyncImage(model = store.fileOf(c), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    if (c.marks.isNotEmpty()) Canvas(Modifier.fillMaxSize()) { c.marks.forEach { drawMark(it) } }
                }
            }
            val cur = clips.getOrNull(state.currentPage)
            val host = cur?.source?.let { if (it.startsWith("http")) Uri.parse(it).host?.removePrefix("www.") else null }
            val caption = listOfNotNull(
                if (cur?.kind == "reel") "Reel" else cur?.framing?.let { Analyzer.framingLabel(it) }?.takeIf { it.isNotEmpty() },
                host
            ).joinToString("  ·  ")
            Text(
                caption.ifEmpty { "Son kaydedilenler" },
                color = Color(0xCCFFFFFF), fontSize = 13.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 14.dp, bottom = 18.dp)
            )
        }
    }
}

@Composable
fun ShelfRow(shelf: Shelf, store: Store, wide: Boolean, onHeader: () -> Unit, onOpen: (String) -> Unit) {
    val coverH = if (wide) 210.dp else 150.dp
    val bar = remember(shelf.clips) { shelfColor(shelf.clips) }
    Column(Modifier.fillMaxWidth().padding(top = 18.dp)) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onHeader).padding(horizontal = 20.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(shelf.title, fontSize = 17.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Text("${shelf.clips.size} görsel", color = Color.Gray, fontSize = 13.sp)
            Text("   ›", color = Color.Gray, fontSize = 18.sp)
        }
        Box(Modifier.fillMaxWidth().height(coverH + 22.dp)) {
            LazyRow(contentPadding = PaddingValues(horizontal = 22.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(shelf.clips.take(24), key = { it.id }) { c ->
                    Box(
                        Modifier.height(coverH).aspectRatio(ratioOf(c).coerceIn(0.62f, 1.4f))
                            .clip(RoundedCornerShape(3.dp)).clickable { onOpen(c.id) }
                    ) {
                        AsyncImage(model = store.fileOf(c), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        if (c.marks.isNotEmpty()) Canvas(Modifier.fillMaxSize()) { c.marks.forEach { drawMark(it) } }
                        if (c.kind != "image") {
                            Text(
                                "▶", color = Color.White, fontSize = 11.sp,
                                modifier = Modifier.align(Alignment.TopStart).padding(5.dp).background(Color(0x99000000)).padding(horizontal = 5.dp)
                            )
                        }
                    }
                }
            }
            // the shelf: a translucent bar in the shelf's dominant colour, like a ledge the images sit in
            Box(
                Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp).fillMaxWidth().height(coverH * 0.42f)
                    .clip(RoundedCornerShape(10.dp)).background(bar.copy(alpha = 0.55f))
            ) {
                Box(Modifier.align(Alignment.CenterStart).padding(start = 9.dp).size(7.dp).clip(CircleShape).background(Color(0xB3FFFFFF)))
                Box(Modifier.align(Alignment.CenterEnd).padding(end = 9.dp).size(7.dp).clip(CircleShape).background(Color(0xB3FFFFFF)))
            }
        }
    }
}

@Composable
fun isWide(): Boolean = LocalConfiguration.current.screenWidthDp >= 600
