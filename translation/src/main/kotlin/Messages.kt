package app.overdub.translation

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

// Сообщения протокола. Поля со значением по умолчанию не отправляются, как и принято в protobuf.

@Serializable
internal class SessionRequest(
    @ProtoNumber(1) val uuid: String,
    @ProtoNumber(2) val module: String,
)

@Serializable
internal class SessionResponse(
    @ProtoNumber(1) val secretKey: String = "",
    @ProtoNumber(2) val expires: Int = 0,
)

@Serializable
internal class TranslationRequest(
    @ProtoNumber(3) val url: String,
    @ProtoNumber(5) val firstRequest: Boolean,
    @ProtoNumber(6) val duration: Double,
    @ProtoNumber(7) val unknown0: Boolean,
    @ProtoNumber(8) val language: String,
    @ProtoNumber(9) val forceSourceLang: Boolean = false,
    @ProtoNumber(14) val responseLanguage: String,
    @ProtoNumber(15) val unknown2: Boolean,
    @ProtoNumber(16) val configVersion: Int,
    @ProtoNumber(18) val useLivelyVoice: Boolean = false,
)

@Serializable
internal class TranslationResponse(
    @ProtoNumber(1) val url: String? = null,
    @ProtoNumber(4) val status: Int = 0,
    @ProtoNumber(5) val remainingTime: Int? = null,
    @ProtoNumber(9) val message: String? = null,
    @ProtoNumber(10) val isLivelyVoice: Boolean = false,
)

@Serializable
internal class SubtitlesRequest(
    @ProtoNumber(1) val url: String,
    @ProtoNumber(2) val language: String,
)

@Serializable
internal class SubtitlesResponse(
    @ProtoNumber(1) val waiting: Boolean = false,
    @ProtoNumber(2) val tracks: List<SubtitleTrack> = emptyList(),
)

@Serializable
class SubtitleTrack(
    @ProtoNumber(4) val translatedLanguage: String = "",
    @ProtoNumber(5) val translatedUrl: String = "",
)
