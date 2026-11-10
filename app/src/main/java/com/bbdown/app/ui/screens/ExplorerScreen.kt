package com.bbdown.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.with
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bbdown.app.core.DownloadTask
import com.bbdown.app.ui.AppViewModel
import com.bbdown.app.ui.SvgPath
import com.bbdown.app.ui.components.EmptyState
import com.bbdown.app.ui.components.BBDownLogo
import com.bbdown.app.ui.style.Style
import com.bbdown.app.ui.style.page
import com.bbdown.app.ui.theme.AppTheme
import com.bbdown.app.ui.theme.MonoFamily
import com.bbdown.app.ui.theme.Spec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 任务列表 / 任务详情。
 *
 * 严格按原版 renderExplorer + renderTaskItemsHTML + renderTaskDetail 的结构实现：
 *  - 无任务：.welcome-hero 空状态
 *  - 有任务：.sb-items.main-task-list 卡片列表（封面背景 + 状态滤镜 + #序号 + BV号 + 进度覆盖层）
 *  - 点卡片：任务详情（.detail-cover / .state-pill / .progress-wrap / .stat-grid）
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun ExplorerScreen(vm: AppViewModel) {
    val selected = vm.tasks.find { it.taskId == vm.selectedTaskId }

    AnimatedContent(
        targetState = selected,
        transitionSpec = {
            if (targetState != null) {
                (slideInHorizontally(tween(280)) { it / 4 } + fadeIn(tween(220))) with fadeOut(tween(160))
            } else {
                fadeIn(tween(220)) with (slideOutHorizontally(tween(260)) { it / 4 } + fadeOut(tween(160)))
            }
        },
        label = "explorerDetail",
    ) { task ->
        if (task != null) TaskDetail(vm, task) else TaskList(vm)
    }
}

// ==================== 任务列表 ====================

@Composable
private fun TaskList(vm: AppViewModel) {
    val c = AppTheme.colors
    val tasks = vm.tasks
    // Composable 内不能用 return（会破坏 Compose slot table）
    if (tasks.isEmpty()) {
        // .view{padding:16px;max-width:760px;margin:0 auto}
        EmptyHero(Modifier.fillMaxWidth().page())
    } else TaskListView(vm, tasks)
}

@Composable
private fun TaskListView(vm: AppViewModel, tasks: List<DownloadTask>) {
    val c = AppTheme.colors
    val filtered = vm.filteredTasks()
    Column(Modifier.fillMaxSize()) {
        // 分类筛选栏已上移到 #editor 顶部的 .tabs 常驻条（原版 renderTaskTabsBar 语义）

        if (filtered.isEmpty()) {
            // 原版 .sb-empty 内联 style="padding:30px 16px" + line-height:1.7 + text-align:center
            Box(
                Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 30.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                Text(
                    "该分类下暂无任务", color = c.fgDim, fontSize = 12.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    lineHeight = 20.4.sp,
                )
            }
        } else {
            // .main-task-list{padding:4px 8px} + .main-task-list .task-item{margin:4px 0}
            // → 容器左右 8dp；相邻卡片间距 = 4+4 = 8dp；首尾各 4dp（容器 4 + 卡片 4）
            LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 8.dp),
            ) {
                itemsIndexed(filtered, key = { i, t -> "${t.taskId}@$i" }) { idx, t ->
                    TaskCard(
                        t, idx + 1,
                        manageMode = vm.manageMode,
                        selected = vm.taskSelected.contains(t.taskId),
                        onSwipe = {
                            if (vm.manageMode) vm.swipeSelectTask(t.taskId)
                            else vm.enterTaskManage(t.taskId)
                        },
                    ) {
                        if (vm.manageMode) vm.toggleTaskSelect(t.taskId) else vm.selectedTaskId = t.taskId
                    }
                }
            }
        }
    }
}

/**
 * 任务卡片。CSS `.task-item`：
 *   display:flex; align-items:center; gap:10px; padding:14px; margin:0 4px;
 *   border-radius:12px; min-height:92px; position:relative; overflow:hidden
 *   .ti-bg{ position:absolute; inset:-4px; background-size:cover;
 *           filter:brightness(.93) saturate(1.02); transform:scale(1.08) }
 *   .ti-shade{ inset:0; box-shadow:inset 0 0 18px 8px rgba(0,0,0,.16) }
 *   .ti-index{ top:6px; left:8px; font-size:12px; font-weight:700; color:rgba(251,114,153,.55) }
 *   .ti-bv{ bottom:6px; right:8px; font-size:9.5px; color:var(--ti-bv-color); font-family:mono }
 *   .ti-progress{ top:0; left:0; bottom:0; background:linear-gradient(90deg,rgba(251,114,153,.18),rgba(251,114,153,.06)) }
 *   .ti-title{ font-size:13px; color:#fff; font-weight:500; text-shadow:0 1px 4px rgba(0,0,0,.7) }
 *   .ti-sub{ font-size:11px; color:rgba(255,255,255,.85); margin-top:4px }
 */
@Composable
private fun TaskCard(
    t: DownloadTask,
    index: Int,
    manageMode: Boolean = false,
    selected: Boolean = false,
    onSwipe: (Float) -> Unit = {},
    onClick: () -> Unit,
) {
    val c = AppTheme.colors
    val hasCover = t.pic.isNotEmpty()
    val pct = (t.progress.coerceIn(0f, 1f) * 100).roundToInt()
    val running = t.isRunning

    val scale by animateFloatAsState(1f, label = "cardScale")

    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 92.dp)
            .clip(RoundedCornerShape(12.dp))
            .then(
                if (hasCover) Modifier
                else Modifier.background(c.cardBg).border(1.dp, c.cardBorder, RoundedCornerShape(12.dp))
            )
            .then(
                if (manageMode && selected) Modifier.border(2.dp, c.accent, RoundedCornerShape(12.dp))
                else Modifier
            )
            // 原版 bindTaskItemEvents：横向拖动 >10px 记为滑动，松手时 |dx|>50 触发
            //   非管理模式 → enterTaskManage(该卡)；管理模式 → swipeSelectTask 范围选择
            .pointerInput(t.taskId, manageMode) {
                var startX = 0f
                var dx = 0f
                var dragged = false
                detectHorizontalDragGestures(
                    onDragStart = { startX = it.x; dx = 0f; dragged = false },
                    onHorizontalDrag = { _, delta ->
                        dx += delta
                        if (kotlin.math.abs(dx) > 10f) dragged = true
                    },
                    onDragEnd = {
                        if (dragged && kotlin.math.abs(dx) > 50f) onSwipe(dx)
                    },
                    onDragCancel = { },
                )
            }
            .clickable { onClick() },
    ) {
        // .ti-check：管理模式下的圆形勾选框
        if (manageMode) {
            Box(
                Modifier.align(Alignment.CenterStart).padding(start = 10.dp).size(20.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    // .ti-check{background:rgba(0,0,0,.3);border:2px solid var(--border-light)}
                    .background(if (selected) c.accent else Color.Black.copy(alpha = 0.3f))
                    .border(2.dp, if (selected) c.accent else c.borderLight, RoundedCornerShape(percent = 50)),
                contentAlignment = Alignment.Center,
            ) { if (selected) Text("✓", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
        // .ti-bg：封面铺满作背景
        if (hasCover) {
            AsyncImage(
                model = normalizePic(t.pic),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize().alpha(0.93f),
            )
            // .ti-shade{box-shadow:inset 0 0 18px 8px rgba(0,0,0,.16), inset 0 0 36px 2px rgba(0,0,0,.06)}
            // 只压暗边缘、中部保持封面清晰
            Box(
                Modifier.matchParentSize().background(
                    Brush.radialGradient(
                        0f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.16f)
                    )
                )
            )
        }

        // .ti-progress{position:absolute;top:0;left:0;bottom:0;width:$pct%}
        //   background:linear-gradient(90deg,rgba(251,114,153,.18),rgba(251,114,153,.06));
        //   border-right:1.5px solid rgba(251,114,153,.45)
        // 原版仅在 status 1/2/3（解析中/下载中/合并中）显示
        if (t.isRunning) {
            Box(Modifier.matchParentSize()) {
                Row(
                    Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Start,
                ) {
                    Box(
                        Modifier
                            .fillMaxHeight().fillMaxWidth(t.progress.coerceIn(0f, 1f))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(c.accent.copy(alpha = 0.18f), c.accent.copy(alpha = 0.06f))
                                )
                            )
                            // border-right:1.5px solid rgba(251,114,153,.45)
                            .drawBehind {
                                drawLine(
                                    color = c.accent.copy(alpha = 0.45f),
                                    start = Offset(size.width - 1.5f / 2, 0f),
                                    end = Offset(size.width - 1.5f / 2, size.height),
                                    strokeWidth = 1.5f,
                                )
                            }
                    )
                }
            }
        }

        // 覆盖层：.ti-index{top:6px;left:8px} / .ti-bv{bottom:6px;right:8px}
        // 二者是相对 .task-item 绝对定位（卡片 padding 之外），所以单独一层、不套 14dp padding
        Box(Modifier.matchParentSize()) {
            Text(
                "#$index",
                color = c.accent.copy(alpha = 0.55f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp,
                modifier = Modifier.align(Alignment.TopStart).padding(start = 8.dp, top = 6.dp),
            )
            val bv = extractBv(t.url)
            if (bv.isNotEmpty()) {
                // --ti-bv-color：深色 rgba(255,255,255,.45)
                Text(
                    bv,
                    color = if (hasCover) Color.White.copy(alpha = 0.45f) else c.fgDim,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = MonoFamily,
                    letterSpacing = 0.3.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 6.dp)
                        .widthIn(max = 120.dp),
                )
            }
        }

        // .ti-body{align-self:flex-end;padding-bottom:2px}：卡片内 14dp padding
        Box(Modifier.matchParentSize().padding(
            if (manageMode) PaddingValues(start = 40.dp, top = 14.dp, end = 14.dp, bottom = 14.dp)
            else PaddingValues(14.dp)
        )) {
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(end = 60.dp, bottom = 2.dp)) {
                Text(
                    t.title,
                    color = if (hasCover) Color.White else c.fg,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(t.status, hasCover)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        // 真值 .ti-sub 内容 = statusDot + (pageCount>1 ? " · NP" : "")，
                        // 不含百分比（进度由 .ti-progress 覆盖层表达）
                        buildString {
                            append(statusText(t.status))
                            if (t.pages.size > 1) append(" · ${t.pages.size}P")
                        },
                        color = if (hasCover) Color.White.copy(alpha = 0.85f) else c.fgDim,
                        fontSize = 11.sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * 状态圆点（原版 taskStatusDot + .dot-* 配色）：
 *   .dot-done{background:badge-done-bg(#1f3a1f);color:success}
 *   .dot-failed{background:badge-fail-bg(#3a1f1f);color:error}
 *   .dot-canceled{background:border-light;color:fg-dim}
 *   .dot-paused{background:warn;color:#fff}
 *   有封面时（.has-cover .dot-*）改亮色半透明底 + 亮字，保证叠在封面上可见
 */
@Composable
private fun StatusDot(status: Int, hasCover: Boolean = false) {
    val c = AppTheme.colors
    // (bg, fg) 对应原版 .dot-* 与 .has-cover .dot-*
    val (bg, fg) = when (status) {
        DownloadTask.STATUS_DONE ->
            if (hasCover) Color(0x4089D185) to Color(0xFFA8E8A4) else Color(0xFF1F3A1F) to c.success
        DownloadTask.STATUS_FAILED ->
            if (hasCover) Color(0x40F48771) to Color(0xFFF6A898) else Color(0xFF3A1F1F) to c.error
        DownloadTask.STATUS_CANCELED ->
            if (hasCover) Color(0x1AFFFFFF) to Color(0x66FFFFFF) else c.borderLight to c.fgDim
        DownloadTask.STATUS_PAUSED ->
            if (hasCover) Color(0x4DCCA700) to Color(0xFFFFD966) else c.warn to Color.White
        DownloadTask.STATUS_PARSING, DownloadTask.STATUS_DOWNLOADING, DownloadTask.STATUS_MUXING ->
            c.accent.copy(alpha = if (hasCover) 0.25f else 1f) to Color.White
        else -> c.fgDim.copy(alpha = if (hasCover) 0.25f else 1f) to Color.White
    }
    // 运行中呼吸
    val infinite = rememberInfiniteTransition(label = "dot")
    val a by if (status == DownloadTask.STATUS_DOWNLOADING || status == DownloadTask.STATUS_PARSING || status == DownloadTask.STATUS_MUXING) {
        infinite.animateFloat(1f, 0.4f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse), label = "dotA")
    } else {
        remember { androidx.compose.runtime.mutableStateOf(1f) }
    }
    // 原版 .dot 尺寸见 taskStatusDot：小方点 + 内嵌文字/图标色
    Box(
        Modifier.size(6.dp).alpha(a).clip(RoundedCornerShape(percent = 50))
            .background(bg).border(0.dp, fg),
    )
}

private fun statusText(status: Int): String = when (status) {
    DownloadTask.STATUS_PENDING -> "等待中"
    DownloadTask.STATUS_PARSING -> "解析中"
    DownloadTask.STATUS_DOWNLOADING -> "下载中"
    DownloadTask.STATUS_MUXING -> "合并中"
    DownloadTask.STATUS_DONE -> "已完成"
    DownloadTask.STATUS_FAILED -> "失败"
    DownloadTask.STATUS_CANCELED -> "已取消"
    DownloadTask.STATUS_PAUSED -> "已暂停"
    else -> "未知"
}

private fun extractBv(url: String): String {
    val m = Regex("[Bb][Vv]1[0-9A-Za-z]{9}").find(url)
    return m?.value ?: ""
}

// ==================== 空状态 ====================

/** .welcome-hero：64px logo + 26px/200 标题 + 12px 粉色副标题 + 13px 提示 */
@Composable
private fun EmptyHero(modifier: Modifier = Modifier) {
    val c = AppTheme.colors
    Column(
        modifier.padding(
            start = Spec.WelcomeHero.padH, end = Spec.WelcomeHero.padH,
            top = Spec.WelcomeHero.padTop, bottom = Spec.WelcomeHero.padBottom,
        ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // .logo-big 容器 64px，内部 <svg width=56 height=56> 是 inline 元素，坐在文本基线上
        // （vertical-align:baseline）→ 实际顶部对齐容器顶部，而非垂直居中。
        // 实测原版：SVG 顶 = 容器顶，故这里用 TopCenter（居中会多出 4dp，导致 hero 整体下移）。
        Box(Modifier.size(Spec.WelcomeHero.logoSize), contentAlignment = Alignment.TopCenter) {
            BBDownLogo(Modifier.size(Spec.WelcomeHero.logoSvgSize))
        }
        Spacer(Modifier.height(Spec.WelcomeHero.logoMarginBottom))
        Text("BBDown", color = c.fgBright, fontSize = Spec.WelcomeHero.h1Size,
            fontWeight = Spec.WelcomeHero.h1Weight, letterSpacing = Spec.WelcomeHero.h1LetterSpacing,
            lineHeight = Spec.WelcomeHero.h1LineHeight)
        Spacer(Modifier.height(Spec.WelcomeHero.verMarginTop))
        Text("B站视频下载器", color = c.accent, fontSize = Spec.WelcomeHero.verSize,
            letterSpacing = Spec.WelcomeHero.verLetterSpacing)
        Spacer(Modifier.height(14.dp))
        // .lead margin-top:14px
        Text("点击左侧「新建下载」开始", color = c.fgDim, fontSize = 13.sp)
    }
}

// ==================== 任务详情 ====================

/**
 * 任务详情。CSS：
 *   .detail-cover{ width:100%; max-height:200px; object-fit:contain; border-radius:8px; margin-bottom:14px }
 *   h1{ font-size:20px; font-weight:300 }  .detail-meta{ font-size:12px; color:fg-dim }
 *   .state-pill{ font-size:11px; padding:3px 9px; border-radius:10px; font-weight:600 }
 *   .progress-bar{ height:6px; border-radius:3px }  .progress-info{ font-size:11.5px; mono }
 *   .stat-grid{ grid 2列; gap:8px }  .stat-card{ padding:12px; radius:8px }
 */
@Composable
private fun TaskDetail(vm: AppViewModel, t: DownloadTask) {
    val c = AppTheme.colors
    val pct = (t.progress.coerceIn(0f, 1f) * 100).roundToInt()
    val running = t.isRunning

    LazyColumn(Modifier.fillMaxSize().page()) {
        // 标题
        item {
            // 真值 renderTaskDetail 用 <h1>${t.title}</h1>（wv17_app.js:1159），
            // 即 .view h1{font-size:20px;font-weight:300;margin:0 0 4px}，不是 .detail-title。
            Style.H1(t.title)
            // .detail-meta{color:fg-dim;font-size:12px;margin-bottom:16px}
            Text(
                buildString {
                    if (t.pages.size > 1) append("${t.pages.size} 个分P · ")
                    append("创建于 ${SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(t.createTime * 1000))}")
                },
                color = c.fgDim, fontSize = 12.sp,
            )
            Spacer(Modifier.height(16.dp))
        }
        // 封面
        if (t.pic.isNotEmpty()) {
            item {
                AsyncImage(
                    model = normalizePic(t.pic),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp)
                        .clip(RoundedCornerShape(8.dp)).background(c.cardBg),
                )
                Spacer(Modifier.height(14.dp))
            }
        }
        // 状态胶囊
        item {
            Row(
                Modifier.clip(RoundedCornerShape(10.dp))
                    // .state-running{background:badge-run-bg(#3d1f2a);color:accent}
                    // .state-success{background:badge-done-bg(#1f3a1f);color:success}
                    // .state-failed{background:badge-fail-bg(#3a1f1f);color:error}
                    // .state-paused{background:rgba(204,167,0,.2);color:warn}
                    .background(
                        when (t.status) {
                            DownloadTask.STATUS_DONE -> Color(0xFF1F3A1F)
                            DownloadTask.STATUS_FAILED -> Color(0xFF3A1F1F)
                            DownloadTask.STATUS_PAUSED -> Color(0x33CCA700)
                            else -> Color(0xFF3D1F2A)
                        }
                    )
                    .padding(horizontal = 9.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusDot(t.status)
                Spacer(Modifier.width(5.dp))
                Text(statusText(t.status), fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                    color = when (t.status) {
                        DownloadTask.STATUS_DONE -> c.success
                        DownloadTask.STATUS_FAILED -> c.error
                        DownloadTask.STATUS_PAUSED -> c.warn
                        else -> c.accent
                    })
            }
            Spacer(Modifier.height(14.dp))
        }
        // 错误信息（原版 .task-err：color error / 12px / padding 10 / bg error-bg / radius 4）
        if (t.errorMsg.isNotEmpty()) {
            item {
                Text(
                    t.errorMsg, color = c.error, fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(c.errorBg)
                        .padding(10.dp),
                )
            }
        }
        // 进度
        item {
            SmoothProgress(t.progress, t.status)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    buildString {
                        append("$pct%")
                        if (running && t.speed > 0) append(" · ${fmtSpeed(t.speed)}")
                    },
                    color = c.fgDim, fontSize = 11.5.sp, fontFamily = MonoFamily,
                )
                Text(
                    if (t.status == DownloadTask.STATUS_DONE && t.totalBytes > 0) fmtBytes(t.totalBytes)
                    else "${fmtBytes(t.downloadedBytes)} / ${if (t.totalBytes > 0) fmtBytes(t.totalBytes) else "?"}",
                    color = c.fgDim, fontSize = 11.5.sp, fontFamily = MonoFamily,
                )
            }
            Spacer(Modifier.height(14.dp))
        }
        // .stat-grid{display:grid;grid-template-columns:1fr 1fr;gap:8px;margin:14px 0}
        item {
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatCard("状态", statusText(t.status), Modifier.weight(1f))
                StatCard("分P数", "${t.pages.size}", Modifier.weight(1f))
            }
            Spacer(Modifier.height(14.dp))
        }
        // 输出文件（原版 wv17_app.js L1177-1191）
        // .file-item{display:flex;align-items:center;gap:8px;padding:10px;card-bg;border card-border;
        //            radius 8;margin-top:8px;font-size:12px}
        //   svg 文件图标(16px, fg-dim) | .fi-content(.fi-name 12.5px fg-bright 500 +
        //   .fi-path-full 10.5px mono fg-dim .7) | 「打开」按钮(btn-sec 11px padding 4px 10px)
        if (t.outputFiles.isNotEmpty()) {
            item { Style.H2("输出文件") }
            items(t.outputFiles.size) { i ->
                val f = t.outputFiles[i]
                val parts = f.split('/')
                val fileName = parts.lastOrNull()?.ifEmpty { f } ?: f
                val dirPath = parts.dropLast(1).joinToString("/")
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.cardBg)
                        .border(1.dp, c.cardBorder, RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // 原版内联 SVG: M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z
                    SvgPath("M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z",
                        c.fgDim, Modifier.size(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            fileName, color = c.fgBright, fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (dirPath.isNotEmpty()) {
                            Text(
                                dirPath, color = c.fgDim.copy(alpha = 0.7f), fontSize = 10.5.sp,
                                fontFamily = MonoFamily, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Style.Button("打开", { vm.openFile(f) }, kind = Style.Kind.Secondary,
                        fontSize = 11.sp, padV = 4.dp, padH = 10.dp)
                }
            }
        }
        // 操作按钮
        item {
            Spacer(Modifier.height(14.dp))
            // 原版 .detail-actions{display:flex;gap:8px;flex-wrap:wrap;margin-top:14px;align-items:center}
            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 暂停/继续/重试：btn-primary + 14px 图标（wv17_app.js L1194-1196）
                when {
                    running || t.status == DownloadTask.STATUS_PENDING ->
                        Style.Button("暂停", { vm.pauseTask(t.taskId) }, kind = Style.Kind.Primary, fontSize = 13.sp,
                            modifier = Modifier.widthIn(min = 110.dp),  // .da-toggle{min-width:110px}
                            iconPath = "M6 5h4v14H6zm8 0h4v14h-4z")
                    t.status == DownloadTask.STATUS_PAUSED ->
                        Style.Button("继续下载", { vm.resumeTask(t.taskId) }, kind = Style.Kind.Primary, fontSize = 13.sp,
                            modifier = Modifier.widthIn(min = 110.dp),
                            iconPath = "M8 5v14l11-7z")
                    t.status == DownloadTask.STATUS_FAILED || t.status == DownloadTask.STATUS_CANCELED ->
                        Style.Button("重试", { vm.retryTask(t.taskId) }, kind = Style.Kind.Primary, fontSize = 13.sp,
                            modifier = Modifier.widthIn(min = 110.dp),
                            iconPath = "M17.65 6.35A7.96 7.96 0 0 0 12 4a8 8 0 1 0 7.74 10h-2.08A6 6 0 1 1 12 6c1.66 0 3.14.69 4.22 1.78L13 11h7V4z")
                }
                // 取消下载：btn-danger（仅运行中）
                if (running) {
                    Style.Button("取消下载", { vm.cancelTask(t.taskId) }, kind = Style.Kind.Danger, fontSize = 13.sp,
                        modifier = Modifier.widthIn(min = 90.dp))  // .da-sec{min-width:90px}
                }
                // 删除：da-delete（透明底 + border-light 边框），且仅「非运行中且未完成」时显示
                if (!running && t.status != DownloadTask.STATUS_DONE) {
                    Style.Button("删除", { vm.removeTask(t.taskId); vm.selectedTaskId = null },
                        kind = Style.Kind.Outline, fontSize = 13.sp, padV = 8.dp, padH = 14.dp,
                        iconPath = "M6 19a2 2 0 0 0 2 2h8a2 2 0 0 0 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z")
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** `.stat-card{ padding:12px; radius:8px }` + `.sc-label{ 10.5px uppercase }` + `.sc-value{ 16px mono }` */
@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    val c = AppTheme.colors
    Column(
        modifier.clip(RoundedCornerShape(8.dp)).background(c.cardBg)
            .border(1.dp, c.cardBorder, RoundedCornerShape(8.dp)).padding(12.dp),
    ) {
        Text(label.uppercase(), color = c.fgDim, fontSize = 10.5.sp, letterSpacing = 0.5.sp)
        Spacer(Modifier.height(3.dp))
        Text(value, color = c.fgBright, fontSize = 16.sp, fontFamily = MonoFamily)
    }
}

/** `.progress-bar{ height:6px; radius:3px }` + `.progress-fill` 渐变 + shimmer */
@Composable
private fun SmoothProgress(progress: Float, status: Int) {
    val c = AppTheme.colors
    val animated by animateFloatAsState(progress.coerceIn(0f, 1f), tween(420), label = "prog")
    Box(
        Modifier.fillMaxWidth().height(6.dp)
            .clip(RoundedCornerShape(3.dp)).background(c.borderLight)
    ) {
        Box(
            Modifier.fillMaxWidth(animated).height(6.dp).clip(RoundedCornerShape(3.dp))
                .background(
                    when (status) {
                        DownloadTask.STATUS_DONE -> androidx.compose.ui.graphics.SolidColor(c.success)
                        DownloadTask.STATUS_FAILED -> androidx.compose.ui.graphics.SolidColor(c.error)
                        else -> Brush.horizontalGradient(listOf(c.accent, c.accentBtnHover))
                    }
                )
        )
    }
}

// ==================== 工具 ====================

internal fun fmtBytes(b: Long): String = when {
    b <= 0 -> "0 B"
    b >= 1_073_741_824 -> String.format("%.2f GB", b / 1_073_741_824.0)
    b >= 1_048_576 -> String.format("%.2f MB", b / 1_048_576.0)
    b >= 1024 -> String.format("%.1f KB", b / 1024.0)
    else -> "$b B"
}

internal fun fmtSpeed(bps: Long): String = if (bps <= 0) "" else "${fmtBytes(bps)}/s"

/** B站图片地址规整 */
internal fun normalizePic(pic: String): String {
    if (pic.isEmpty()) return ""
    var p = pic
    if (p.startsWith("//")) p = "https:$p"
    else if (!p.startsWith("http")) p = "https://$p"
    if (p.contains("hdslb.com") && !p.contains("@")) p = "$p@336w_189h_1c.webp"
    return p
}
