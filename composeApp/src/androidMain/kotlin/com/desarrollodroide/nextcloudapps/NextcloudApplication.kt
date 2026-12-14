package com.desarrollodroide.nextcloudapps

import android.app.Application
import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity
import com.desarrollodroide.nextcloudapps.data.database.initDatabase
import com.desarrollodroide.nextcloudapps.data.security.initSecureSettings
import com.desarrollodroide.nextcloudapps.feature.settings.platform.PlatformActionsProvider
import com.desarrollodroide.nextcloudapps.di.appModule
import com.desarrollodroide.nextcloudapps.feature.settings.platform.AndroidPlatformActions
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.ObservePendingOfflineChangesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SyncAllPendingChangesUseCase
import com.desarrollodroide.nextcloudapps.sync.PendingSyncScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.android.ext.android.get
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.startKoin
import org.koin.core.logger.Level

class NextcloudApplication : Application() {

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun onCreate() {
        super.onCreate()

        // In release, errors only. Kermit had no minimum level and the `logger.d` calls reached the
        // logcat of the published build with the user, the server (`AuthRepositoryImpl`) and card
        // titles. It goes first: everything initialized after it already logs.
        Logger.setMinSeverity(if (BuildConfig.DEBUG) Severity.Verbose else Severity.Error)

        // Initialize Room database with application context
        initDatabase(this)

        // Initialize secure settings with application context
        initSecureSettings(this)

        PlatformActionsProvider.setPlatformActions(AndroidPlatformActions(this))

        startKoin {
            // Don't dump the DI graph to Logcat in release builds
            androidLogger(if (BuildConfig.DEBUG) Level.INFO else Level.NONE)
            androidContext(applicationContext)
            modules(appModule)
        }

        // As soon as something is pending, the upload is scheduled, also with the app open: the
        // task waits for network and uploads on its own. Before, it was only scheduled when going
        // to the background, so a change made offline with the app in front stayed waiting for
        // "Sync" even if the network came back. KEEP: if one is already waiting, no other is
        // created; it only reacts when going from "nothing pending" to "something pending".
        // Without News: its queue fills just by reading, and scheduling the upload for every
        // article that scrolls past kept the list syncing endlessly.
        appScope.launch {
            get<AuthRepository>().sessionState
                .flatMapLatest { account ->
                    if (account == null) {
                        flowOf(0)
                    } else {
                        get<ObservePendingOfflineChangesUseCase>()(account, includeNews = false)
                    }
                }
                .map { it > 0 }
                .distinctUntilChanged()
                .collect { hasPending ->
                    if (hasPending) PendingSyncScheduler.schedule(this@NextcloudApplication)
                }
        }

        // When the app goes to the background with changes not uploaded, the upload is scheduled:
        // they reach the server as soon as there is network even if the app is not opened again.
        // If nothing is left, nothing is scheduled.
        //
        // And when coming back to the foreground, everything pending is uploaded, without waiting
        // for each section to be opened: the same as iOS does (PendingSyncCoordinator), with the
        // same shared function.
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                appScope.launch { runCatching { get<SyncAllPendingChangesUseCase>()() } }
            }

            override fun onStop(owner: LifecycleOwner) {
                appScope.launch {
                    val pending = runCatching { get<SyncAllPendingChangesUseCase>().pendingCount() }.getOrDefault(0)
                    if (pending > 0) PendingSyncScheduler.schedule(this@NextcloudApplication)
                }
            }
        })
    }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}
