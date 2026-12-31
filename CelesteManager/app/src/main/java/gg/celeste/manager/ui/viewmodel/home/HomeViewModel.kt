package gg.celeste.manager.ui.viewmodel.home

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.cachedIn
import cafe.adriel.voyager.core.model.ScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import gg.celeste.manager.BuildConfig
import gg.celeste.manager.R
import gg.celeste.manager.domain.manager.DownloadManager
import gg.celeste.manager.domain.manager.DownloadResult
import gg.celeste.manager.domain.manager.InstallManager
import gg.celeste.manager.domain.manager.InstallMethod
import gg.celeste.manager.domain.manager.PreferenceManager
import gg.celeste.manager.domain.manager.ReleaseManager
import gg.celeste.manager.domain.repository.RestRepository
import gg.celeste.manager.installer.Installer
import gg.celeste.manager.installer.session.SessionInstaller
import gg.celeste.manager.installer.shizuku.ShizukuInstaller
import gg.celeste.manager.network.utils.CommitsPagingSource
import gg.celeste.manager.utils.DiscordVersion
import gg.celeste.manager.utils.isMiui
import gg.celeste.manager.utils.showToast
import gg.celeste.signed.SignedList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class HomeViewModel(
    private val repo: RestRepository,
    val context: Context,
    val prefs: PreferenceManager,
    val installManager: InstallManager,
    private val downloadManager: DownloadManager,
    private val releases: ReleaseManager
) : ScreenModel {

    private val cacheDir = context.externalCacheDir ?: File(
        Environment.getExternalStorageDirectory(),
        Environment.DIRECTORY_DOWNLOADS
    ).resolve("CelesteManager").also { it.mkdirs() }

    var release by mutableStateOf<SignedList?>(null)
        private set

    var showUpdateDialog by mutableStateOf(false)
    var isUpdating by mutableStateOf(false)
    val commits = Pager(PagingConfig(pageSize = 20)) { CommitsPagingSource(repo) }.flow.cachedIn(screenModelScope)

    init {
        if (prefs.autoClearCache) screenModelScope.launch { autoClearCache() }
        checkForUpdate()
    }

    fun launchCeleste() {
        installManager.current?.let {
            val intent = context.packageManager.getLaunchIntentForPackage(it.packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun uninstallCeleste() {
        installManager.uninstall()
    }

    fun launchCelesteInfo() {
        installManager.current?.let {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                data = Uri.parse("package:${it.packageName}")
                context.startActivity(this)
            }
        }
    }

    private fun autoClearCache() {
        val currentVersion =
            DiscordVersion.fromVersionCode(installManager.current?.longVersionCode.toString()) ?: return
        if (prefs.targetVersion(currentVersion) > currentVersion) {
            for (file in (context.externalCacheDir ?: context.cacheDir).listFiles()
                ?: emptyArray()) {
                if (file.isDirectory) file.deleteRecursively()
            }
        }
    }

    fun checkForUpdate() {
        screenModelScope.launch {
            val newest = releases.newest() ?: return@launch
            release = newest
            showUpdateDialog = newest.file(ReleaseManager.MANAGER).number > BuildConfig.VERSION_CODE
        }
    }

    fun downloadAndInstallUpdate() {
        val release = release ?: return
        screenModelScope.launch {
            val update = File(cacheDir, "update.apk")
            if (update.exists()) update.delete()
            isUpdating = true
            val file = release.file(ReleaseManager.MANAGER)
            val result = downloadManager.download(release.address(file), update) {}
            val fault = withContext(Dispatchers.IO) { runCatching { file.check(update) }.exceptionOrNull() }
            isUpdating = false

            if (result !is DownloadResult.Success || fault != null) {
                Log.w("CelesteReleases", "the new installer is not used: $result", fault)
                update.delete()
                context.showToast(if (result is DownloadResult.Success) R.string.msg_download_verify_failed else R.string.msg_download_failed)
                return@launch
            }

            val installer: Installer = when (prefs.installMethod) {
                InstallMethod.DEFAULT -> SessionInstaller(context)
                InstallMethod.SHIZUKU -> ShizukuInstaller(context)
            }

            installer.installApks(silent = !isMiui, update)
        }
    }

}
