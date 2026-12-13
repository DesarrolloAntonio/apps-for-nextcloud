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

        // En release, sólo errores. Kermit no tenía nivel mínimo y los `logger.d` llegaban al
        // logcat del build publicado con el usuario y el servidor (`AuthRepositoryImpl`) y títulos
        // de tarjetas. Va lo primero: todo lo que se inicializa detrás ya registra.
        Logger.setMinSeverity(if (BuildConfig.DEBUG) Severity.Verbose else Severity.Error)

        // Initialize Room database with application context
        initDatabase(this)

        // Initialize secure settings with application context
        initSecureSettings(this)

        PlatformActionsProvider.setPlatformActions(AndroidPlatformActions(this))

        startKoin {
            // A21: don't dump the DI graph to Logcat in release builds
            androidLogger(if (BuildConfig.DEBUG) Level.INFO else Level.NONE)
            androidContext(applicationContext)
            modules(appModule)
        }

        // En cuanto queda algo pendiente se deja programada la subida, también con la app abierta:
        // la tarea espera a que haya red y sube sola. Antes sólo se programaba al pasar a segundo
        // plano, así que un cambio hecho sin red con la app delante se quedaba esperando a «Sync»
        // aunque volviera la red (emulador, 2026-10-08). KEEP: si ya hay una esperando, no se crea
        // otra; sólo reacciona al pasar de «nada pendiente» a «algo pendiente».
        // Sin News: su cola se llena sólo con leer, y programar la subida en cada artículo que pasa
        // al hacer scroll dejaba la lista sincronizándose sin parar (2026-10-21).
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

        // Al irse la app a segundo plano con cambios sin subir, se deja programada la subida: así
        // llegan al servidor en cuanto haya red aunque no se vuelva a abrir. Si no queda nada, no
        // se programa nada.
        //
        // Y al volver a primer plano se sube todo lo pendiente, sin esperar a abrir cada sección:
        // lo mismo que hace iOS (PendingSyncCoordinator), con la misma función compartida.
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
