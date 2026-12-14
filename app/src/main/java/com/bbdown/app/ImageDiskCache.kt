package com.bbdown.app

import android.content.Context
import com.bbdown.app.core.Logger
import java.io.File
import java.security.MessageDigest

/**
 * 封面/头像图片的磁盘缓存。
 *
 * 背景：WebView 版封面统一走 `AndroidBridge.fetchImage` 取 base64 再转 blob URL，
 * JS 侧的 `_imgCache` 只有内存 LRU（80 条），进程重启即全部失效 → 每次冷启动
 * 都要把整屏封面重新下载一遍（账号页关注列表 50 个头像 + 收藏夹卡片尤其明显）。
 *
 * 这里按 URL 的 SHA-1 落盘，命中直接返回字节，避免重复网络请求。
 * 放在 cacheDir（可被系统在低存储时回收），并受 [MAX_BYTES] 容量上限约束，
 * 超限时按 lastModified 淘汰最旧文件。
 */
object ImageDiskCache {
    private const val DIR_NAME = "imgcache"
    private const val MAX_BYTES = 64L * 1024 * 1024   // 64MB
    private const val TTL_MS = 7L * 24 * 3600 * 1000  // 7 天
    /** 每次写入后最多做一次容量检查（避免每张图都遍历目录） */
    private const val TRIM_INTERVAL_MS = 60_000L
    /** 单张图入库上限：超过不缓存（既占空间又慢，缩略图正常 < 256KB） */
    private const val MAX_ENTRY_BYTES = 2L * 1024 * 1024
    /** 淘汰目标：压到 80% 而不是刚好等于上限，避免每次写入都触发遍历 */
    private const val TRIM_TARGET = (MAX_BYTES * 8 / 10)
    @Volatile private var lastTrimAt = 0L
    private val trimLock = Any()

    @Volatile private var dir: File? = null

    /** 缓存子目录名（供缓存统计时排除，避免与 WebView 缓存重复计数） */
    fun dirName(): String = DIR_NAME

    fun init(context: Context) {
        if (dir != null) return
        synchronized(this) {
            if (dir != null) return
            val d = File(context.cacheDir, DIR_NAME)
            if (!d.exists()) d.mkdirs()
            dir = d
            Logger.i("ImageDiskCache", "缓存目录: ${d.absolutePath}")
        }
    }

    private fun key(url: String): String {
        val md = MessageDigest.getInstance("SHA-1")
        val h = md.digest(url.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(h.size * 2)
        for (b in h) sb.append(String.format("%02x", b))
        return sb.toString()
    }

    /** 命中且未过期则返回字节，否则 null */
    fun get(url: String): ByteArray? {
        val d = dir ?: return null
        val f = File(d, key(url))
        if (!f.exists()) return null
        if (System.currentTimeMillis() - f.lastModified() > TTL_MS) {
            f.delete()
            return null
        }
        return try {
            val bytes = f.readBytes()
            if (bytes.isEmpty()) { f.delete(); null }   // 半文件（写入中断）直接丢弃
            else { f.setLastModified(System.currentTimeMillis()); bytes }
        } catch (e: Exception) {
            Logger.w("ImageDiskCache", "读取失败: ${e.message}")
            f.delete()
            null
        }
    }

    /** 写入缓存（失败静默：缓存不是关键路径） */
    fun put(url: String, bytes: ByteArray) {
        val d = dir ?: return
        if (bytes.isEmpty()) return
        if (bytes.size > MAX_ENTRY_BYTES) return   // 超大图不缓存（内存与磁盘双赢）
        try {
            val f = File(d, key(url))
            // 原子写：先写临时文件再 rename，避免并发写同一 key 产生半文件被 get 读到坏图
            val tmp = File(d, f.name + ".tmp" + Thread.currentThread().id)
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(f)) { tmp.delete(); f.writeBytes(bytes) }
            maybeTrim(d)
        } catch (e: Exception) {
            Logger.w("ImageDiskCache", "写入失败: ${e.message}")
        }
    }

    /** 容量超限时按最久未使用淘汰（压到 80%，并至少保留最近 20 个文件） */
    private fun maybeTrim(d: File) {
        if (System.currentTimeMillis() - lastTrimAt < TRIM_INTERVAL_MS) return
        synchronized(trimLock) {
            if (System.currentTimeMillis() - lastTrimAt < TRIM_INTERVAL_MS) return
            lastTrimAt = System.currentTimeMillis()
        }
        try {
            val all = d.listFiles()?.filter { it.isFile } ?: return
            // 清理孤儿临时文件（进程被杀留下的 .tmp<tid>），避免长期堆积
            val cutoff = System.currentTimeMillis() - 60_000L
            all.filter { it.name.contains(".tmp") && it.lastModified() < cutoff }.forEach { it.delete() }
            val files = all.filter { !it.name.contains(".tmp") }
            var total = files.sumOf { it.length() }
            // 入口阈值 90%：避免一次写入刚过 100% 就被砍到 80% 而丢弃大量新鲜数据
            if (total <= MAX_BYTES * 9 / 10) return
            // 从最旧开始删，但保留最近 20 个（否则刚写入的缩略图也可能被删，命中率归零）
            val sorted = files.sortedBy { it.lastModified() }
            val keepNewest = 20
            val candidates = if (sorted.size > keepNewest) sorted.dropLast(keepNewest) else emptyList()
            for (f in candidates) {
                if (total <= TRIM_TARGET) break
                val len = f.length()
                if (f.delete()) total -= len
            }
            Logger.i("ImageDiskCache", "超限淘汰完成，剩余 ${total / 1024} KB")
        } catch (e: Exception) {
            Logger.w("ImageDiskCache", "淘汰失败: ${e.message}")
        }
    }

    /** 清空缓存，返回释放的字节数 */
    fun clear(): Long {
        val d = dir ?: return 0
        var cleared = 0L
        try {
            d.listFiles()?.forEach { f ->
                if (f.isFile) { cleared += f.length(); f.delete() }
            }
        } catch (e: Exception) {
            Logger.w("ImageDiskCache", "清空失败: ${e.message}")
        }
        lastTrimAt = 0L
        return cleared
    }

    /** 当前占用字节数 */
    fun size(): Long = dir?.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
}
