package com.leonidshutov.purga

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.content.ContextCompat
import com.leonidshutov.purga.ui.MainScreen
import com.leonidshutov.purga.ui.theme.PurgaTheme
import timber.log.Timber

class MainActivity : ComponentActivity() {
    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            Timber.d("Notification permission granted")
            ForegroundService.sync(this)
        } else {
            Timber.d("Notification permission denied")
            Toast.makeText(
                this,
                getString(R.string.notification_permission_required),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private val themeManager by lazy { ThemeManager(this) }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.applyLocale(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        if (BuildConfig.DEBUG && Timber.forest().isEmpty()) {
            Timber.plant(Timber.DebugTree())
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            val darkTheme = when (themeManager.getSelectedTheme()) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }
            PurgaTheme(
                darkTheme = darkTheme,
                dynamicColor = false
            ) {
                MainScreen(
                    darkTheme = darkTheme,
                    onThemeSelected = { theme ->
                        themeManager.setSelectedTheme(theme)
                        recreate()
                    }
                )
            }
        }
    }
}

fun setAppLanguage(context: Context, languageCode: String) {
    LanguageManager.setSelectedLanguage(context, languageCode)
    (context as? Activity)?.recreate()
}

@Preview(showBackground = true)
@Composable
fun DefaultPreview() {
    MainScreen(onThemeSelected = {})
}
