package com.example.ui.kuran

import android.content.Context
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.data.local.QuranCatalog
import com.example.ui.screens.KuranScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.QuranViewModel

class KuranActivity : ComponentActivity() {

    private val quranViewModel: QuranViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Ekranın okuma sırasında kapanmaması (FLAG_KEEP_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val prefs = getSharedPreferences("quran_prefs", Context.MODE_PRIVATE)
        val savedLastPage = prefs.getInt("last_read_page", 0)
            .coerceIn(com.example.data.local.QuranPdfPageMapper.MIN_MUSHAF_PAGE, QuranCatalog.TOTAL_PAGES)
        val initialPage = intent.getIntExtra("EXTRA_START_PAGE", savedLastPage)
            .coerceIn(com.example.data.local.QuranPdfPageMapper.MIN_MUSHAF_PAGE, QuranCatalog.TOTAL_PAGES)

        setContent {
            MyApplicationTheme {
                KuranScreen(
                    initialPage = initialPage,
                    onNavigateBack = { finish() },
                    viewModel = quranViewModel
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}
