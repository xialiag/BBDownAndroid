package com.bbdown.app.ui

import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache

/**
 * 图片加载器：显式配置内存 + 磁盘缓存。
 *
 * 为什么必须显式配：
 *  - B 站封面/头像的响应头带 `Cache-Control: no-cache`，Coil 默认尊重它 → 每次都重新下载。
 *    必须 respectCacheHeaders(false) 才能命中缓存。
 *  - 默认磁盘缓存上限较大但未按图片尺寸优化，这里按 B 站图片实际大小（几十 KB）设为 64MB。
 *  - 开启 crossfade，避免图片从无到有的白闪。
 */
class BBDownImageLoaderFactory : ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(BBDownApp.instance)
            .memoryCache {
                MemoryCache.Builder(BBDownApp.instance)
                    .maxSizePercent(0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(BBDownApp.instance.cacheDir.resolve("image_cache"))
                    .maxSizeBytes(64L * 1024 * 1024)
                    .build()
            }
            .respectCacheHeaders(false)
            .crossfade(180)
            .build()
}
