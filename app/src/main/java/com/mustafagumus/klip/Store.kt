package com.mustafagumus.klip

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.media.MediaMetadataRetriever
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** A hand-drawn stroke. Points and width are fractions of the image size, so they fit any display size. */
data class Mark(val color: Int, val width: Float, val pts: List<Float>)

data class Clip(
    val id: String,
    val file: String,            // image (for reels/videos: the cover frame)
    val source: String,
    val w: Int,
    val h: Int,
    val added: Long,
    val color: Int = 0,          // dominant colour (ARGB), 0 = not analysed
    val framing: String = "",    // full / amerikan / bel / yakin / detay / ""
    val person: Int = -1,        // 1 model, 0 no model, -1 unknown
    val analyzed: Boolean = false,
    val kind: String = "image",  // image / reel / video
    val link: String = "",       // reel URL
    val media: String = "",      // video file name
    val marks: List<Mark> = emptyList(),
    val sig: String = ""         // tiny colour/layout fingerprint for "Benzer"
)

data class Board(val id: String, val name: String, val clips: List<Clip>)

const val INBOX = "inbox"

class Store(private val ctx: Context) {
    val clipsDir: File = File(ctx.filesDir, "clips").apply { mkdirs() }
    private val indexFile = File(ctx.filesDir, "boards.json")

    fun load(): List<Board> {
        if (!indexFile.exists()) return emptyList()
        return try {
            val arr = JSONArray(indexFile.readText())
            (0 until arr.length()).map { i ->
                val b = arr.getJSONObject(i)
                val ca = b.getJSONArray("clips")
                Board(b.getString("id"), b.getString("name"), (0 until ca.length()).map { j -> clipFrom(ca.getJSONObject(j)) })
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun clipFrom(c: JSONObject): Clip {
        val marks = mutableListOf<Mark>()
        c.optJSONArray("marks")?.let { ma ->
            for (k in 0 until ma.length()) {
                val m = ma.getJSONObject(k)
                val p = m.getJSONArray("p")
                marks += Mark(m.getInt("c"), m.getDouble("w").toFloat(), (0 until p.length()).map { p.getDouble(it).toFloat() })
            }
        }
        return Clip(
            c.getString("id"), c.getString("file"), c.optString("source"),
            c.optInt("w"), c.optInt("h"), c.optLong("added"),
            c.optInt("color"), c.optString("framing"), c.optInt("person", -1), c.optBoolean("analyzed"),
            c.optString("kind", "image"), c.optString("link"), c.optString("media"), marks, c.optString("sig")
        )
    }

    private fun clipJson(c: Clip): JSONObject {
        val ma = JSONArray()
        c.marks.forEach { m ->
            val p = JSONArray()
            m.pts.forEach { p.put(Math.round(it * 10000) / 10000.0) }
            ma.put(JSONObject().put("c", m.color).put("w", m.width.toDouble()).put("p", p))
        }
        return JSONObject().put("id", c.id).put("file", c.file).put("source", c.source)
            .put("w", c.w).put("h", c.h).put("added", c.added)
            .put("color", c.color).put("framing", c.framing).put("person", c.person).put("analyzed", c.analyzed)
            .put("kind", c.kind).put("link", c.link).put("media", c.media).put("marks", ma).put("sig", c.sig)
    }

    fun save(boards: List<Board>) {
        val arr = JSONArray()
        boards.forEach { b ->
            val ca = JSONArray()
            b.clips.forEach { ca.put(clipJson(it)) }
            arr.put(JSONObject().put("id", b.id).put("name", b.name).put("clips", ca))
        }
        val tmp = File(indexFile.path + ".tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(indexFile)
    }

    /** Reload-modify-save, so the share popup and the app never overwrite each other. */
    fun addClips(boardId: String, clips: List<Clip>): List<Board> {
        val nb = merge(load(), boardId, clips)
        save(nb)
        return nb
    }

    fun createBoard(name: String): Board {
        val b = Board(newId(), name, emptyList())
        save(listOf(b) + load())
        return b
    }

    fun newId(): String = UUID.randomUUID().toString()

    fun fileOf(c: Clip) = File(clipsDir, c.file)
    fun mediaOf(c: Clip) = File(clipsDir, c.media)

    fun deleteFiles(c: Clip) {
        fileOf(c).delete()
        if (c.media.isNotEmpty()) mediaOf(c).delete()
    }

    /** Move a downloaded temp file into the library. */
    fun importFile(tmp: File, ext: String, source: String, w: Int, h: Int): Clip {
        val id = newId()
        val name = "$id.$ext"
        tmp.copyTo(File(clipsDir, name), overwrite = true)
        tmp.delete()
        return Clip(id, name, source, w, h, System.currentTimeMillis())
    }

    /** Saves a bitmap as the clip image (reel placeholder, video frame). */
    fun importBitmap(bmp: Bitmap, source: String): Clip {
        val id = newId()
        val name = "$id.jpg"
        File(clipsDir, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return Clip(id, name, source, bmp.width, bmp.height, System.currentTimeMillis())
    }

    /** Copy an image or video shared from another app. */
    fun importUri(uri: Uri): Clip? {
        return try {
            val mime = ctx.contentResolver.getType(uri) ?: ""
            val tmp = File(ctx.cacheDir, "in_" + System.nanoTime())
            ctx.contentResolver.openInputStream(uri)?.use { inp -> tmp.outputStream().use { inp.copyTo(it) } } ?: return null
            if (mime.startsWith("video/")) {
                val vname = newId() + ".mp4"
                val vfile = File(clipsDir, vname)
                tmp.copyTo(vfile, overwrite = true)
                tmp.delete()
                val r = MediaMetadataRetriever()
                val frame = try {
                    r.setDataSource(vfile.path)
                    r.getFrameAtTime(1_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } finally {
                    r.release()
                }
                val cover = frame ?: placeholder()
                importBitmap(cover, "").copy(kind = "video", media = vname)
            } else {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(tmp.path, o)
                if (o.outWidth <= 0) {
                    tmp.delete(); return null
                }
                importFile(tmp, extFor(o.outMimeType), "", o.outWidth, o.outHeight)
            }
        } catch (e: Exception) {
            null
        }
    }

    /** Copies clips to cache with readable names (Pano_01.jpg …); drawings are burned into the image. */
    fun shareCopies(clips: List<Clip>, boardName: String): List<File> {
        val dir = File(ctx.cacheDir, "share")
        dir.deleteRecursively()
        dir.mkdirs()
        val safe = boardName.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").trim('_').ifEmpty { "Klip" }
        return clips.mapIndexed { i, c ->
            val n = "%s_%02d".format(safe, i + 1)
            when {
                c.kind == "video" && c.media.isNotEmpty() ->
                    File(dir, "$n.mp4").also { mediaOf(c).copyTo(it, overwrite = true) }
                c.marks.isNotEmpty() -> {
                    val out = File(dir, "$n.jpg")
                    val b = renderWithMarks(c)
                    if (b != null) out.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                    else fileOf(c).copyTo(out, overwrite = true)
                    out
                }
                else -> {
                    val src = fileOf(c)
                    File(dir, "$n.${src.extension.ifEmpty { "jpg" }}").also { src.copyTo(it, overwrite = true) }
                }
            }
        }
    }

    private fun renderWithMarks(c: Clip): Bitmap? {
        val bmp = BitmapFactory.decodeFile(fileOf(c).path, BitmapFactory.Options().apply { inMutable = true }) ?: return null
        val canvas = Canvas(bmp)
        val w = bmp.width.toFloat()
        val h = bmp.height.toFloat()
        c.marks.forEach { m ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = m.color
                style = Paint.Style.STROKE
                strokeWidth = m.width * w
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            if (m.pts.size == 2) {
                canvas.drawPoint(m.pts[0] * w, m.pts[1] * h, paint)
            } else {
                val p = Path()
                var k = 0
                while (k + 1 < m.pts.size) {
                    val x = m.pts[k] * w
                    val y = m.pts[k + 1] * h
                    if (k == 0) p.moveTo(x, y) else p.lineTo(x, y)
                    k += 2
                }
                canvas.drawPath(p, paint)
            }
        }
        return bmp
    }

    companion object {
        fun merge(boards: List<Board>, boardId: String, clips: List<Clip>): List<Board> =
            if (boards.any { it.id == boardId }) {
                boards.map { if (it.id == boardId) it.copy(clips = clips + it.clips) else it }
            } else {
                boards + Board(boardId, if (boardId == INBOX) "Gelen" else "Pano", clips)
            }

        fun extFor(mime: String?): String = when {
            mime == null -> "jpg"
            mime.contains("png") -> "png"
            mime.contains("webp") -> "webp"
            mime.contains("gif") -> "gif"
            mime.contains("heif") || mime.contains("heic") -> "heic"
            else -> "jpg"
        }

        fun placeholder(): Bitmap {
            val b = Bitmap.createBitmap(720, 1280, Bitmap.Config.ARGB_8888)
            val cv = Canvas(b)
            cv.drawColor(0xFF1E1E1E.toInt())
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFFFFF.toInt(); textSize = 64f; textAlign = Paint.Align.CENTER
            }
            cv.drawText("▶  Reel", 360f, 660f, p)
            return b
        }
    }
}
