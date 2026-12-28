package gg.celeste.manager.installer.step.download

import android.content.Context
import gg.celeste.manager.R
import gg.celeste.manager.domain.manager.PreferenceManager
import gg.celeste.manager.installer.step.Step
import gg.celeste.manager.installer.step.StepGroup
import gg.celeste.manager.installer.step.StepRunner
import gg.celeste.manager.installer.util.Packs
import gg.celeste.manager.installer.util.RemoteZip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.koin.core.component.inject
import java.io.File
import java.net.URL
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Fetches what Discord leaves to Google's shop, see [Packs]; it is kept from one installation to the next. Without it Celeste still
 * works, silent and with plain names, so a host that does not answer does not stop the installation.
 */
class DownloadPacksStep(private val dir: File) : Step() {

    private val context: Context by inject()
    private val preferences: PreferenceManager by inject()

    override val group = StepGroup.DL
    override val nameRes = R.string.step_dl_packs

    /** by their place in the app */
    var files: Map<String, ByteArray> = emptyMap()
        private set

    override suspend fun run(runner: StepRunner) = withContext(Dispatchers.IO) {
        val packs = Packs.read(context.assets.open("packs.json").use { it.reader().readText() })
        val kept = File(dir, "packs-${packs.version}.zip")
        val found = HashMap<String, ByteArray>()

        suspend fun take(what: String, tries: Int = 3, read: () -> Map<String, ByteArray>) {
            for (left in tries - 1 downTo 0) {
                val fault = runCatching { found += packs.checked(read()) }.exceptionOrNull() ?: return
                if (left == 0) runner.logger.e("LOST: $what", fault) else delay(2_000)
            }
        }

        if (kept.exists()) take("what was kept of the packs", tries = 1) {
            ZipFile(kept).use { zip -> zip.entries().asSequence().filter { it.name in packs.sums }.associate { it.name to zip.getInputStream(it).readBytes() } }
        }
        val before = found.size
        if (!found.keys.containsAll(packs.files.keys)) take("sounds and fonts") {
            packs.files(RemoteZip.at("${preferences.mirror.baseUrl}/tracker/download/${packs.version}/base"))
        }
        for ((name, whole) in packs.whole) if (Packs.place(name) !in found) take("pack $name") {
            val c = URL(whole.url).openConnection().apply { connectTimeout = 20_000; readTimeout = 60_000 }
            mapOf(Packs.place(name) to c.getInputStream().use { it.readBytes() })
        }
        if (found.size > before) ZipOutputStream(kept.outputStream()).use { zip ->
            for ((to, bytes) in found) {
                zip.putNextEntry(ZipEntry(to))
                zip.write(bytes)
            }
        }
        val missing = packs.sums.keys - found.keys
        if (missing.isNotEmpty()) runner.logger.e("LOST: ${missing.size} files of the packs: ${missing.joinToString()}")
        runner.logger.i("${found.size} files of the packs of ${packs.version}")
        files = found
    }
}
