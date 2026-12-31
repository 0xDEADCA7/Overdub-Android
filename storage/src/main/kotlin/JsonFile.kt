package app.overdub.storage

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Значение в файле [file]. Запись заменяет его целиком, поэтому прерванная ничего не портит. */
class JsonFile<T>(private val file: File, private val serializer: KSerializer<T>, private val empty: T) {
    /** Повреждённый файл откладывается в сторону, и всё начинается заново. */
    fun read(): T {
        if (!file.exists()) return empty
        return try {
            json.decodeFromString(serializer, file.readText())
        } catch (_: SerializationException) {
            file.renameTo(File(file.path + ".broken"))
            empty
        }
    }

    @Throws(IOException::class)
    fun write(value: T) {
        file.parentFile?.mkdirs()
        val draft = File(file.path + ".new")
        draft.writeText(json.encodeToString(serializer, value))
        Files.move(draft.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }
}

/** Незнакомые поля остаются от другой версии приложения, читать остальное они не мешают. */
private val json = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
}
