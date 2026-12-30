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
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/**
 * Takes the links of celeste.gg and hands them to the app, or to the browser when they are pages.
 * Android verifies a name for one signing key: this installer has the same key everywhere, the app it makes has one per telephone.
 */
class LinkActivity : Activity() {
    private val prefs: PreferenceManager by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent?.data ?: return finish()
        when (LINKS.place(uri.pathSegments)) {
            Links.Place.APP -> toApp(uri)
            Links.Place.BROWSER -> toBrowser(uri)
            Links.Place.MAYBE_A_SERVER -> thread(name = "celeste-link") {
                val gone = isNoServer(uri.lastPathSegment.orEmpty())
                runOnUiThread { if (!isFinishing) if (gone) toBrowser(uri) else toApp(uri) }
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

    /** only a clear no sends the link to the browser: without an answer it is an invitation, as the app says better than a page */
    private fun isNoServer(word: String): Boolean = try {
        val asked = URL("https://$HOST/api/v9/invites/${Uri.encode(word)}").openConnection() as HttpURLConnection
        asked.connectTimeout = PATIENCE_MS
        asked.readTimeout = PATIENCE_MS
        try { asked.responseCode == HttpURLConnection.HTTP_NOT_FOUND } finally { asked.disconnect() }
    } catch (e: IOException) {
        Log.i(TAG, "celeste.gg did not say whether this is an invitation: ${e.message}")
        false
    }

    companion object {
        private const val TAG = "CelesteLinks"
        private const val HOST = "celeste.gg"
        private const val PATIENCE_MS = 1500

        val LINKS = Links(BuildConfig.LINKS_IN_APP, BuildConfig.LINK_PAGES)
    }
}
