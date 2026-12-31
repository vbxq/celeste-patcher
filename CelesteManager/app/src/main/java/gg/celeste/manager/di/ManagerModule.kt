package gg.celeste.manager.di

import gg.celeste.manager.domain.manager.DownloadManager
import gg.celeste.manager.domain.manager.InstallManager
import gg.celeste.manager.domain.manager.PreferenceManager
import gg.celeste.manager.domain.manager.ReleaseManager
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module

val managerModule = module {
    singleOf(::DownloadManager)
    singleOf(::PreferenceManager)
    singleOf(::InstallManager)
    singleOf(::ReleaseManager)
}