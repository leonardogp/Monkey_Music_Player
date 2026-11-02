package com.lg.monkeymusicplayer.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.SideEffect
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.media3.common.util.UnstableApi
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.lg.monkeymusicplayer.core.billing.BillingManager
import com.lg.monkeymusicplayer.core.cast.CastManager
import com.lg.monkeymusicplayer.core.player.MusicPlayerManager
import com.lg.monkeymusicplayer.core.utils.SongCoverFetcher
import com.lg.monkeymusicplayer.data.database.MusicDatabase
import com.lg.monkeymusicplayer.data.repository.MusicRepository
import com.lg.monkeymusicplayer.ui.components.PermissionHandler
import com.lg.monkeymusicplayer.util.PermissionHelper
import com.lg.monkeymusicplayer.ui.components.ScaffoldWithInsets
import com.lg.monkeymusicplayer.ui.theme.monkeymusicplayerTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : AppCompatActivity(), ImageLoaderFactory {

    private val viewModel: MusicViewModel by viewModels()

    @javax.inject.Inject
    lateinit var castManager: CastManager

    @javax.inject.Inject
    lateinit var billingManager: BillingManager

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components { add(SongCoverFetcher.Factory(this@MainActivity)) }
            .build()
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class, UnstableApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        // Mantener el splash del sistema visible hasta que el primer frame de Compose
        // esté listo. Sin esto hay un flash negro entre ambas pantallas.
        var splashDone = false
        installSplashScreen().setKeepOnScreenCondition { !splashDone }

        super.onCreate(savedInstanceState)

        // Iniciar el servicio de reproducción explícitamente al arrancar la app.
        startService(Intent(this, com.lg.monkeymusicplayer.core.player.MusicService::class.java))
        // Inicializar Cast SDK — requiere hilo principal y contexto Activity
        castManager.initialize()
        billingManager.connect()

        // Usar PermissionHelper como única fuente de verdad para el listado de permisos.
        val permissions = PermissionHelper.getRequiredReadPermissions().toMutableList()

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)

            // Liberar el splash del sistema en el primer frame de Compose
            SideEffect { splashDone = true }

            monkeymusicplayerTheme(windowSizeClass = windowSizeClass) {
                PermissionHandler(
                    requiredPermissions = permissions,
                    onExit = { finish() },
                    onPermissionsGranted = {
                        ScaffoldWithInsets {
                            AppRoot(viewModel, windowSizeClass)
                        }
                    }
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        castManager.release()
        billingManager.disconnect()
    }
}
