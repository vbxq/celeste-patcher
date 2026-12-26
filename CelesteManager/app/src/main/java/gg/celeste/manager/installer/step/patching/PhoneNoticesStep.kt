package gg.celeste.manager.installer.step.patching

import com.github.diamondminer88.zip.ZipWriter
import com.google.devrel.gmscore.tools.apk.arsc.BinaryResourceValue
import com.google.devrel.gmscore.tools.apk.arsc.TypeChunk
import gg.celeste.manager.BuildConfig
import gg.celeste.manager.R
import gg.celeste.manager.installer.step.Step
import gg.celeste.manager.installer.step.StepGroup
import gg.celeste.manager.installer.step.StepRunner
import gg.celeste.manager.installer.step.download.DownloadBaseStep
import gg.celeste.manager.installer.util.ArscUtil
import gg.celeste.manager.installer.util.ArscUtil.getMainArscChunk
import gg.celeste.manager.installer.util.ArscUtil.getPackageChunk

/**
 * Points the app's Firebase library at Celeste's own Google project: a phone's address made for Discord's project takes no notice of ours.
 * The six words come from `app/google-services.json` at build time; without that file the step changes nothing.
 */
class PhoneNoticesStep : Step() {

    override val group = StepGroup.PATCHING
    override val nameRes = R.string.step_phone_notices

    private val words = mapOf(
        "project_id" to BuildConfig.FIREBASE_PROJECT_ID,
        "gcm_defaultSenderId" to BuildConfig.FIREBASE_SENDER_ID,
        "google_app_id" to BuildConfig.FIREBASE_APP_ID,
        "google_api_key" to BuildConfig.FIREBASE_API_KEY,
        "google_storage_bucket" to BuildConfig.FIREBASE_STORAGE_BUCKET,
        "firebase_database_url" to BuildConfig.FIREBASE_DATABASE_URL,
    )

    override suspend fun run(runner: StepRunner) {
        if (words.getValue("project_id").isEmpty()) {
            runner.logger.i("Built without google-services.json: the app gets no notices")
            return
        }
        val baseApk = runner.getCompletedStep<DownloadBaseStep>().workingCopy
        val arsc = ArscUtil.readArsc(baseApk)
        val pool = arsc.getMainArscChunk().stringPool
        val left = words.keys.toMutableSet()

        for (chunk in arsc.getPackageChunk().getTypeChunks("string")) {
            val changed = HashMap<Int, TypeChunk.Entry>()
            for ((index, entry) in chunk.entries) {
                val word = words[entry.key()] ?: continue
                val value = BinaryResourceValue(BinaryResourceValue.Type.STRING, pool.addString(word, /* deduplicate = */ true))
                changed[index] = TypeChunk.Entry(entry.headerSize(), entry.flags(), entry.keyIndex(), value, null, 0, chunk)
                left -= entry.key()
            }
            if (changed.isNotEmpty()) chunk.overrideEntries(changed)
        }
        // a word left as it was would make addresses of the wrong project, which fail far from here
        if (left.isNotEmpty()) error("This version of the app has no $left to replace")

        ZipWriter(baseApk, /* append = */ true).use {
            it.deleteEntry("resources.arsc")
            it.writeEntry("resources.arsc", arsc.toByteArray())
        }
        runner.logger.i("The app now registers with ${words["project_id"]}")
    }
}
