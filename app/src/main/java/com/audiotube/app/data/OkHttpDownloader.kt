package com.audiotube.app.data

import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.IOException

/**
 * Реализация Downloader'а для NewPipe Extractor.
 * Использует общий клиент [Network], поэтому извлечение метаданных
 * и аудиопотока идёт через тот же прокси, что и воспроизведение.
 */
class OkHttpDownloader private constructor() : Downloader() {

    companion object {
        @Volatile
        private var instance: OkHttpDownloader? = null

        fun getInstance(): OkHttpDownloader =
            instance ?: OkHttpDownloader().also { instance = it }
    }

    @Throws(IOException::class, ReCaptchaException::class)
    override fun execute(request: Request): Response {
        val body = request.dataToSend()?.let { it.toRequestBody(null) }
        val builder = okhttp3.Request.Builder()
            .method(request.httpMethod(), body)
            .url(request.url())

        val languageTag = request.localization()?.localizationCode
        if (languageTag != null) {
            builder.addHeader("Accept-Language", languageTag)
        }

        request.headers().forEach { (name, values) ->
            values.forEach { builder.addHeader(name, it) }
        }

        Network.client().newCall(builder.build()).execute().use { response ->
            if (response.code == 429) {
                throw ReCaptchaException("reCaptcha Challenge requested", request.url())
            }
            val responseBody = response.body?.string() ?: ""
            return Response(
                response.code,
                response.message,
                response.headers.toMultimap(),
                responseBody,
                response.request.url.toString()
            )
        }
    }
}
