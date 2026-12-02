package com.mustafagumus.klip

import android.graphics.BitmapFactory
import android.webkit.CookieManager
import org.json.JSONArray
import org.json.JSONTokener
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object Fetcher {

    data class Found(
        val candidate: String,   // URL as found on the page
        val url: String,         // URL actually downloaded (may be a larger version)
        val file: File,
        val ext: String,
        val w: Int,
        val h: Int
    )

    /** Collects every image URL a page shows: img/srcset (largest), lazy-load attrs, og:image, CSS backgrounds. */
    const val JS = """
(function(){
  var out = {};
  function add(u){
    if(!u) return;
    try { u = new URL(u, location.href).href; } catch(e) { return; }
    if (u.indexOf('http') === 0) out[u] = 1;
  }
  function best(ss){
    if(!ss) return null;
    var b = null, bw = -1;
    ss.split(',').forEach(function(p){
      var a = p.trim().split(/\s+/);
      if(!a[0]) return;
      var w = parseFloat(a[1]) || 1;
      if (w >= bw) { bw = w; b = a[0]; }
    });
    return b;
  }
  document.querySelectorAll('img').forEach(function(i){
    add(best(i.getAttribute('srcset')) || i.currentSrc || i.src);
    add(i.getAttribute('data-src'));
    add(i.getAttribute('data-original'));
    add(best(i.getAttribute('data-srcset')));
  });
  document.querySelectorAll('source').forEach(function(s){ add(best(s.getAttribute('srcset'))); });
  document.querySelectorAll('meta[property="og:image"],meta[name="twitter:image"]').forEach(function(m){ add(m.content); });
  document.querySelectorAll('a[href]').forEach(function(a){
    if (/\.(jpe?g|png|webp)(\?|$)/i.test(a.getAttribute('href'))) add(a.getAttribute('href'));
  });
  var all = document.querySelectorAll('*');
  for (var k = 0; k < all.length && k < 4000; k++) {
    var bg = getComputedStyle(all[k]).backgroundImage;
    if (bg && bg !== 'none') {
      var m = bg.match(/url\(["']?(.*?)["']?\)/);
      if (m) add(m[1]);
    }
  }
  return JSON.stringify(Object.keys(out));
})()
"""

    fun parseJs(raw: String?): List<String> {
        if (raw == null) return emptyList()
        return try {
            val s = JSONTokener(raw).nextValue() as? String ?: return emptyList()
            val arr = JSONArray(s)
            (0 until arr.length()).map { arr.getString(it) }
                .filter { !it.contains(".svg", ignoreCase = true) }
                .take(80)
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Larger versions to try first for CDNs that encode size in the URL. */
    fun upgrades(u: String): List<String> {
        val list = mutableListOf<String>()
        val pin = Regex("(i\\.pinimg\\.com/)\\d+x\\d*/")
        if (pin.containsMatchIn(u)) list += pin.replace(u, "\$1originals/")
        val conde = Regex("/w_\\d+(,|/)")
        if (conde.containsMatchIn(u)) list += conde.replace(u) { "/w_2560" + it.groupValues[1] }
        list += u
        return list.distinct()
    }

    fun fetchBest(candidate: String, referer: String?, ua: String?, dir: File): Found? {
        for (u in upgrades(candidate)) {
            val f = download(u, referer, ua, dir)
            if (f != null) return f.copy(candidate = candidate)
        }
        return null
    }

    private fun download(url: String, referer: String?, ua: String?, dir: File): Found? {
        var tmp: File? = null
        return try {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 15000
            conn.readTimeout = 25000
            conn.instanceFollowRedirects = true
            CookieManager.getInstance().getCookie(url)?.let { conn.setRequestProperty("Cookie", it) }
            if (referer != null) conn.setRequestProperty("Referer", referer)
            if (ua != null) conn.setRequestProperty("User-Agent", ua)
            conn.setRequestProperty("Accept", "image/webp,image/jpeg,image/png,image/*;q=0.8")
            if (conn.responseCode !in 200..299) {
                conn.disconnect(); return null
            }
            val f = File(dir, "cand_" + System.nanoTime())
            tmp = f
            conn.inputStream.use { inp -> f.outputStream().use { inp.copyTo(it) } }
            conn.disconnect()
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.path, o)
            if (o.outWidth <= 0) {
                f.delete(); return null
            }
            Found(url, url, f, Store.extFor(o.outMimeType), o.outWidth, o.outHeight)
        } catch (e: Exception) {
            tmp?.delete()
            null
        }
    }
}
