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
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import android.webkit.WebChromeClient
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.zIndex
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.Typography
import androidx.compose.ui.composed
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.style.TextOverflow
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
import androidx.compose.ui.unit.em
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

val Paper = Color(0xFFF2F1EE)
val Ink = Color(0xFF1A1A1A)
val Muted = Color(0xFF8A8885)
val Chip = Color(0xFFE5E3DF)

val InterTight = FontFamily(
    Font(R.font.intertight_light, FontWeight.Light),
    Font(R.font.intertight_regular, FontWeight.Normal),
    Font(R.font.intertight_medium, FontWeight.Medium),
    Font(R.font.intertight_semibold, FontWeight.SemiBold)
)

private fun klipTypography(): Typography {
    val t = Typography()
    fun TextStyle.f(track: Float) = copy(fontFamily = InterTight, letterSpacing = track.em)
    return Typography(
        displayLarge = t.displayLarge.f(-0.03f), displayMedium = t.displayMedium.f(-0.03f), displaySmall = t.displaySmall.f(-0.025f),
        headlineLarge = t.headlineLarge.f(-0.025f), headlineMedium = t.headlineMedium.f(-0.02f), headlineSmall = t.headlineSmall.f(-0.02f),
        titleLarge = t.titleLarge.f(-0.015f), titleMedium = t.titleMedium.f(-0.01f), titleSmall = t.titleSmall.f(0f),
        bodyLarge = t.bodyLarge.f(0f), bodyMedium = t.bodyMedium.f(0f), bodySmall = t.bodySmall.f(0.005f),
        labelLarge = t.labelLarge.f(0f), labelMedium = t.labelMedium.f(0.01f), labelSmall = t.labelSmall.f(0.015f)
    )
}

@Composable
fun KlipTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Ink, onPrimary = Color.White,
            secondaryContainer = Chip, onSecondaryContainer = Ink,
            background = Paper, surface = Paper, onSurface = Ink, onBackground = Ink
        ),
        typography = klipTypography(),
        content = content
    )
}

/** Tap feedback: a quick spring shrink instead of a ripple. */
fun Modifier.pressable(onLongClick: (() -> Unit)? = null, onClick: () -> Unit): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val sc by animateFloatAsState(if (pressed) 0.97f else 1f, spring(dampingRatio = 1f, stiffness = 2200f), label = "press")
    this.graphicsLayer { scaleX = sc; scaleY = sc }
        .combinedClickable(interactionSource = src, indication = null, onClick = onClick, onLongClick = onLongClick)
}

@Composable
fun Pill(text: String, selected: Boolean, dark: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    val bg = when {
        selected && dark -> Color.White
        selected -> Ink
        dark -> Color(0x26FFFFFF)
        else -> Chip
    }
    val fg = when {
        selected && dark -> Ink
        selected -> Color.White
        dark -> Color.White
        else -> Ink
    }
    Box(
        Modifier.clip(shape).background(bg).pressable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp)
    ) { Text(text, color = fg, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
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
                    Modifier.size(24.dp).clip(CircleShape).background(Color(swatch))
                        .border(if (on) 2.dp else 1.dp, if (on) Ink else Color(0x1F000000), CircleShape)
                        .pressable { onChange(f.copy(color = if (on) null else key)) }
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
        columns = StaggeredGridCells.Adaptive(160.dp),
        modifier = modifier,
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 40.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalItemSpacing = 10.dp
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
                Modifier.fillMaxWidth().aspectRatio(ratioOf(c)).clip(RoundedCornerShape(10.dp)).background(Chip)
                    .pressable(onLongClick = { onLongPress(c.id) }) { onOpen(c.id) }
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
                webChromeClient = WebChromeClient()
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
    var playing by remember { mutableStateOf(true) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    Box(modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
        player?.let { if (it.isPlaying) { it.pause(); playing = false } else { it.start(); playing = true } }
    }) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                            val mp = MediaPlayer()
                            try {
                                mp.setDataSource(file.path)
                                mp.setSurface(Surface(st))
                                mp.isLooping = true
                                mp.setOnPreparedListener { it.start() }
                                mp.prepareAsync()
                                player = mp
                            } catch (e: Exception) {
                                mp.release()
                            }
                        }
                        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                            player?.release(); player = null; return true
                        }
                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        if (!playing) {
            Box(
                Modifier.align(Alignment.Center).size(56.dp).clip(CircleShape).background(Color(0xCCFFFFFF)),
                contentAlignment = Alignment.Center
            ) { Text("▶", color = Ink, fontSize = 20.sp) }
        }
    }
}

private val PEN_COLORS = listOf(0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFFE53935.toInt())

@Composable
fun ClipViewer(
    c: Clip, store: Store, boardName: String, startDrawing: Boolean,
    onClose: () -> Unit, onDelete: (Clip) -> Unit, onUpdate: (Clip) -> Unit, onSimilar: (Clip) -> Unit
) {
    val ctx = LocalContext.current
    var drawing by remember { mutableStateOf(startDrawing && c.kind == "image") }
    var penColor by remember { mutableStateOf(PEN_COLORS[2]) }
    var thick by remember { mutableStateOf(false) }
    var chrome by remember { mutableStateOf(true) }
    var editTags by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val wide = isWide()
    val host = if (c.source.startsWith("http")) (Uri.parse(c.source).host?.removePrefix("www.") ?: "") else ""

    Dialog(
        onDismissRequest = { if (drawing) drawing = false else onClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val media: @Composable (Modifier) -> Unit = { mod ->
            Box(
                mod.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { if (!drawing) chrome = !chrome },
                contentAlignment = Alignment.Center
            ) {
                when {
                    c.kind == "reel" && c.link.isNotEmpty() ->
                        Box(Modifier.fillMaxHeight().aspectRatio(9f / 16f).clip(RoundedCornerShape(14.dp)).background(Color.Black)) {
                            ReelPlayer(c.link, Modifier.fillMaxSize())
                        }
                    c.kind == "video" && c.media.isNotEmpty() ->
                        Box(Modifier.aspectRatio(ratioOf(c)).clip(RoundedCornerShape(14.dp)).background(Color.Black)) {
                            VideoPlayer(store.mediaOf(c), Modifier.fillMaxSize())
                        }
                    else -> Box(Modifier.aspectRatio(ratioOf(c))) {
                        DrawableImage(
                            c, store, drawing, penColor, if (thick) 0.018f else 0.008f,
                            onAdd = { mk -> onUpdate(c.copy(marks = c.marks + mk)) },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        // Taschen-style caption: small sans text under the plate.
        val caption: @Composable () -> Unit = {
            val tags = listOfNotNull(
                if (c.kind == "reel") "Instagram reel" else if (c.kind == "video") "Video" else null,
                Analyzer.framingLabel(c.framing).takeIf { it.isNotEmpty() },
                when (c.person) { 1 -> "modelli"; 0 -> "modelsiz"; else -> null }
            ).joinToString(", ").replaceFirstChar { it.uppercase() }
            val date = java.text.SimpleDateFormat("d MMMM yyyy", java.util.Locale("tr")).format(java.util.Date(c.added))
            Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    (if (tags.isEmpty()) "Etiket yok" else tags) + "  —  düzenle",
                    fontSize = 12.sp, color = Ink, fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable { editTags = true }
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    listOfNotNull(host.takeIf { it.isNotEmpty() }, if (c.kind == "image") "${c.w} × ${c.h}" else null, date, boardName)
                        .joinToString("  ·  "),
                    fontSize = 11.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                Modifier.size(38.dp).clip(CircleShape).background(Chip).pressable { onClose() },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Filled.Close, contentDescription = "Kapat", tint = Ink, modifier = Modifier.size(17.dp)) }
            }
        }

        val actions: @Composable () -> Unit = {
            if (drawing) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PEN_COLORS.forEach { col ->
                        Box(
                            Modifier.size(26.dp).clip(CircleShape).background(Color(col))
                                .border(if (penColor == col) 2.dp else 1.dp, if (penColor == col) Ink else Color(0x33000000), CircleShape)
                                .pressable { penColor = col }
                        )
                    }
                    Pill(if (thick) "Kalın" else "İnce", false) { thick = !thick }
                    Spacer(Modifier.weight(1f))
                    TextButton(enabled = c.marks.isNotEmpty(), onClick = { onUpdate(c.copy(marks = c.marks.dropLast(1))) }) { Text("Geri al", color = Ink) }
                    TextButton(enabled = c.marks.isNotEmpty(), onClick = { onUpdate(c.copy(marks = emptyList())) }) { Text("Temizle", color = Muted) }
                    Box(Modifier.clip(RoundedCornerShape(50)).background(Ink).pressable { drawing = false }.padding(horizontal = 16.dp, vertical = 9.dp)) {
                        Text("Bitti", color = Color.White, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                    }
                }
            } else {
                val open = if (c.kind == "reel") c.link else if (host.isNotEmpty()) c.source else ""
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { onSimilar(c) }) { Text("Benzer", color = Ink, fontWeight = FontWeight.SemiBold) }
                    if (c.kind == "image") TextButton(onClick = { drawing = true }) { Text("Çiz", color = Ink) }
                    TextButton(onClick = { shareClips(ctx, store, listOf(c), boardName) }) { Text("Paylaş", color = Ink) }
                    if (open.isNotEmpty()) {
                        TextButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(open))) }) {
                            Text(if (c.kind == "reel") "Instagram" else "Kaynak", color = Ink)
                        }
                    }
                    TextButton(onClick = { confirmDelete = true }) { Text("Sil", color = Color(0xFFB3261E)) }
                }
            }
        }

        val bg by animateColorAsState(if (chrome || drawing) Paper else Color.Black, tween(220), label = "bg")
        Box(Modifier.fillMaxSize().background(bg)) {
            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    media(Modifier.weight(1f).fillMaxHeight())
                    AnimatedVisibility(visible = chrome || drawing, enter = fadeIn(), exit = fadeOut()) {
                        Column(Modifier.width(380.dp).fillMaxHeight().padding(vertical = 24.dp), verticalArrangement = Arrangement.Center) {
                            if (!drawing) caption()
                            Spacer(Modifier.height(16.dp))
                            actions()
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    media(Modifier.weight(1f).fillMaxWidth())
                    AnimatedVisibility(visible = chrome || drawing, enter = fadeIn(), exit = fadeOut()) {
                        Column(Modifier.navigationBarsPadding()) {
                            Spacer(Modifier.height(12.dp))
                            if (!drawing) caption()
                            actions()
                        }
                    }
                }
            }
        }

        if (editTags) {
            AlertDialog(
                onDismissRequest = { editTags = false },
                title = { Text("Etiketler", fontWeight = FontWeight.Medium) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill("Modelli", c.person == 1) { onUpdate(c.copy(person = 1, analyzed = true)) }
                            Pill("Modelsiz", c.person == 0) { onUpdate(c.copy(person = 0, framing = "", analyzed = true)) }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(Analyzer.FRAMINGS) { (key, label) ->
                                Pill(label, c.framing == key) { onUpdate(c.copy(framing = key, person = 1, analyzed = true)) }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { editTags = false }) { Text("Tamam", color = Ink) } },
                containerColor = Paper
            )
        }
        if (confirmDelete) {
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text("Silinsin mi?") },
                text = { Text("Bu görsel telefondan silinecek.") },
                confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete(c) }) { Text("Sil", color = Color(0xFFB3261E)) } },
                dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Vazgeç", color = Ink) } },
                containerColor = Paper
            )
        }
    }
}

// ---------- home pieces ----------

fun captionLine(c: Clip): String = listOfNotNull(
    if (c.kind == "reel") "Reel" else Analyzer.framingLabel(c.framing).takeIf { it.isNotEmpty() },
    when (c.person) { 1 -> "modelli"; 0 -> "modelsiz"; else -> null },
    if (c.source.startsWith("http")) Uri.parse(c.source).host?.removePrefix("www.") else null
).joinToString(", ")

/** Recent saves at their real proportions, snapping one by one, with a small catalogue caption. */
@Composable
fun RecentStrip(clips: List<Clip>, store: Store, wide: Boolean, onOpen: (String) -> Unit) {
    val h = if (wide) 440.dp else 340.dp
    val state = rememberLazyListState()
    LazyRow(
        state = state,
        flingBehavior = rememberSnapFlingBehavior(state),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        items(clips.size, key = { clips[it].id }) { i ->
            val c = clips[i]
            Column(Modifier.width(h * ratioOf(c).coerceIn(0.5f, 1.6f))) {
                Box(
                    Modifier.height(h).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Chip)
                        .pressable { onOpen(c.id) }
                ) {
                    AsyncImage(model = store.fileOf(c), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    if (c.marks.isNotEmpty()) Canvas(Modifier.fillMaxSize()) { c.marks.forEach { drawMark(it) } }
                    if (c.kind != "image") {
                        Box(
                            Modifier.align(Alignment.Center).size(46.dp).clip(CircleShape).background(Color(0xCCFFFFFF)),
                            contentAlignment = Alignment.Center
                        ) { Text("▶", color = Ink, fontSize = 16.sp) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row {
                    Text("%02d".format(i + 1), fontSize = 11.sp, color = Ink, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.width(8.dp))
                    Text(captionLine(c), fontSize = 11.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** A board as a fanned stack of prints, the last one blurred with a +N count. */
@Composable
fun BoardStack(b: Board, store: Store, onOpen: () -> Unit) {
    val shown = b.clips.take(4)
    val more = b.clips.size - 3
    val rot = listOf(-7f, 4f, -3f, 6f)
    val df = remember { java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale("tr")) }
    Column(
        Modifier.fillMaxWidth().pressable(onClick = onOpen).padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.fillMaxWidth().height(190.dp), contentAlignment = Alignment.Center) {
            if (shown.isEmpty()) {
                Box(
                    Modifier.size(120.dp, 160.dp).clip(RoundedCornerShape(14.dp)).border(1.dp, Color(0x22000000), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) { Text("Boş", color = Muted, fontSize = 13.sp) }
            }
            val n = shown.size
            shown.forEachIndexed { i, c ->
                val dx = (i - (n - 1) / 2f) * 66f
                Box(
                    Modifier.offset(x = dx.dp).zIndex(i.toFloat()).rotate(rot[i])
                        .size(118.dp, 158.dp)
                        .shadow(10.dp, RoundedCornerShape(14.dp), ambientColor = Color(0x33000000), spotColor = Color(0x33000000))
                        .clip(RoundedCornerShape(14.dp)).background(Color.White).padding(3.dp).clip(RoundedCornerShape(11.dp))
                ) {
                    val overflow = i == 3 && more > 1
                    AsyncImage(
                        model = store.fileOf(c), contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().then(if (overflow) Modifier.blur(14.dp) else Modifier)
                    )
                    if (overflow) {
                        Box(Modifier.fillMaxSize().background(Color(0x55FFFFFF)), contentAlignment = Alignment.Center) {
                            Text("+$more", fontSize = 26.sp, color = Ink, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(b.name, fontSize = 18.sp, fontWeight = FontWeight.Medium, color = Ink)
        Text(
            "${b.clips.size} görsel" + (b.clips.maxOfOrNull { it.added }?.let { "  ·  " + df.format(java.util.Date(it)) } ?: ""),
            fontSize = 12.sp, color = Muted
        )
    }
}

/** Big, obvious "see all" button. */
@Composable
fun SeeAll(text: String = "Tümünü gör", onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(Ink).pressable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.width(6.dp))
        Text("→", color = Color.White, fontSize = 15.sp)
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
                    .clip(RoundedCornerShape(12.dp))
                    .border(if (on) 2.5.dp else 0.dp, Ink, RoundedCornerShape(12.dp))
                    .pressable { if (on) scan.selected.remove(f.candidate) else scan.selected.add(f.candidate) }
            ) {
                AsyncImage(model = f.file, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                if (on) {
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp).clip(CircleShape).background(Ink),
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
                }
                Text(
                    "${f.w}×${f.h}", color = Color.White, fontSize = 10.sp,
                    modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).clip(RoundedCornerShape(4.dp)).background(Color(0x99000000)).padding(horizontal = 5.dp)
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

@Composable
fun isWide(): Boolean = LocalConfiguration.current.screenWidthDp >= 600
