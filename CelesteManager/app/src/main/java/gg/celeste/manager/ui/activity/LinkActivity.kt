package gg.celeste.manager.ui.activity

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import gg.celeste.manager.domain.manager.PreferenceManager
import org.koin.android.ext.android.inject

/**
 * Takes the links of celeste.gg and hands them to the app.
 * Android verifies a name for one signing key: this installer has the same key everywhere, the app it makes has one per telephone.
 */
class LinkActivity : Activity() {
    private val prefs: PreferenceManager by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent?.data?.let(::handOver)
        finish()
    }

    private fun handOver(uri: Uri) {
        val view = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (isForApp(uri.pathSegments)) {
            try {
                startActivity(Intent(view).setPackage(prefs.packageName))
                return
            } catch (e: ActivityNotFoundException) {
                Log.i("CelesteLinks", "The app is not installed, $uri goes to the browser")
            }
        }
        view.selector = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER)
        try {
            startActivity(view)
        } catch (e: ActivityNotFoundException) {
            Log.w("CelesteLinks", "No browser for $uri", e)
        }
    }

    companion object {
        // the same list as LinksModule.PAGES of CelesteXposed
        private val PAGES = setOf("terms", "privacy", "guidelines", "rules", "download", "developers", "admin", "status", "blog", "safety", "company", "discovery", "register", "help", "tos", "arrive", "leave", "widget", "popout", "account-standing", "forgot", "api", "assets", ".well-known")
        private val INSIDE = setOf("invite", "channels", "template", "events", "users", "gifts", "login", "ra", "oauth2", "activities", "settings", "shop", "quests", "verify", "reset", "connections")

        fun isForApp(path: List<String>): Boolean {
            val first = path.firstOrNull()?.lowercase() ?: return false
            return first in INSIDE || first !in PAGES && path.size == 1
        }
    }
}
