package gg.celeste.xposed

import android.app.Activity
import android.app.Instrumentation
import android.content.Context
import android.content.ContextWrapper
import android.os.Bundle
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.IXposedHookZygoteInit
import de.robv.android.xposed.callbacks.XC_LoadPackage
import gg.celeste.xposed.Utils.Log
import gg.celeste.xposed.modules.*
import gg.celeste.xposed.modules.appearance.FontsModule
import gg.celeste.xposed.modules.appearance.SysColorsModule
import gg.celeste.xposed.modules.appearance.ThemesModule
import gg.celeste.xposed.modules.bridge.AdditionalBridgeMethodsModule
import gg.celeste.xposed.modules.bridge.BridgeModule
import gg.celeste.xposed.modules.no_track.BlockCrashReportingModule
import gg.celeste.xposed.modules.no_track.BlockDeepLinksTrackingModule
import kotlinx.coroutines.CompletableDeferred

object HookStateHolder {
    /**
     * Whether all hooks are completed, and we are ready to load the JS bundle.
     */
    val readyDeferred = CompletableDeferred<Unit>()

    /**
     * Whether we have successfully received a [Context] yet.
     * Sometimes the app process is recreated and Xposed hooks way too late for us to get [Context] from [ContextWrapper.attachBaseContext].
     * But since Xposed hooks before [Activity.onCreate], we can still get it from there and still initialize properly.
     */
    @Volatile
    var gotContext = false
}

class Main : Module(), IXposedHookLoadPackage, IXposedHookZygoteInit {
    private var hooked = false
    private val modules = mutableListOf(
        NetworkRedirectModule,
        LinksModule,
        HookScriptLoaderModule,
        BridgeModule,
        AdditionalBridgeMethodsModule,
        PluginsModule(),
        PacksModule,
        UpdaterModule,
        FixResourcesModule,
        BlockDeepLinksTrackingModule,
        BlockCrashReportingModule,
        LogBoxModule,
        CacheModule,
        FontsModule,
        ThemesModule,
        SysColorsModule
    )

    init {
        modules += PayloadGlobalModule(modules)
    }

    override fun initZygote(startupParam: IXposedHookZygoteInit.StartupParam) {
        for (module in modules) module.onInit(startupParam)
    }

    override fun handleLoadPackage(param: XC_LoadPackage.LoadPackageParam) = with(param) {
        if (hooked) return

        ContextWrapper::class.java.hookMethod("attachBaseContext", Context::class.java) {
            after {
                val ctx = args[0] as Context
                HookStateHolder.gotContext = true
                Log.i("Received Context")
                this@Main.onContext(ctx)
            }
        }
        hookActivities()

        this@Main.onLoad(param)

        hooked = true
    }

    // whichever screen comes first: a picture shared to a closed app opens ShareActivity, the launcher's never comes
    private fun hookActivities() {
        val onCreate = Instrumentation::class.java.getDeclaredMethod("callActivityOnCreate", Activity::class.java, Bundle::class.java)
        onCreate.hook {
            after {
                val act = args[0] as Activity
                Log.i("Received Activity ${act.javaClass.name}")

                if (!HookStateHolder.gotContext) {
                    Log.w("Activity created before we got Context, process may have been recreated!")
                    this@Main.onContext(act.applicationContext)
                }

                this@Main.onActivity(act)
                HookStateHolder.readyDeferred.complete(Unit)
            }
        }
    }

    // one module failing on a new discord build must not take the others down with it
    private inline fun forEachModule(stage: String, block: (Module) -> Unit) {
        for (module in modules) {
            try {
                block(module)
            } catch (e: Throwable) {
                Log.lost("${module.javaClass.simpleName}.$stage", e)
            }
        }
    }

    override fun onLoad(packageParam: XC_LoadPackage.LoadPackageParam) = forEachModule("onLoad") { it.onLoad(packageParam) }

    override fun onContext(context: Context) = forEachModule("onContext") { it.onContext(context) }

    override fun onActivity(activity: Activity) = forEachModule("onActivity") { it.onActivity(activity) }
}
