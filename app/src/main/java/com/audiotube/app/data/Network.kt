package com.audiotube.app.data

import android.os.Build
import com.audiotube.app.BuildConfig
import okhttp3.OkHttpClient
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit

/**
 * Единый HTTP-клиент приложения: используется и NewPipe Extractor'ом,
 * и ExoPlayer (OkHttpDataSource), и загрузкой обложек.
 *
 * В debug-сборке НА ЭМУЛЯТОРЕ трафик идёт через xray-прокси на хост-машине
 * (10.0.2.2 — localhost Mac изнутри эмулятора), потому что видеохостинг напрямую
 * из этой сети недоступен. На реальном устройстве прокси выключен:
 * там трафик заворачивается на уровне системы (v2rayNG per-app VPN).
 */
object Network {

    private const val EMULATOR_PROXY_HOST = "10.0.2.2"
    private const val EMULATOR_PROXY_PORT = 10808

    @Volatile
    private var client: OkHttpClient? = null

    fun client(): OkHttpClient = client ?: buildClient().also { client = it }

    private fun buildClient(): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
        if (BuildConfig.DEBUG && isEmulator()) {
            builder.proxy(
                Proxy(Proxy.Type.HTTP, InetSocketAddress(EMULATOR_PROXY_HOST, EMULATOR_PROXY_PORT))
            )
        }
        return builder.build()
    }

    private fun isEmulator(): Boolean =
        Build.FINGERPRINT.contains("generic") ||
            Build.FINGERPRINT.contains("emulator") ||
            Build.MODEL.contains("Emulator") ||
            Build.MODEL.contains("sdk_g") ||
            Build.PRODUCT.contains("sdk") ||
            Build.PRODUCT.contains("emu") ||
            Build.HARDWARE.contains("ranchu") ||
            Build.HARDWARE.contains("vbox")
}
