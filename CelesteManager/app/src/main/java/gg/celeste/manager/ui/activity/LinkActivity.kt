package gg.celeste.manager.ui.activity

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import gg.celeste.links.Links
import gg.celeste.manager.BuildConfig
import gg.celeste.manager.domain.manager.PreferenceManager
import org.koin.android.ext.android.inject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.concurrent.thread

/**
 * Takes the links of celeste.gg and hands them to the app, or to the browser when they are pages.
 * Android verifies a name for one signing key: this installer has the same key everywhere, the app it makes has one per telephone.
 */
class LinkActivity : Activity() {
    private val prefs: PreferenceManager by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent?.data?.takeIf { ours(it.scheme, it.host) } ?: return finish()
        when (LINKS.place(uri.pathSegments)) {
            Links.Place.APP -> toApp(uri)
            Links.Place.BROWSER -> toBrowser(uri)
            Links.Place.MAYBE_A_SERVER -> thread(name = "celeste-link") {
                // only a clear no sends the link to the browser: without an answer it is an invitation, as the app says better than a page
                val gone = trueWithin(PATIENCE_MS) { isNoServer(uri.lastPathSegment.orEmpty()) }
                runOnUiThread { if (!isFinishing && !isDestroyed) if (gone) toBrowser(uri) else toApp(uri) }
            }
        }
    }

    private fun toApp(uri: Uri) {
        // the app takes every path of celeste.gg, and only some of its former name
        val ours = uri.buildUpon().scheme("https").authority(HOST).build()
        try {
            startActivity(Intent(Intent.ACTION_VIEW, ours).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).setPackage(prefs.packageName))
            finish()
        } catch (e: ActivityNotFoundException) {
            Log.i(TAG, "The app is not installed, the link goes to the browser")
            toBrowser(uri)
        }
    }

    private fun toBrowser(uri: Uri) {
        val view = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        view.selector = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER)
        try {
            startActivity(view)
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No browser for a link", e)
        }
        finish()
    }

    private fun isNoServer(word: String): Boolean {
        val asked = URL("https://$HOST/api/v9/invites/${Uri.encode(word)}").openConnection() as HttpURLConnection
        asked.connectTimeout = PATIENCE_MS.toInt()
        asked.readTimeout = PATIENCE_MS.toInt()
        return try { asked.responseCode == HttpURLConnection.HTTP_NOT_FOUND } finally { asked.disconnect() }
    }

    companion object {
        private const val TAG = "CelesteLinks"
        private const val HOST = "celeste.gg"
        private const val PATIENCE_MS = 1500L

        val LINKS = Links(BuildConfig.LINKS_IN_APP, BuildConfig.LINK_PAGES)

        /** another application may name this activity with any address */
        fun ours(scheme: String?, host: String?) = scheme.equals("https", true) && host?.lowercase() in setOf(HOST, "alpha.$HOST")

        /** what [ask] says, false when it fails or has not said it in [ms], the search of the name and every address tried included */
        fun trueWithin(ms: Long, ask: () -> Boolean): Boolean {
            val answer = FutureTask(ask)
            thread(name = "celeste-link-question", isDaemon = true) { answer.run() }
            return try {
                answer.get(ms, TimeUnit.MILLISECONDS)
            } catch (e: TimeoutException) {
                false
            } catch (e: ExecutionException) {
                false
            }
        }
    }
}
