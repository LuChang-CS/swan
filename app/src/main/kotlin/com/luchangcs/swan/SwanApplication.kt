package com.luchangcs.swan

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import com.luchangcs.swan.core.data.artwork.SongArtworkFetcher
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class SwanApplication : Application(), SingletonImageLoader.Factory {
    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components {
            add(SongArtworkFetcher.Factory(this@SwanApplication))
            add(SongArtworkFetcher.ArtworkKeyer)
        }
        .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.2).build() }
        .build()
}
