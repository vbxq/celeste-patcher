package gg.celeste.xposed.modules.no_track

import de.robv.android.xposed.callbacks.XC_LoadPackage
import gg.celeste.xposed.Module
import gg.celeste.xposed.Utils.Log

/**
 * Sentry must not start by itself; what Discord's own CrashReporting would still send is refused by name in NetworkRedirectModule.
 */
object BlockCrashReportingModule : Module() {
    override fun onLoad(packageParam: XC_LoadPackage.LoadPackageParam) = with(packageParam) {
        val sentryInitProviderClass = classLoader.safeLoadClass("io.sentry.android.core.SentryInitProvider")
        sentryInitProviderClass?.hookMethod("onCreate") {
            before {
                Log.i("Blocked SentryInitProvider initialization")
                result = true
            }
        }

        return@with
    }
}