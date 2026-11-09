package com.bbdown.app.ui.screens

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
import com.bbdown.app.ui.theme.Dimens

/** 下载模式选项 */
private val DOWNLOAD_MODES = listOf(
    "all" to "完整下载",
    "video_only" to "仅视频",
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
fun AddTaskScreen(vm: AppViewModel) {
    val c = AppTheme.colors
    var keyword by remember { mutableStateOf(vm.addTaskInput) }
    var advanced by remember { mutableStateOf(false) }
    var showCollection by remember { mutableStateOf(false) }
    // 换视频（videoInfo 变化）时复位合集面板，避免上一个视频的展开状态残留
    LaunchedEffect(vm.videoInfo?.bvid) { showCollection = false }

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
        // .view .lead{margin:0 0 8px} + .parse-box 上方 p 的 margin 6px（非合并）= 14dp
        Row(Modifier.padding(top = 1.5.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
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
            Style.Button(
                if (vm.addTaskLoading) "解析中" else "解析",
                onClick = { vm.parseAndLoad(keyword) },
                kind = Style.Kind.Primary,
                enabled = !vm.addTaskLoading && keyword.isNotBlank(),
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
                    Row {
                        Box(
                            Modifier.width(110.dp).aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(Dimens.radiusMd)).background(c.bgInput),
                        ) {
                            if (info.pic.isNotEmpty()) {
                                AsyncImage(
                                    model = normalizePic(info.pic), contentDescription = null,
                                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(info.title, color = c.fgBright, fontSize = 13.sp,
                                fontWeight = FontWeight.Medium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            if (info.upperName.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text(info.upperName, color = c.fgDim, fontSize = 11.sp)
                            }
                        }
                    }

                    // 合集横幅（原版 .collection-banner：检测到合集时显示入口）
                    vm.collectionInfo?.let { col ->
                        Row(
                            Modifier.fillMaxWidth().padding(top = 12.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.accent.copy(alpha = 0.12f))
                                .border(1.dp, c.accent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("合集：${col.title}", color = c.fgBright, fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("共 ${vm.collectionVideos.size} 个视频", color = c.fgDim, fontSize = 11.sp,
                                    modifier = Modifier.padding(top = 2.dp))
                            }
                            Style.Button("下载整个合集", { showCollection = true },
                                kind = Style.Kind.Primary, fontSize = 12.sp)
                        }
                        Spacer(Modifier.height(12.dp))
                    }

                    // 分P 选择
                    if (info.pages.size > 1) {
                        SectionTitle("分P (${vm.selectedPages.size}/${info.pages.size})")
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Style.Button("全选", { vm.selectAllPages(true, info.pages.map { it.index }) }, fontSize = 11.sp)
                            Style.Button("取消全选", { vm.selectAllPages(false, emptyList()) }, fontSize = 11.sp)
                        }
                        Spacer(Modifier.height(6.dp))
                        info.pages.forEach { p ->
                            val sel = vm.selectedPages.contains(p.index)
                            PressableBox(
                                onClick = { vm.togglePage(p.index) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp)
                                    .clip(RoundedCornerShape(Dimens.radiusSm))
                                    .background(if (sel) c.bgActive else c.bgInput)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        Modifier.size(14.dp).clip(RoundedCornerShape(4.dp))
                                            .background(if (sel) c.accent else c.pillBg)
                                            .border(1.dp, if (sel) c.accent else c.pillBorder, RoundedCornerShape(4.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) { if (sel) Text("✓", color = androidx.compose.ui.graphics.Color.White, fontSize = 10.sp) }
                                    Spacer(Modifier.width(8.dp))
                                    Text("P${p.index} ${p.title}", color = c.fg, fontSize = 11.5.sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }

                    // 下载模式
                    SectionTitle("内容")
                    Column {
                        DOWNLOAD_MODES.chunked(3).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(bottom = 6.dp)) {
                                row.forEach { (value, label) ->
                                    Pill(label, (vm.settings["downloadMode"] ?: "all") == value,
                                        { vm.saveSetting("downloadMode", value) })
                                }
                            }
                        }
                    }

                    // 编码
                    SectionTitle("视频编码")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CODECS.forEach { (value, label) ->
                            Pill(label, (vm.settings["preferCodec"] ?: "avc") == value,
                                { vm.saveSetting("preferCodec", value) })
                        }
                    }

                    // 流选择（已解析到具体流时）
                    vm.playInfo?.let { play ->
                        // 视频/音频流：单选项，按索引判定（VideoTrack.id 是画质 ID，同画质多条编码会重复）
                        if (play.videos.isNotEmpty()) {
                            SectionTitle("视频流 (${play.videos.size})")
                            StreamList(
                                items = play.videos.take(8).map { v ->
                                    listOfNotNull(
                                        v.dfn, v.res, v.codecs,
                                        v.bandwidth.takeIf { it > 0 }?.let { "${it}kbps" },
                                    ).joinToString(" · ")
                                },
                                selectedIndex = vm.selectedVideoIndex,
                                onSelect = { vm.selectVideoIndex(it) },
                            )
                        }
                        if (play.audios.isNotEmpty()) {
                            SectionTitle("音频流 (${play.audios.size})")
                            StreamList(
                                items = play.audios.take(6).map { a ->
                                    listOfNotNull(a.codecs, a.bandwidth.takeIf { it > 0 }?.let { "${it}kbps" })
                                        .joinToString(" · ")
                                },
                                selectedIndex = vm.selectedAudioIndex,
                                onSelect = { vm.selectAudioIndex(it) },
                            )
                        }
                    }

                    // 高级选项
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
                        // 与设置页「高级默认值」一致的卡片列表：
                        // .opt-list.compact{card-bg;border;radius 10;overflow hidden} + 分隔线 opt-item
                        Column(Modifier.padding(top = 8.dp)) {
                            OptionCard {
                                listOf(
                                    "skipSubtitle" to "跳过字幕",
                                    "skipCover" to "跳过封面",
                                    "skipAi" to "跳过AI字幕",
                                    "skipMux" to "跳过混流",
                                    "downloadDanmaku" to "附带弹幕",
                                    "forceHttp" to "强制HTTP",
                                ).forEachIndexed { i, (key, label) ->
                                    OptionRow(
                                        label = label,
                                        checked = vm.settings[key] == "true",
                                        last = i == 5,
                                        onToggle = {
                                            val on = vm.settings[key] == "true"
                                            vm.saveSetting(key, if (on) "false" else "true")
                                        },
                                    )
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

        // 批量解析结果
        if (vm.batchResults.isNotEmpty() || vm.batchErrors.isNotEmpty()) {
            SectionTitle("批量解析结果：成功 ${vm.batchResults.size} 个" +
                if (vm.batchErrors.isNotEmpty()) "，失败 ${vm.batchErrors.size} 个" else "")
            vm.batchResults.forEachIndexed { i, item ->
                StaggeredItem(i) {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(Dimens.radiusSm))
                            .background(c.cardBg).padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("✓", color = c.success, fontSize = 12.sp)
                        Spacer(Modifier.width(8.dp))
                        Text(item.title, color = c.fg, fontSize = 11.5.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    }
                }
            }
            vm.batchErrors.forEach { e ->
                Text("✗ $e", color = c.error, fontSize = 11.sp, modifier = Modifier.padding(vertical = 2.dp))
            }
            Spacer(Modifier.height(14.dp))
            // 原版「批量下载全部」按钮（renderBatchFlow 的 btnAction）
            if (vm.batchResults.isNotEmpty()) {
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

        // 合集选择面板（原版 renderCollectionSelection）
        if (showCollection && vm.collectionInfo != null) {
            Spacer(Modifier.height(16.dp))
            Style.H2("选择合集视频")
            Text("合集：${vm.collectionInfo?.title} · 共 ${vm.collectionVideos.size} 个视频",
                color = c.fgDim, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Style.Button("全选", { vm.selectAllCollection(true) }, fontSize = 11.sp)
                Style.Button("取消全选", { vm.selectAllCollection(false) }, fontSize = 11.sp)
                Spacer(Modifier.weight(1f))
                Text("${vm.collectionSelected.size}/${vm.collectionVideos.size} 已选",
                    color = c.fgDim, fontSize = 11.sp)
            }
            Spacer(Modifier.height(8.dp))
            vm.collectionVideos.forEachIndexed { i, v ->
                val sel = vm.collectionSelected.contains(v.bvid)
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (sel) c.bgActive else c.bgInput)
                        .clickable { vm.toggleCollectionItem(v.bvid) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(14.dp).clip(RoundedCornerShape(4.dp))
                            .background(if (sel) c.accent else c.pillBg)
                            .border(1.dp, if (sel) c.accent else c.pillBorder, RoundedCornerShape(4.dp)),
                        contentAlignment = Alignment.Center,
                    ) { if (sel) Text("✓", color = Color.White, fontSize = 10.sp) }
                    Spacer(Modifier.width(8.dp))
                    Text("${i + 1}. ${v.title}", color = c.fg, fontSize = 12.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(12.dp))
            Style.Button("下载选中视频 (${vm.collectionSelected.size})",
                { vm.submitCollectionDownload() }, kind = Style.Kind.Primary, fill = true, fontSize = 14.sp)
        }

        Spacer(Modifier.height(24.dp))
    }
}

/**
 * 流列表（单选）：与设置页「高级默认值」一致的卡片列表样式
 * （.opt-list.compact：card-bg 圆角容器 + 分隔线 + 选中项 accent）
 */
@Composable
private fun StreamList(items: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    val c = AppTheme.colors
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(c.cardBg)
            .border(1.dp, c.cardBorder, RoundedCornerShape(10.dp)),
    ) {
        items.forEachIndexed { i, label ->
            val sel = i == selectedIndex
            Row(
                Modifier.fillMaxWidth()
                    .clickable { onSelect(i) }
                    .background(if (sel) c.bgActive else Color.Transparent)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(14.dp).clip(CircleShape)
                        .background(if (sel) c.accent else Color.Transparent)
                        .border(1.5.dp, if (sel) c.accent else c.borderLight, CircleShape),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    label, color = if (sel) c.accent else c.fg, fontSize = 11.5.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            if (i != items.lastIndex) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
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
                if (checked) {
                    // 白色对勾
                    SvgCheck(Modifier.size(10.dp), Color.White)
                }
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
    Canvas(modifier) {
        val path = Path().apply {
            moveTo(size.width * 0.12f, size.height * 0.52f)
            lineTo(size.width * 0.40f, size.height * 0.80f)
            lineTo(size.width * 0.88f, size.height * 0.22f)
        }
        drawPath(path, color, style = Stroke(width = size.minDimension * 0.22f,
            cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
