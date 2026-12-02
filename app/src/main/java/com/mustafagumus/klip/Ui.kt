package com.mustafagumus.klip

import android.content.Context
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.webkit.WebView
import android.widget.Toast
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
    val person: Int? = null
)

fun applyFilters(clips: List<Clip>, f: Filters): List<Clip> {
    var l = clips
    f.color?.let { col -> l = l.filter { Analyzer.family(it.color) == col } }
    f.framing?.let { fr -> l = l.filter { it.framing == fr } }
    f.person?.let { p -> l = l.filter { it.person == p } }
    return when (f.sort) {
        "eski" -> l.sortedBy { it.added }
        "renk" -> l.sortedWith(
            compareBy<Clip>({ Analyzer.familyIndex(it.color) }, { Analyzer.hue(it.color) }, { -Analyzer.value(it.color) })
        )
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
    onOpen: (String) -> Unit, empty: String, modifier: Modifier = Modifier
) {
    val shown = remember(clips, filters) { applyFilters(clips, filters) }
    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(2),
        modifier = modifier,
        contentPadding = PaddingValues(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalItemSpacing = 8.dp
    ) {
        item(span = StaggeredGridItemSpan.FullLine) { FilterBar(filters, onFilters) }
        if (shown.isEmpty()) {
            item(span = StaggeredGridItemSpan.FullLine) {
                Text(empty, color = Color.Gray, modifier = Modifier.padding(24.dp))
            }
        }
        items(shown.size, key = { shown[it].id }) { i ->
            val c = shown[i]
            val ratio = if (c.w > 0 && c.h > 0) c.w.toFloat() / c.h else 1f
            AsyncImage(
                model = store.fileOf(c), contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(ratio).clickable { onOpen(c.id) }
            )
        }
    }
}

@Composable
fun ClipViewer(
    c: Clip, store: Store, boardName: String,
    onClose: () -> Unit, onDelete: (Clip) -> Unit, onUpdate: (Clip) -> Unit
) {
    val ctx = LocalContext.current
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black)) {
            AsyncImage(
                model = store.fileOf(c), contentDescription = null, contentScale = ContentScale.Fit,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
            val host = if (c.source.startsWith("http")) (Uri.parse(c.source).host ?: "") else ""
            Text(
                "${c.w}×${c.h}" + (if (host.isNotEmpty()) "  ·  $host" else "") +
                    (if (!c.analyzed) "  ·  analiz bekliyor" else ""),
                color = Color.LightGray, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                item { Pill("Modelli", c.person == 1, dark = true) { onUpdate(c.copy(person = 1, analyzed = true)) } }
                item { Pill("Modelsiz", c.person == 0, dark = true) { onUpdate(c.copy(person = 0, framing = "", analyzed = true)) } }
                items(Analyzer.FRAMINGS) { (key, label) ->
                    Pill(label, c.framing == key, dark = true) {
                        onUpdate(c.copy(framing = key, person = 1, analyzed = true))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                TextButton(onClick = { shareClips(ctx, store, listOf(c), boardName) }) { Text("Paylaş", color = Color.White) }
                if (host.isNotEmpty()) {
                    TextButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(c.source))) }) {
                        Text("Kaynak", color = Color.White)
                    }
                }
                TextButton(onClick = { onDelete(c) }) { Text("Sil", color = Color(0xFFFF6B6B)) }
                TextButton(onClick = onClose) { Text("Kapat", color = Color.White) }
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
    i.type = "image/*"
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

fun tag(store: Store, c: Clip): Clip {
    val r = Analyzer.analyze(store.fileOf(c)) ?: return c.copy(analyzed = true)
    return c.copy(color = r.color, framing = r.framing, person = r.person, analyzed = true)
}
