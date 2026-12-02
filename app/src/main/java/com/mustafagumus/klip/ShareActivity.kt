package com.mustafagumus.klip

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
                    ).also { it.loadUrl(inc.url); webView = it }
                },
                modifier = Modifier.fillMaxSize().alpha(0f)
            )
        }
        // Scrim: tap outside to close.
        Box(
            Modifier.fillMaxSize().background(Color(0x77000000))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { if (!saving) onDone() }
        )
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .background(Color.White)
                .pointerInput(Unit) { detectTapGestures { } }
                .navigationBarsPadding()
                .padding(16.dp)
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).width(36.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFDDDDDD)))
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Klip'e kaydet", fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
                if (inc is Incoming.Link) {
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
                    if (scan.found.isNotEmpty()) FoundRow(scan, height = 150)
                }
                is Incoming.Images -> {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                        items(inc.uris) { u ->
                            AsyncImage(
                                model = u, contentDescription = null, contentScale = ContentScale.Crop,
                                modifier = Modifier.height(150.dp).width(110.dp).clip(RoundedCornerShape(6.dp))
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            BoardPicker(boards, boardId, onSelect = { boardId = it }, onCreate = { createBoard(it) })
            Spacer(Modifier.height(12.dp))

            val count = if (inc is Incoming.Images) inc.uris.size else scan.selected.size
            Button(
                enabled = count > 0 && !saving,
                colors = ButtonDefaults.buttonColors(containerColor = Color.Black),
                modifier = Modifier.fillMaxWidth().height(50.dp),
                onClick = {
                    saving = true
                    val target = boardId
                    when (inc) {
                        is Incoming.Link -> {
                            val toSave = scan.found.filter { it.candidate in scan.selected }
                            val source = pageUrl
                            scope.launch {
                                val n = withContext(Dispatchers.IO) { saveFinds(store, toSave, target, source) }
                                Toast.makeText(ctx, "$n görsel Klip'e kaydedildi", Toast.LENGTH_SHORT).show()
                                onDone()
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
                                onDone()
                            }
                        }
                    }
                }
            ) {
                if (saving) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                else Text(if (count > 0) "Kaydet ($count)" else "Kaydet")
            }
            OutlinedButton(onClick = onDone, enabled = !saving, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text("Vazgeç", color = Color.Black)
            }
        }
    }
}
