package ru.xrfoxyxr.journal_mobile.screens.auth

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import ru.xrfoxyxr.journal_mobile.ui.theme.Journal_mobileTheme
import java.util.Locale

// Допустимый формат кода доступа
private val AccessCodePattern =
    Regex("^[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{12}$")

// ==================================================
// Экран авторизации
// ==================================================

@Composable
fun LoginScreen(
    onLogin: (String) -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    errorMessage: String? = null
) {
    // Код не сохраняется при уничтожении экрана
    var accessCode by remember {
        mutableStateOf("")
    }

    var codeVisible by remember {
        mutableStateOf(false)
    }

    val focusManager = LocalFocusManager.current

    // Проверка формата кода перед отправкой
    val canLogin =
        AccessCodePattern.matches(accessCode) && !isLoading

    val submitLogin: () -> Unit = {
        if (canLogin) {
            focusManager.clearFocus()
            onLogin(accessCode)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),

            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Логотип приложения
            JournalLogo()

            Spacer(modifier = Modifier.height(24.dp))

            // Название приложения
            Text(
                text = "Journal",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Журнал успеваемости",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(48.dp))

            // Поле ввода кода доступа
            OutlinedTextField(
                value = accessCode,

                onValueChange = { value ->
                    accessCode = value
                        .uppercase(Locale.ROOT)
                        .take(12)
                },

                modifier = Modifier.fillMaxWidth(),
                enabled = !isLoading,
                singleLine = true,

                label = {
                    Text("Код доступа")
                },

                placeholder = {
                    Text("Введите код")
                },

                shape = RoundedCornerShape(12.dp),

                visualTransformation = if (codeVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },

                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),

                keyboardActions = KeyboardActions(
                    onDone = {
                        submitLogin()
                    }
                ),

                trailingIcon = {
                    TextButton(
                        onClick = {
                            codeVisible = !codeVisible
                        }
                    ) {
                        Text(
                            text = if (codeVisible) {
                                "Скрыть"
                            } else {
                                "Показать"
                            },
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                },

                supportingText = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("12-символьный код")
                        Text("${accessCode.length}/12")
                    }
                }
            )

            // Сообщение об ошибке авторизации
            if (!errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Кнопка авторизации
            Button(
                onClick = submitLogin,
                enabled = canLogin,

                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),

                shape = RoundedCornerShape(12.dp)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                } else {
                    Text(
                        text = "Войти",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Информация о приложении
            Text(
                text = "Journal Mobile · XRfoxyXR",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

// ==================================================
// Логотип приложения
// ==================================================

@Composable
private fun JournalLogo() {
    val logoColor = MaterialTheme.colorScheme.primary

    Surface(
        modifier = Modifier.size(88.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Box(
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier.size(48.dp)
            ) {
                val w = size.width
                val h = size.height

                // Левая и правая страницы книги
                val book = Path().apply {
                    moveTo(w * 0.5f, h * 0.23f)

                    cubicTo(
                        w * 0.37f, h * 0.12f,
                        w * 0.20f, h * 0.10f,
                        w * 0.08f, h * 0.19f
                    )

                    lineTo(w * 0.08f, h * 0.79f)

                    cubicTo(
                        w * 0.24f, h * 0.70f,
                        w * 0.38f, h * 0.74f,
                        w * 0.5f, h * 0.86f
                    )

                    cubicTo(
                        w * 0.62f, h * 0.74f,
                        w * 0.76f, h * 0.70f,
                        w * 0.92f, h * 0.79f
                    )

                    lineTo(w * 0.92f, h * 0.19f)

                    cubicTo(
                        w * 0.80f, h * 0.10f,
                        w * 0.63f, h * 0.12f,
                        w * 0.5f, h * 0.23f
                    )

                    close()

                    // Центральная линия книги
                    moveTo(w * 0.5f, h * 0.23f)
                    lineTo(w * 0.5f, h * 0.86f)
                }

                drawPath(
                    path = book,
                    color = logoColor,
                    style = Stroke(
                        width = 3.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
        }
    }
}

// ==================================================
// Предварительный просмотр
// ==================================================

@Preview(
    name = "Светлая тема",
    showBackground = true,
    widthDp = 393,
    heightDp = 852
)
@Composable
private fun LoginScreenLightPreview() {
    Journal_mobileTheme(darkTheme = false) {
        LoginScreen(
            onLogin = {}
        )
    }
}

@Preview(
    name = "Тёмная тема",
    showBackground = true,
    widthDp = 393,
    heightDp = 852
)
@Composable
private fun LoginScreenDarkPreview() {
    Journal_mobileTheme(darkTheme = true) {
        LoginScreen(
            onLogin = {}
        )
    }
}