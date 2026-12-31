package gg.celeste.xposed.modules

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.widget.Toast
import de.robv.android.xposed.callbacks.XC_LoadPackage
import dev.rushii.libunbound.LibUnbound
import gg.celeste.signed.Kept
import gg.celeste.signed.bytes
import gg.celeste.signed.newestList
import gg.celeste.signed.opened
import gg.celeste.xposed.BuildConfig
import gg.celeste.xposed.Constants
import gg.celeste.xposed.Module
import gg.celeste.xposed.Utils
import gg.celeste.xposed.Utils.Companion.JSON
import gg.celeste.xposed.Utils.Companion.reloadApp
import gg.celeste.xposed.Utils.Log
import gg.celeste.xposed.modules.bridge.BridgeModule
import io.ktor.client.*
import io.ktor.client.engine.cio.*
import io.ktor.client.plugins.*
import kotlinx.coroutines.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.io.File
import java.lang.ref.WeakReference

@Serializable
data class LoaderConfig(val disableInjection: Boolean = false)

@Serializable
data class EndpointInfo(val paths: ArrayList<String>, val hash: String? = null, val version: String)

object UpdaterModule : Module() {
    private lateinit var config: LoaderConfig
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lastActivity: WeakReference<Activity>? = null

    /** celeste.js as a release of ours gave it, signed */
    lateinit var script: Kept
        private set

    private const val TIMEOUT_STRICT = 15000L

    // the script is 1.1 MB: a slow network gets it too, a dead one ends by the socket's own limit
    private const val TIMEOUT_WHOLE = 120_000L
    private const val CONFIG_FILE = "loader.json"

    private const val SCRIPT = "celeste.js"
    private const val PRODUCT = "android"

    override fun onLoad(packageParam: XC_LoadPackage.LoadPackageParam) = with(packageParam) {
        val filesDir = File(appInfo.dataDir, Constants.FILES_DIR).apply { mkdirs() }

        script = Kept(File(appInfo.dataDir, Constants.SCRIPT_DIR), SCRIPT, PRODUCT, BuildConfig.KEYS.toList())
        // what 1.7.1 and before kept there has no signature and never runs again
        File(appInfo.dataDir, "cache/pyoncord").deleteRecursively()

        val configFile = File(filesDir, CONFIG_FILE)
        config = runCatching {
            if (configFile.exists()) JSON.decodeFromString<LoaderConfig>(configFile.readText()) else LoaderConfig()
        }.getOrDefault(LoaderConfig())

        BridgeModule.registerMethod("revenge.updater.clear") {
            script.forget()
            null
        }
    }

    fun downloadScript(activity: Activity? = null, showUpdateDialog: Boolean = true): Job = scope.launch {
        try {
            HttpClient(CIO) {
                expectSuccess = false
                install(HttpTimeout) {
                    requestTimeoutMillis = TIMEOUT_WHOLE
                    connectTimeoutMillis = 5000L
                    socketTimeoutMillis = TIMEOUT_STRICT
                }
                install(UserAgent) { agent = Constants.USER_AGENT }
                install(HttpRedirect) { checkHttpMethod = false }
            }.use { client ->
                val list = client.newestList()
                val held = script.now { Log.e("The kept script is not used", it) }
                if (held != null && held.list.isOf(list)) {
                    held.file.setLastModified(System.currentTimeMillis())
                    return@use Log.i("Script ${held.entry.number} is the newest")
                }
                val release = client.opened(list, PRODUCT, BuildConfig.KEYS.toList())
                val offer = script.offer(release, held, BuildConfig.SCRIPT)
                if (offer == null) {
                    held?.file?.setLastModified(System.currentTimeMillis())
                    return@use Log.i("Release ${release.version} has no newer script than ${held?.entry?.number}")
                }
                script.keep(offer, client.bytes(release.address(offer.entry), offer.entry.size), held)
                Log.i("Script ${offer.entry.number} of ${release.version} is kept")

                if (activity != null) {
                    withContext(Dispatchers.Main) {
                        AlertDialog.Builder(activity)
                            .setTitle("Update Successful")
                            .setMessage("Reload required.")
                            .setPositiveButton("Reload") { _, _ -> reloadApp() }
                            .setCancelable(false)
                            .show()
                    }
                }
            }
        } catch (e: Throwable) {
            Log.e("Updater Error", e)
            if (activity != null) withContext(Dispatchers.Main) {
                Toast.makeText(activity, "Update failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onActivity(activity: Activity) {
        lastActivity = WeakReference(activity)
    }

    fun setDisableInjection(context: Context, disabled: Boolean) {
        val filesDir = File(context.dataDir, Constants.FILES_DIR).apply { mkdirs() }
        val configFile = File(filesDir, CONFIG_FILE)
        val newCfg = config.copy(disableInjection = disabled)
        configFile.writeText(JSON.encodeToString(newCfg))
        config = newCfg
        Toast.makeText(context, "Injection ${if (disabled) "disabled" else "enabled"}", Toast.LENGTH_SHORT).show()
    }

    fun isInjectionDisabled(context: Context? = null): Boolean {
        return if (::config.isInitialized) config.disableInjection else false
    }
}