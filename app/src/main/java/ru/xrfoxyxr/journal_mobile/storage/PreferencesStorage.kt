package ru.xrfoxyxr.journal_mobile.storage

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map


// ==================================================
// Режимы оформления приложения
// ==================================================

enum class AppThemeMode(
    val storageValue: String
) {

    SYSTEM("system"),

    LIGHT("light"),

    DARK("dark");


    companion object {

        fun fromStorage(value: String?): AppThemeMode {

            return entries.firstOrNull {
                it.storageValue == value
            } ?: SYSTEM
        }
    }
}


// ==================================================
// Единое локальное хранилище настроек приложения
// ==================================================

private val Context.journalPreferences by preferencesDataStore(
    name = "journal_preferences"
)


class PreferencesStorage(context: Context) {

    private val dataStore =
        context.applicationContext.journalPreferences


    // ==================================================
    // Ключи глобальных настроек
    // ==================================================

    private val themeModeKey =
        stringPreferencesKey("theme_mode")


    // ==================================================
    // Управление оформлением приложения
    // ==================================================

    // Наблюдение за выбранной темой

    fun observeThemeMode(): Flow<AppThemeMode> {

        return dataStore.data

            .map { preferences ->

                AppThemeMode.fromStorage(
                    preferences[themeModeKey]
                )
            }

            .distinctUntilChanged()
    }


    // Сохранение выбранной темы

    suspend fun setThemeMode(mode: AppThemeMode) {

        dataStore.edit { preferences ->

            preferences[themeModeKey] =
                mode.storageValue
        }
    }


    // ==================================================
    // Персонализация пользовательского аккаунта
    // ==================================================

    // Формирование ключа персонализации аккаунта

    private fun selectedStudentKey(userId: Long) =
        longPreferencesKey("selected_student_$userId")


    // Наблюдение за выбранным студентом

    fun observeSelectedStudent(userId: Long): Flow<Long?> {

        require(userId > 0)

        return dataStore.data

            .map { preferences ->

                preferences[selectedStudentKey(userId)]
                    ?.takeIf { it > 0 }
            }

            .distinctUntilChanged()
    }


    // Сохранение выбранного студента

    suspend fun setSelectedStudent(
        userId: Long,
        studentId: Long
    ) {

        require(userId > 0)
        require(studentId > 0)

        dataStore.edit { preferences ->

            preferences[selectedStudentKey(userId)] =
                studentId
        }
    }


    // Сброс персонализации аккаунта

    suspend fun clearSelectedStudent(userId: Long) {

        require(userId > 0)

        dataStore.edit { preferences ->

            preferences.remove(
                selectedStudentKey(userId)
            )
        }
    }
}