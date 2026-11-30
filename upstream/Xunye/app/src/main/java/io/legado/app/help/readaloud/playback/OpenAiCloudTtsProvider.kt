package io.legado.app.help.readaloud.playback

import io.legado.app.R
import io.legado.app.domain.model.readaloud.CloudTtsAudio
import io.legado.app.domain.model.readaloud.CloudTtsEngine
import io.legado.app.domain.model.readaloud.CloudTtsProviderType
import io.legado.app.domain.model.readaloud.CloudTtsSynthesisRequest
import io.legado.app.domain.model.readaloud.CloudTtsVoiceDescriptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import splitties.init.appCtx

internal class OpenAiCloudTtsProvider : CloudTtsProvider {
    override val type = CloudTtsProviderType.OpenAiSpeech

    override fun fetchVoices(engine: CloudTtsEngine): List<CloudTtsVoiceDescriptor> =
        VOICES.map { CloudTtsVoiceDescriptor(it, it.replaceFirstChar(Char::uppercase)) }

    override fun synthesize(
        engine: CloudTtsEngine,
        request: CloudTtsSynthesisRequest,
    ): CloudTtsAudio {
        require(engine.apiKey.isNotBlank()) {
            appCtx.getString(R.string.x_readaloud_openai_key_required)
        }
        require(engine.model.isNotBlank()) {
            appCtx.getString(R.string.x_readaloud_openai_model_required)
        }
        require(request.voiceId.isNotBlank()) {
            appCtx.getString(R.string.x_readaloud_openai_voice_required)
        }
        require(request.speed.isFinite() && request.speed in 0.25f..4f) {
            appCtx.getString(R.string.x_readaloud_openai_speed_range)
        }
        val format = request.format.lowercase()
        require(format in FORMATS) {
            appCtx.getString(R.string.x_readaloud_openai_format_unsupported, format)
        }
        val instructions = listOfNotNull(
            request.style.takeIf(String::isNotBlank),
            request.instructions.takeIf(String::isNotBlank),
        ).joinToString(" ")
        val body = JSONObject().apply {
            put("model", engine.model)
            put("input", request.text)
            if (request.voiceId.startsWith("voice_")) {
                put("voice", JSONObject().put("id", request.voiceId))
            } else {
                put("voice", request.voiceId)
            }
            put("response_format", format)
            put("speed", request.speed)
            if (instructions.isNotBlank() && !engine.model.startsWith("tts-1")) {
                put("instructions", instructions)
            }
        }
        val baseUrl = engine.baseUrl.ifBlank { DEFAULT_BASE_URL }.trimEnd('/')
        val endpoint = if (baseUrl.endsWith("/audio/speech")) baseUrl else "$baseUrl/audio/speech"
        val httpRequest = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer ${engine.apiKey}")
            .header("Content-Type", "application/json")
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        return cloudTtsHttpClient.newCall(httpRequest).execute().use { response ->
            val bytes = response.requireCloudTtsSuccessful("OpenAI TTS").body.bytes()
            require(bytes.isNotEmpty()) {
                appCtx.getString(R.string.x_readaloud_openai_no_audio)
            }
            CloudTtsAudio(bytes, format)
        }
    }

    private companion object {
        const val DEFAULT_BASE_URL = "https://api.openai.com/v1"
        val JSON_MEDIA_TYPE = "application/json".toMediaType()
        val FORMATS = setOf("mp3", "opus", "aac", "flac", "wav", "pcm")
        val VOICES = listOf(
            "alloy", "ash", "ballad", "coral", "echo", "fable", "nova", "onyx",
            "sage", "shimmer", "verse", "marin", "cedar",
        )
    }
}
