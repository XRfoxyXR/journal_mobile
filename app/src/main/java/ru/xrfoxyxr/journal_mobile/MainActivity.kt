package ru.xrfoxyxr.journal_mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import ru.xrfoxyxr.journal_mobile.screens.auth.LoginScreen
import ru.xrfoxyxr.journal_mobile.ui.theme.Journal_mobileTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        setContent {
            Journal_mobileTheme {

                var errorMessage by remember {
                    mutableStateOf<String?>(null)
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    LoginScreen(
                        onLogin = {
                            // Временная заглушка до подключения API
                            errorMessage =
                                "Подключение к серверу ещё не настроено"
                        },
                        errorMessage = errorMessage
                    )
                }
            }
        }
    }
}