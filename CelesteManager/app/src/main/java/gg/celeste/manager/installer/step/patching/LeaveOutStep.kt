package gg.celeste.manager.installer.step.patching

import com.github.diamondminer88.zip.ZipReader
import com.github.diamondminer88.zip.ZipWriter
import gg.celeste.manager.R
import gg.celeste.manager.installer.step.Step
import gg.celeste.manager.installer.step.StepGroup
import gg.celeste.manager.installer.step.StepRunner
import gg.celeste.manager.installer.step.download.DownloadLibsStep

/**
 * Since 359 Discord's application holds a second client, all native, that a server's word can start in place of the first: nothing of ours
 * reaches it. Without its libraries the application takes itself for a build that has none and only ever runs React Native.
 */
class LeaveOutStep : Step() {

    override val group = StepGroup.PATCHING
    override val nameRes = R.string.step_leave_out

    override suspend fun run(runner: StepRunner) {
        val libs = runner.getCompletedStep<DownloadLibsStep>().workingCopy
        val second = ZipReader(libs).use { zip -> zip.entryNames.filter { it.substringAfterLast('/') in LIBRARIES } }
        if (second.size != LIBRARIES.size) runner.logger.e("LOST: of the second client's libraries only $second are in ${libs.name}")
        ZipWriter(libs, /* append = */ true).use { zip ->
            // the hole is filled, or the libraries behind it lose their alignment; signing leaves the hole out
            for (path in second) zip.deleteEntry(path, /* fillVoid = */ true)
        }
        runner.logger.i("Left out: ${second.joinToString()}")
    }

    private companion object {
        val LIBRARIES = setOf("libapp.so", "liblibdiscord_wasm_host.so")
    }
}
