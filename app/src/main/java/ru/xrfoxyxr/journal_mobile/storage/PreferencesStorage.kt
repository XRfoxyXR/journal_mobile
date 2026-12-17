package ru.xrfoxyxr.journal_mobile.storage

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map


// Единое локальное хранилище настроек приложения

private val Context.journalPreferences by preferencesDataStore(
    name = "journal_preferences"
)


class PreferencesStorage(context: Context) {

    private val dataStore =
        context.applicationContext.journalPreferences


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
            preferences[selectedStudentKey(userId)] = studentId
        }
    }


    // Сброс персонализации аккаунта

    suspend fun clearSelectedStudent(userId: Long) {

        require(userId > 0)

        dataStore.edit { preferences ->
            preferences.remove(selectedStudentKey(userId))
        }
    }
}