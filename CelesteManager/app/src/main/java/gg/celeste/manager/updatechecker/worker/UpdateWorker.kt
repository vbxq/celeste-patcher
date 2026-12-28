package gg.celeste.manager.updatechecker.worker

import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import gg.celeste.manager.domain.manager.InstallManager
import gg.celeste.manager.domain.manager.PreferenceManager
import gg.celeste.manager.updatechecker.reciever.UpdateBroadcastReceiver
import gg.celeste.manager.utils.DiscordVersion
import gg.celeste.manager.utils.Intents
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class UpdateWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params), KoinComponent {

    val prefs: PreferenceManager by inject()
    val installManager: InstallManager by inject()

    override suspend fun doWork(): Result {
        if (prefs.discordVersion.isNotBlank()) return Result.success()
        val currentVersion = DiscordVersion.fromVersionCode(installManager.current?.longVersionCode.toString()) ?: return Result.failure()
        if (DiscordVersion.BASE > currentVersion) {
            context.sendBroadcast(Intent(context, UpdateBroadcastReceiver::class.java).apply {
                putExtra(Intents.Extras.VERSION, DiscordVersion.BASE.toVersionCode())
            })
        }
        return Result.success()
    }

}