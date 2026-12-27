package gg.celeste.manager.installer.step.patching

import android.content.Context
import com.github.diamondminer88.zip.ZipReader
import com.github.diamondminer88.zip.ZipWriter
import gg.celeste.manager.R
import gg.celeste.manager.installer.step.Step
import gg.celeste.manager.installer.step.StepGroup
import gg.celeste.manager.installer.step.StepRunner
import gg.celeste.manager.installer.step.download.DownloadBaseStep
import gg.celeste.manager.installer.step.download.DownloadResourcesStep
import org.koin.core.component.inject
import java.io.File

/**
 * Puts Celeste's pictures where the app has Discord's: `assets/pictures/<apk>/` holds each one at the path and size of the one it replaces.
 */
class PicturesStep : Step() {

    private val context: Context by inject()

    override val group = StepGroup.PATCHING
    override val nameRes = R.string.step_pictures

    // our own compiled drawables: they only name android's attributes, so they mean the same in any apk
    private val drawings = mapOf(
        "res/drawable/ic_notification_24dp.xml" to R.drawable.celeste_notice,
        "res/drawable/ic_notification_message_24dp.xml" to R.drawable.celeste_notice_message,
        "res/drawable/ic_notification_call_24dp.xml" to R.drawable.celeste_notice_call,
        "res/drawable/ic_notification_friends_24dp.xml" to R.drawable.celeste_notice_friends,
        "res/drawable/brand_dark_foreground.xml" to R.drawable.celeste_icon_layer,
    )

    override suspend fun run(runner: StepRunner) {
        val base = runner.getCompletedStep<DownloadBaseStep>().workingCopy
        replace(runner, base, pictures("base") + drawings.mapValues { (_, id) -> { context.resources.openRawResource(id).use { it.readBytes() } } })
        replace(runner, runner.getCompletedStep<DownloadResourcesStep>().workingCopy, pictures("xxhdpi"))
    }

    private fun pictures(apk: String): Map<String, () -> ByteArray> {
        val root = "pictures/$apk"
        fun walk(dir: String): List<String> = context.assets.list(dir).orEmpty().flatMap { name ->
            val path = "$dir/$name"
            if (name.contains('.')) listOf(path) else walk(path)
        }
        return walk(root).associate { path -> path.removePrefix("$root/") to { context.assets.open(path).use { it.readBytes() } } }
    }

    private fun replace(runner: StepRunner, apk: File, ours: Map<String, () -> ByteArray>) {
        val theirs = ZipReader(apk).use { it.entryNames.toHashSet() }
        val (known, gone) = ours.keys.partition { it in theirs }
        if (gone.isNotEmpty()) runner.logger.e("Not in ${apk.name} any more: ${gone.joinToString()}")
        ZipWriter(apk, /* append = */ true).use { zip ->
            for (path in known) {
                zip.deleteEntry(path)
                zip.writeEntry(path, ours.getValue(path)())
            }
        }
        runner.logger.i("${known.size} pictures replaced in ${apk.name}")
    }
}
