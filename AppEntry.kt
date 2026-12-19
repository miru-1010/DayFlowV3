package com.dayflow.app

import android.app.Application
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class DayflowApplication : Application() {
    val database: DayflowDatabase by lazy { DayflowDatabase.getInstance(this) }
    val preferences: DayflowPreferences by lazy { DayflowPreferences(this) }
    val repository: DayflowRepository by lazy { DayflowRepository(database, preferences) }
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as DayflowApplication
        val initialTab = parseTargetTab(intent)
        setContent {
            DayflowAppShell(
                repo = app.repository,
                prefs = app.preferences,
                initialTab = initialTab
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // 위젯/알림에서 다른 탭을 요청하면 해당 탭으로 다시 시작한다.
        if (intent.hasExtra(EXTRA_TARGET_TAB)) recreate()
    }

    private fun parseTargetTab(source: Intent?): DayflowTab {
        val raw = source?.getStringExtra(EXTRA_TARGET_TAB) ?: return DayflowTab.HOME
        return DayflowTab.values().firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
            ?: DayflowTab.HOME
    }

    companion object {
        const val EXTRA_TARGET_TAB = "target_tab"
    }
}
