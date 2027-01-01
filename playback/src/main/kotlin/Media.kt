package app.overdub.playback

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import app.overdub.words.tr
import java.io.IOException

/** Что лежит в файле. Длительность в секундах. */
class Media(val duration: Double, val hasPicture: Boolean) {
    companion object {
        /** Вызывать не из главного потока. */
        fun of(context: Context, file: Uri): Media {
            val reader = MediaMetadataRetriever()
            try {
                reader.setDataSource(context, file)
                if (reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) != "yes") throw IOException(tr("В файле нет звука"))
                val duration = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
                if (duration <= 0) throw IOException(tr("Не удалось узнать длительность файла"))
                return Media(duration / 1000.0, reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes")
            } catch (error: RuntimeException) {
                // Так система сообщает и о чужом формате, и о пропавшем файле.
                throw IOException(tr("Файл не открылся: он удалён, или телефон не знает его формат"), error)
            } finally {
                reader.release()
            }
        }
    }
}
