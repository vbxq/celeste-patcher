package gg.celeste.manager.installer.step.download

import androidx.compose.runtime.Stable
import gg.celeste.manager.R
import gg.celeste.manager.installer.step.download.base.DownloadDiscordStep
import java.io.File

/**
 * Downloads the languages split, will always be English because Discord doesn't store their strings in this split
 */
@Stable
class DownloadLangStep(
    dir: File,
    workingDir: File,
    version: String
): DownloadDiscordStep(dir, workingDir, version, "config.en") {

    override val nameRes = R.string.step_dl_lang

}
