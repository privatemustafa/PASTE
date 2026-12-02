package com.mustafagumus.klip

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Share target: a bottom sheet over whatever app you're in. Save and you're back where you were. */
class ShareActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val inc = parseShareIntent(intent)
        if (inc == null) {
            Toast.makeText(this, "Bunda link ya da görsel bulamadım", Toast.LENGTH_SHORT).show()
            finish(); return
        }
        val store = Store(this)
        setContent {
            KlipTheme {
                ShareSheet(
                    inc = inc, store = store,
                    onDone = { finish() },
                    onOpenApp = { url ->
                        startActivity(
                            Intent(this, MainActivity::class.java)
                                .setAction(ACTION_OPEN_LINK).putExtra("url", url)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        )
                        finish()
                    }
                )
            }
        }
    }
}

@Composable
fun ShareSheet(inc: Incoming, store: Store, onDone: () -> Unit, onOpenApp: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var boards by remember { mutableStateOf(store.load()) }
    var boardId by remember { mutableStateOf(INBOX) }
    var saving by remember { mutableStateOf(false) }
    val scan = remember { ScanState(scope, ctx.cacheDir) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var pageUrl by remember { mutableStateOf((inc as? Incoming.Link)?.url ?: "") }
    var finishedTick by remember { mutableIntStateOf(0) }
    val reel = (inc as? Incoming.Link)?.url?.let { reelCode(it) } != null
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }

    fun close() {
        shown = false
        scope.launch { delay(230); onDone() }
    }

    fun createBoard(name: String): String {
        val b = store.createBoard(name)
        boards = store.load()
        return b.id
    }

    LaunchedEffect(finishedTick) {
        if (finishedTick > 0) {
            delay(1200)
            webView?.let { scan.scan(it, prescroll = true) }
        }
    }

    Box(Modifier.fillMaxSize()) {
        // The page loads invisibly behind the sheet so lazy-loaded images still appear.
        if (inc is Incoming.Link) {
            AndroidView(
                factory = { c ->
                    makeWebView(
                        c,
                        onStarted = {},
                        onFinished = { u -> u?.let { pageUrl = it }; finishedTick++ }
                    ).also { it.loadUrl(reelEmbed(inc.url) ?: inc.url); webView = it }
                },
                modifier = Modifier.fillMaxSize().alpha(0f)
            )
        }
        // Scrim: tap outside to close.
        AnimatedVisibility(visible = shown, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier.fillMaxSize().background(Color(0x77000000))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { if (!saving) close() }
            )
        }
        AnimatedVisibility(
            visible = shown,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(),
            exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(220))
        ) {
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .background(Color.White)
                .pointerInput(Unit) { detectTapGestures { } }
                .navigationBarsPadding()
                .padding(16.dp)
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).width(36.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFDDDDDD)))
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (reel) "Reel'i kaydet" else "Klip'e kaydet", fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
                if (inc is Incoming.Link && !reel) {
                    TextButton(onClick = { onOpenApp(pageUrl) }) { Text("Uygulamada aç", color = Color.Black) }
                }
            }

            when (inc) {
                is Incoming.Link -> {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                        if (scan.scanning || !scan.done) {
                            CircularProgressIndicator(Modifier.size(14.dp), color = Color.Black, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            if (!scan.done && !scan.scanning) "Sayfa açılıyor…" else scan.status,
                            fontSize = 12.sp, color = Color.DarkGray, modifier = Modifier.weight(1f)
                        )
                        if (scan.done && !scan.scanning) {
                            TextButton(onClick = { webView?.let { scan.scan(it, prescroll = true) } }) { Text("Tekrar tara", color = Color.Black) }
                        }
                    }
                    if (reel) {
                        val cover = scan.found.firstOrNull()
                        if (cover != null) {
                            AsyncImage(
                                model = cover.file, contentDescription = null, contentScale = ContentScale.Crop,
                                modifier = Modifier.padding(vertical = 6.dp).height(180.dp).width(110.dp).clip(RoundedCornerShape(6.dp))
                            )
                        }
                        Text("Klip'te açınca uygulamanın içinde oynar.", fontSize = 12.sp, color = Color.Gray)
                    } else if (scan.found.isNotEmpty()) FoundRow(scan, height = 150)
                }
                is Incoming.Images -> {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                        items(inc.uris) { u ->
                            val isVideo = ctx.contentResolver.getType(u)?.startsWith("video/") == true
                            if (isVideo) {
                                Box(
                                    Modifier.height(150.dp).width(110.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF1E1E1E)),
                                    contentAlignment = Alignment.Center
                                ) { Text("▶ Video", color = Color.White) }
                            } else {
                                AsyncImage(
                                    model = u, contentDescription = null, contentScale = ContentScale.Crop,
                                    modifier = Modifier.height(150.dp).width(110.dp).clip(RoundedCornerShape(6.dp))
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            BoardPicker(boards, boardId, onSelect = { boardId = it }, onCreate = { createBoard(it) })
            Spacer(Modifier.height(12.dp))

            val count = when {
                inc is Incoming.Images -> inc.uris.size
                reel -> if (scan.done) 1 else 0
                else -> scan.selected.size
            }
            Button(
                enabled = count > 0 && !saving,
                colors = ButtonDefaults.buttonColors(containerColor = Color.Black),
                modifier = Modifier.fillMaxWidth().height(50.dp),
                onClick = {
                    saving = true
                    val target = boardId
                    when (inc) {
                        is Incoming.Link -> if (reel) {
                            val cover = scan.found.firstOrNull()
                            val link = inc.url
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    val base = if (cover != null) store.importFile(cover.file, cover.ext, link, cover.w, cover.h)
                                    else store.importBitmap(Store.placeholder(), link)
                                    store.addClips(target, listOf(tag(store, base.copy(kind = "reel", link = link))))
                                }
                                Toast.makeText(ctx, "Reel Klip'e kaydedildi", Toast.LENGTH_SHORT).show()
                                close()
                            }
                        } else {
                            val toSave = scan.found.filter { it.candidate in scan.selected }
                            val source = pageUrl
                            scope.launch {
                                val n = withContext(Dispatchers.IO) { saveFinds(store, toSave, target, source) }
                                Toast.makeText(ctx, "$n görsel Klip'e kaydedildi", Toast.LENGTH_SHORT).show()
                                close()
                            }
                        }
                        is Incoming.Images -> {
                            val uris: List<Uri> = inc.uris
                            scope.launch {
                                val n = withContext(Dispatchers.IO) {
                                    val clips = uris.mapNotNull { store.importUri(it) }.map { tag(store, it) }
                                    store.addClips(target, clips)
                                    clips.size
                                }
                                Toast.makeText(ctx, "$n görsel Klip'e kaydedildi", Toast.LENGTH_SHORT).show()
                                close()
                            }
                        }
                    }
                }
            ) {
                if (saving) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                else Text(if (reel) "Kaydet" else if (count > 0) "Kaydet ($count)" else "Kaydet")
            }
            OutlinedButton(onClick = { close() }, enabled = !saving, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text("Vazgeç", color = Color.Black)
            }
        }
    }
    }
}
