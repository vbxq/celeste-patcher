package gg.celeste.xposed.modules

import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XC_LoadPackage
import gg.celeste.xposed.Module
import gg.celeste.xposed.Site
import gg.celeste.xposed.Utils.Log

object NetworkRedirectModule : Module() {

    private val SITE_HOSTS = setOf(
        "discord.com", "ptb.discord.com", "canary.discord.com", "www.discord.com",
        "discordapp.com", "status.discord.com", "discord.gg", Site.NAME, Site.FORMER,
    )

    private val HOST_MAP = mapOf(
        "gateway.discord.gg" to "alpha-gateway.celeste.gg",
        "cdn.discordapp.com" to "cdn.celeste.gg",
        "cdn.discord.com" to "cdn.celeste.gg",
        "media.discordapp.net" to "media.celeste.gg",
        "images.discordapp.net" to "media.celeste.gg",
    )

    private fun ownHost(host: String): String? = if (host in SITE_HOSTS) Site.host else HOST_MAP[host]

    private val HOST_IN_URL = Regex("((?:https?|wss?)://)([A-Za-z0-9.-]+)")

    // the links the app makes itself; what people wrote is copied as they wrote it
    private val OWN_LINK = Regex("https://(?:(?:ptb|canary)\\.)?discord\\.com/(?:channels|events|template|invite)/\\S+")

    private fun rewriteOwnLink(text: String): String = if (OWN_LINK.matches(text)) rewriteUrl(text) else text

    private val CDN_HOSTS = setOf(
        "cdn.discordapp.com", "cdn.discord.com",
        "media.discordapp.net", "images.discordapp.net",
    )

    // Discord's own files: our media host keeps them at the paths of Discord's cdn
    private val CATALOGUE = listOf(
        "/app-assets/", "/app-icons/", "/assets/", "/avatar-decoration-presets/",
        "/bad-domains/", "/detectables/", "/embed/", "/media/",
    )

    // the picture of an application made on Celeste is an upload: it stays at our cdn
    private val OWN_APPLICATION = Regex("^/app-icons/\\d+/c_")

    private fun catalogueUrl(url: String): String? {
        val uri = runCatching { android.net.Uri.parse(url) }.getOrNull() ?: return null
        val host = uri.host?.lowercase() ?: return null
        if (host !in CDN_HOSTS) return null
        val path = uri.encodedPath ?: return null
        if (CATALOGUE.none { path.startsWith(it) } || OWN_APPLICATION.containsMatchIn(path)) return null
        return uri.buildUpon().encodedAuthority("media.celeste.gg").build().toString()
    }

    // what somebody put at Discord is only there: a link to it leads where its writer said
    private val OF_SOMEBODY_AT_DISCORD =
        Regex("^https?://(?:cdn\\.discord(?:app)?\\.com|(?:media|images)\\.discordapp\\.net)/(?:attachments|ephemeral-attachments|external)/")

    private fun isHostOnlyCdn(url: String): Boolean {
        val uri = runCatching { android.net.Uri.parse(url) }.getOrNull() ?: return false
        val host = uri.host?.lowercase() ?: return false
        if (host !in CDN_HOSTS) return false
        val path = uri.path
        return path.isNullOrEmpty() || path == "/"
    }

    private fun isRemoteAuthHandoff(url: String): Boolean {
        val uri = runCatching { android.net.Uri.parse(url) }.getOrNull() ?: return false
        return uri.path?.startsWith("/ra/") == true
    }

    private fun rewriteUrl(url: String): String {
        if (isRemoteAuthHandoff(url)) return url
        if (OF_SOMEBODY_AT_DISCORD.containsMatchIn(url)) return url
        // whole host names only: support.discord.com and the like are not ours to answer
        val result = HOST_IN_URL.replace(catalogueUrl(url) ?: url) { m ->
            ownHost(m.groupValues[2].lowercase())?.let { m.groupValues[1] + it } ?: m.value
        }
        return overridden(result)
    }

    private fun overridden(url: String): String {
        var result = url
        for ((host, base) in targetOverride) {
            result = result.replace("https://$host", base).replace("http://$host", base)
        }
        return result
    }

    // debug only, never shipped: lets a test device point the app at a local stack, e.g. {"alpha.celeste.gg": "http://10.0.2.2:5002", "celeste.gg": "http://10.0.2.2:5002"}
    private var targetOverride: Map<String, String> = emptyMap()

    private fun loadTargetOverride(dataDir: String) {
        val file = java.io.File(dataDir, "${gg.celeste.xposed.Constants.FILES_DIR}/celeste_target_override.json")
        if (!file.exists()) return
        try {
            val json = org.json.JSONObject(file.readText())
            targetOverride = json.keys().asSequence().associateWith { json.getString(it).trimEnd('/') }
            Log.w("Target override active: $targetOverride")
        } catch (e: Throwable) {
            Log.e("Ignoring unreadable target override: ${e.message}")
        }
    }

    override fun onLoad(packageParam: XC_LoadPackage.LoadPackageParam) { with(packageParam) {
        // method names on Request.Builder (url(String) / url(HttpUrl)) and the whole  HttpUrl.Builder class get renamed on almost every build
        // so hooking them by their obfuscated names (s/t/l,okhttp3.HttpUrl$a, ...) is wacky and breaks
        // that's what broke between 331.x and 332.x:
        // Request.Builder.url(String)  : `s`  ->  `i`
        // Request.Builder.url(HttpUrl) : `t`  ->  removed (inlined to a field write)
        // HttpUrl.Builder              : okhttp3.HttpUrl$a -> hs.s, host() `l` -> `e`
        // class name `okhttp3.HttpUrl` and this constructor's shape are kept stable across versions (bc public OkHttp API surface)
        // so this survives R8 renames
        loadTargetOverride(appInfo.dataDir)
        Site.learn(appInfo.dataDir, ::overridden)
        hookHttpUrlConstructor(classLoader)

        hookNetworkingModule(classLoader)
        hookClipboard()
        hookShareIntent()
        hookLookups()
    } }

    private fun hookHttpUrlConstructor(classLoader: ClassLoader) {
        try {
            // okhttp3.HttpUrl has exactly one constructor (9 args)
            // locate it by arity + the int port at index 4 instead of an exact parameter type list
            // this way we don't depend on List-vs-ArrayList descriptor details that differ between decompilers/R8 builds
            val ctor = runCatching { classLoader.loadClass("okhttp3.HttpUrl") }.getOrNull()?.let(::httpUrlConstructor)
                ?: findObfuscatedHttpUrlConstructor(classLoader)
                ?: throw NoSuchMethodException("okhttp3.HttpUrl 9-arg constructor not found")
            Log.i("HttpUrl constructor: $ctor")

            XposedBridge.hookMethod(ctor, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    try {
                        if (Thread.currentThread().name.contains("OkHttp")) return
                        val url = param.args[8] as? String ?: return
                        if (!url.contains("discord") && !url.contains(Site.NAME) && targetOverride.isEmpty()) return
                        if (isHostOnlyCdn(url)) return

                        val newUrl = rewriteUrl(url)
                        if (newUrl == url) return
                        param.args[8] = newUrl

                        // keep the standalone scheme/host/port fields consistent with the new url
                        val parsed = android.net.Uri.parse(newUrl)
                        val newScheme = parsed.scheme
                        val newHost = parsed.host
                        if (newScheme != null && newHost != null) {
                            param.args[0] = newScheme
                            param.args[3] = newHost
                            param.args[4] = if (parsed.port != -1) parsed.port else if (newScheme == "http") 80 else 443
                        }

                        Log.i("Redirect: $url -> $newUrl")
                    } catch (e: Throwable) {
                        Log.e("HttpUrl redirect hook error; passing through: ${e.message}")
                    }
                }
            })
            Log.i("Hooked okhttp3.HttpUrl.<init> (host+url redirect)")
        } catch (e: Throwable) {
            Log.lost("the addresses the app asks (HttpUrl)", e)
        }
    }

    private fun httpUrlConstructor(cls: Class<*>): java.lang.reflect.Constructor<*>? =
        cls.declaredConstructors.firstOrNull { c ->
            val p = c.parameterTypes
            p.size == 9 &&
                p[0] == String::class.java &&
                p[3] == String::class.java &&
                p[4] == Integer.TYPE &&
                p[8] == String::class.java
        }

    // discord 352+ renames okhttp3.HttpUrl, so walk the okhttp types reachable from NetworkingModule's client
    private fun findObfuscatedHttpUrlConstructor(classLoader: ClassLoader): java.lang.reflect.Constructor<*>? {
        val root = classLoader.loadClass("com.facebook.react.modules.network.NetworkingModule")
        val seen = HashSet<Class<*>>()
        var frontier = listOf(root)
        repeat(5) {
            val next = ArrayList<Class<*>>()
            for (cls in frontier) {
                if (!seen.add(cls)) continue
                if (cls != root) httpUrlConstructor(cls)?.let { return it }
                val referenced = runCatching {
                    cls.declaredFields.map { it.type } +
                        cls.declaredMethods.flatMap { it.parameterTypes.toList() + it.returnType } +
                        cls.declaredConstructors.flatMap { it.parameterTypes.toList() }
                }.getOrDefault(emptyList())
                referenced.filterTo(next) { isCandidateType(it) && it !in seen }
            }
            if (seen.size > 2000) return null
            frontier = next.distinct()
        }
        return null
    }

    private fun isCandidateType(cls: Class<*>): Boolean {
        if (cls.isPrimitive || cls.isArray || cls.isInterface) return false
        val name = cls.name
        return !name.startsWith("java.") && !name.startsWith("javax.") && !name.startsWith("android.") &&
            !name.startsWith("kotlin.") && !name.startsWith("com.facebook.")
    }

    private fun hookNetworkingModule(classLoader: ClassLoader) {
        try {
            val networkingModule = classLoader.loadClass("com.facebook.react.modules.network.NetworkingModule")
            for (method in networkingModule.declaredMethods) {
                if (method.name == "sendRequest" || method.name == "sendRequestInternal") {
                    val paramTypes = method.parameterTypes
                    val urlParamIndex = paramTypes.indexOfFirst { it == String::class.java }
                    if (urlParamIndex >= 0) {
                        XposedBridge.hookMethod(method, object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                try {
                                    val url = param.args[urlParamIndex] as? String ?: return
                                    val rewritten = rewriteUrl(url)
                                    if (rewritten != url) {
                                        param.args[urlParamIndex] = rewritten
                                        Log.i("RN Redirect: $url -> $rewritten")
                                    }
                                } catch (e: Throwable) {
                                    Log.e("RN redirect hook error; passing through: ${e.message}")
                                }
                            }
                        })
                        Log.i("Hooked NetworkingModule.${method.name}()")
                    }
                }
            }
        } catch (e: Exception) {
            Log.lost("the requests of the script (NetworkingModule)", e)
        }
    }

    // the app warms up the name discord.com calls an advertising tracker at each start, and sends its crashes to Discord's own account
    private fun hookLookups() {
        XposedBridge.hookMethod(java.net.InetAddress::class.java.getDeclaredMethod("getAllByName", String::class.java), object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val host = (param.args[0] as? String)?.lowercase() ?: return
                if (TRACKERS.any { host == it || host.endsWith(".$it") }) param.throwable = java.net.UnknownHostException(host)
                else if (host == "discord.com") param.args[0] = Site.host
            }
        })
    }

    private val TRACKERS = listOf("appsflyersdk.com", "appsflyer.com", "sentry.io")

    private fun hookClipboard() {
        try {
            val clipDataClass = android.content.ClipData::class.java
            val newPlainTextMethod = clipDataClass.getDeclaredMethod(
                "newPlainText", CharSequence::class.java, CharSequence::class.java
            )
            XposedBridge.hookMethod(newPlainTextMethod, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val text = param.args[1]?.toString() ?: return
                    val rewritten = rewriteOwnLink(text)
                    if (rewritten != text) {
                        param.args[1] = rewritten
                        Log.i("Clipboard: $text -> $rewritten")
                    }
                }
            })
            Log.i("Hooked ClipData.newPlainText()")
        } catch (e: Exception) {
            Log.lost("what is copied", e)
        }
    }

    private fun hookShareIntent() {
        try {
            val intentClass = android.content.Intent::class.java
            val putExtraMethod = intentClass.getDeclaredMethod(
                "putExtra", String::class.java, String::class.java
            )
            XposedBridge.hookMethod(putExtraMethod, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val key = param.args[0] as? String ?: return
                    if (key != android.content.Intent.EXTRA_TEXT) return
                    val text = param.args[1] as? String ?: return
                    val rewritten = rewriteOwnLink(text)
                    if (rewritten != text) {
                        param.args[1] = rewritten
                        Log.i("Share intent: $text -> $rewritten")
                    }
                }
            })
            Log.i("Hooked Intent.putExtra() for share")
        } catch (e: Exception) {
            Log.lost("what is shared", e)
        }
    }
}
