package ru.xrfoxyxr.journal_mobile.storage

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class TokenStorage(context: Context) {

    companion object {
        private const val PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "journal_session_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_LENGTH = 12
        private const val TAG_LENGTH = 128
        private const val FORMAT_VERSION: Byte = 1

        private val tokenPattern =
            Regex("^[A-Za-z0-9_-]{1,4096}$")

        private val lock = Any()
    }

    // Хранилище, исключённое из резервного копирования
    private val file = AtomicFile(
        File(
            context.applicationContext.noBackupFilesDir,
            "journal_session"
        )
    )

    // Получение системного хранилища ключей
    private fun getKeyStore(): KeyStore =
        KeyStore.getInstance(PROVIDER).apply {
            load(null)
        }

    // Получение существующего ключа
    private fun getKey(): SecretKey? =
        getKeyStore().getKey(KEY_ALIAS, null) as? SecretKey

    // Создание ключа AES-256
    private fun getOrCreateKey(): SecretKey {

        getKey()?.let { return it }

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            PROVIDER
        )

        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or
                        KeyProperties.PURPOSE_DECRYPT
            )
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(
                    KeyProperties.ENCRYPTION_PADDING_NONE
                )
                .setRandomizedEncryptionRequired(true)
                .build()
        )

        return generator.generateKey()
    }

    // Шифрование и атомарное сохранение токена
    suspend fun saveToken(token: String): Unit =
        withContext(Dispatchers.IO) {
            synchronized(lock) {

                require(tokenPattern.matches(token)) {
                    "Некорректный формат токена"
                }

                val cipher = Cipher.getInstance(TRANSFORMATION)

                cipher.init(
                    Cipher.ENCRYPT_MODE,
                    getOrCreateKey()
                )

                val iv = cipher.iv

                check(iv.size == IV_LENGTH)

                val encrypted = cipher.doFinal(
                    token.toByteArray(Charsets.UTF_8)
                )

                val data =
                    byteArrayOf(FORMAT_VERSION) + iv + encrypted

                val stream = file.startWrite()

                try {
                    stream.write(data)
                    file.finishWrite(stream)
                } catch (error: Throwable) {
                    file.failWrite(stream)
                    throw error
                }
            }
        }

    // Чтение и расшифровка токена
    suspend fun getToken(): String? =
        withContext(Dispatchers.IO) {
            synchronized(lock) {

                val data = try {
                    file.readFully()
                } catch (error: FileNotFoundException) {
                    if (file.baseFile.exists()) throw error
                    return@synchronized null
                }

                check(
                    data.size in 30..4125 &&
                            data[0] == FORMAT_VERSION
                ) {
                    "Некорректный формат хранилища"
                }

                val key = getKey()
                    ?: throw IllegalStateException(
                        "Ключ шифрования недоступен"
                    )

                val iv = data.copyOfRange(
                    1,
                    1 + IV_LENGTH
                )

                val encrypted = data.copyOfRange(
                    1 + IV_LENGTH,
                    data.size
                )

                val cipher = Cipher.getInstance(TRANSFORMATION)

                cipher.init(
                    Cipher.DECRYPT_MODE,
                    key,
                    GCMParameterSpec(TAG_LENGTH, iv)
                )

                val token = cipher.doFinal(encrypted)
                    .toString(Charsets.UTF_8)

                check(tokenPattern.matches(token)) {
                    "Некорректный формат токена"
                }

                token
            }
        }

    // Удаление локального сеанса
    suspend fun clearToken(): Unit =
        withContext(Dispatchers.IO) {
            synchronized(lock) {
                getKeyStore().deleteEntry(KEY_ALIAS)
                file.delete()
            }
        }
}