package com.mustafagumus.klip

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.palette.graphics.Palette
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import java.io.File

/** On-device tagging: dominant colour (Palette) + person / framing (ML Kit pose). No internet, no cost. */
object Analyzer {

    data class Result(val color: Int, val framing: String, val person: Int, val sig: String)

    val FRAMINGS = listOf(
        "full" to "Full body",
        "amerikan" to "Amerikan",
        "bel" to "Bel üstü",
        "yakin" to "Yakın plan",
        "detay" to "Detay"
    )

    fun framingLabel(key: String): String = FRAMINGS.firstOrNull { it.first == key }?.second ?: ""

    /** Colour families in sort order, with a swatch colour for the UI. */
    val FAMILIES = listOf(
        "siyah" to 0xFF111111.toInt(),
        "gri" to 0xFF9A9A9A.toInt(),
        "beyaz" to 0xFFF4F1EA.toInt(),
        "kahve" to 0xFF7A5230.toInt(),
        "kirmizi" to 0xFFC62828.toInt(),
        "turuncu" to 0xFFEF7D1A.toInt(),
        "sari" to 0xFFF2C94C.toInt(),
        "yesil" to 0xFF3E8E41.toInt(),
        "mavi" to 0xFF2F5FD0.toInt(),
        "mor" to 0xFF7B3FB5.toInt(),
        "pembe" to 0xFFE27AB0.toInt()
    )

    private val FAMILY_LABELS = mapOf(
        "siyah" to "Siyah", "gri" to "Gri", "beyaz" to "Beyaz", "kahve" to "Kahve", "kirmizi" to "Kırmızı",
        "turuncu" to "Turuncu", "sari" to "Sarı", "yesil" to "Yeşil", "mavi" to "Mavi", "mor" to "Mor", "pembe" to "Pembe"
    )

    fun familyLabel(key: String): String = FAMILY_LABELS[key] ?: key

    private val detector by lazy {
        PoseDetection.getClient(
            PoseDetectorOptions.Builder().setDetectorMode(PoseDetectorOptions.SINGLE_IMAGE_MODE).build()
        )
    }

    private fun hsv(c: Int): FloatArray {
        val out = FloatArray(3)
        android.graphics.Color.colorToHSV(c, out)
        return out
    }

    fun family(c: Int): String {
        if (c == 0) return ""
        val (h, s, v) = hsv(c).let { Triple(it[0], it[1], it[2]) }
        if (v < 0.18f) return "siyah"
        if (s < 0.15f) return if (v > 0.82f) "beyaz" else "gri"
        return when {
            h < 15f || h >= 345f -> "kirmizi"
            h < 45f -> if (v < 0.55f) "kahve" else "turuncu"
            h < 70f -> if (v < 0.45f) "kahve" else "sari"
            h < 165f -> "yesil"
            h < 255f -> "mavi"
            h < 290f -> "mor"
            else -> "pembe"
        }
    }

    fun familyIndex(c: Int): Int {
        val f = family(c)
        val i = FAMILIES.indexOfFirst { it.first == f }
        return if (i < 0) 99 else i
    }

    fun hue(c: Int): Float = if (c == 0) 999f else hsv(c)[0]
    fun value(c: Int): Float = if (c == 0) 0f else hsv(c)[2]

    private fun decodeScaled(file: File, maxSide: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, o)
        if (o.outWidth <= 0) return null
        var sample = 1
        while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= maxSide) sample *= 2
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    /** 6×6 colour grid = composition + palette in 216 hex chars. */
    private fun signatureOf(bmp: Bitmap): String {
        val s = Bitmap.createScaledBitmap(bmp, 6, 6, true)
        val sb = StringBuilder()
        for (y in 0 until 6) for (x in 0 until 6) {
            val p = s.getPixel(x, y)
            sb.append("%02x%02x%02x".format((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF))
        }
        if (s != bmp) s.recycle()
        return sb.toString()
    }

    fun signature(file: File): String {
        val bmp = try { decodeScaled(file, 96) } catch (e: Throwable) { null } ?: return ""
        val sig = signatureOf(bmp)
        bmp.recycle()
        return sig
    }

    private fun distance(a: String, b: String): Float {
        if (a.isEmpty() || a.length != b.length) return 1f
        var sum = 0.0
        var i = 0
        while (i + 1 < a.length) {
            val d = a.substring(i, i + 2).toInt(16) - b.substring(i, i + 2).toInt(16)
            sum += (d * d).toDouble()
            i += 2
        }
        return (Math.sqrt(sum / (a.length / 2)) / 255.0).toFloat()
    }

    /** Lower = more alike: colour/composition grid, plus framing, model and orientation. */
    fun score(a: Clip, b: Clip): Float {
        var s = distance(a.sig, b.sig)
        if (a.framing != b.framing) s += 0.12f
        if (a.person != b.person) s += 0.15f
        val ra = if (a.h > 0) a.w.toFloat() / a.h else 1f
        val rb = if (b.h > 0) b.w.toFloat() / b.h else 1f
        if ((ra >= 1f) != (rb >= 1f)) s += 0.08f
        return s
    }

    /** Runs off the main thread. */
    fun analyze(file: File): Result? {
        val bmp = try { decodeScaled(file, 720) } catch (e: Throwable) { null } ?: return null
        val color = try {
            val p = Palette.from(bmp).maximumColorCount(16).generate()
            p.dominantSwatch?.rgb ?: 0
        } catch (e: Throwable) { 0 }

        var framing = ""
        var person = 0
        try {
            val pose = Tasks.await(detector.process(InputImage.fromBitmap(bmp, 0)))
            fun vis(vararg types: Int) = types.any { t ->
                (pose.getPoseLandmark(t)?.inFrameLikelihood ?: 0f) > 0.6f
            }
            if (pose.allPoseLandmarks.isNotEmpty()) {
                val head = vis(PoseLandmark.NOSE, PoseLandmark.LEFT_EYE, PoseLandmark.RIGHT_EYE)
                val shoulders = vis(PoseLandmark.LEFT_SHOULDER, PoseLandmark.RIGHT_SHOULDER)
                val hips = vis(PoseLandmark.LEFT_HIP, PoseLandmark.RIGHT_HIP)
                val knees = vis(PoseLandmark.LEFT_KNEE, PoseLandmark.RIGHT_KNEE)
                val feet = vis(
                    PoseLandmark.LEFT_ANKLE, PoseLandmark.RIGHT_ANKLE,
                    PoseLandmark.LEFT_HEEL, PoseLandmark.RIGHT_HEEL
                )
                val upper = head || shoulders
                if (upper || hips || knees || feet) {
                    person = 1
                    framing = when {
                        upper && feet -> "full"
                        upper && knees -> "amerikan"
                        upper && hips -> "bel"
                        upper -> "yakin"
                        else -> "detay"
                    }
                }
            }
        } catch (e: Throwable) {
            // detector unavailable: keep colour only
        }
        val sig = signatureOf(bmp)
        bmp.recycle()
        return Result(color, framing, person, sig)
    }
}
