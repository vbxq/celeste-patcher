package gg.celeste.manager.installer.step.patching

import com.github.diamondminer88.zip.ZipCompression
import com.github.diamondminer88.zip.ZipReader
import com.github.diamondminer88.zip.ZipWriter
import gg.celeste.manager.R
import gg.celeste.manager.installer.step.Step
import gg.celeste.manager.installer.step.StepGroup
import gg.celeste.manager.installer.step.StepRunner
import gg.celeste.manager.installer.step.download.DownloadBaseStep
import gg.celeste.manager.installer.step.download.DownloadPacksStep

/**
 * Puts the sounds and fonts of the shop's packs inside the app; the manifest names their packs, see ManifestPatcher
 */
class AddPacksStep : Step() {

    override val group = StepGroup.PATCHING
    override val nameRes = R.string.step_add_packs

    override suspend fun run(runner: StepRunner) {
        val base = runner.getCompletedStep<DownloadBaseStep>().workingCopy
        val there = ZipReader(base).use { it.entryNames.toHashSet() }
        val missing = runner.getCompletedStep<DownloadPacksStep>().files.filterKeys { it !in there }
        ZipWriter(base, /* append = */ true).use { zip ->
            // the player opens a sound inside the apk, which only works for one that is stored as it is
            for ((path, bytes) in missing) if (path.endsWith(".mp3")) zip.writeEntry(path, bytes, ZipCompression.NONE, 4) else zip.writeEntry(path, bytes)
        }
        runner.logger.i("${missing.size} sounds and fonts put in ${base.name}")
    }
}
