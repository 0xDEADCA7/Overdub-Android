package app.overdub.engine

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import app.overdub.words.tr
import java.io.File
import java.io.IOException

/** Папка для готовых роликов: выбранная в настройках или «Загрузки». Одинаковые имена система различает сама. */
class Shelf(private val context: Context, private val folder: String?) {
    private val files = context.contentResolver

    fun put(file: File, name: String, type: String): Uri {
        val target = if (folder == null) downloads(name, type) else chosen(folder, name, type)
        try {
            val output = files.openOutputStream(target) ?: throw IOException(tr("Файл не записался"))
            output.use { file.inputStream().use { input -> input.copyTo(it) } }
            if (folder == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                files.update(target, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            }
            return target
        } catch (error: Exception) {
            // Файл создали мы сами, значит и недописанный наш.
            runCatching { if (folder == null) files.delete(target, null, null) else DocumentsContract.deleteDocument(files, target) }
            throw error
        }
    }

    private fun downloads(name: String, type: String): Uri {
        // До Android 10 в «Загрузки» пускают только с доступом ко всем файлам, а он приложению не нужен.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) throw IOException(tr("Выбери папку для роликов в настройках"))
        val about = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, type)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        return files.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, about) ?: throw IOException(tr("Файл не создался в «Загрузках»"))
    }

    private fun chosen(folder: String, name: String, type: String): Uri {
        val tree = Uri.parse(folder)
        val place = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        try {
            return DocumentsContract.createDocument(files, place, type, name) ?: throw IOException(tr("Файл не создался в выбранной папке"))
        } catch (error: SecurityException) {
            throw IOException(tr("Нет доступа к папке, выбери её в настройках заново"), error)
        } catch (error: IllegalArgumentException) {
            throw IOException(tr("Папки больше нет, выбери другую в настройках"), error)
        }
    }

    companion object {
        /** Вызывать не из главного потока. */
        fun exists(context: Context, file: String): Boolean = try {
            context.contentResolver.openFileDescriptor(Uri.parse(file), "r")?.use { true } ?: false
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }
}
