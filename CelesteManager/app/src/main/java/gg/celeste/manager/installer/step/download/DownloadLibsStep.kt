package gg.celeste.manager.installer.step.download

import android.os.Build
import androidx.compose.runtime.Stable
import gg.celeste.manager.R
import gg.celeste.manager.installer.step.download.base.DownloadDiscordStep
import java.io.File

/**
 * Downloads the split containing the native libraries for the current devices architecture
 */
@Stable
class DownloadLibsStep(
    dir: File,
    workingDir: File,
    version: String
): DownloadDiscordStep(dir, workingDir, version, "config.${Build.SUPPORTED_ABIS.first().replace("-v", "_v")}") {

    override val nameRes = R.string.step_dl_lib

}
