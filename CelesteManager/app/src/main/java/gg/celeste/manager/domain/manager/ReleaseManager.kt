package gg.celeste.manager.domain.manager

import android.content.Context
import android.util.Log
import gg.celeste.manager.BuildConfig
import gg.celeste.signed.Believed
import gg.celeste.signed.SignedList
import gg.celeste.signed.newestList
import gg.celeste.signed.opened
import io.ktor.client.HttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Our newest release, as its signed list tells it. The newest list ever seen is kept: an older one that is shown again is not believed */
class ReleaseManager(private val http: HttpClient, context: Context) {
    private val seen = File(context.filesDir, "release.signed")
    private val believed = Believed(File(context.filesDir, "release.key"), PRODUCT, KEYS)

    /** null: GitHub gave nothing that can be believed, and nothing was seen before */
    suspend fun newest(): SignedList? = withContext(Dispatchers.IO) {
        val before = runCatching { if (seen.exists()) SignedList.read(seen, listOf(PRODUCT), KEYS) else null }.onFailure { Log.w(TAG, "the release seen last", it) }.getOrNull()
        runCatching {
            val list = http.newestList()
            if (before?.isOf(list) == true) return@runCatching before
            val now = http.opened(list, believed)
            if (before == null || now.isAbove(before)) now.also { it.write(seen) } else before
        }.onFailure { Log.w(TAG, "the newest release", it) }.getOrDefault(before)
    }

    companion object {
        const val MANAGER = "CelesteManager.apk"
        const val MODULE = "CelesteXposed.apk"
        private const val PRODUCT = "android"
        private const val TAG = "CelesteReleases"
        private val KEYS = BuildConfig.KEYS.toList()
    }
}
