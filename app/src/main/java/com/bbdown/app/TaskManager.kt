package com.bbdown.app

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import com.bbdown.app.core.DownloadEngine
import com.bbdown.app.core.DownloadTask
import com.bbdown.app.core.Http
import com.bbdown.app.core.Logger
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.ThreadFactory
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * 任务管理器：单例，维护全部下载任务并在后台线程池执行。
 * - 并行下载（已解除API限速限制），支持多任务同时执行
 * - 每个任务独立异常隔离，单任务失败不影响其他任务
 * - 内存压力检测：批量下载时自动降低线程数，防止 OOM 闪退
 * - 任务持久化：每次状态变更自动保存，应用退出后可恢复
 */
object TaskManager {
    private val tasks = ConcurrentHashMap<String, DownloadTask>()
    private val downloaders = ConcurrentHashMap<String, com.bbdown.app.core.MultiThreadDownloader>()
    // 全局递增序列号：确保批量下载按添加顺序执行，不因 createTime 精度不足而乱序
    private val seqCounter = AtomicLong(0)
    @Volatile var outputDir: File = File("/sdcard/Download/BBDown")
    /** 并行任务数（同时下载的文件数），由设置页「线程数」控制 */
    @Volatile var threads: Int = 8
    /** 单文件分片并发数：与并行任务数解耦。
     *  原来 threads 同时充当两者，8 个任务 × 8 分片 = 64 条并发连接，
     *  对 B 站 CDN 是重风控来源，也显著抬高内存与耗电。
     *  分片固定 4，总并发 ≈ 并行任务数 × 4，可控且仍能跑满带宽。 */
    val segmentThreads: Int get() = 4
    @Volatile var interTaskDelay: Int = 0  // 已禁用：任务间延迟（原防API风控，现已移除限制）
    // 并行下载线程池：核心线程 2 + 最大 16，allowCoreThreadTimeOut 回收空闲线程。
    // 关键修正：原来是 newFixedThreadPool(threads) 一次性固定，用户在设置页把线程数从 8 改成
    // 16/4 后线程池根本不变（改设置等于没改）。现在池容量是动态的，改设置立即生效。
    private val executor = java.util.concurrent.ThreadPoolExecutor(
        2, 16, 30L, TimeUnit.SECONDS,
        java.util.concurrent.LinkedBlockingQueue<Runnable>(),
        object : ThreadFactory {
            override fun newThread(r: Runnable): Thread {
                val t = Thread(r, "BBDown-DownloadWorker")
                t.isDaemon = false
                // 捕获工作线程未处理异常，写入崩溃日志，避免静默退出
                t.uncaughtExceptionHandler = Thread.UncaughtExceptionHandler { _, e ->
                    Logger.e("TaskManager", "下载工作线程未捕获异常", e)
                    try { TaskStore.save() } catch (_: Exception) {}
                }
                return t
            }
        }
    ).apply { allowCoreThreadTimeOut(true) }
    /** 正在执行的任务数：用于日志与 UI */
    private val runningTasks = AtomicInteger(0)
    /** 并行下载闸门：在「提交前」排队，绝不在工作线程内阻塞等待。
     *  曾把 wait 放进工作线程，导致等待者占满线程池、resume 路径绕过闸门、
     *  并发可短暂翻倍（正是本次降并发想避免的 OOM 场景）。 */
    private val slotGate = PendingGate()

    /** 提交一个下载作业：线性闸门保证同时下载数 ≤ getEffectiveThreads()（动态）。
     *  提交端排队，不占用线程池线程。 */
    private fun submitDownload(block: () -> Unit) {
        slotGate.submit({ getEffectiveThreads() }, {
            executor.execute {
                runningTasks.incrementAndGet()
                try { block() } finally {
                    runningTasks.decrementAndGet()
                    slotGate.release()
                }
            }
        })
    }
    /** 名额闸门：满足「正在跑 < limit」才交给线程池，否则挂起；release 时尝试放行下一个。 */
    private class PendingGate {
        private val lock = Object()
        private val queue = ArrayDeque<Pair<() -> Int, () -> Unit>>()
        private var running = 0

        fun submit(limit: () -> Int, action: () -> Unit) {
            synchronized(lock) {
                val lim = limit()
                if (running >= lim.coerceAtLeast(1)) {
                    // 有明确日志，避免用户看到"任务排队但从不开始"却无从排查
                    Logger.i("TaskManager", "并行任务已满($running/$lim)，排队等待：队列 ${queue.size + 1}")
                }
                queue.addLast(limit to action)
                drainLocked()
            }
        }

        fun release() {
            synchronized(lock) {
                if (running > 0) running--
                drainLocked()
            }
        }

        /** 线程数变化时也调用：让更宽松的 limit 立即生效 */
        fun poke() = synchronized(lock) { drainLocked() }

        private fun drainLocked() {
            while (queue.isNotEmpty()) {
                val head = queue.first()
                val limit = head.first().coerceAtLeast(1)
                if (running >= limit) break
                queue.removeFirst()
                running++
                try {
                    head.second()
                } catch (e: Throwable) {
                    // 派发失败必须回滚名额，否则闸门永久少一个槽
                    running--
                    Logger.e("TaskManager", "派发下载作业失败，名额已回滚", e)
                }
            }
        }
    }

    /** 线程数设置变化时调用：唤醒等待中的任务重新评估闸门 */
    fun onThreadsChanged() {
        slotGate.poke()
    }

    private var appContext: Context? = null
    private val pendingCount = AtomicInteger(0)

    // === 内存动态管理 ===
    /** 系统内存压力级别：0=正常, 1=偏低, 2=紧张, 3=危险, 4=临界 */
    @Volatile private var memPressureLevel = 0
    /** 应用是否在前台。用于区分 TRIM_MEMORY_UI_HIDDEN(20) 与 TRIM_MEMORY_RUNNING_LOW(20)——
     *  两者常量值相同，但 UI_HIDDEN 是切后台必发、与内存无关，必须忽略 */
    @Volatile private var appForeground = true
    /** 压力等级最后更新时间：Android 内存恢复后不会发回调，等级需按时间过期 */
    @Volatile private var memPressureTs = 0L
    /** 压力等级有效期：超过则视为已恢复（系统不再发回调） */
    private const val MEM_PRESSURE_TTL_MS = 60_000L
    /** JVM 堆内存使用率上限（超过则降低并发） */
    private const val HEAP_WARN_RATIO = 0.75f
    private const val HEAP_CRITICAL_RATIO = 0.90f

    val all: List<DownloadTask> get() = tasks.values.sortedByDescending { it.seq }

    /**
     * 是否存在未完成任务(排队/解析/下载/合并中)。
     * 前台服务的存活判定依据：只要还有任务未终结就不退出，
     * 避免批量下载时任务间切换的间隙导致服务被误停。
     */
    fun hasActiveTasks(): Boolean =
        tasks.values.any {
            it.status != DownloadTask.STATUS_DONE &&
                it.status != DownloadTask.STATUS_FAILED &&
                it.status != DownloadTask.STATUS_CANCELED
        }

    fun get(id: String): DownloadTask? = tasks[id]

    /** 初始化上下文（应用启动时调用），注册系统内存回调 + 申请堆内存增长 */
    fun init(context: Context) {
        appContext = context.applicationContext

        // 跟踪应用前台状态：用于区分 onTrimMemory 的 UI_HIDDEN(切后台) 与 RUNNING_LOW
        try {
            (appContext as? Application)?.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
                override fun onActivityResumed(activity: Activity) { appForeground = true }
                override fun onActivityPaused(activity: Activity) { appForeground = false }
                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
                override fun onActivityStarted(activity: Activity) {}
                override fun onActivityStopped(activity: Activity) {}
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
                override fun onActivityDestroyed(activity: Activity) {}
            })
        } catch (_: Exception) {}

        // 启动时打印堆内存限制，并尝试申请增长
        logHeapLimits("init")
        requestHeapGrowth("init")

        // 注册系统内存压力回调，实时响应 onTrimMemory
        try {
            context.applicationContext.registerComponentCallbacks(object : ComponentCallbacks2 {
                override fun onTrimMemory(level: Int) {
                    // 20 级 = UI_HIDDEN(切后台必发) 与 RUNNING_LOW 同值。后台收到 20 一律视为 UI_HIDDEN，
                    // 直接忽略（不覆盖已有等级、不刷新 TTL），下载由前台服务保护，真正的危机信号是 15/10 级
                    if (!appForeground && level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) return
                    memPressureLevel = when {
                        // 后台缓存 trim(40/60/80)：下载有前台服务保护，仅作参考
                        level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> 4
                        level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE -> 3
                        level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> 2
                        // 20=RUNNING_LOW：前台收到说明系统内存确实偏低；后台的 20 已在上方按 UI_HIDDEN 忽略
                        level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> 1
                        // 前台运行压力(15)：系统整体内存偏低
                        level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE -> 1
                        // 前台临界(10)：系统即将杀进程，真正需要降并发保活
                        level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> 2
                        else -> 0
                    }
                    memPressureTs = System.currentTimeMillis()
                    if (memPressureLevel >= 2) {
                        Logger.w("TaskManager", "系统内存压力回调: level=$level, 调整等级=$memPressureLevel")
                        System.gc()
                        // 内存紧张时尝试申请堆增长
                        requestHeapGrowth("onTrimMemory($level)")
                    }
                }
                override fun onConfigurationChanged(newConfig: Configuration) {}
                override fun onLowMemory() {
                    memPressureLevel = 4
                    memPressureTs = System.currentTimeMillis()
                    Logger.w("TaskManager", "系统低内存回调，强制GC + 申请堆增长")
                    System.gc()
                    requestHeapGrowth("onLowMemory")
                }
            })
        } catch (_: Exception) {}
    }

    /**
     * 通过 VMRuntime 申请 JVM 堆内存增长。
     * Android 的堆上限在启动时确定，但 VMRuntime.requestHeapGrowth() 可以
     * 向系统申请扩大上限（需要 largeHeap=true 配合）。
     * 通过反射调用隐藏 API，兼容所有 Android 版本。
     */
    private fun requestHeapGrowth(reason: String) {
        try {
            val vmRuntimeClass = Class.forName("dalvik.system.VMRuntime")
            val getRuntime = vmRuntimeClass.getMethod("getRuntime")
            val vmRuntime = getRuntime.invoke(null)
            val requestGrowth = vmRuntimeClass.getMethod("requestHeapGrowth")
            requestGrowth.invoke(vmRuntime)
            Logger.d("TaskManager", "[$reason] 已申请堆内存增长")
        } catch (_: Exception) {
            // 部分 ROM/Android 版本可能不支持此 API，静默忽略
        }
    }

    /** 打印当前 JVM 堆内存限制 */
    private fun logHeapLimits(reason: String) {
        try {
            val rt = Runtime.getRuntime()
            val maxMB = rt.maxMemory() / (1024 * 1024)
            val totalMB = rt.totalMemory() / (1024 * 1024)
            val freeMB = rt.freeMemory() / (1024 * 1024)
            val usedMB = totalMB - freeMB
            Logger.i("TaskManager", "[$reason] 堆内存: 已用=${usedMB}MB, 已分配=${totalMB}MB, 上限=${maxMB}MB")
        } catch (_: Exception) {}
    }

    fun add(task: DownloadTask): DownloadTask {
        // 去重：如果已存在相同 url + 分P cid 的未完成任务，跳过添加，直接返回已有任务。
        // 这解决了"分P视频重复添加导致任务堆积卡在等待"的问题：
        // 应用重启自动续传旧任务后，用户再次添加同一批分P时，重复任务会被跳过。
        val dupKey = task.dupKey()
        val existing = tasks.values.find {
            it.dupKey() == dupKey &&
            it.status != DownloadTask.STATUS_DONE &&
            it.status != DownloadTask.STATUS_CANCELED
        }
        if (existing != null) {
            Logger.i("TaskManager", "任务已存在，跳过重复添加: ${task.title} (已有任务 seq=${existing.seq}, status=${existing.status})")
            return existing
        }
        // 分配全局递增序列号，确保批量下载按添加顺序执行
        if (task.seq == 0L) task.seq = seqCounter.incrementAndGet()
        else if (task.seq > seqCounter.get()) seqCounter.set(task.seq)
        tasks[task.taskId] = task
        pendingCount.incrementAndGet()
        // 启动前台服务，防止后台下载被中断
        try { appContext?.let { DownloadService.start(it) } } catch (_: Exception) {}
        // 保存任务列表
        try { TaskStore.save() } catch (_: Exception) {}
        // 走统一闸门：同时下载数 ≤ 线程数（动态），提交端排队不占线程池
        submitDownload {
            try {
                // 执行前再次检查任务是否已被取消或暂停（可能在排队期间被删除/暂停）
                if (task.status == DownloadTask.STATUS_CANCELED) {
                    Logger.i("TaskManager", "任务已取消，跳过执行: ${task.title}")
                    return@submitDownload
                }
                if (task.status == DownloadTask.STATUS_PAUSED) {
                    Logger.i("TaskManager", "任务已暂停，跳过执行: ${task.title}")
                    return@submitDownload
                }
                Logger.i("TaskManager", "开始执行任务[seq=${task.seq}](thread=${Thread.currentThread().name}): ${task.title}")
                // 内存压力检测：综合系统内存+JVM堆+onTrimMemory 三层信号
                val effectiveThreads = getEffectiveThreads()
                if (effectiveThreads != threads) {
                    Logger.w("TaskManager", "内存压力：线程 ${threads}→${effectiveThreads} | ${getMemoryStatus()}")
                }
                // 分片并发与并行任务数解耦：单文件固定 segmentThreads 片，
                // 总连接数 ≈ 并行任务数 × 4，避免 8×8=64 条并发拖垮 CDN 并抬高内存
                DownloadEngine.execute(task, outputDir, segmentThreads.coerceAtMost(effectiveThreads))
            } catch (e: OutOfMemoryError) {
                Logger.e("TaskManager", "OOM(内存不足)导致任务失败: ${task.title}", e)
                // OOM 后先 GC + 申请堆增长，争取更多内存
                System.gc()
                requestHeapGrowth("OOM")
                logHeapLimits("OOM")
                if (task.status != DownloadTask.STATUS_CANCELED) {
                    task.status = DownloadTask.STATUS_FAILED
                    task.errorMsg = "内存不足(OOM)，请减少批量下载数量"
                }
            } catch (e: Throwable) {
                Logger.e("TaskManager", "任务执行异常(已隔离): ${task.title}", e)
                if (task.status != DownloadTask.STATUS_CANCELED) {
                    task.status = DownloadTask.STATUS_FAILED
                    task.errorMsg = e.message ?: e.javaClass.simpleName
                }
            } finally {
                // 确保下载器引用被清理，避免内存泄漏
                downloaders.remove(task.taskId)
                // 通知持久化层更新
                try { TaskStore.save() } catch (_: Exception) {}
                // 任务完成后更新前台服务状态
                val remaining = pendingCount.decrementAndGet()
                if (remaining <= 0) {
                    try { appContext?.let { DownloadService.update(it) } } catch (_: Exception) {}
                }
                // 批量任务间不主动 GC：ART 自适应 GC 更高效，手动调用会造成全局停顿导致 UI 卡顿
            }
        }
        return task
    }

    /**
     * 综合内存状态动态调整下载线程数，结合三层信号防止 OOM：
     * 1. 系统可用内存（ActivityManager）
     * 2. JVM 堆内存使用率（Runtime）
     * 3. 系统 onTrimMemory 回调压力等级
     *
     * 取三者中最保守的值：
     * - 任一信号到"危险"级别 → 最多 1 线程
     * - 任一信号到"紧张"级别 → 最多 2 线程
     * - 任一信号到"偏低"级别 → 最多 4 线程
     * - 全部正常 → 使用用户设定值
     */
    private fun getEffectiveThreads(): Int {
        var maxThreads = threads
        // 信号1：系统可用内存
        val ctx = appContext
        if (ctx != null) {
            try {
                val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                val memInfo = ActivityManager.MemoryInfo()
                am?.getMemoryInfo(memInfo)
                val availMB = memInfo.availMem / (1024 * 1024)
                val sysLimit = when {
                    availMB < 32 -> 1
                    availMB < 64 -> 2
                    availMB < 128 -> 4
                    availMB < 256 -> 6
                    else -> threads
                }
                maxThreads = maxThreads.coerceAtMost(sysLimit)
            } catch (_: Exception) {}
        }
        // 信号2：JVM 堆内存使用率
        try {
            val rt = Runtime.getRuntime()
            val maxHeap = rt.maxMemory()
            val usedHeap = rt.totalMemory() - rt.freeMemory()
            val heapRatio = usedHeap.toFloat() / maxHeap
            val heapLimit = when {
                heapRatio >= HEAP_CRITICAL_RATIO -> 1  // 堆使用 >90%：极危险
                heapRatio >= HEAP_WARN_RATIO -> 2      // 堆使用 >75%：偏高
                else -> threads
            }
            maxThreads = maxThreads.coerceAtMost(heapLimit)
        } catch (_: Exception) {}
        // 信号3：系统 onTrimMemory 压力等级
        // 注意：Android 内存恢复后不会发回调，等级必须在有效期内才生效，否则视为已恢复
        val trimLimit = if (System.currentTimeMillis() - memPressureTs < MEM_PRESSURE_TTL_MS) {
            when (memPressureLevel) {
                4 -> 1  // TRIM_MEMORY_COMPLETE：临界
                3 -> 1  // TRIM_MEMORY_MODERATE：危险
                2 -> 2  // TRIM_MEMORY_BACKGROUND：紧张
                1 -> 4  // TRIM_MEMORY_RUNNING_LOW：偏低
                else -> threads
            }
        } else threads
        maxThreads = maxThreads.coerceAtMost(trimLimit)
        val result = maxThreads.coerceAtLeast(1)
        // 压力解除后必须唤醒闸门里排队等待的任务：否则内存恢复、limit 变大，
        // 但只有 release()/改设置才会重新 drain，用户会看到「有任务但永远不开始」。
        if (result > lastGateLimit) {
            lastGateLimit = result
            slotGate.poke()
        } else if (result < lastGateLimit) {
            lastGateLimit = result
        }
        return result
    }

    /** 上次生效的闸门上限：用于检测「限制放宽」时主动唤醒排队任务 */
    @Volatile private var lastGateLimit: Int = 1

    /** 获取当前内存状态摘要（供日志和调试用） */
    fun getMemoryStatus(): String {
        val rt = Runtime.getRuntime()
        val maxHeap = rt.maxMemory() / (1024 * 1024)
        val usedHeap = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024)
        val heapRatio = String.format("%.0f%%", (usedHeap.toFloat() / maxHeap) * 100)
        val sysAvail = try {
            val am = appContext?.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)
            "${memInfo.availMem / (1024 * 1024)}MB"
        } catch (_: Exception) { "未知" }
        return "系统可用=$sysAvail, JVM堆=${usedHeap}MB/${maxHeap}MB($heapRatio), 压力等级=$memPressureLevel"
    }

    /** 注册下载器实例，用于取消时中断 */
    fun registerDownloader(taskId: String, downloader: com.bbdown.app.core.MultiThreadDownloader) {
        downloaders[taskId] = downloader
    }

    /** 暂停任务：中断当前下载器或阻止排队中的任务开始，标记状态为暂停（可恢复） */
    fun pause(id: String) {
        tasks[id]?.let { t ->
            if (t.isRunning) {
                // 正在下载/解析/合并中的任务：中断下载器
                val wasMuxing = t.status == DownloadTask.STATUS_MUXING
                t.status = DownloadTask.STATUS_PAUSED
                t.speed = 0
                downloaders[id]?.cancel()
                if (wasMuxing) com.bbdown.app.core.FFmpegMuxer.cancelCurrent()
            } else if (t.status == DownloadTask.STATUS_PENDING) {
                // 排队等待中的任务：直接标记暂停，executor 中的任务开始时会检查此状态
                t.status = DownloadTask.STATUS_PAUSED
                t.speed = 0
                Logger.i("TaskManager", "暂停排队中的任务: ${t.title}")
            }
            Unit
        }
        try { TaskStore.save() } catch (_: Exception) {}
    }

    /** 恢复暂停的任务：重新执行下载（支持断点续传） */
    fun resumePausedTask(task: DownloadTask): DownloadTask {
        task.status = DownloadTask.STATUS_PENDING
        task.errorMsg = ""
        task.speed = 0
        tasks[task.taskId] = task
        pendingCount.incrementAndGet()
        try { appContext?.let { DownloadService.start(it) } } catch (_: Exception) {}
        try { TaskStore.save() } catch (_: Exception) {}
        submitDownload {
            try {
                // 恢复前检查任务是否已被取消（可能在排队期间被删除）
                if (task.status == DownloadTask.STATUS_CANCELED) {
                    Logger.i("TaskManager", "恢复任务已取消，跳过执行: ${task.title}")
                    return@submitDownload
                }
                Logger.i("TaskManager", "恢复暂停任务(thread=${Thread.currentThread().name}): ${task.title}")
                val effectiveThreads = getEffectiveThreads()
                DownloadEngine.execute(task, outputDir, effectiveThreads)
            } catch (e: OutOfMemoryError) {
                Logger.e("TaskManager", "OOM导致恢复失败: ${task.title}", e)
                if (task.status != DownloadTask.STATUS_CANCELED && !task.isPaused) {
                    task.status = DownloadTask.STATUS_FAILED
                    task.errorMsg = "内存不足(OOM)，请减少批量下载数量"
                }
                System.gc()
            } catch (e: Throwable) {
                Logger.e("TaskManager", "恢复执行异常(已隔离): ${task.title}", e)
                if (task.status != DownloadTask.STATUS_CANCELED && !task.isPaused) {
                    task.status = DownloadTask.STATUS_FAILED
                    task.errorMsg = e.message ?: e.javaClass.simpleName
                }
            } finally {
                downloaders.remove(task.taskId)
                try { TaskStore.save() } catch (_: Exception) {}
                val remaining = pendingCount.decrementAndGet()
                if (remaining <= 0) {
                    try { appContext?.let { DownloadService.update(it) } } catch (_: Exception) {}
                }
                // 批量任务间不主动 GC：ART 自适应 GC 更高效，手动调用会造成全局停顿导致 UI 卡顿
            }
        }
        return task
    }

    fun cancel(id: String) {
        tasks[id]?.let { t ->
            // 先判断是否在混流，再改状态（否则 STATUS_MUXING 已被覆盖，判断恒假）
            val wasMuxing = t.status == DownloadTask.STATUS_MUXING
            t.status = DownloadTask.STATUS_CANCELED
            downloaders[id]?.cancel()
            // 正在混流的任务：杀掉 FFmpeg session，否则会一直占到超时
            if (wasMuxing) com.bbdown.app.core.FFmpegMuxer.cancelCurrent()
        }
        try { TaskStore.save() } catch (_: Exception) {}
    }

    fun remove(id: String) {
        val t = tasks[id]
        cancel(id)
        tasks.remove(id)
        if (t != null) purgeTempFiles(t)
        try { TaskStore.save() } catch (_: Exception) {}
    }

    /** 删除任务时一并清掉它的断点/临时文件（.dl / .vpart / .apart / .meta.*）
     *
     * 之前只移除任务记录，临时文件留在输出目录里无人回收 —— 缓存管理页实测堆积 200+ 个。
     * 这里按任务已产出的文件名反推（DownloadEngine 的临时文件都是「目标文件名 + 后缀」），
     * 找不到对应输出文件时交给启动时的孤儿清理兜底。 */
    private fun purgeTempFiles(t: DownloadTask) {
        try {
            val dir = if (t.outputFiles.isNotEmpty()) {
                java.io.File(t.outputFiles[0]).parentFile ?: TaskManager.outputDir
            } else TaskManager.outputDir
            if (!dir.exists()) return
            val stems = t.outputFiles.map { java.io.File(it).name }
            dir.listFiles()?.forEach { f ->
                if (!f.isFile) return@forEach
                val name = f.name
                val isTemp = name.endsWith(".dl") || name.endsWith(".vpart") ||
                    name.endsWith(".apart") || name.contains(".meta.")
                if (!isTemp) return@forEach
                // 精确匹配「输出文件名去扩展名 + 临时后缀」，
                // 不能用 startsWith(前缀)：同一合集里「第1集」「第10集」会互相误删
                val hit = stems.any { stem ->
                    val base = stem.substringBeforeLast('.')
                    name == "$base.dl" || name == "$base.vpart" || name == "$base.apart" ||
                        name.startsWith("$base.meta.")
                }
                if (hit) {
                    Logger.i("TaskManager", "清理临时文件: ${name}")
                    f.delete()
                }
            }
        } catch (e: Exception) {
            Logger.w("TaskManager", "清理临时文件失败: ${e.message}")
        }
    }

    /** 启动时清理孤儿临时文件：输出目录里超过 7 天且不属于任何当前任务的 .dl/.vpart/.apart
     *  （用户删除任务、重装、或崩溃后残留的断点文件），避免缓存无限增长。 */
    fun purgeOrphanTempFiles() {
        try {
            val dir = TaskManager.outputDir
            if (!dir.exists()) return
            val cutoff = System.currentTimeMillis() - 7L * 24 * 3600 * 1000
            val stems = tasks.values.flatMap { t ->
                t.outputFiles.map { java.io.File(it).name.substringBeforeLast('.') }
            }
            var n = 0
            var freed = 0L
            dir.listFiles()?.forEach { f ->
                if (!f.isFile) return@forEach
                val name = f.name
                val isTemp = name.endsWith(".dl") || name.endsWith(".vpart") ||
                    name.endsWith(".apart") || name.contains(".meta.")
                if (!isTemp || f.lastModified() > cutoff) return@forEach
                // 精确匹配当前任务的临时文件（同上，避免前缀误判）
                if (stems.any { base ->
                        name == "$base.dl" || name == "$base.vpart" || name == "$base.apart" ||
                            name.startsWith("$base.meta.")
                    }) return@forEach
                freed += f.length()
                if (f.delete()) n++
            }
            if (n > 0) Logger.i("TaskManager", "清理孤儿临时文件 $n 个，释放 ${freed / 1024}KB")
        } catch (e: Exception) {
            Logger.w("TaskManager", "孤儿清理失败: ${e.message}")
        }
    }

    fun clearFinished() {
        val toRemove = tasks.values.filter {
            it.status == DownloadTask.STATUS_DONE ||
            it.status == DownloadTask.STATUS_FAILED ||
            it.status == DownloadTask.STATUS_CANCELED
        }.map { it.taskId }
        toRemove.forEach { tasks.remove(it) }
        try { TaskStore.save() } catch (_: Exception) {}
    }

    fun setCookie(cookie: String) {
        Http.cookie = cookie
    }

    /** 从持久化恢复任务列表（应用启动时调用）
     *
     * 运行中的任务自动续传，保持原始下载顺序。
     * 配合 add() 的去重逻辑，避免重复任务堆积。
     */
    fun restoreTasks(saved: List<DownloadTask>) {
        var resumeCount = 0
        for (t in saved) {
            // 恢复序列号，确保全局计数器不冲突
            if (t.seq > seqCounter.get()) seqCounter.set(t.seq)
            // 运行中的任务标记为等待，稍后自动续传
            if (t.isRunning) {
                t.status = DownloadTask.STATUS_PENDING
                t.errorMsg = "应用重启，等待续传"
                resumeCount++
            } else if (t.status == DownloadTask.STATUS_PAUSED) {
                // 暂停是用户的明确意图，重启后保持暂停。不要覆盖已有 errorMsg
                // （它可能是上次失败的真实原因），只在为空时补一句可操作提示。
                if (t.errorMsg.isNullOrBlank()) {
                    t.errorMsg = "已暂停，点「继续」可续传"
                }
            }
            tasks[t.taskId] = t
        }
        Logger.i("TaskManager", "已恢复 ${saved.size} 个任务，其中 $resumeCount 个待续传")

        // 自动续传被中断的任务：按 seq 排序，保持原始下载顺序。
        // 必须直接在当前线程逐个 resumeTask（submitDownload 自身已做提交端排队），
        // 不能再包一层 executor.execute —— 那会在下载 worker 内再提交任务，
        // 既占掉一个真实下载线程，又让闸门在重入 drain 时把名额一次性派发完。
        if (resumeCount > 0) {
            val toResume = saved.filter { it.status == DownloadTask.STATUS_PENDING }
                .sortedBy { it.seq }
            for (t in toResume) {
                Logger.i("TaskManager", "自动续传任务: ${t.title}")
                resumeTask(t)
            }
        }
    }

    /** 续传任务：重新执行下载引擎（MultiThreadDownloader 会自动检测 .dl 断点文件）。
     *  用于失败/取消后重试，重置进度和错误状态。 */
    fun resumeTask(task: DownloadTask): DownloadTask {
        task.status = DownloadTask.STATUS_PENDING
        task.errorMsg = ""
        task.speed = 0
        // 重试时重置进度显示，但保留 downloadedBytes 供断点续传使用
        task.progress = 0f
        tasks[task.taskId] = task
        pendingCount.incrementAndGet()
        try { appContext?.let { DownloadService.start(it) } } catch (_: Exception) {}
        try { TaskStore.save() } catch (_: Exception) {}
        submitDownload {
            try {
                // 续传前检查任务是否已被取消（可能在排队期间被删除）
                if (task.status == DownloadTask.STATUS_CANCELED) {
                    Logger.i("TaskManager", "续传任务已取消，跳过执行: ${task.title}")
                    return@submitDownload
                }
                Logger.i("TaskManager", "开始执行续传任务[seq=${task.seq}](thread=${Thread.currentThread().name}): ${task.title}")
                val effectiveThreads = getEffectiveThreads()
                DownloadEngine.execute(task, outputDir, effectiveThreads)
            } catch (e: OutOfMemoryError) {
                Logger.e("TaskManager", "OOM(内存不足)导致续传失败: ${task.title}", e)
                if (task.status != DownloadTask.STATUS_CANCELED) {
                    task.status = DownloadTask.STATUS_FAILED
                    task.errorMsg = "内存不足(OOM)，请减少批量下载数量"
                }
                System.gc()
            } catch (e: Throwable) {
                Logger.e("TaskManager", "续传执行异常(已隔离): ${task.title}", e)
                if (task.status != DownloadTask.STATUS_CANCELED) {
                    task.status = DownloadTask.STATUS_FAILED
                    task.errorMsg = e.message ?: e.javaClass.simpleName
                }
            } finally {
                downloaders.remove(task.taskId)
                try { TaskStore.save() } catch (_: Exception) {}
                val remaining = pendingCount.decrementAndGet()
                if (remaining <= 0) {
                    try { appContext?.let { DownloadService.update(it) } } catch (_: Exception) {}
                }
                // 批量任务间不主动 GC：ART 自适应 GC 更高效，手动调用会造成全局停顿导致 UI 卡顿
            }
        }
        return task
    }

    /** 保存当前所有任务到磁盘（可在 Activity onPause/onDestroy 时调用） */
    fun saveAll() {
        try { TaskStore.save() } catch (e: Exception) {
            Logger.e("TaskManager", "保存任务失败", e)
        }
    }
}
