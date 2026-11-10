package com.bbdown.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bbdown.app.ui.AppViewModel
import com.bbdown.app.ui.components.Pill
import com.bbdown.app.ui.components.SectionTitle
import com.bbdown.app.ui.style.Style
import com.bbdown.app.ui.style.page
import com.bbdown.app.ui.theme.AppTheme
import com.bbdown.app.ui.theme.Dimens

private val THREAD_OPTIONS = listOf("4", "8", "16")

private val MODE_LABELS = listOf(
    "all" to "完整下载",
    "video_only" to "仅视频",
    "audio_only" to "仅音频",
    "subtitle_only" to "仅字幕",
    "cover_only" to "仅封面",
    "danmaku_only" to "仅弹幕",
)

/**
 * 设置页。所有修改即时保存（与 WebView 版 onchange 即 saveSetting 一致）。
 * 动效：展开的调试面板用 expandVertically；开关项用 Pill 颜色插值。
 */
@Composable
fun SettingsScreen(
    vm: AppViewModel,
    onRequestAllFilesAccess: () -> Unit = {},
    onRequestBatteryExempt: () -> Unit = {},
) {
    val c = AppTheme.colors
    var showCrash by remember { mutableStateOf(false) }
    var showCache by remember { mutableStateOf(false) }
    // 原版 state._showSetAdv 默认 falsy → 高级默认值默认折叠（▶）
    var showAdv by remember { mutableStateOf(false) }
    // 原版 input value="${s.output_dir||''}" —— 预填实际路径
    var outDirDraft by remember { mutableStateOf(vm.settings["output_dir"] ?: "") }

    LaunchedEffect(Unit) { vm.loadApiType(); vm.loadDebugServerUrl(); vm.loadCacheSizes(); vm.refreshLogStats() }
    // 调试服务器开关切换后刷新地址（原版 setTimeout(updateDebugServerUrl, 600)）
    LaunchedEffect(vm.settings["debug_server"]) {
        kotlinx.coroutines.delay(600)
        vm.loadDebugServerUrl()
    }

    // 原版 showDebugLogs 是独立子页（tabs 条显示「调试日志」返回头）
    if (vm.debugLogView) {
        DebugLogPage(vm)
        return
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
    ) {
        Style.H1("设置")

        // ---------- 主题模式（原版 3 段：深色/浅色/跟随系统）----------
        // .theme-toggle{ display:flex; align-items:center; justify-content:space-between;
        //                padding:12px 0; border-bottom:1px solid border-light; margin-bottom:8px }
        Row(
            Modifier.fillMaxWidth()
                .drawBehind {
                    val t = 1.dp.toPx()
                    drawLine(c.borderLight, Offset(0f, size.height - t / 2), Offset(size.width, size.height - t / 2), t)
                }
                // .theme-toggle{padding:12px 0;border-bottom:1px;margin-bottom:8px}
                // 边框占 1dp 布局，故底部 = 12+1+8 = 21dp
                .padding(horizontal = 0.dp)
                .padding(top = 12.dp, bottom = 21.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("主题模式", color = c.fg, fontSize = 13.sp)          // .tt-label
                Text("切换深色/浅色外观", color = c.fgDim, fontSize = 11.sp,  // .tt-desc
                    modifier = Modifier.padding(top = 2.dp))
            }
            // .theme-switch{ gap:4px; background:pill-bg; border:1px solid pill-border; radius:10px; padding:3px }
            val themes = listOf("dark" to "深色", "light" to "浅色", "system" to "跟随系统")
            val cur = vm.settings["theme"] ?: "dark"
            Row(
                Modifier.clip(RoundedCornerShape(10.dp)).background(c.pillBg)
                    .border(1.dp, c.pillBorder, RoundedCornerShape(10.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                themes.forEach { (v, label) ->
                    val active = cur == v
                    Text(
                        label,
                        color = if (active) Color.White else c.fgDim,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        // .theme-switch button{padding:6px 10px;border-radius:7px}
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (active) c.accentBtn else Color.Transparent)
                            .clickable { vm.saveSetting("theme", v) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }

        // ---------- 下载目录（输入框 + 检查权限）----------
        FieldLabel("下载目录")
        Style.Input(value = outDirDraft, onValueChange = { outDirDraft = it; vm.saveSetting("output_dir", it) },
            placeholder = "应用私有目录")
        // 实测原版「输入框底→说明文字顶」= 7.6dp（原 Spacer6 + top5 = 11dp 偏大）
        Text(
            "默认使用应用私有存储（无需权限，Android 11+ 可直接写入）\n" +
                "如需保存到公共目录(如 Movies/)，需授予「所有文件访问权限」",
            color = c.fgDim, fontSize = 10.5.sp, lineHeight = 16.sp,
            modifier = Modifier.padding(top = 7.5.dp),
        )
        Spacer(Modifier.height(14.dp))

        // ---------- 文件访问权限（原版 .form-row：field-label 在卡外，卡内=状态+授予按钮）----------
        FieldLabel("文件访问权限")
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(c.cardBg).border(1.dp, c.cardBorder, RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 原版 checkStoragePermissionStatus 三态文案
            Text(
                if (vm.storageGranted) "已授权（可写入公共目录）" else "未授权（仅可写入应用私有目录）",
                color = if (vm.storageGranted) c.success else c.fgDim,
                fontSize = 12.sp, modifier = Modifier.weight(1f),
            )
            // 原版 inline: font-size:11px;padding:5px 12px
            Style.Button("授予权限", onRequestAllFilesAccess, kind = Style.Kind.Secondary,
                fontSize = 11.sp, padV = 5.dp, padH = 12.dp)
        }
        Spacer(Modifier.height(14.dp))

        // ---------- 电池优化（同上结构；文案来自 refreshBatteryStatus）----------
        FieldLabel("电池优化")
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(c.cardBg).border(1.dp, c.cardBorder, RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (vm.batteryExempt) "已豁免，后台下载不受系统限制" else "未豁免，后台下载可能被系统杀死",
                color = if (vm.batteryExempt) c.success else c.fgDim,
                fontSize = 12.sp, modifier = Modifier.weight(1f),
            )
            Style.Button("授予权限", onRequestBatteryExempt, kind = Style.Kind.Secondary,
                fontSize = 11.sp, padV = 5.dp, padH = 12.dp)
        }
        Spacer(Modifier.height(14.dp))

        // ---------- 下载参数 ----------
        // 原版 .compact-opts{display:flex;flex-wrap:wrap;gap:12px;margin-bottom:12px}
        //      .compact-field{display:flex;flex-direction:column;gap:5px;min-width:0}
        //      .compact-field>.pill-group{align-self:flex-start;max-width:100%}
        // 字段宽=内容宽（无 flex-grow），pill 组不拉伸；行内字段按自然宽度排列。
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CompactField("线程数") {
                Style.SegmentedTabs(
                    options = listOf("4", "8", "16"),
                    selected = when (vm.settings["threads"]) { "4" -> 0; "16" -> 2; else -> 1 },
                    onSelect = { vm.saveSetting("threads", listOf("4", "8", "16")[it]) },
                    fillWidth = false,
                )
            }
            CompactField("默认模式", Modifier.weight(1f)) {
                Style.SelectBox(
                    options = MODE_LABELS.map { it.second },
                    selectedIndex = MODE_LABELS.indexOfFirst {
                        it.first == (vm.settings["downloadMode"] ?: "all")
                    }.coerceAtLeast(0),
                    onSelect = { vm.saveSetting("downloadMode", MODE_LABELS[it].first) },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        // 批量清晰度（独占一行，带长说明）
        CompactField("批量清晰度", Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            Style.SelectBox(
                options = listOf(
                    "自动（每视频取最高，含8K/杜比视界）",
                    "8K 超高清", "杜比视界", "HDR 真彩", "4K 超清",
                    "1080P 高帧率", "1080P 高码率", "1080P 高清",
                    "720P 高帧率", "720P 高清", "480P 清晰", "360P 流畅",
                ),
                selectedIndex = 0,
                onSelect = { },
            )
            Text(
                "批量/合集下载的清晰度偏好：自动=每个视频独立取最高可用（含 8K/杜比视界，不区分编码）；" +
                    "固定值=有则用，没有自动回退该视频最高可用",
                color = c.fgDim, fontSize = 10.sp, lineHeight = 15.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        // ---------- 编码优先级 ----------
        FieldLabel("编码优先级")
        Style.SegmentedTabs(
            options = listOf("AVC", "HEVC", "AV1"),
            selected = when (vm.settings["preferCodec"]) { "hevc" -> 1; "av1" -> 2; else -> 0 },
            onSelect = { vm.saveSetting("preferCodec", listOf("avc", "hevc", "av1")[it]) },
            fillWidth = false,
        )
        // 原版编码优先级下的说明（wv17_app.js L3520，font-size:10px;margin-top:4px）
        Text(
            "自动选择时同清晰度优先的编码：AVC兼容最广(原版默认)、HEVC体积小硬解普及、AV1体积最小但老设备不支持",
            color = c.fgDim, fontSize = 10.sp, lineHeight = 15.sp,
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
        )

        // ---------- API 类型（原版 pill-group：WEB/TV/APP/国际版）----------
        FieldLabel("API类型")
        Style.SegmentedTabs(
            options = listOf("WEB", "TV", "APP", "国际版"),
            selected = when (vm.apiType) { "tv" -> 1; "app" -> 2; "intl" -> 3; else -> 0 },
            onSelect = { vm.changeApiType(listOf("web", "tv", "app", "intl")[it]) },
            fillWidth = false,
        )
        Text("选择解析/下载使用的API类型", color = c.fgDim, fontSize = 10.sp,
            modifier = Modifier.padding(bottom = 12.dp))

        // ---------- 高级默认值（原版 .adv-toggle + 展开 .opt-list.compact）----------
        // .adv-toggle{display:flex;align-items:center;gap:6px;padding:8px 0;font-size:12px;color:var(--fg-dim)}
        Row(
            Modifier.fillMaxWidth().clickable { showAdv = !showAdv }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(if (showAdv) "▼" else "▶", color = c.fgDim, fontSize = 10.sp)
            Text("高级默认值", color = c.fgDim, fontSize = 12.sp)
        }
        if (showAdv) {
            // .opt-list.compact{background:card-bg;border:1px solid card-border;border-radius:10px;overflow:hidden}
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.cardBg)
                    .border(1.dp, c.cardBorder, RoundedCornerShape(10.dp))
                    .padding(bottom = 12.dp),
            ) {
                listOf(
                    "skipSubtitle" to "跳过字幕",
                    "skipCover" to "跳过封面",
                    "skipAi" to "跳过AI字幕",
                    "skipMux" to "跳过混流",
                    "downloadDanmaku" to "附带弹幕",
                    "videoAscending" to "视频升序",
                    "audioAscending" to "音频升序",
                    "forceHttp" to "强制HTTP",
                ).forEach { (key, label) ->
                    // .opt-list.compact .opt-item{border-radius:0;border-bottom:1px solid border-light;padding:10px 12px}
                    Style.CheckRow(
                        label = label,
                        checked = vm.settings[key] == "true",
                        onCheckedChange = { vm.saveSetting(key, if (it) "true" else "false") },
                    )
                }
                // 任务间隔(秒)：<input type=number min=0 max=60>
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("任务间隔(秒)", color = c.fg, fontSize = 11.sp)
                    Style.Input(
                        value = vm.settings["delayPerPage"] ?: "0",
                        onValueChange = { v -> vm.saveSetting("delayPerPage", v.filter { it.isDigit() }.take(2)) },
                        modifier = Modifier.width(60.dp),
                    )
                }
                // 四个命名模板（原版在高级区内，不在外层）
                Column(Modifier.padding(horizontal = 12.dp)) { PatternRow(vm, "普通视频命名模板", "filePattern", "{pageTitle}") }
                Column(Modifier.padding(horizontal = 12.dp)) { PatternRow(vm, "多P视频命名模板", "filePatternMultiPage", "{pageTitle} P{pageNumber}") }
                Column(Modifier.padding(horizontal = 12.dp)) { PatternRow(vm, "合集视频命名模板", "filePatternCollection", "{collectionIndex}. {pageTitle}") }
                Column(Modifier.padding(horizontal = 12.dp)) { PatternRow(vm, "合集多P命名模板", "filePatternCollectionMultiPage", "{collectionIndex}. {videoTitle} P{pageNumber}") }
                Text(
                    "可用变量：{videoTitle} {pageTitle} {pageNumber} {collectionIndex} {bvid} {ownerMid}",
                    color = c.fgDim, fontSize = 10.sp,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp),
                )
            }
        }

        // 原版 .switch-row：退出时清理已完成任务（clearOnExit）
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("退出时清理已完成任务", color = c.fg, fontSize = 12.5.sp)
                Text("应用退出时自动移除已完成的任务记录", color = c.fgDim, fontSize = 10.sp)
            }
            Style.Switch(
                checked = vm.settings["clearOnExit"] == "true",
                onCheckedChange = { vm.saveSetting("clearOnExit", if (it) "true" else "false") },
            )
        }

        // ---------- 缓存管理（原版 <h2>缓存管理</h2>）----------
        Style.H2("缓存管理")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Style.Button("缓存管理", { vm.loadCacheSizes(); showCache = true }, fontSize = 12.sp)
            if (showCache) Style.Button("清理缓存", { vm.clearCache("cache") }, kind = Style.Kind.Danger, fontSize = 12.sp)
        }
        // 原版 cache-size-line 常驻（font-size:11px;margin-top:6px）
        Text(
            if (vm.cacheSizes.isEmpty()) "加载中…"
            else "缓存总计: ${fmtBytes(vm.cacheSizes["cache"] ?: 0L)}" +
                "（临时文件 ${fmtBytes(vm.cacheSizes["tempFiles"] ?: 0L)}" +
                " · 崩溃日志 ${fmtBytes(vm.cacheSizes["crashLogs"] ?: 0L)}" +
                " · 调试日志 ${fmtBytes(vm.cacheSizes["debugLogs"] ?: 0L)}" +
                " · WebView ${fmtBytes(vm.cacheSizes["webCache"] ?: 0L)}）",
            color = c.fgDim, fontSize = 11.sp,
            modifier = Modifier.padding(top = 6.dp),
        )

        // ---------- 调试 ----------
        SectionTitle("调试")
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("调试服务器", color = c.fg, fontSize = 12.5.sp)
                // 原版 debug-server-desc：开启时显示真实局域网 IP
                Text(
                    if (vm.debugServerRunning && vm.debugServerUrl.isNotEmpty())
                        "已开启：${vm.debugServerUrl}（同一 WiFi 浏览器访问，实时日志与崩溃日志）"
                    else "端口 19865，开启后同一 WiFi 浏览器可访问实时日志与崩溃日志（默认关闭）",
                    color = c.fgDim, fontSize = 10.sp,
                )
            }
            Style.Switch(
                checked = vm.settings["debug_server"] == "true",
                onCheckedChange = { vm.saveSetting("debug_server", if (it) "true" else "false") },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
            // 原版「查看调试日志」打开独立子页（showDebugLogs），非行内展开
            Style.Button("查看调试日志",
                { vm.loadDebugLogs(); vm.debugLogView = true }, fontSize = 11.sp)
        }
        // 原版 debug-log-count-line（font-size:11px;margin-top:6px）
        Text(
            "调试日志: ${vm.debugLogCount} 条",
            color = c.fgDim, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp),
        )
        // ---------- 崩溃日志（原版 h2 崩溃日志 → crash-log-count-line → 查看崩溃日志）----------
        Style.H2("崩溃日志")
        Text(
            "崩溃日志: ${vm.crashLogCount} 个", color = c.fgDim, fontSize = 11.sp,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Style.Button("查看崩溃日志", {
                showCrash = !showCrash
                if (showCrash) vm.loadCrashLogs()
            }, fontSize = 12.sp)
            if (showCrash && vm.crashLogs.isNotEmpty()) {
                Style.Button("清空", { vm.clearCrashLogs() }, kind = Style.Kind.Danger, fontSize = 12.sp)
            }
        }
        if (showCrash) {
            Spacer(Modifier.height(8.dp))
            if (vm.crashLogs.isEmpty()) {
                Text("暂无崩溃日志", color = c.fgDim, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp))
            } else {
                vm.crashLogs.forEach { (name, size, mtime) ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(8.dp)).background(c.cardBg)
                            .border(1.dp, c.cardBorder, RoundedCornerShape(8.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(name, color = c.fg, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${size / 1024} KB · ${java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(mtime))}",
                                color = c.fgDim, fontSize = 10.sp)
                        }
                        Style.Button("删除", { vm.deleteCrashLog(name) }, kind = Style.Kind.Ghost, fontSize = 11.sp)
                    }
                }
            }
        }

        // ---------- 更新（原版 <h2>更新</h2> + 检查更新按钮；「启动时检查更新」switch 已在上方）----------
        Style.H2("更新")
        Row(modifier = Modifier.fillMaxWidth()) {
            Style.Button("检查更新", { vm.checkUpdateNow() }, fontSize = 12.sp)
        }
        // 原版 .switch-row（margin-top:8px）：启动时检查更新 —— 位于「更新」区内，不在「调试」区
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("启动时检查更新", color = c.fg, fontSize = 12.5.sp)
                Text(
                    "启动后静默检查 GitHub 新版本，有新版本才提示（仓库: xialiag/BBDownAndroid）",
                    color = c.fgDim, fontSize = 10.sp,
                )
            }
            Style.Switch(
                checked = (vm.settings["check_update"] ?: "true") == "true",
                onCheckedChange = { vm.saveSetting("check_update", if (it) "true" else "false") },
            )
        }
    }
}

@Composable
private fun SettingRow(label: String, content: @Composable () -> Unit) {
    val c = AppTheme.colors
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, color = c.fgDim, fontSize = 11.sp, modifier = Modifier.padding(bottom = 5.dp))
        content()
    }
}

/** 文件名模板输入行：失焦即保存 */
@Composable
private fun PatternRow(vm: AppViewModel, label: String, key: String, default: String) {
    val c = AppTheme.colors
    var text by remember(key) { mutableStateOf(vm.settings[key] ?: default) }
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(label, color = c.fgDim, fontSize = 10.5.sp, modifier = Modifier.padding(bottom = 4.dp))
        BasicTextField(
            value = text,
            onValueChange = { text = it; vm.saveSetting(key, it) },
            singleLine = true,
            textStyle = TextStyle(color = c.fg, fontSize = 11.sp),
            cursorBrush = SolidColor(c.accent),
            modifier = Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(Dimens.radiusSm))
                .background(c.bgInput)
                .border(1.dp, c.borderLight, RoundedCornerShape(Dimens.radiusSm))
                .padding(horizontal = 10.dp, vertical = 8.dp),
        )
    }
}

/** 帮助页：静态说明 */
@Composable
fun HelpScreen(vm: AppViewModel) {
    val c = AppTheme.colors
    // 原版帮助页：h2 分区 + 逐行 p，无卡片包裹
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).page()) {
        Style.H1("使用说明")

        HelpSection("支持的链接", listOf(
            "· 视频: https://www.bilibili.com/video/BV1xxx 或 https://b23.tv/xxx 短链",
            "· 番剧: https://www.bilibili.com/bangumi/play/epxxx(/ssxxx) 或 /bangumi/media/mdxxx",
            "· 课程: https://www.bilibili.com/cheese/play/epxxx(/ssxxx)",
            "· 纯ID: BV1xxx, av12345, ep12345, ss1234, md12345",
        ))
        HelpSection("下载模式", listOf(
            "· 完整下载: 视频+音频合并+字幕+封面+弹幕",
            "· 仅视频: 视频+音频合并(不含字幕/弹幕等附加)",
            "· 仅音频: 只下载音频流(m4a)",
            "· 仅字幕: 下载字幕文件(srt)",
            "· 仅封面: 下载封面图片",
            "· 仅弹幕: 下载弹幕文件(xml)",
        ))
        HelpSection("批量下载", listOf(
            "· 在输入框中用空格分割多个链接",
            "· 例: BV1xxx BV2yyy BV3zzz",
            "· 解析后会显示所有视频，一键批量下载",
        ))
        HelpSection("登录授权", listOf(
            "· 点击左侧「账号」图标进入登录页",
            "· 网页版登录: 使用哔哩哔哩APP扫码，可下载大会员内容",
            "· TV版授权: 使用TV版二维码授权，获取TV端access_token",
            "· 两种登录可同时使用，互不影响",
        ))
        HelpSection("API类型", listOf(
            "· 在设置中切换API类型: WEB / TV / APP / 国际版",
            "· 不同API类型可能获取不同的下载地址和清晰度",
            "· 遇到下载失败时可尝试切换API类型",
        ))
        HelpSection("搜索", listOf(
            "· 点击左侧「搜索」图标",
            "· 需先登录B站账号",
            "· 切换「UP主」或「视频」搜索类型",
            "· 搜索UP主可查看投稿视频列表",
            "· 搜索视频可直接点击下载",
        ))
        HelpSection("收藏夹下载", listOf(
            "· 登录后在账号页查看收藏夹列表",
            "· 点击收藏夹查看视频",
            "· 勾选视频后一键批量下载",
        ))
        HelpSection("关注列表", listOf(
            "· 登录后在账号页查看已关注的UP主",
            "· 点击UP主查看其投稿视频",
            "· 可直接下载投稿视频",
        ))
        HelpSection("合集下载", listOf(
            "· 解析视频时自动检测是否属于合集",
            "· 检测到合集后显示「下载整个合集」按钮",
            "· 合集内容会下载到以合集名命名的子文件夹",
        ))
        HelpSection("任务管理", listOf(
            "· 左右滑动任务卡进入管理模式",
            "· 管理模式下再次滑动任务，自动选中两次滑动之间的所有任务",
            "· 点击任务可单独切换选中，全选按钮可一键选择",
            "· 支持批量暂停、继续/重试、删除",
            "· 支持按状态筛选: 全部 / 进行中 / 已完成 / 失败",
        ))
        HelpSection("日志管理", listOf(
            "· 设置中点击「查看调试日志」查看运行日志",
            "· 设置中点击「查看崩溃日志」查看闪退记录",
            "· 崩溃日志支持单个分享和删除",
            "· 遇到问题时可分享日志文件便于排查",
        ))
        HelpSection("存储说明", listOf(
            "· 默认下载到应用私有目录(Movies/BBDown)",
            "· 在设置中可自定义输出目录",
            "· 如需保存到公共目录，需授予「所有文件访问权限」",
            "· 支持自定义文件命名模板，四种类型独立设置",
        ))
        HelpSection("其他设置", listOf(
            "· 主题: 深色 / 浅色 / 跟随系统",
            "· 下载线程数: 默认8线程,可调4/16",
            "· 视频编码: 自动下载时同清晰度按「编码优先级」选择,默认 AVC,可切换 HEVC / AV1",
            "· 音频: 默认 M4A;Hi-Res FLAC 可在下载页「音频流」中选择",
            "· 批量清晰度: 自动(每视频独立取最高)或固定清晰度(缺失自动回退)",
            "· 可跳过字幕、封面、AI字幕、混流等步骤",
        ))
        Spacer(Modifier.height(24.dp))
    }
}

/** 帮助页分区：h2 标题 + 逐行 p（原版结构，无卡片） */
/**
 * 调试日志子页（原版 showDebugLogs）：
 *   subHeader('调试日志') + .lead「共 N 条日志」 + .btn-row(刷新/保存到文件/清除)
 *   + pre.debug-log-view{background:--bg;border:1px solid card-border;border-radius:8px;
 *     padding:12px;mono 11px;line-height:1.6;max-height:60vh;min-height:200px}
 */
@Composable
private fun DebugLogPage(vm: AppViewModel) {
    val c = AppTheme.colors
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).page()) {
        Style.Lead("共 ${vm.debugLogCount} 条日志")
        Row(
            Modifier.fillMaxWidth().padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Style.Button("刷新", { vm.loadDebugLogs() }, fontSize = 12.sp)
            Style.Button("保存到文件", { vm.saveDebugLogsToFile() }, fontSize = 12.sp)
            Style.Button("清除", { vm.clearDebugLogs() }, fontSize = 12.sp)
        }
        Box(
            Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 480.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(c.bg)
                .border(1.dp, c.cardBorder, RoundedCornerShape(8.dp))
                .padding(12.dp),
        ) {
            // 原版 colorizeLogs：按级别上色（D=fgDim / I=success / W=warn / E=error，tag=accent）
            Text(
                buildAnnotatedString { append(ColorizedLogs(vm.debugLogs)) },
                fontSize = 11.sp,
                fontFamily = com.bbdown.app.ui.theme.MonoFamily,
                lineHeight = 17.6.sp,
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            )
        }
    }
}

@Composable
private fun HelpSection(title: String, lines: List<String>) {
    val c = AppTheme.colors
    Column {
        Style.H2(title)
        // .view p{font-size:13px;margin:6px 0}：相邻 p 的 6dp 上下 margin 合并 → 行间 6dp
        lines.forEach { line ->
            Text(line, color = c.fg, fontSize = 13.sp,
                modifier = Modifier.padding(vertical = 3.dp))
        }
    }
}
/** `label.field-label{ font-size:11.5px; color:var(--fg-title); margin-bottom:5px; font-weight:500 }` */
@Composable
private fun FieldLabel(text: String) {
    val c = AppTheme.colors
    Text(text, color = c.fgTitle, fontSize = 11.5.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(bottom = 5.dp))
}

/**
 * 日志着色（原版 colorizeLogs）：匹配 `[HH:mm:ss.SSS][LEVEL][TAG]` 前缀，
 * time=fgDim(.7) / lvl D=fgDim I=success W=warn E=error / tag=accent(.8)，
 * 续行（msg 内含换行）沿用上一行级别色。
 */
@Composable
private fun ColorizedLogs(raw: String): AnnotatedString {
    val c = AppTheme.colors
    if (raw.isBlank()) return AnnotatedString("(无日志)").let {
        buildAnnotatedString { withStyle(SpanStyle(color = c.fgDim)) { append(it) } }
    }
    val re = Regex("""^\[(\d{2}:\d{2}:\d{2}\.\d{3})]\[([DIWE])]\[([^]]+)]""")
    var curLvl = ""
    return buildAnnotatedString {
        raw.split('\n').forEachIndexed { idx, line ->
            if (idx > 0) append('\n')
            val m = re.find(line)
            if (m != null) {
                curLvl = m.groupValues[2]
                val time = m.groupValues[1]
                val tag = m.groupValues[3]
                val rest = line.substring(m.range.last + 1)
                withStyle(SpanStyle(color = c.fgDim.copy(alpha = 0.7f))) { append("[$time]") }
                withStyle(SpanStyle(color = levelColor(curLvl, c), fontWeight = FontWeight.Bold)) {
                    append("[$curLvl]")
                }
                withStyle(SpanStyle(color = c.accent.copy(alpha = 0.8f))) { append("[$tag]") }
                withStyle(SpanStyle(color = levelColor(curLvl, c))) { append(rest) }
            } else {
                withStyle(SpanStyle(color = if (curLvl.isEmpty()) c.fgDim else levelColor(curLvl, c))) {
                    append(line)
                }
            }
        }
    }
}

private fun levelColor(lvl: String, c: com.bbdown.app.ui.theme.Palette): Color = when (lvl) {
    "E" -> c.error
    "W" -> c.warn
    "I" -> c.success
    else -> c.fgDim
}

/** `.compact-field{display:flex;flex-direction:column;gap:5px;min-width:0}` + label 样式 */
@Composable
private fun CompactField(label: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val c = AppTheme.colors
    Column(
        modifier,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // 真值 .compact-field>label{font-size:10.5px;font-weight:600;letter-spacing:.3px;
        //      text-transform:uppercase;opacity:.7}（wv17_app.css:510）
        Text(
            label, color = c.fgTitle, fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold, letterSpacing = 0.3.sp,
            modifier = Modifier.alpha(0.7f),
        )
        content()
    }
}
