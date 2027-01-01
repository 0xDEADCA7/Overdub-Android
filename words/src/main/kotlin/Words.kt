package app.overdub.words

enum class Lang { Ru, En }

/** Язык приложения. Надписи в коде русские, английские берутся из [ENGLISH]. */
@Volatile
var lang = Lang.Ru

/** Надпись на выбранном языке, значения встают на места `{}`. То, чего нет в словаре, остаётся как есть. */
fun tr(russian: String, vararg values: Any?): String {
    val pieces = (if (lang == Lang.En) ENGLISH[russian] ?: russian else russian).split("{}")
    return pieces.first() + pieces.drop(1).zip(values).joinToString("") { (piece, value) -> "$value$piece" }
}
