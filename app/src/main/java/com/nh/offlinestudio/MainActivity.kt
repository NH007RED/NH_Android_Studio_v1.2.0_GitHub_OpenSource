package com.nh.offlinestudio

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nh.offlinestudio.core.NhCreditVault
import com.nh.offlinestudio.core.VaultStatus
import com.nh.offlinestudio.ui.components.OpenCodeTouchFieldOverlay
import com.nh.offlinestudio.ui.screens.ProtectionLockScreen
import com.nh.offlinestudio.ui.screens.StudioMainScreen
import com.nh.offlinestudio.ui.theme.NHOfflineStudioTheme
import com.nh.offlinestudio.viewmodel.StudioViewModel

class MainActivity : ComponentActivity() {
    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* graceful: foreground build runs either way */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        val initialStatus: VaultStatus = try {
            NhCreditVault.verifyLocalAndSync(this)
        } catch (t: Throwable) {
            VaultStatus(isAllowed = false, reason = "Security check error: ${t.message}")
        }

        setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides this@MainActivity) {
                val liveStatus by NhCreditVault.vaultStatus.collectAsState()
                val effectiveStatus = if (!initialStatus.isAllowed) initialStatus else liveStatus

                if (!effectiveStatus.isAllowed) {
                    NHOfflineStudioTheme(darkTheme = false) {
                        OpenCodeTouchFieldOverlay(isDark = false) {
                            ProtectionLockScreen(
                                reason = effectiveStatus.reason,
                                telegramUrl = effectiveStatus.telegramUrl,
                            )
                        }
                    }
                } else {
                    val vm: StudioViewModel = viewModel()
                    val state by vm.uiState.collectAsState()
                    NHOfflineStudioTheme(darkTheme = state.isDarkTheme) {
                        OpenCodeTouchFieldOverlay(isDark = state.isDarkTheme) {
                            StudioMainScreen(viewModel = vm)
                        }
                    }
                }
            }
        }
    }
}
