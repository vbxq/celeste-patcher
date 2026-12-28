package gg.celeste.manager.installer.step.download

import androidx.compose.runtime.Stable
import gg.celeste.manager.R
import gg.celeste.manager.installer.step.download.base.DownloadDiscordStep
import java.io.File

/**
 * Downloads the split containing all images, fonts, and other assets
 */
@Stable
class DownloadResourcesStep(
    dir: File,
    workingDir: File,
    version: String
): DownloadDiscordStep(dir, workingDir, version, "config.xxhdpi") {

    override val nameRes = R.string.step_dl_res

}
