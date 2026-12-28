package gg.celeste.manager.installer.step.download

import androidx.compose.runtime.Stable
import gg.celeste.manager.R
import gg.celeste.manager.installer.step.download.base.DownloadDiscordStep
import java.io.File

/**
 * Downloads the base Discord APK
 */
@Stable
class DownloadBaseStep(
    dir: File,
    workingDir: File,
    version: String
): DownloadDiscordStep(dir, workingDir, version, "base") {

    override val nameRes = R.string.step_dl_base

}
