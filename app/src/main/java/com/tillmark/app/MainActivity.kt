package com.tillmark.app

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.tillmark.app.daily.Notices
import com.tillmark.app.ui.LockScreen
import com.tillmark.app.ui.TillmarkNavigation
import com.tillmark.app.ui.TillmarkTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val model: AppViewModel by viewModels()
    private val lock get() = (application as TillmarkApp).lock

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // A restored screen may hold a file that is not saved with an entry yet.
        if (savedInstanceState == null) {
            model.cleanUpFiles()
            readRequest(intent)
        }
        lifecycleScope.launch { model.settings.map { it.locks }.distinctUntilChanged().collect(::hideFromRecents) }
        setContent {
            val isLocked by lock.isLocked.collectAsStateWithLifecycle()
            // Keeps a half-typed entry while the lock screen takes its place.
            val screens = rememberSaveableStateHolder()
            TillmarkTheme {
                if (isLocked) LockScreen(lock::unlock) else screens.SaveableStateProvider("app") { TillmarkNavigation(model) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readRequest(intent)
    }

    override fun onStart() {
        super.onStart()
        if (!isChangingConfigurations) lock.returned()
        model.addRepeats()
    }

    override fun onResume() {
        super.onResume()
        lock.resumed()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) lock.left()
    }

    /** Every photo, camera and file picker goes through here. */
    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        lock.leavingForResult()
        super.startActivityForResult(intent, requestCode, options)
    }

    private fun readRequest(intent: Intent) {
        if (intent.getBooleanExtra(Notices.OPEN_LEDGER, false)) model.wantsLedger.value = true
    }

    private fun hideFromRecents(hides: Boolean) {
        if (Build.VERSION.SDK_INT >= 33) {
            setRecentsScreenshotEnabled(!hides)
        } else if (hides) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}
