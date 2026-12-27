package io.github.ffenuss.modkit

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import io.github.ffenuss.modkit.space.OwnedSession
import io.github.ffenuss.modkit.ui.screens.WorkEntry
import io.github.ffenuss.modkit.runtime.RepackedRuntimeInstallStatusHandler
import io.github.ffenuss.modkit.runtime.RepackedRuntimeInstallStatusStore
import io.github.ffenuss.modkit.ui.ModKitApp
import io.github.ffenuss.modkit.ui.theme.ModKitTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (BuildConfig.FIXTURE_BETA) {
            // No asset, extra, restored state or back navigation can select the full host.
            setContent { ModKitTheme { WorkEntry { finish() } } }
            return
        }
        RepackedRuntimeInstallStatusStore.restore(applicationContext)
        handleInstallStatus(intent)
        setContent {
            ModKitTheme {
                var showWork by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(OwnedSession.managedBuild(this@MainActivity)) }
                if (showWork) WorkEntry { showWork = false }
                else if (BuildConfig.DEBUG && intent.getBooleanExtra("open_profiles", false)) {
                    io.github.ffenuss.modkit.ui.screens.DeveloperProfilesScreen { finish() }
                } else ModKitApp()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (BuildConfig.FIXTURE_BETA) return
        setIntent(intent)
        handleInstallStatus(intent)
    }

    private fun handleInstallStatus(intent: Intent?) {
        val confirmation = RepackedRuntimeInstallStatusHandler.handle(
            context = applicationContext,
            intent = intent,
        )
        if (confirmation != null) {
            startActivity(confirmation)
        }
    }
}
