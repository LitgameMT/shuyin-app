package com.baijiu.shuyin

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.baijiu.shuyin.data.ShuyinCacheManager
import com.baijiu.shuyin.data.ShuyinDownloadManager

class ShuyinApp : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        ShuyinCacheManager.init(this)
        ShuyinDownloadManager.init(this)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(ShuyinCacheManager.imageCacheDir(this))
                    .maxSizeBytes(200L * 1024 * 1024) // 200 MB 图片与封面持久缓存
                    .build()
            }
            // 忽略抖音/B站 CDN 短过期头，确保历史消息封面与头像长期秒开
            .respectCacheHeaders(false)
            .crossfade(true)
            .build()
    }
}
