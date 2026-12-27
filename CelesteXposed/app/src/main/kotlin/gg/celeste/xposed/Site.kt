package gg.celeste.xposed

import gg.celeste.xposed.Utils.Log
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/** the name Celeste answers at: celeste.gg, or alpha.celeste.gg for as long as celeste.gg only leads there */
object Site {
    const val NAME = "celeste.gg"
    const val FORMER = "alpha.celeste.gg"

    @Volatile
    var host = FORMER
        private set

    /** what an answer of celeste.gg/api says; null when it says nothing (no network, a server in trouble) */
    fun told(status: Int): String? = when (status) {
        in 200..299 -> NAME
        in 300..399 -> FORMER
        else -> null
    }

    // a redirected POST arrives as an empty GET, so the api is only asked at a name that answers by itself
    fun learn(dataDir: String, address: (String) -> String) {
        val kept = File(dataDir, "${Constants.FILES_DIR}/site.txt")
        runCatching { if (kept.exists() && kept.readText() == NAME) host = NAME }.onFailure { Log.w("The site's name is not readable", it) }
        thread(name = "celeste-site", isDaemon = true) {
            try {
                val c = URL(address("https://$NAME/api/v9/gateway")).openConnection() as HttpURLConnection
                c.instanceFollowRedirects = false
                c.connectTimeout = 5000
                c.readTimeout = 5000
                val status = try { c.responseCode } finally { c.disconnect() }
                val now = told(status)
                if (now == null) {
                    Log.w("celeste.gg answered $status, still at $host")
                    return@thread
                }
                host = now
                kept.parentFile?.mkdirs()
                kept.writeText(now)
                Log.i("The site is at $now")
            } catch (e: Throwable) {
                Log.w("celeste.gg was not reached, still at $host", e)
            }
        }
    }
}
