package com.metrowin.keyboard.translate

import android.os.Handler
import android.os.Looper
import android.util.Log
import com.metrowin.keyboard.Prefs
import com.metrowin.keyboard.gif.Net
import java.io.IOException
import java.util.concurrent.Executors

/** Sends text to the translation service the user chose, only when they ask, and gives back the result on the main thread. */
class Translator(private val prefs: Prefs) {
    // Not one thread for all: a request stuck on a bad network (a DNS lookup has no timeout) must not hold up every later translation.
    private val io = Executors.newCachedThreadPool { r -> Thread(r, "translate").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var generation = 0

    /** What the user must still set up for the chosen service, or null. */
    fun problem(): String? {
        val p = Provider.from(prefs.translateProvider)
        if (p.needsKey && prefs.translateKey.isBlank()) return "key"
        if (p.needsUrl && !prefs.translateUrl.startsWith("https://")) return "url"
        return null
    }

    /**
     * Translates [text] (its first [Providers.MAX_CHARS] letters) piece by piece. [progress] says how many pieces are done of how many, on
     * the main thread. A translation that makes no progress for [STALL_MS] ends as an error, however long the text is: the time is
     * not a limit on the text, a piece that never answers is.
     */
    fun translate(text: String, source: String, target: String, progress: ((Int, Int) -> Unit)? = null, done: (Result<Translated>) -> Unit) {
        val mine = ++generation
        val p = Provider.from(prefs.translateProvider)
        val key = prefs.translateKey; val url = prefs.translateUrl
        val dog = Runnable { if (mine == generation) { generation++; finish(done, Result.failure(TranslationException("Timed out"))) } }
        main.postDelayed(dog, STALL_MS)
        io.execute {
            val r = runCatching {
                var detected: String? = null
                val sb = StringBuilder()
                val pieces = Providers.chunk(text.take(Providers.MAX_CHARS), Providers.chunkSize(p))
                pieces.forEachIndexed { i, piece ->
                    val t = one(p, piece, source, target, key, url) { mine == generation }
                    if (detected == null) detected = t.detectedLanguage
                    sb.append(t.text)
                    main.post { if (mine == generation) { main.removeCallbacks(dog); main.postDelayed(dog, STALL_MS); progress?.invoke(i + 1, pieces.size) } }
                }
                Translated(sb.toString(), detected)
            }
            // Answered: the generation moves on, so the watchdog above finds nothing to end.
            main.post { main.removeCallbacks(dog); if (mine == generation) { generation++; finish(done, r) } }
        }
    }

    /** One piece; cut in two (and each half sent) when the service would refuse it; sent again once when the network failed. */
    private fun one(p: Provider, piece: String, source: String, target: String, key: String, url: String, alive: () -> Boolean): Translated {
        if (!alive()) throw InterruptedException()
        val req = Providers.request(p, piece, source, target, key, url)
        if (Providers.tooBig(p, piece, req)) {
            val (a, b) = Providers.halve(piece)
            val x = one(p, a, source, target, key, url, alive); val y = one(p, b, source, target, key, url, alive)
            return Translated(x.text + y.text, x.detectedLanguage ?: y.detectedLanguage)
        }
        var attempt = 0
        while (true) {
            try {
                return Providers.parse(p, Net.request(req.method, req.url, req.body, req.contentType, req.headers))
            } catch (e: IOException) {
                if (++attempt > 1 || !alive()) throw e
                Thread.sleep(400)
            }
        }
    }

    /** A mistake in what the caller does with the answer must not take the keyboard down with it. */
    private fun finish(done: (Result<Translated>) -> Unit, r: Result<Translated>) {
        try { done(r) } catch (e: Throwable) { Log.w("Translator", "handler failed", e) }
    }

    /** How much of the plan is left, or null when the chosen service cannot tell. Runs off the main thread; [done] on the main one. */
    fun usage(done: (Result<Usage>?) -> Unit) {
        val p = Provider.from(prefs.translateProvider)
        val key = prefs.translateKey
        val req = Providers.usageRequest(p, key)
        if (req == null || key.isBlank()) { done(null); return }
        io.execute {
            val r = runCatching { Providers.parseUsage(Net.request(req.method, req.url, req.body, req.contentType, req.headers)) }
            main.post { done(r) }
        }
    }

    fun cancel() { generation++ }
    fun shutdown() { generation++; io.shutdownNow() }

    private companion object { const val STALL_MS = 45_000L }
}
