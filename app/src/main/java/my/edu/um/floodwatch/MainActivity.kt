package my.edu.um.floodwatch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import my.edu.um.floodwatch.ui.screens.FloodWatchAppShell
import my.edu.um.floodwatch.ui.screens.FloodWatchViewModel
import my.edu.um.floodwatch.ui.theme.UMFloodWatchTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as FloodWatchApplication

        setContent {
            UMFloodWatchTheme {
                val floodViewModel: FloodWatchViewModel = viewModel(
                    factory = FloodWatchViewModel.Factory(app.repository)
                )
                FloodWatchAppShell(viewModel = floodViewModel)
            }
        }
    }
}
