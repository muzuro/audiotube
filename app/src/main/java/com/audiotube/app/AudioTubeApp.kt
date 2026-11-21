package com.audiotube.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.audiotube.app.data.Network
import com.audiotube.app.data.OkHttpDownloader
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.Localization
import java.util.Locale

class AudioTubeApp : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        NewPipe.init(
            OkHttpDownloader.getInstance(),
            Localization.fromLocale(Locale.getDefault())
        )
    }

    // Обложки грузим тем же клиентом, что и остальное — через общий прокси
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .okHttpClient(Network.client())
            .crossfade(true)
            .build()
}
