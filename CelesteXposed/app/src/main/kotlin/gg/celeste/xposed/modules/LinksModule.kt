package gg.celeste.xposed.modules

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XC_LoadPackage
import gg.celeste.xposed.Module
import gg.celeste.xposed.Utils.Log

/** a link of Celeste that android gives to the app: an invitation, a place inside the app, or a page that belongs to the browser */
object LinksModule : Module() {
    private val HOSTS = setOf("celeste.gg", "www.celeste.gg", "alpha.celeste.gg")
    private val PAGES = setOf("terms", "privacy", "guidelines", "rules", "download", "developers", "admin", "status", "blog", "safety", "company", "discovery", "register", "help", "tos", "arrive", "leave", "widget", "popout", "account-standing", "forgot")
    private val INSIDE = setOf("channels", "template", "events", "users", "gifts", "login", "ra", "oauth2", "activities", "settings", "shop", "quests", "verify", "reset", "connections")

    /** the address the app understands, or null when the page is not for the app */
    fun forApp(host: String, path: List<String>, rest: String): String? {
        if (host.lowercase() !in HOSTS) return null
        val first = path.firstOrNull()?.lowercase() ?: return null
        return when {
            first == "invite" && path.size > 1 -> "https://celeste.gg/${path[1]}$rest"
            first in INSIDE -> "https://discord.com/${path.joinToString("/")}$rest"
            first in PAGES || path.size > 1 -> null
            else -> "https://celeste.gg/${path[0]}$rest"
        }
    }

    private fun open(activity: Activity, intent: Intent?) {
        val uri = intent?.data ?: return
        if (intent.action != Intent.ACTION_VIEW || (uri.scheme != "https" && uri.scheme != "http") || uri.host?.lowercase() !in HOSTS) return
        val rest = (uri.encodedQuery?.let { "?$it" } ?: "") + (uri.encodedFragment?.let { "#$it" } ?: "")
        val to = forApp(uri.host!!, uri.pathSegments, rest)
        Log.i("Link: $uri -> ${to ?: "the browser"}")
        if (to != null) {
            intent.data = Uri.parse(to)
            return
        }
        intent.data = null
        intent.action = Intent.ACTION_MAIN
        val page = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        page.selector = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER)
        runCatching { activity.startActivity(page) }.onFailure { Log.e("No browser for $uri: ${it.message}") }
    }

    override fun onLoad(packageParam: XC_LoadPackage.LoadPackageParam) {
        val before = object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val activity = param.args[0] as Activity
                open(activity, param.args[1] as? Intent ?: activity.intent)
            }
        }
        val calls = Instrumentation::class.java
        XposedBridge.hookMethod(calls.getDeclaredMethod("callActivityOnCreate", Activity::class.java, Bundle::class.java), before)
        XposedBridge.hookMethod(calls.getDeclaredMethod("callActivityOnNewIntent", Activity::class.java, Intent::class.java), before)
    }
}
