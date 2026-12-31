package gg.celeste.manager.installer.step.download

import androidx.compose.runtime.Stable
import gg.celeste.manager.R
import gg.celeste.manager.domain.manager.ReleaseManager
import gg.celeste.manager.installer.step.StepRunner
import gg.celeste.manager.installer.step.download.base.DownloadStep
import gg.celeste.manager.installer.util.ModuleFile
import gg.celeste.signed.SignedList
import org.koin.core.component.inject
import java.io.File

/**
 * Downloads the CelesteXposed module
 *
 * https://github.com/celeste-gg/CelesteXposed
 */
@Stable
class DownloadCelesteStep(
    workingDir: File
): DownloadStep() {

    override val nameRes = R.string.step_dl_vd

    override lateinit var url: String
        private set
    override val destination = preferenceManager.moduleLocation
    override val workingCopy = workingDir.resolve("xposed.apk")

    private val releases: ReleaseManager by inject()
    private var signed: SignedList.Entry? = null

    override suspend fun run(runner: StepRunner) {
        // a developer's own module, at a place of its own, is taken as it is
        val own = destination != preferenceManager.DEFAULT_MODULE_LOCATION && destination.exists()
        if (own) url = "" else {
            val release = releases.newest() ?: error("No release of Celeste that can be believed was found")
            val module = release.file(ReleaseManager.MODULE)
            signed = module
            url = release.address(module)
        }
        super.run(runner)
    }

    override suspend fun verify() {
        super.verify()
        signed?.let {
            it.check(destination)
            ModuleFile.check(destination, File(context.applicationInfo.sourceDir))
        }
    }

    /** what goes into the app is looked at once more, right before */
    fun checkCopy() {
        signed?.check(workingCopy)
    }

}
