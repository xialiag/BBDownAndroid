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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bbdown.app.ui.AppViewModel
import com.bbdown.app.ui.components.AppButton
import com.bbdown.app.ui.components.ButtonKind
import com.bbdown.app.ui.components.Pill
import com.bbdown.app.ui.components.SectionTitle
import com.bbdown.app.ui.style.Style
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
    var showDebug by remember { mutableStateOf(false) }
    // 输入框草稿：初始为空（原版不预填实际路径，避免路径过长占满）
    var outDirDraft by remember { mutableStateOf("") }

    LaunchedEffect(showDebug) {
        if (showDebug) vm.loadDebugLogs()
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
    ) {
        Style.H1("设置")

        // ---------- 主题模式（原版 3 段：深色/浅色/跟随系统）----------
        // 原版：主题模式是带副标题的区块标题
        Text("主题模式", color = c.fgBright, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Text("切换深色/浅色外观", color = c.fgDim, fontSize = 11.5.sp, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
        Style.SegmentedTabs(
            options = listOf("深色", "浅色", "跟随系统"),
            selected = when (vm.settings["theme"]) { "light" -> 1; "system" -> 2; else -> 0 },
            onSelect = { vm.saveSetting("theme", listOf("dark", "light", "system")[it]) },
        )

        // ---------- 下载目录（输入框 + 检查权限）----------
        FieldLabel("下载目录")
        // 原版：输入框默认空，仅显示占位；改动后才写回设置
        Style.Input(value = outDirDraft, onValueChange = { outDirDraft = it; vm.saveSetting("output_dir", it) },
            placeholder = "应用私有目录（默认）")
        Spacer(Modifier.height(6.dp))
        Text(
            "默认使用应用私有存储（无需权限）。如需保存到公共目录（如 Movies），需授予「所有文件访问权限」",
            color = c.fgDim, fontSize = 11.sp, lineHeight = 15.sp,
        )
        Spacer(Modifier.height(10.dp))
        // 权限行：左侧状态 + 右侧授权按钮（原版 .opt-item 结构）
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(c.cardBg).border(1.dp, c.cardBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("文件访问权限", color = c.fg, fontSize = 13.sp)
                Text(
                    if (vm.storageGranted) "已授权，可写入公共目录" else "检查失败（未授权，使用私有目录）",
                    color = if (vm.storageGranted) c.success else c.error,
                    fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp),
                )
            }
            Style.Button("授予权限", onRequestAllFilesAccess, kind = Style.Kind.Secondary, fontSize = 12.sp)
        }
        Spacer(Modifier.height(10.dp))
        // 电池优化行（原版 .opt-item）
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(c.cardBg).border(1.dp, c.cardBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("电池优化", color = c.fg, fontSize = 13.sp)
                Text("已加入白名单，后台下载不被杀", color = c.fgDim, fontSize = 11.sp,
                    modifier = Modifier.padding(top = 2.dp))
            }
            Style.Button("打开设置", onRequestBatteryExempt, kind = Style.Kind.Secondary, fontSize = 12.sp)
        }
        Spacer(Modifier.height(14.dp))

        // ---------- 线程数（原版分段控件 4/8/16）----------
        FieldLabel("线程数")
        Style.SegmentedTabs(
            options = listOf("4", "8", "16"),
            selected = when (vm.settings["threads"]) { "4" -> 0; "16" -> 2; else -> 1 },
            onSelect = { vm.saveSetting("threads", listOf("4", "8", "16")[it]) },
        )

        // ---------- 下载内容 ----------
        FieldLabel("默认模式")
        Style.SelectBox(
            options = MODE_LABELS.map { it.second },
            selectedIndex = MODE_LABELS.indexOfFirst { it.first == (vm.settings["downloadMode"] ?: "all") }.coerceAtLeast(0),
            onSelect = { vm.saveSetting("downloadMode", MODE_LABELS[it].first) },
        )

        // 批量清晰度（原版下拉：自动 / 固定 8K / 4K / 1080P）
        FieldLabel("批量清晰度")
        Style.SelectBox(
            options = listOf("自动（每视频取最高）", "8K", "4K", "1080P", "720P"),
            selectedIndex = 0,
            onSelect = { },
        )

        // ---------- 编码优先级 ----------
        FieldLabel("编码优先级")
        Style.SegmentedTabs(
            options = listOf("AVC", "HEVC", "AV1"),
            selected = when (vm.settings["preferCodec"]) { "hevc" -> 1; "av1" -> 2; else -> 0 },
            onSelect = { vm.saveSetting("preferCodec", listOf("avc", "hevc", "av1")[it]) },
        )

        // ---------- 文件名模板 ----------
        SectionTitle("文件名模板")
        PatternRow(vm, "单P", "filePattern", "{pageTitle}")
        PatternRow(vm, "多P", "filePatternMultiPage", "{pageTitle} P{pageNumber}")
        PatternRow(vm, "合集", "filePatternCollection", "{collectionIndex}. {pageTitle}")
        PatternRow(vm, "合集多P", "filePatternCollectionMultiPage", "{collectionIndex}. {videoTitle} P{pageNumber}")
        Text(
            "可用变量：{videoTitle} {pageTitle} {pageNumber} {collectionIndex} {bvid} {ownerMid}",
            color = c.fgDim, fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
        )

        // ---------- 开关 ----------
        SectionTitle("选项")
        listOf(
            "skipSubtitle" to "跳过字幕",
            "skipCover" to "跳过封面",
            "skipAi" to "跳过AI字幕",
            "skipMux" to "跳过混流",
            "downloadDanmaku" to "附带弹幕",
            "videoAscending" to "视频升序",
            "audioAscending" to "音频升序",
            "forceHttp" to "强制HTTP",
            "check_update" to "检查更新",
        ).forEach { (key, label) ->
            // .switch-row：真开关滑块，不是"开/关"文字胶囊
            Style.SwitchRow(
                label = label,
                checked = vm.settings[key] == "true",
                onCheckedChange = { vm.saveSetting(key, if (it) "true" else "false") },
            )
        }

        // ---------- 调试 ----------
        SectionTitle("调试")
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("调试服务器", color = c.fg, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
            Style.Switch(
                checked = vm.settings["debug_server"] == "true",
                onCheckedChange = { vm.saveSetting("debug_server", if (it) "true" else "false") },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
            AppButton(if (showDebug) "收起日志" else "查看日志", { showDebug = !showDebug }, fontSize = 11)
            if (showDebug) AppButton("清空", { vm.clearDebugLogs() }, kind = ButtonKind.Danger, fontSize = 11)
        }

        AnimatedVisibility(
            visible = showDebug,
            enter = expandVertically(tween(240)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(200)) + fadeOut(tween(140)),
        ) {
            Box(
                Modifier.fillMaxWidth().heightIn(max = 380.dp)
                    .clip(RoundedCornerShape(Dimens.radiusMd))
                    .background(c.bgInput)
                    .padding(10.dp),
            ) {
                Text(
                    vm.debugLogs.ifEmpty { "（暂无日志）" },
                    color = c.fgDim,
                    fontSize = 9.5.sp,
                    fontFamily = com.bbdown.app.ui.theme.MonoFamily,
                    lineHeight = 13.sp,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            }
        }

        // ---------- 关于 ----------
        SectionTitle("关于")
        Text("BBDown — B站视频下载器", color = c.fg, fontSize = 12.sp)
        Text("基于 BBDown 移植 · Jetpack Compose 重写", color = c.fgDim, fontSize = 10.5.sp,
            modifier = Modifier.padding(top = 2.dp, bottom = 24.dp))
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
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Dimens.screenPadding),
    ) {
        Text("使用说明", color = c.fgBright, fontSize = 18.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 14.dp, bottom = 12.dp))

        HelpBlock(
            "快速开始",
            listOf(
                "1. 左侧「新建下载」粘贴视频链接或 BV 号，点解析",
                "2. 选择分P、清晰度、下载内容后点「开始下载」",
                "3. 在任务列表查看进度，完成后到输出目录取文件",
            ),
        )
        HelpBlock(
            "搜索与批量下载",
            listOf(
                "「搜索」页可搜 UP 主或视频，点卡片直接进入下载",
                "UP 主投稿列表支持分页浏览，点任一视频即可下载",
                "新建下载支持空格分隔多个链接批量解析",
            ),
        )
        HelpBlock(
            "登录说明",
            listOf(
                "网页版登录态会过期（约一个月），到「账号」页重新扫码",
                "TV 版登录更持久，但部分功能仍依赖网页版",
                "登录失效时接口会明确报错，不会假装成功",
            ),
        )
        HelpBlock(
            "常见问题",
            listOf(
                "「无可用音视频流」：多为登录失效或该视频需要大会员",
                "「账号未登录(code=-101)」：网页版登录已过期，重新扫码",
                "下载中断：任务支持断点续传，重试会从断点继续",
                "混流卡住：内置超时机制，超时会自动终止并保留原文件",
            ),
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun HelpBlock(title: String, lines: List<String>) {
    val c = AppTheme.colors
    Column(
        Modifier.fillMaxWidth().padding(vertical = 6.dp)
            .clip(RoundedCornerShape(Dimens.radiusLg))
            .background(c.cardBg)
            .border(1.dp, c.cardBorder, RoundedCornerShape(Dimens.radiusLg))
            .padding(12.dp),
    ) {
        Text(title, color = c.accent, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        lines.forEach {
            Text(it, color = c.fg, fontSize = 11.5.sp, lineHeight = 17.sp,
                modifier = Modifier.padding(vertical = 2.dp))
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
