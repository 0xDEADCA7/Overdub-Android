package app.overdub.translation

import okhttp3.Credentials

/**
 * Читает команду загрузки файла из описания API хостинга:
 * `curl -F "reqtype=fileupload" -F "fileToUpload=@cat.mp4" https://catbox.moe/user/api.php`.
 *
 * Пусто, если в ней нет адреса с https или файла. Один адрес без команды тоже подходит.
 */
fun parseCurl(text: String): Hosting? {
    // Длинную команду переносят на новую строку обратной чертой.
    val words = WORD.findAll(text.replace(Regex("\\\\\\s"), " ")).map { word -> word.value.replace(QUOTED) { it.groupValues[1] + it.groupValues[2] } }.toList()
    val address = words.find { it.startsWith("https://") } ?: return null
    val (files, fields) = words.after('F', "--form", "--form-string").map { it.cut('=') }.partition { it.value.startsWith("@") }
    val file = if (words.size == 1) "file" else files.singleOrNull()?.name ?: return null
    val headers = words.after('H', "--header").map { it.cut(':') } +
        words.after('b', "--cookie").map { Param(COOKIE, it) } +
        words.after('u', "--user").map { Param(KEY, Credentials.basic(it.substringBefore(':'), it.substringAfter(':', ""))) }
    return Hosting("", "", address, file, fields, headers).takeIf(Hosting::isReady)
}

/** Та же загрузка командой, которую поймёт и [parseCurl], и консоль. */
fun Hosting.toCurl(): String {
    val parts = headers.map { "-H " + quote("${it.name}: ${it.value}") } + fields.map { "-F " + quote("${it.name}=${it.value}") }
    return (listOf("curl") + parts + "-F ${quote("$file=@file.mp4")}" + address).joinToString(" ")
}

/** Заголовки, у которых в конструкторе есть свои поля. */
const val KEY = "Authorization"
const val COOKIE = "Cookie"

/** Значения ключа [short]: он бывает отдельно, слитно со значением и после ключей без значений, как в `-sF`. */
private fun List<String>.after(short: Char, vararg long: String) = mapIndexedNotNull { index, word ->
    val value = if (word in long) "" else Regex("-[sSLfkivgN#]*$short(.*)").matchEntire(word)?.groupValues?.get(1)
    value?.ifEmpty { getOrNull(index + 1) }
}

private fun String.cut(by: Char) = Param(substringBefore(by).trim(), substringAfter(by, "").trim())

private fun quote(text: String) = if ('"' in text) "'$text'" else "\"$text\""

private val QUOTED = Regex("\"([^\"]*)\"|'([^']*)'")
private val WORD = Regex("(?:\"[^\"]*\"|'[^']*'|[^\\s\"'])+")
