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
import kotlinx.coroutines.withContext
import org.koin.core.component.inject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Fetches the sounds and fonts Discord leaves to Google's shop, see [Packs]; they are kept from one installation to the next
 */
class DownloadPacksStep(private val dir: File) : Step() {

    private val context: Context by inject()
    private val preferences: PreferenceManager by inject()

    override val group = StepGroup.DL
    override val nameRes = R.string.step_dl_packs

    lateinit var packs: Packs
        private set
    lateinit var files: Map<String, ByteArray>
        private set

    override suspend fun run(runner: StepRunner) = withContext(Dispatchers.IO) {
        packs = Packs.read(context.assets.open("packs.json").use { it.reader().readText() })
        val kept = File(dir, "packs-${packs.version}.zip")
        files = runCatching { ZipFile(kept).use { zip -> packs.check { to -> zip.getEntry(to)?.let { zip.getInputStream(it).readBytes() } } } }.getOrElse {
            packs.from(RemoteZip.at("${preferences.mirror.baseUrl}/tracker/download/${packs.version}/base")).also { fetched ->
                ZipOutputStream(kept.outputStream()).use { zip ->
                    for ((to, bytes) in fetched) {
                        zip.putNextEntry(ZipEntry(to))
                        zip.write(bytes)
                    }
                }
            }
        }
        runner.logger.i("${files.size} sounds and fonts of ${packs.version}")
    }
}
