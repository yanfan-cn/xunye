package io.legado.app.help.readaloud.playback

import android.util.Base64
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
import kotlin.uuid.Uuid

internal class VolcengineCloudTtsProvider : CloudTtsProvider {
    override val type = CloudTtsProviderType.Volcengine

    override fun fetchVoices(engine: CloudTtsEngine): List<CloudTtsVoiceDescriptor> = BUILT_IN_VOICES

    override fun synthesize(
        engine: CloudTtsEngine,
        request: CloudTtsSynthesisRequest,
    ): CloudTtsAudio {
        require(engine.appId.isNotBlank()) {
            appCtx.getString(R.string.x_readaloud_volc_app_id_required)
        }
        require(engine.apiKey.isNotBlank()) {
            appCtx.getString(R.string.x_readaloud_volc_access_token_required)
        }
        require(request.speed.isFinite() && request.speed in 0.2f..3f) {
            appCtx.getString(R.string.x_readaloud_volc_speed_range)
        }
        require(request.pitch.isFinite() && request.pitch in 0.1f..3f) {
            appCtx.getString(R.string.x_readaloud_volc_pitch_range)
        }
        require(request.volume.isFinite() && request.volume in 0.1f..3f) {
            appCtx.getString(R.string.x_readaloud_volc_volume_range)
        }
        val format = request.format.lowercase()
        require(format in FORMATS) {
            appCtx.getString(R.string.x_readaloud_volc_format_unsupported, format)
        }
        val options = runCatching { JSONObject(engine.optionsJson) }.getOrElse { JSONObject() }
        val body = JSONObject().apply {
            put("app", JSONObject()
                .put("appid", engine.appId)
                .put("token", engine.apiKey)
                .put("cluster", options.optString("cluster", "volcano_tts")))
            put("user", JSONObject().put("uid", options.optString("uid", "legado")))
            put("audio", JSONObject()
                .put("voice_type", request.voiceId)
                .put("encoding", format)
                .put("speed_ratio", request.speed)
                .put("volume_ratio", request.volume)
                .put("pitch_ratio", request.pitch)
                .apply { if (request.style.isNotBlank()) put("emotion", request.style) })
            put("request", JSONObject()
                .put("reqid", Uuid.random().toString())
                .put("text", request.text)
                .put("text_type", "plain")
                .put("operation", "query"))
        }
        val httpRequest = Request.Builder()
            .url(engine.baseUrl.ifBlank { DEFAULT_ENDPOINT })
            .header("Authorization", "Bearer;${engine.apiKey}")
            .header("Content-Type", "application/json")
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        return cloudTtsHttpClient.newCall(httpRequest).execute().use { response ->
            val json = JSONObject(
                response.requireCloudTtsSuccessful(
                    appCtx.getString(R.string.x_readaloud_provider_volcengine)
                ).body.string()
            )
            val code = json.optInt("code")
            require(code == 0 || code == 3000) {
                appCtx.getString(
                    R.string.x_readaloud_volc_request_failed,
                    code,
                    json.optString("message"),
                )
            }
            val data = json.optString("data")
            require(data.isNotBlank()) {
                appCtx.getString(R.string.x_readaloud_volc_no_audio)
            }
            CloudTtsAudio(Base64.decode(data, Base64.DEFAULT), format)
        }
    }

    private companion object {
        const val DEFAULT_ENDPOINT = "https://openspeech.bytedance.com/api/v1/tts"
        val JSON_MEDIA_TYPE = "application/json".toMediaType()
        val FORMATS = setOf("mp3", "ogg_opus", "wav", "pcm")
        val BUILT_IN_VOICES = listOf(
            CloudTtsVoiceDescriptor(
                "BV001_streaming",
                appCtx.getString(R.string.x_readaloud_volc_voice_general_female),
                "zh-CN",
                "Female",
            ),
            CloudTtsVoiceDescriptor(
                "BV002_streaming",
                appCtx.getString(R.string.x_readaloud_volc_voice_general_male),
                "zh-CN",
                "Male",
            ),
            CloudTtsVoiceDescriptor("BV700_streaming", "灿灿", "zh-CN", "Female"),
            CloudTtsVoiceDescriptor("BV701_streaming", "擎苍", "zh-CN", "Male"),
        )
    }
}
