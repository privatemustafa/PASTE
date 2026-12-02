package com.mustafagumus.klip

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class Clip(
    val id: String,
    val file: String,
    val source: String,
    val w: Int,
    val h: Int,
    val added: Long,
    val color: Int = 0,          // dominant colour (ARGB), 0 = not analysed
    val framing: String = "",    // full / amerikan / bel / yakin / detay / ""
    val person: Int = -1,        // 1 model, 0 no model, -1 unknown
    val analyzed: Boolean = false
)

const val INBOX = "inbox"

data class Board(val id: String, val name: String, val clips: List<Clip>)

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
                Board(
                    b.getString("id"),
                    b.getString("name"),
                    (0 until ca.length()).map { j ->
                        val c = ca.getJSONObject(j)
                        Clip(
                            c.getString("id"), c.getString("file"), c.optString("source"),
                            c.optInt("w"), c.optInt("h"), c.optLong("added"),
                            c.optInt("color"), c.optString("framing"), c.optInt("person", -1),
                            c.optBoolean("analyzed")
                        )
                    }
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun save(boards: List<Board>) {
        val arr = JSONArray()
        boards.forEach { b ->
            val ca = JSONArray()
            b.clips.forEach { c ->
                ca.put(
                    JSONObject().put("id", c.id).put("file", c.file).put("source", c.source)
                        .put("w", c.w).put("h", c.h).put("added", c.added)
                        .put("color", c.color).put("framing", c.framing).put("person", c.person)
                        .put("analyzed", c.analyzed)
                )
            }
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

    /** Move a downloaded temp file into the library. */
    fun importFile(tmp: File, ext: String, source: String, w: Int, h: Int): Clip {
        val id = newId()
        val name = "$id.$ext"
        val dest = File(clipsDir, name)
        tmp.copyTo(dest, overwrite = true)
        tmp.delete()
        return Clip(id, name, source, w, h, System.currentTimeMillis())
    }

    /** Copy an image shared from another app (screenshot, gallery, Instagram…). */
    fun importUri(uri: Uri): Clip? {
        return try {
            val tmp = File(ctx.cacheDir, "in_" + System.nanoTime())
            ctx.contentResolver.openInputStream(uri)?.use { inp ->
                tmp.outputStream().use { inp.copyTo(it) }
            } ?: return null
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tmp.path, o)
            if (o.outWidth <= 0) {
                tmp.delete(); return null
            }
            importFile(tmp, extFor(o.outMimeType), "", o.outWidth, o.outHeight)
        } catch (e: Exception) {
            null
        }
    }

    /** Copies clips to cache with readable names (Pano_01.jpg …) for sharing to Drive. */
    fun shareCopies(clips: List<Clip>, boardName: String): List<File> {
        val dir = File(ctx.cacheDir, "share")
        dir.deleteRecursively()
        dir.mkdirs()
        val safe = boardName.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").trim('_').ifEmpty { "Klip" }
        return clips.reversed().mapIndexed { i, c ->
            val src = fileOf(c)
            val ext = src.extension.ifEmpty { "jpg" }
            val out = File(dir, "%s_%02d.%s".format(safe, i + 1, ext))
            src.copyTo(out, overwrite = true)
            out
        }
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
    }
}
