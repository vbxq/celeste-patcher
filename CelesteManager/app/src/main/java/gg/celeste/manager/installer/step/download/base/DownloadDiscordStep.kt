package gg.celeste.manager.installer.step.download.base

import androidx.compose.runtime.Stable
import gg.celeste.manager.installer.util.DiscordFile
import java.io.File

/**
 * Downloads one of the files Discord's application is made of
 *
 * @param part Its name at the tracker: base, or config. and what the split is for
 */
@Stable
abstract class DownloadDiscordStep(
    dir: File,
    workingDir: File,
    private val version: String,
    part: String
): DownloadStep() {

    override val url: String = "$baseUrl/tracker/download/$version/$part"
    override val destination = dir.resolve("$part-$version.apk")
    override val workingCopy = workingDir.resolve("$part-$version.apk")

    override suspend fun verify() {
        super.verify()
        DiscordFile.check(destination, version)
    }

}
