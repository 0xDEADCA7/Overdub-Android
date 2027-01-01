package app.overdub.engine

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import app.overdub.storage.Source
import app.overdub.words.tr
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * Файлы, которыми поделились из других приложений.
 *
 * Доступ к ним Android даёт ненадолго, а очередь и история живут дольше, поэтому нужна своя копия.
 */
class Shared(private val context: Context) {
    private val folder = File(context.filesDir, "shared")

    /** Вызывать не из главного потока. */
    fun copy(file: Uri): Source.File {
        // Иначе чужое приложение могло бы подсунуть наш собственный файл, например вход в Яндекс, и он ушёл бы на хостинг.
        if (file.scheme != ContentResolver.SCHEME_CONTENT) throw IOException(tr("Это приложение не даёт прочитать файл"))
        val (name, size) = describe(context, file)
        folder.mkdirs()
        if (size > folder.usableSpace) throw IOException(tr("На телефоне не хватает места для копии файла"))
        val copy = File(folder, UUID.randomUUID().toString())
        try {
            val input = context.contentResolver.openInputStream(file) ?: throw IOException(tr("Файл не открылся"))
            input.use { copy.outputStream().use(it::copyTo) }
        } catch (error: Exception) {
            copy.delete()
            throw error
        }
        return Source.File(Uri.fromFile(copy).toString(), name)
    }

    /** Удаляет копии, которые больше никому не нужны. Чужие файлы не трогает. */
    fun sweep(used: List<Source>) {
        val names = used.mapNotNull { (it as? Source.File)?.uri?.let(Uri::parse)?.lastPathSegment }.toSet()
        folder.listFiles()?.filter { it.name !in names }?.forEach(File::delete)
    }

    fun remove(source: Source) {
        val path = (source as? Source.File)?.uri?.let(Uri::parse)?.takeIf { it.scheme == ContentResolver.SCHEME_FILE }?.path ?: return
        File(path).takeIf { it.parentFile == folder }?.delete()
    }
}

/** Имя и размер файла. Размер бывает неизвестен, тогда он ноль. */
internal fun describe(context: Context, file: Uri): Pair<String, Long> =
    context.contentResolver.query(file, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
        ?.use { if (it.moveToFirst()) (it.getString(0) ?: tr("Файл")) to it.getLong(1) else null }
        ?: (tr("Файл") to 0L)
