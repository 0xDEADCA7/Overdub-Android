package app.overdub.engine

import android.content.Context
import android.net.Uri
import app.overdub.Network
import app.overdub.playback.Export
import app.overdub.playback.Media
import app.overdub.playback.Mixer
import app.overdub.playback.VoiceTrack
import app.overdub.storage.Entry
import app.overdub.storage.Options
import app.overdub.storage.Prefs
import app.overdub.storage.Source
import app.overdub.storage.Stream
import app.overdub.translation.Order
import app.overdub.translation.Hosting
import app.overdub.translation.Stage
import app.overdub.translation.Translator
import app.overdub.translation.Uploader
import app.overdub.translation.Yandex
import app.overdub.words.tr
import app.overdub.youtube.YouTube
import app.overdub.youtube.fetch
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

class Translated(val title: String, val stream: Stream, val subtitles: String?, val warning: String?)

/** Одна работа от начала до конца: перевести запись или сохранить готовую. Об очереди и экранах здесь не знают. */
class Work(private val context: Context, private val network: Network, private val youtube: YouTube) {
    private val translator = Translator(Yandex(network.http), Uploader(network.http))
    private val export = Export(context)
    private val root = File(context.cacheDir, "work")

    init {
        // Остатки прошлого запуска, если его прервали.
        root.deleteRecursively()
    }

    suspend fun translate(source: Source, options: Options, token: String?, hosting: Hosting, onTitle: (String) -> Unit, onStage: (Progress) -> Unit): Translated =
        inFolder { folder ->
            val order = Order(options.from, options.to, hosting, token.takeIf { options.lively })
            val report = { stage: Stage -> onStage(Progress.of(stage)) }
            val sound = File(folder, "sound.mp4")
            val title: String
            val tracks: List<String>
            val voice = when (source) {
                is Source.Link -> {
                    report(Stage.Opening)
                    val video = runInterruptible(Dispatchers.IO) { youtube.open(source.address) }
                    title = video.title
                    tracks = listOfNotNull(video.picture, video.sound)
                    onTitle(title)
                    translator.voice(video.page, video.duration, order, {
                        if (!sound.exists()) download(video.sound ?: video.picture, sound) { report(Stage.Downloading(it)) }
                        sound
                    }, report)
                }
                is Source.File -> {
                    report(Stage.Preparing(0f))
                    val file = Uri.parse(source.uri)
                    val media = runInterruptible(Dispatchers.IO) { Media.of(context, file) }
                    title = source.name
                    tracks = listOf(source.uri)
                    translator.voice(null, media.duration, order, {
                        if (!sound.exists()) export.sound(file, sound) { report(Stage.Preparing(it)) }
                        sound
                    }, report)
                }
            }
            val warnings = mutableListOf<String>()
            if (options.lively && !voice.lively) warnings += tr("Живых голосов для этой записи нет, озвучено обычными")
            val subtitles = if (options.subtitles) {
                try {
                    translator.subtitles(voice.link, order, report)
                } catch (error: Exception) {
                    if (isCancelled()) throw error
                    warnings += tr("Без субтитров: {}", explain(error))
                    null
                }
            } else {
                null
            }
            Translated(title, Stream(tracks, voice.address, System.currentTimeMillis()), subtitles, warnings.joinToString("; ").ifEmpty { null })
        }

    /** Озвучка для плеера. Лежит в кэше, пока её не закроют. */
    suspend fun voice(address: String): VoiceTrack {
        val folder = File(root, "voice-${System.nanoTime()}").apply { mkdirs() }
        return runInterruptible(Dispatchers.IO) { VoiceTrack(fetch(network.http, address, File(folder, "voice.mp3")), File(folder, "voice.pcm")) }
    }

    /** Сохраняет ролик с уже сведённым звуком в папку из настроек и возвращает его адрес. */
    suspend fun save(entry: Entry, stream: Stream, subtitles: String?, prefs: Prefs, onStage: (Progress) -> Unit): Uri = inFolder { folder ->
        val downloading = { part: Float -> onStage(Progress(tr("Скачиваю ролик"), part)) }
        downloading(0f)
        val picture: Uri?
        val sound: Uri
        when (val source = entry.source) {
            is Source.Link -> {
                // Для просмотра картинка нужна одна, а для файла качество выбирают в настройках.
                val video = runInterruptible(Dispatchers.IO) { youtube.open(source.address, prefs.quality) }
                val whole = File(folder, "picture.mp4")
                download(video.picture, whole) { downloading(it * PICTURE) }
                picture = Uri.fromFile(whole)
                sound = video.sound?.let { address ->
                    val file = File(folder, "sound.mp4")
                    download(address, file) { downloading(PICTURE + it * (1 - PICTURE)) }
                    Uri.fromFile(file)
                } ?: picture
            }
            is Source.File -> {
                sound = Uri.parse(source.uri)
                picture = sound.takeIf { runInterruptible(Dispatchers.IO) { Media.of(context, sound) }.hasPicture }
            }
        }
        val result = File(folder, "result.mp4")
        val voice = VoiceTrack(File(folder, "voice.mp3").also { download(stream.voice, it) {} }, File(folder, "voice.pcm"))
        voice.use {
            runInterruptible(Dispatchers.IO) { voice.decode { onStage(Progress(tr("Готовлю озвучку"), it)) } }
            onStage(Progress(tr("Свожу звук"), 0f))
            val mixer = Mixer(voice)
            mixer.original = entry.options.volume
            mixer.ducked = prefs.ducked
            export.video(picture, sound, mixer, result) { onStage(Progress(tr("Свожу звук"), it)) }
        }
        val name = "${fileName(entry.title.substringBeforeLast(".").takeIf { entry.source is Source.File } ?: entry.title)}.${entry.options.to}"
        runInterruptible(Dispatchers.IO) {
            val target = Shelf(context, prefs.folder)
            val saved = if (picture != null) target.put(result, "$name.mp4", "video/mp4") else target.put(result, "$name.m4a", "audio/mp4")
            if (subtitles != null) {
                target.put(File(folder, "words.srt").apply { writeText(subtitles) }, "$name.srt", "application/x-subrip")
            }
            saved
        }
    }

    private suspend fun download(address: String, target: File, onProgress: (Float) -> Unit) {
        runInterruptible(Dispatchers.IO) { fetch(network.http, address, target, onProgress) }
    }

    private suspend fun <T> inFolder(work: suspend (File) -> T): T {
        val folder = File(root, "job-${System.nanoTime()}")
        if (!folder.mkdirs()) throw IOException(tr("На телефоне не хватает места"))
        try {
            return work(folder)
        } finally {
            folder.deleteRecursively()
        }
    }
}

/** Название ролика в виде, который примет любая файловая система. */
internal fun fileName(title: String): String = title
    .map { if (it.isISOControl() || it in "<>:\"/\\|?*") ' ' else it }.joinToString("")
    .split(' ').filter(String::isNotEmpty).joinToString(" ")
    .take(100).trim(' ', '.')
    .ifEmpty { tr("Ролик") }

/** Какую часть скачивания занимает картинка, остальное звук. */
private const val PICTURE = 0.93f
