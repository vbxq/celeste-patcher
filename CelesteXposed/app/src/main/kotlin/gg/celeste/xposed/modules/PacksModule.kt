package gg.celeste.xposed.modules

import android.content.Context
import gg.celeste.xposed.Module
import gg.celeste.xposed.Utils.Log
import java.io.File

/**
 * Animations and the words of emojis in each language: Google's shop brings them after an installation, and only to its own. CelesteManager
 * puts them in the apk under assets/packs; the app only opens them where the shop's library keeps a pack it brought:
 * files/assetpacks/<pack>/<version of the app>/<version of the pack>/assets
 */
object PacksModule : Module() {
    override fun onContext(context: Context) {
        // every wrapped context comes by here, the first ones may not see the app's own files yet
        val names = if (done) return else context.assets.list("packs").orEmpty()
        if (names.isEmpty() || context.filesDir == null) return
        done = true
        val version = context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode
        for (name in names) {
            val pack = File(context.filesDir, "assetpacks/${name.substringBefore('.')}")
            val to = File(pack, "$version/1/assets/$name")
            val size = context.assets.openFd("packs/$name").use { it.length }
            if (to.length() == size) continue
            pack.deleteRecursively()
            to.parentFile!!.mkdirs()
            val part = File(pack, "part")
            context.assets.open("packs/$name").use { from -> part.outputStream().use { from.copyTo(it) } }
            if (!part.renameTo(to)) throw java.io.IOException("$name could not take its place")
            Log.i("Pack $name is in its place")
        }
    }

    private var done = false
}
