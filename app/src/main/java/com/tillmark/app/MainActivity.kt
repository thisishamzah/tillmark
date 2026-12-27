package com.tillmark.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.tillmark.app.ui.TillmarkNavigation
import com.tillmark.app.ui.TillmarkTheme

class MainActivity : ComponentActivity() {
    private val model: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // A restored screen may hold a photo that is not saved with an entry yet.
        if (savedInstanceState == null) model.cleanUpReceipts()
        setContent {
            TillmarkTheme { TillmarkNavigation(model) }
        }
    }
}
