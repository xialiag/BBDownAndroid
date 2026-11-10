package com.bbdown.app.ui.screens

import com.bbdown.app.ui.formatDuration

import com.bbdown.app.ui.SvgPath
import com.bbdown.app.ui.VideoItem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bbdown.app.core.VideoTrack
import com.bbdown.app.ui.AppViewModel
import com.bbdown.app.ui.components.ErrorRow
import com.bbdown.app.ui.components.LoadingRow
import com.bbdown.app.ui.components.Pill
import com.bbdown.app.ui.components.PressableBox
import com.bbdown.app.ui.components.SectionTitle
import com.bbdown.app.ui.components.SmoothProgressBar
import com.bbdown.app.ui.components.StaggeredItem
import com.bbdown.app.ui.style.Style
import com.bbdown.app.ui.style.page
import com.bbdown.app.ui.theme.AppTheme
import com.bbdown.app.ui.theme.MonoFamily
import com.bbdown.app.ui.theme.Dimens

/** 下载模式选项 */
// 文案与原版 renderEditor_ParseFlow 的 modeOpts 一致（下拉显示完整说明）
private val DOWNLOAD_MODES = listOf(
    "all" to "完整下载(含字幕/封面/弹幕)",
    "video_only" to "仅视频(有声不含附加)",
    "audio_only" to "仅音频",
    "subtitle_only" to "仅字幕",
    "cover_only" to "仅封面",
    "danmaku_only" to "仅弹幕",
)

private val CODECS = listOf("avc" to "AVC", "hevc" to "HEVC", "av1" to "AV1")

/**
 * 新建下载页。
 * 动效：
 *  - 解析完成时结果区从上方展开淡入
 *  - 批量解析进度条平滑推进
 *  - 分P 选中状态用颜色插值过渡
 */
@Composable
private fun AddTaskForm(vm: AppViewModel) {
    val c = AppTheme.colors
    var keyword by remember { mutableStateOf(vm.addTaskInput) }
    var advanced by remember { mutableStateOf(false) }
    var showCollection by remember { mutableStateOf(false) }
    // 原版 downloadOptsHTML 的高级复选框（按内容模式过滤，wv17_app.js:1420-1428）
    fun advItemsFor(mode: String): List<Pair<String, String>> = buildList {
        if (mode == "all") {
            add("skipSubtitle" to "跳过字幕")
            add("skipCover" to "跳过封面")
            add("skipMux" to "跳过混流")
            add("downloadDanmaku" to "附带弹幕")
        }
        if (mode == "all" || mode == "subtitle_only") add("skipAi" to "跳过AI字幕")
        if (mode == "all" || mode == "video_only") add("videoAscending" to "视频升序(最小体积)")
        if (mode == "all" || mode == "audio_only") add("audioAscending" to "音频升序(最小体积)")
        add("forceHttp" to "强制HTTP")
    }
    // 换视频（videoInfo 变化）时复位合集面板，避免上一个视频的展开状态残留
    LaunchedEffect(vm.videoInfo?.bvid) { vm.collectionPanelOpen = false }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).page(),
    ) {
        Style.H1("新建下载任务")
        // .view h1{margin:0 0 4px} + .view .lead{margin:0 0 8px}：h1 的 padding(bottom=4) 已含，
        // 但 .lead 前还需 p 的 margin-top 6px（实测 base h1底→lead顶 12.7dp，原缺 1.4dp）
        Text("输入B站视频链接，支持批量(空格分割)", color = c.fgDim, fontSize = 13.sp,
            modifier = Modifier.padding(top = 1.5.dp, bottom = 8.dp))

        // 输入行。原版 input[type=text]{padding:9px 10px;font-size:13px;border:1px solid border-light;
        // border-radius:8px} 单行 → 实际高度 9+9+13*1.2+2 ≈ 35.6dp（实测 base 35.6dp）。
        // 此前用 height(44.dp)+maxLines(3) 导致内容撑高到 64dp。
        // 实测 base 按钮底→hint 顶 17.1dp；Compose 用 14+6=20dp 后实测 22.9dp（偏大 5.8dp）
        // → bottom 取 8.dp
        Row(Modifier.padding(top = 1.5.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.bgInput)
                    .border(1.dp, c.borderLight, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicTextField(
                    value = keyword,
                    onValueChange = { keyword = it; vm.updateAddTaskInput(it) },
                    singleLine = true,
                    textStyle = TextStyle(color = c.fgBright, fontSize = 13.sp),
                    cursorBrush = SolidColor(c.accent),
                    decorationBox = { inner ->
                        Box {
                            if (keyword.isEmpty()) {
                                Text("视频/番剧/课程链接，或 BV/av/ep/ss/md 号",
                                    color = c.fgDim.copy(alpha = 0.6f), fontSize = 13.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            inner()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.width(8.dp))
            // 原版「解析」按钮始终可点击（无 disabled 态）；空输入时由 VM toast「请输入链接」
            Style.Button(
                if (vm.addTaskLoading) "解析中" else "解析",
                onClick = { vm.parseAndLoad(keyword) },
                kind = Style.Kind.Primary,
                enabled = !vm.addTaskLoading,
            )
        }

        // 原版 hint 行（renderAddTask）：单个: `BV1aE5T65Ebt` / `ep12345` · 批量: 空格分割多个链接
        /* 原版全站无全局 code 样式（仅 .fp-vars-table code 有底块）：
           addtask 的 <code> 继承父级，即 11px var(--fg-dim) 无背景、无等宽 */
        val hintStyle = SpanStyle(color = c.fgDim, fontSize = 11.sp)
        val codeStyle = SpanStyle(color = c.fgDim, fontSize = 11.sp)
        Text(
            buildAnnotatedString {
                withStyle(hintStyle) { append("单个: ") }
                withStyle(codeStyle) { append("BV1aE5T65Ebt") }
                withStyle(hintStyle) { append(" / ") }
                withStyle(codeStyle) { append("ep12345") }
                withStyle(hintStyle) { append(" · 批量: 空格分割多个链接") }
            },
            // .parse-box{margin-bottom:14px} + hint{margin-top:6px}（非合并）→ 共 20dp
            modifier = Modifier.padding(top = 6.dp),
        )

        // 批量解析进度
        AnimatedVisibility(
            visible = vm.batchLoading,
            enter = expandVertically(tween(200)) + fadeIn(tween(160)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
        ) {
            Column(Modifier.padding(top = 12.dp)) {
                LoadingRow("正在批量解析…（已处理 ${vm.batchProgress} 个）")
                SmoothProgressBar(
                    progress = if (vm.batchProgress <= 0) 0f else (vm.batchProgress.toFloat() / (vm.batchProgress + 1)),
                )
            }
        }

        vm.addTaskError?.let { err ->
            ErrorRow(err, null, Modifier.padding(top = 10.dp))
        }

        // 单视频解析结果
        AnimatedVisibility(
            visible = vm.videoInfo != null,
            enter = expandVertically(tween(260)) + fadeIn(tween(200)),
            exit = shrinkVertically(tween(200)) + fadeOut(tween(150)),
        ) {
            vm.videoInfo?.let { info ->
                Column(Modifier.padding(top = 14.dp)) {
                    // 原版 renderEditor_ParseFlow：<div class="vc-list"> 内放一个完整
                    // videoCardHTML（showUpper:true），不是自造的简化封面行
                    VideoCard(
                        VideoItem(
                            bvid = info.bvid,
                            title = info.title,
                            pic = info.pic,
                            ownerName = info.upperName,
                            ownerFace = info.ownerFace,
                            ownerMid = info.ownerMid,
                            duration = formatDuration(info.duration),
                            play = info.play,
                            danmaku = info.danmaku,
                            pubdate = info.pubTime,
                        ),
                        checked = null,
                        onClick = { },
                    )

                    // 合集横幅（原版 .collection-banner：检测到合集时显示入口）
                    vm.collectionInfo?.let { col ->
                        // .collection-banner{display:flex;gap:12px;padding:12px 14px;margin-bottom:14px;
                        //   border:1px solid var(--accent);border-radius:12px;
                        //   background:linear-gradient(135deg,rgba(251,114,153,.08),rgba(251,114,153,.03))}
                        Row(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            c.accent.copy(alpha = 0.08f),
                                            c.accent.copy(alpha = 0.03f),
                                        )
                                    )
                                )
                                .border(1.dp, c.accent, RoundedCornerShape(12.dp))
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("合集：${col.title}", color = c.fgBright, fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("共 ${vm.collectionVideos.size} 个视频", color = c.fgDim, fontSize = 11.sp,
                                    modifier = Modifier.padding(top = 2.dp))
                            }
                            Style.Button("下载整个合集", { vm.collectionPanelOpen = true },
                                kind = Style.Kind.Primary, fontSize = 12.sp)
                        }
                        Spacer(Modifier.height(12.dp))
                    }

                    // 分P 选择（原版 wv17_app.js:1513-1525 + CSS :469-477）
                    //   .compact-row：label.field-label「分P选择」+「N/M 已选」+ 全选(auto)/取消(10px 3/8)
                    //   .page-list{max-height:220px;overflow:auto;border 1px;radius 8;card-bg;mb 14}
                    //   .page-item{gap:10px;padding:10px 12px;border-bottom 1px border-light；末项无}
                    if (info.pages.size > 1) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("分P选择", color = c.fgTitle, fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium)
                            Text("${vm.selectedPages.size}/${info.pages.size} 已选",
                                color = c.fgDim, fontSize = 11.sp)
                            Spacer(Modifier.weight(1f))
                            Style.Button("全选", { vm.selectAllPages(true, info.pages.map { it.index }) },
                                fontSize = 10.sp, padV = 3.dp, padH = 8.dp)
                            Style.Button("取消", { vm.selectAllPages(false, emptyList()) },
                                fontSize = 10.sp, padV = 3.dp, padH = 8.dp)
                        }
                        Spacer(Modifier.height(8.dp))
                        Column(
                            Modifier.fillMaxWidth()
                                .heightIn(max = 220.dp)
                                .verticalScroll(rememberScrollState())
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.cardBg)
                                .border(1.dp, c.cardBorder, RoundedCornerShape(8.dp))
                                .padding(bottom = 14.dp),
                        ) {
                            info.pages.forEachIndexed { i, p ->
                                val sel = vm.selectedPages.contains(p.index)
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clickable { vm.togglePage(p.index) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    // .checkbox{18x18;border 2px border-light;radius 4;bg-input}
                                    Box(
                                        Modifier.size(18.dp).clip(RoundedCornerShape(4.dp))
                                            .background(if (sel) c.accent else c.bgInput)
                                            .border(2.dp, if (sel) c.accent else c.borderLight,
                                                RoundedCornerShape(4.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (sel) SvgPath("M5 10.5L8.5 14L15 7", Color.White,
                                            Modifier.size(11.dp))
                                    }
                                    // .pi-title{12.5px;fg;nowrap ellipsis}
                                    Text("P${p.index} ${p.title}", color = c.fg, fontSize = 12.5.sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f))
                                }
                                if (i != info.pages.lastIndex) {
                                    // .page-item{border-bottom:1px solid var(--border-light)}
                                    Box(Modifier.fillMaxWidth().height(1.dp).background(c.borderLight))
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                    }

                    // 下载选项（原版 downloadOptsHTML）：内容/视频流/音频流 均为 .compact-field + 下拉
                    val mode = vm.settings["downloadMode"] ?: "all"
                    // 原版：showVstream = mode in (all, video_only)；showAudio = mode in (all, video_only, audio_only)
                    val showVstream = mode == "all" || mode == "video_only"
                    val showAudio = mode == "all" || mode == "video_only" || mode == "audio_only"
                    val play = vm.playInfo

                    Column(
                        Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CsField("内容") {
                            CsDropdown(
                                label = DOWNLOAD_MODES.firstOrNull { it.first == mode }?.second ?: "完整下载",
                                options = DOWNLOAD_MODES.map { it.second },
                                selectedIndex = DOWNLOAD_MODES.indexOfFirst { it.first == mode }.coerceAtLeast(0),
                                onSelect = { vm.saveSetting("downloadMode", DOWNLOAD_MODES[it].first) },
                            )
                        }
                        if (showVstream && play != null && play.videos.isNotEmpty()) {
                            val vs = play.videos.take(8)
                            CsField("视频流") {
                                CsDropdown(
                                    label = vs.getOrNull(vm.selectedVideoIndex)?.let(::streamShortLabel) ?: "",
                                    options = vs.map(::streamShortLabel),
                                    selectedIndex = vm.selectedVideoIndex.coerceIn(0, vs.lastIndex),
                                    onSelect = { vm.selectVideoIndex(it) },
                                    subLines = vs.map { v ->
                                        listOfNotNull(
                                            v.codecs, v.res,
                                            v.bandwidth.takeIf { it > 0 }?.let { "${it}kbps" },
                                        ).joinToString(" · ")
                                    },
                                )
                            }
                        }
                        if (showAudio) {
                            val auds = play?.audios?.take(6) ?: emptyList()
                            if (auds.isNotEmpty()) {
                                CsField("音频流") {
                                    CsDropdown(
                                        label = auds.getOrNull(vm.selectedAudioIndex)
                                            ?.let { streamShortAudioLabel(it.codecs, it.bandwidth) } ?: "",
                                        options = auds.map { streamShortAudioLabel(it.codecs, it.bandwidth) },
                                        selectedIndex = vm.selectedAudioIndex.coerceIn(0, auds.lastIndex),
                                        onSelect = { vm.selectAudioIndex(it) },
                                    )
                                }
                            } else {
                                // 无 audioOpts 时真值用 .pill-group：自动 / M4A / FLAC / E-AC-3
                                // （wv17_app.js:1404-1411）
                                val codes = listOf("auto", "m4a", "flac", "e-ac-3")
                                val labels = listOf("自动", "M4A", "FLAC", "E-AC-3")
                                val cur = vm.settings["preferAudio"] ?: "m4a"
                                CsField("音频流") {
                                    Style.SegmentedTabs(
                                        options = labels,
                                        selected = codes.indexOf(cur).coerceAtLeast(0),
                                        onSelect = { vm.saveSetting("preferAudio", codes[it]) },
                                        fillWidth = false,
                                    )
                                }
                            }
                        }
                    }

                    // 高级选项（原版：仅 all/video_only/audio_only/subtitle_only 显示，并按模式过滤复选框）
                    val advMode = mode
                    val showAdv = advMode == "all" || advMode == "video_only" ||
                        advMode == "audio_only" || advMode == "subtitle_only"
                    if (showAdv) {
                        Spacer(Modifier.height(12.dp))
                        PressableBox(onClick = { advanced = !advanced }, modifier = Modifier.padding(vertical = 4.dp)) {
                            Text(
                                (if (advanced) "▾ " else "▸ ") + "高级选项",
                                color = c.fgTitle, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                            )
                        }
                        AnimatedVisibility(
                            visible = advanced,
                            enter = expandVertically(tween(220)) + fadeIn(tween(160)),
                            exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
                        ) {
                            // 条件与原版一致（wv17_app.js L1418-1430）
                            val advItems = advItemsFor(advMode)
                            Column(Modifier.padding(top = 8.dp)) {
                                OptionCard {
                                    advItems.forEachIndexed { i, (key, label) ->
                                        OptionRow(
                                            label = label,
                                            checked = vm.settings[key] == "true",
                                            last = false,
                                            onToggle = {
                                                val on = vm.settings[key] == "true"
                                                vm.saveSetting(key, if (on) "false" else "true")
                                            },
                                        )
                                    }
                                    // 命名模板（原版 wv17_app.js L1432-1465）：
                                    //   isCollection: 单P/多P 或 合集/合集多P 两个模板
                                    //   multiPage:    「多P命名模板」
                                    //   否则:         「单P命名模板」
                                    val col = vm.collectionInfo
                                    val multiPage = (vm.videoInfo?.pages?.size ?: 0) > 1
                                    val isSeries = false
                                    when {
                                        col != null -> {
                                            PatternField("${if (isSeries) "单P" else "合集"}命名模板",
                                                "filePatternCollection", "{collectionIndex}. {pageTitle}", vm)
                                            PatternField("${if (isSeries) "多P" else "合集多P"}命名模板",
                                                "filePatternCollectionMultiPage",
                                                "{collectionIndex}. {videoTitle} P{pageNumber}", vm)
                                        }
                                        multiPage -> PatternField("多P命名模板",
                                            "filePatternMultiPage", "{pageTitle} P{pageNumber}", vm)
                                        else -> PatternField("单P命名模板",
                                            "filePattern", "{pageTitle}", vm)
                                    }
                                    FilePatternVarsTable()
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    Style.Button(
                        "开始下载",
                        { vm.submitDownload() },
                        kind = Style.Kind.Primary,
                        modifier = Modifier.fillMaxWidth(),
                        fontSize = 14.sp,
                    )
                    Spacer(Modifier.height(24.dp))
                }
            }
        }

        // 批量解析结果 —— 严格对照 renderBatchFlow（wv17_app.js:1543-1586）：
        //   <p class="lead">共 N 个视频，M 个解析成功[，K个失败]</p>
        //   失败项 .batch-error-item{color:error;font-size:12px;padding:4px 0}，文案 "url: error"
        //   <div class="vc-list"> 成功项用 videoCardHTML（完整视频卡片，序号从 1 开始）
        if (vm.batchResults.isNotEmpty() || vm.batchErrors.isNotEmpty()) {
            val total = vm.batchResults.size + vm.batchErrors.size
            Style.Lead(
                "共 $total 个视频，${vm.batchResults.size} 个解析成功" +
                    if (vm.batchErrors.isNotEmpty()) "，${vm.batchErrors.size}个失败" else ""
            )
            if (vm.batchErrors.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                    vm.batchErrors.forEach { e ->
                        Text(e, color = c.error, fontSize = 12.sp,
                            modifier = Modifier.padding(vertical = 4.dp))
                    }
                }
            }
            if (vm.batchResults.isNotEmpty()) {
                // .vc-list{gap:10px}；点击卡片进入详情（原版此页卡片无 onclick，仅展示）
                Column(Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    vm.batchResults.forEachIndexed { i, item ->
                        StaggeredItem(i) {
                            VideoCard(item) { vm.navigateToAddTaskWith(item.bvid) }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                // 原版批量页同样渲染 downloadOptsHTML(optsCfg)：
                //   .compact-opts 里只有「内容」（showStreams:false 隐藏视频流/音频流）
                val batchMode = vm.settings["downloadMode"] ?: "all"
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CsField("内容") {
                        CsDropdown(
                            label = DOWNLOAD_MODES.firstOrNull { it.first == batchMode }?.second
                                ?: "完整下载",
                            options = DOWNLOAD_MODES.map { it.second },
                            selectedIndex = DOWNLOAD_MODES.indexOfFirst { it.first == batchMode }
                                .coerceAtLeast(0),
                            onSelect = { vm.saveSetting("downloadMode", DOWNLOAD_MODES[it].first) },
                        )
                    }
                }
                if (batchMode == "all" || batchMode == "video_only" ||
                    batchMode == "audio_only" || batchMode == "subtitle_only"
                ) {
                    Spacer(Modifier.height(12.dp))
                    PressableBox(onClick = { advanced = !advanced },
                        modifier = Modifier.padding(vertical = 4.dp)) {
                        Text((if (advanced) "▾ " else "▸ ") + "高级选项",
                            color = c.fgTitle, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                    AnimatedVisibility(
                        visible = advanced,
                        enter = expandVertically(tween(220)) + fadeIn(tween(160)),
                        exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
                    ) {
                        Column(Modifier.padding(top = 8.dp)) {
                            OptionCard {
                                advItemsFor(batchMode).forEach { (key, label) ->
                                    OptionRow(
                                        label = label,
                                        checked = vm.settings[key] == "true",
                                        last = false,
                                        onToggle = {
                                            val on = vm.settings[key] == "true"
                                            vm.saveSetting(key, if (on) "false" else "true")
                                        },
                                    )
                                }
                                // isCollection:true → 命名模板用合集版本（wv17_app.js:1432-1444）
                                PatternField("合集命名模板", "filePatternCollection",
                                    "{collectionIndex}. {pageTitle}", vm)
                                PatternField("合集多P命名模板", "filePatternCollectionMultiPage",
                                    "{collectionIndex}. {videoTitle} P{pageNumber}", vm)
                                FilePatternVarsTable()
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                // 原版 downloadOptsHTML 的 btnLabel「批量下载全部」
                Style.Button(
                    "批量下载全部",
                    { vm.submitBatchDownload() },
                    kind = Style.Kind.Primary,
                    fill = true,
                    fontSize = 14.sp,
                )
            }
            Spacer(Modifier.height(16.dp))
        }


    }
}

/** `.compact-field{display:flex;flex-direction:column;gap:5px}` + `>label{font-size:10.5px;color:fg-title;font-weight:600;letter-spacing:.3px;text-transform:uppercase;opacity:.7}` */
@Composable
private fun CsField(label: String, content: @Composable () -> Unit) {
    val c = AppTheme.colors
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            label.uppercase(), color = c.fgTitle.copy(alpha = 0.7f), fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold, letterSpacing = 0.3.sp,
        )
        content()
    }
}

/** 视频流简短标签（原版 csStreamShortLabel：dfn + codecs + fps） */
private fun streamShortLabel(v: VideoTrack): String =
    listOfNotNull(v.dfn, v.codecs, v.fps.takeIf { it.isNotBlank() }?.let { "${it}fps" })
        .filter { it.isNotBlank() }.joinToString(" ")

private fun streamShortAudioLabel(codecs: String, bandwidth: Long): String =
    listOfNotNull(codecs, bandwidth.takeIf { it > 0 }?.let { "${it}kbps" })
        .filter { it.isNotBlank() }.joinToString(" · ")

/**
 * 原版自定义下拉（.cs-btn + .cs-panel）：
 *   .cs-btn{pill-bg;border:1px solid pill-border;radius 12;padding:9px 14px;font-size:12.5px}
 *   .cs-panel{absolute;top:100%+6px;dropdown-bg;border:1px solid card-border;radius 14;padding:5px;
 *             max-height:260px;box-shadow:0 8px 32px rgba(251,114,153,.15)}  z-index:30
 *   .cs-option{padding:11px 14px;radius 10;margin:2px 0} .sel{color:accent;bg rgba(251,114,153,.08)}
 *   流选项双行：.cos-main(13px dfn+fps) / .cos-sub(11px codecs·res·bandwidth)
 *
 * 面板用 Popup 实现（原版是 absolute 浮层不占布局流）；用 Column 会撑高内容并被状态栏/键盘遮挡。
 */
@Composable
private fun CsDropdown(
    label: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    subLines: List<String>? = null,
) {
    val c = AppTheme.colors
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(c.pillBg)
                .border(1.dp, if (open) c.accent else c.pillBorder, RoundedCornerShape(12.dp))
                .clickable { open = !open }
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label, color = c.fgBright, fontSize = 12.5.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Text("▼", color = if (open) c.accent else c.fgDim, fontSize = 8.sp)
        }
        if (open) {
            androidx.compose.ui.window.Popup(
                onDismissRequest = { open = false },
                properties = androidx.compose.ui.window.PopupProperties(focusable = true),
            ) {
                Column(
                    Modifier
                        .width(340.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.dropdownBg)
                        .border(1.dp, c.cardBorder, RoundedCornerShape(14.dp))
                        .padding(5.dp)
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    options.forEachIndexed { i, opt ->
                        val sel = i == selectedIndex
                        Row(
                            Modifier.fillMaxWidth()
                                .padding(vertical = 2.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sel) c.accent.copy(alpha = 0.08f) else Color.Transparent)
                                .clickable { onSelect(i); open = false }
                                .padding(horizontal = 12.dp, vertical = if (subLines != null) 8.dp else 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (subLines != null) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        opt, color = if (sel) c.accent else c.fgBright,
                                        fontSize = 13.sp, fontWeight = FontWeight.Medium,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                    if (subLines[i].isNotEmpty()) {
                                        Text(
                                            subLines[i],
                                            color = if (sel) c.accent.copy(alpha = 0.75f) else c.fgDim,
                                            fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    opt, color = if (sel) c.accent else c.fg, fontSize = 12.5.sp,
                                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (sel) Text("✓", color = c.accent, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

/** `.opt-list.compact{background:card-bg;border:1px solid card-border;border-radius:10px;overflow:hidden}` */
@Composable
private fun OptionCard(content: @Composable () -> Unit) {
    val c = AppTheme.colors
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(c.cardBg)
            .border(1.dp, c.cardBorder, RoundedCornerShape(10.dp)),
    ) { content() }
}

/**
 * `.opt-item{display:flex;align-items:center;gap:10px;padding:10px 12px}` +
 * `.checkbox{16x16;border:2px solid border-light;border-radius:3px;background:bg-input}`（勾选 = accent 底 + 白勾）
 */
@Composable
private fun OptionRow(label: String, checked: Boolean, last: Boolean, onToggle: () -> Unit) {
    val c = AppTheme.colors
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable { onToggle() }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(16.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (checked) c.accent else c.bgInput)
                    .border(2.dp, if (checked) c.accent else c.borderLight, RoundedCornerShape(3.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (checked) SvgCheck(Modifier.size(10.dp), Color.White)
            }
            Spacer(Modifier.width(10.dp))
            Text(label, color = c.fg, fontSize = 13.sp)
        }
        if (!last) Box(Modifier.fillMaxWidth().height(1.dp).background(c.borderLight))
    }
}

/** 白色对勾（原版 .checkbox:checked::after 的勾角） */
@Composable
private fun SvgCheck(modifier: Modifier = Modifier, color: Color) {
    androidx.compose.foundation.Canvas(modifier) {
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(size.width * 0.12f, size.height * 0.52f)
            lineTo(size.width * 0.40f, size.height * 0.80f)
            lineTo(size.width * 0.88f, size.height * 0.22f)
        }
        drawPath(
            path, color,
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = size.minDimension * 0.22f,
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
                join = androidx.compose.ui.graphics.StrokeJoin.Round,
            ),
        )
    }
}

/** 命名模板输入（原版 `.opt-item` 纵向布局 + `.text-input{font-size:11px;padding:4px 8px}`） */
@Composable
private fun PatternField(label: String, key: String, default: String, vm: AppViewModel) {
    val c = AppTheme.colors
    var text by remember(key) { mutableStateOf(vm.settings[key] ?: default) }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(label, color = c.fg, fontSize = 11.sp)
        BasicTextField(
            value = text,
            onValueChange = { text = it; vm.saveSetting(key, it) },
            singleLine = true,
            textStyle = TextStyle(color = c.fgBright, fontSize = 11.sp),
            cursorBrush = SolidColor(c.accent),
            modifier = Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(c.bgInput)
                .border(1.dp, c.borderLight, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(c.borderLight))
}

/** 可用变量表（原版 filePatternVarsTable，18 个变量） */
@Composable
internal fun FilePatternVarsTable() {
    val c = AppTheme.colors
    val vars = listOf(
        "{videoTitle}" to "视频标题",
        "{pageNumber}" to "分P序号",
        "{pageNumberWithZero}" to "分P序号(补零)",
        "{pageTitle}" to "分P标题",
        "{collectionIndex}" to "合集/系列序号",
        "{bvid}" to "BV号",
        "{aid}" to "AV号",
        "{cid}" to "分P CID",
        "{dfn}" to "画质名称",
        "{res}" to "分辨率",
        "{fps}" to "帧率",
        "{videoCodecs}" to "视频编码",
        "{videoBandwidth}" to "视频码率",
        "{audioCodecs}" to "音频编码",
        "{audioBandwidth}" to "音频码率",
        "{ownerName}" to "UP主名称",
        "{ownerMid}" to "UP主MID",
        "{publishDate}" to "发布时间",
    )
    // .fp-vars-table{max-height:200px;overflow-y:auto;margin:6px 0;border:1px solid border;radius 6}
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
            .heightIn(max = 200.dp)
            .clip(RoundedCornerShape(6.dp))
            .border(1.dp, c.border, RoundedCornerShape(6.dp))
            .verticalScroll(rememberScrollState()),
    ) {
        // 表头（th{background:bg-activity;color:accent;padding:4px 8px}）
        Row(Modifier.fillMaxWidth().background(c.bgActivity).padding(horizontal = 8.dp, vertical = 4.dp)) {
            Text("变量", color = c.accent, fontSize = 10.sp, modifier = Modifier.weight(1f))
            Text("说明", color = c.accent, fontSize = 10.sp, modifier = Modifier.weight(1f))
        }
        vars.forEach { (v, desc) ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    v, color = c.fgBright, fontSize = 10.sp, fontFamily = MonoFamily,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(3.dp))
                        .background(c.bgInput).padding(horizontal = 4.dp, vertical = 1.dp),
                )
                Text(desc, color = c.fgDim, fontSize = 10.sp, modifier = Modifier.weight(1f))
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.borderLight))
        }
    }
}

/**
 * 新建下载页入口。原版 renderEditor 在 `_collectionVideos` 有值时整页替换为
 * renderCollectionSelection（合集选择页），否则才是 renderAddTask/renderEditor_ParseFlow。
 */
@Composable
fun AddTaskScreen(vm: AppViewModel) {
    if (vm.collectionPanelOpen && vm.collectionInfo != null) {
        CollectionSelectView(vm)
    } else {
        AddTaskForm(vm)
    }
}

/** 合集选择页（原版 renderCollectionSelection, wv17_app.js:3375-3409） */
@Composable
private fun CollectionSelectView(vm: AppViewModel) {
    val c = AppTheme.colors
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).page()) {
    // 合集选择页（原版 renderCollectionSelection, wv17_app.js:3375-3409）：
    //   subHeader『选择合集视频』→ #tabs 常驻条（AppRoot）
    //   <p class="lead">合集：{title} · 共 N 个视频</p>
    //   .compact-row{margin-bottom:12px}：全选 / 取消全选 / N/M 已选（右对齐，margin-left:auto）
    //   .vc-list{gap:10px}：完整 videoCardHTML + checkboxData（默认全选）
    //   .btn-row{margin-top:14px}：下载选中视频
    if (vm.collectionInfo != null) {
        Style.Lead("合集：${vm.collectionInfo?.title} · 共 ${vm.collectionVideos.size} 个视频")
        Row(
            Modifier.fillMaxWidth().padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Style.Button("全选", { vm.selectAllCollection(true) },
                fontSize = 11.sp, padV = 5.dp, padH = 10.dp)
            Style.Button("取消全选", { vm.selectAllCollection(false) },
                fontSize = 11.sp, padV = 5.dp, padH = 10.dp)
            Spacer(Modifier.weight(1f))
            Text("${vm.collectionSelected.size}/${vm.collectionVideos.size} 已选",
                color = c.fgDim, fontSize = 11.sp)
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            vm.collectionVideos.forEachIndexed { i, v ->
                StaggeredItem(i) {
                    VideoCard(
                        v,
                        checked = vm.collectionSelected.contains(v.bvid),
                        onClick = { vm.toggleCollectionItem(v.bvid) },
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp)) {
            Style.Button("下载选中视频", { vm.submitCollectionDownload() },
                kind = Style.Kind.Primary, fontSize = 14.sp)
        }
        Spacer(Modifier.height(16.dp))
    }
    }
}
