package gg.celeste.xposed.modules

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XC_LoadPackage
import gg.celeste.links.Links
import gg.celeste.xposed.BuildConfig
import gg.celeste.xposed.Module
import gg.celeste.xposed.Utils.Log

/** a link of Celeste that android gives to the app: an invitation, a place inside the app, or a page that belongs to the browser */
object LinksModule : Module() {
    private val HOSTS = setOf("celeste.gg", "www.celeste.gg", "alpha.celeste.gg")
    private val PLACES = BuildConfig.LINKS_IN_APP.map { it.substringBefore('/') }.toSet()
    private val LINKS = Links(BuildConfig.LINKS_IN_APP, BuildConfig.LINK_PAGES)

    /** the address the app understands, or null when the page is not for the app */
    fun forApp(path: List<String>, rest: String): String? {
        if (LINKS.place(path) == Links.Place.BROWSER) return null
        return when {
            path.size == 1 && path[0].lowercase() !in PLACES -> "https://celeste.gg/${path[0]}$rest"
            path[0].lowercase() == "invite" -> "https://celeste.gg/${path[1]}$rest"
            else -> "https://discord.com/${path.joinToString("/")}$rest"
        }
    }

    private fun open(activity: Activity, intent: Intent?) {
        val uri = intent?.data ?: return
        if (intent.action != Intent.ACTION_VIEW || (uri.scheme != "https" && uri.scheme != "http") || uri.host?.lowercase() !in HOSTS) return
        val rest = (uri.encodedQuery?.let { "?$it" } ?: "") + (uri.encodedFragment?.let { "#$it" } ?: "")
        val to = forApp(uri.pathSegments, rest)
        // the link of a mail carries a word that opens an account: only its page is written down
        Log.i("Link: /${uri.pathSegments.firstOrNull().orEmpty()} -> ${if (to != null) "the app" else "the browser"}")
        if (to != null) {
            intent.data = Uri.parse(to)
            return
        }
        intent.data = null
        intent.action = Intent.ACTION_MAIN
        val page = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        page.selector = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER)
        runCatching { activity.startActivity(page) }.onFailure { Log.e("No browser for a page: ${it.javaClass.simpleName}") }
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
