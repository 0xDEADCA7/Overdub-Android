package app.overdub.translation

/** Языки оригинала, которые понимает Яндекс. */
val SOURCE_LANGUAGES = listOf(
    "auto" to "Определить сам",
    "en" to "Английский",
    "ru" to "Русский",
    "zh" to "Китайский",
    "ko" to "Корейский",
    "ja" to "Японский",
    "de" to "Немецкий",
    "fr" to "Французский",
    "es" to "Испанский",
    "it" to "Итальянский",
    "ar" to "Арабский",
)

/** Языки, на которых Яндекс умеет озвучивать. */
val TARGET_LANGUAGES = listOf("ru" to "Русский", "en" to "Английский", "kk" to "Казахский")

/** Живые голоса Яндекс делает только для перевода на русский. */
fun isLivelySupported(to: String) = to == "ru"
