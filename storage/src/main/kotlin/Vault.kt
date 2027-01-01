package app.overdub.storage

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import app.overdub.translation.Account
import app.overdub.translation.HOSTINGS
import app.overdub.translation.Hosting
import app.overdub.words.tr
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Секреты: вход в Яндекс, адрес прокси и хостинги с их ключами. Ключ к ним лежит в хранилище Android и не покидает телефон. */
class Vault(private val folder: File) {
    /** Пусто, если такого секрета нет или прочитать его больше нельзя. */
    fun read(name: String): String? {
        val file = File(folder, name)
        if (!file.exists()) return null
        return try {
            val bytes = file.readBytes()
            val cipher = Cipher.getInstance(CIPHER)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG, bytes, 0, IV))
            String(cipher.doFinal(bytes, IV, bytes.size - IV))
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IOException) {
            null
        }
    }

    fun write(name: String, value: String) {
        try {
            val cipher = Cipher.getInstance(CIPHER)
            cipher.init(Cipher.ENCRYPT_MODE, key())
            folder.mkdirs()
            File(folder, name).writeBytes(cipher.iv + cipher.doFinal(value.toByteArray()))
        } catch (error: GeneralSecurityException) {
            throw IOException(tr("Хранилище Android не приняло секрет"), error)
        }
    }

    fun remove(name: String) {
        File(folder, name).delete()
    }

    /** Сохранённый вход в Яндекс, если он ещё действует. */
    fun readAccount(): Account? = try {
        read(ACCOUNT)?.let { Json.decodeFromString<Account>(it) }?.takeIf(Account::isValid)
    } catch (_: SerializationException) {
        null
    }

    fun write(account: Account) = write(ACCOUNT, Json.encodeToString(account))

    /** Список хостингов из настроек или тот, с которым приложение ставится. */
    fun readHostings(): List<Hosting> = try {
        read(HOSTING)?.let { Json.decodeFromString<List<Hosting>>(it) }.orEmpty().ifEmpty { HOSTINGS }
    } catch (_: SerializationException) {
        HOSTINGS
    }

    fun write(hostings: List<Hosting>) = write(HOSTING, Json.encodeToString(hostings))

    fun removeAccount() = remove(ACCOUNT)

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(STORE).apply { load(null) }
        (store.getKey(KEY, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).apply { init(spec) }.generateKey()
    }
}

private const val ACCOUNT = "yandex"
private const val HOSTING = "hosting"
private const val STORE = "AndroidKeyStore"
private const val KEY = "overdub"
private const val CIPHER = "AES/GCM/NoPadding"

/** Размеры в байтах и битах, их задаёт сам шифр. */
private const val IV = 12
private const val TAG = 128
