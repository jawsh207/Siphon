package app.tube.siphon

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.tube.siphon.ui.SiphonApp
import app.tube.siphon.ui.theme.SiphonTheme

/** The app's only screen holder; everything inside it is drawn by [SiphonApp]. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            SiphonTheme {
                SiphonApp()
            }
        }
    }
}
