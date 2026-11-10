package com.bbdown.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.with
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.bbdown.app.ui.SvgPath
import androidx.compose.ui.graphics.Color
import com.bbdown.app.ui.theme.MonoFamily
import com.bbdown.app.ui.icons.BBIcons
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bbdown.app.ui.AppViewModel
import com.bbdown.app.ui.UpperItem
import com.bbdown.app.ui.VideoItem
import com.bbdown.app.ui.components.EmptyState
import com.bbdown.app.ui.components.ErrorRow
import com.bbdown.app.ui.components.LoadingRow
import com.bbdown.app.ui.components.Pill
import com.bbdown.app.ui.components.PressableBox
import com.bbdown.app.ui.components.StaggeredItem
import com.bbdown.app.ui.style.Style
import com.bbdown.app.ui.style.page
import com.bbdown.app.ui.theme.AppTheme
import com.bbdown.app.ui.theme.Spec
import com.bbdown.app.ui.theme.Dimens

/**
 * 搜索页：UP主 / 视频 双模式，支持搜索结果点进 UP 投稿列表。
 * 动效：
 *  - 模式切换用 AnimatedContent 横向滑动
 *  - 结果列表逐项错峰淡入
 *  - 进入 UP 投稿 / 返回 有左右转场
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun SearchScreen(vm: AppViewModel) {
    val c = AppTheme.colors
    var keyword by remember { mutableStateOf(vm.searchKeyword) }

    // UP 投稿列表 与 搜索结果 之间切换
    AnimatedContent(
        targetState = vm.currentUpper != null,
        transitionSpec = {
            if (targetState) {
                (slideInHorizontally(tween(280)) { it / 3 } + fadeIn(tween(200))) with fadeOut(tween(150))
            } else {
                fadeIn(tween(200)) with (slideOutHorizontally(tween(260)) { it / 3 } + fadeOut(tween(150)))
            }
        },
        label = "searchUpper",
    ) { inUpper ->
        if (inUpper) {
            vm.currentUpper?.let { UpperVideoList(vm, it) }
        } else {
            Column(Modifier.fillMaxSize().page()) {
                Style.H1("搜索")
                // 原版：未登录时显示引导；已登录显示搜索表单与结果。
                // 关键：Composable 内绝不能写 return / return@label（非局部返回会破坏
                // Compose slot table，运行时抛 ArrayIndexOutOfBoundsException at Stack.pop，
                // 这正是"点搜索崩溃"的根因）。这里改用 if-else 分支。
                if (!vm.webLogin && !vm.tvLogin) {
                    LoginRequiredHint { vm.navigate(com.bbdown.app.ui.View.Account) }
                } else {
                    SearchForm(vm, keyword) { keyword = it }
                }
            }
        }
    }
}

/** 未登录引导。原版 `.detail-empty{display:flex;flex-direction:column;align-items:center;
 *  justify-content:center;height:100%;text-align:center;padding:24px;min-height:240px}` —— 垂直居中 */
@Composable
private fun LoginRequiredHint(onGoLogin: () -> Unit) {
    val c = AppTheme.colors
    Column(
        // .detail-empty{min-height:240px;padding:24px;justify-content:center}
        // 实测原版图标顶距 h1 底 125px(45.5dp)；Compose 顶部对齐 24dp 时差 9.1dp → 33dp 校准
        Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 33.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top,
    ) {
        Icon(
            BBIcons.Account, contentDescription = null,
            tint = c.fgDim.copy(alpha = 0.4f),
            modifier = Modifier.size(48.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text("搜索功能需要登录B站账号", color = c.fg, fontSize = 14.sp)
        // flex column 中子元素 margin 不合并：p{margin-top:4px} + p 的 margin-bottom 6px + button{margin-top:16px}
        Spacer(Modifier.height(4.dp))
        Text("登录后可搜索UP主和视频，并直接下载", color = c.fgDim, fontSize = 12.sp)
        Spacer(Modifier.height(22.dp))
        Style.Button("去登录", onGoLogin, kind = Style.Kind.Primary)
    }
}

/** 搜索表单 + 结果区 */
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.SearchForm(
    vm: AppViewModel,
    keyword: String,
    onKeywordChange: (String) -> Unit,
) {
    val c = AppTheme.colors
    Style.Lead("搜索B站UP主或视频，支持直接下载")

    // .search-type-tabs{display:flex;gap:4px;padding:3px;border-radius:10px;margin-bottom:14px}
    // button{flex:1;padding:7px 12px;border-radius:8px;font-size:12px}
    // 注意与 .pill-group（gap:3px / button 6px 14px / radius 7px）不同，不能沿用默认值。
    Style.SegmentedTabs(
        options = listOf("UP主", "视频"),
        selected = vm.searchMode,
        onSelect = { vm.changeSearchMode(it) },
        itemPadV = 7.dp,
        itemPadH = 12.dp,
        itemRadius = 8.dp,
        gap = 4.dp,
        modifier = Modifier.padding(bottom = 14.dp),
    )

    // 输入行：input + 「搜索」按钮等高
    Row(verticalAlignment = Alignment.CenterVertically) {
        Style.Input(
            value = keyword,
            onValueChange = onKeywordChange,
            modifier = Modifier.weight(1f),
            placeholder = if (vm.searchMode == 0) "输入UP主名称…" else "输入视频关键词…",
        )
        Spacer(Modifier.width(8.dp))
        Style.Button(
            "搜索", { vm.search(keyword) },
            kind = Style.Kind.Primary,
            enabled = !vm.searchLoading,
        )
    }
    // 原版提示行（input 下方 margin-top:6px，常驻）
    Text(
        if (vm.searchMode == 0) "搜索UP主，查看投稿视频列表，支持直接下载"
        else "搜索视频，点击直接下载或查看详情",
        color = c.fgDim, fontSize = 11.sp,
        modifier = Modifier.padding(top = 6.dp, bottom = 22.dp),   // .parse-box{margin-bottom:14px} + .form-section{margin-bottom:8px}
    )

    AnimatedVisibility(visible = vm.searchLoading, enter = fadeIn(tween(150)), exit = fadeOut(tween(120))) {
        LoadingRow("搜索中…")
    }
    vm.searchError?.let { ErrorRow(it, { vm.search(keyword) }) }

    if (!vm.searchLoading && vm.searchError == null) {
        if (vm.searchMode == 0) UpperResultList(vm) else VideoResultList(vm)
    }
}

@Composable
private fun UpperResultList(vm: AppViewModel) {
    // 原版空态文案 .empty-state「未找到相关UP主」（wv17_app.js:1880）；
    // 非空态是 <p class="lead">找到 N 个UP主</p>（:1884），不是 11.5sp 小字。
    if (vm.upperResults.isEmpty()) {
        EmptyState("未找到相关UP主")
    } else LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Style.Lead("找到 ${vm.upperResults.size} 个UP主") }
        itemsIndexed(vm.upperResults, key = { i, u -> "${u.mid}@$i" }) { i, u ->
            StaggeredItem(i) { UpperCard(u) { vm.openUpper(u) } }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

/**
 * UP 主搜索结果卡片。严格对照 `renderSearchResultList`（wv17_app.js:1888）与
 * `.upper-card` CSS（wv17_app.css:973-1003）：
 *   .upper-card{ display:flex; align-items:center; gap:14px; padding:14px;
 *                card-bg; border 1px; radius 12 }
 *   .uc-avatar-wrap{52x52} + .official-badge{15x15; bottom/right -1px; border 1.5px card-bg}
 *   .uc-name{14px;600;fg-bright;margin-bottom:2px}            ← 无 V 徽标（badge 在头像上）
 *   .uc-uid{11.5px;fg-dim;mono;margin-bottom:2px}             renderUpperUid → "UID: xxx"
 *   .uc-sign{12px;fg-dim;line-height 1.4;1 行 ellipsis}       ← 空时用默认文案，仍渲染
 *   .uc-stats{display:flex;gap:12px;margin-top:4px} / .uc-stat{11px;fg-dim}
 *   .uc-arrow{18px;fill fg-dim;opacity .5}
 */
@Composable
private fun UpperCard(u: UpperItem, onClick: () -> Unit) {
    val c = AppTheme.colors
    PressableBox(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(Spec.UpperCard.radius))
            .background(c.cardBg)
            .border(1.dp, c.cardBorder, RoundedCornerShape(Spec.UpperCard.radius))
            .padding(Spec.UpperCard.padding),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spec.UpperCard.gap),
        ) {
            // .uc-avatar-wrap{52px} + .official-badge{15px;bottom:-1px;right:-1px}
            Box(Modifier.size(52.dp)) {
                Avatar(u.face, u.uname, 52.dp)
                if (u.officialType >= 0) {
                    // .official-personal{background:#FFB027} / .official-org{background:#7BAFF0}
                    // border:1.5px solid var(--card-bg)，内部 svg 8px 白
                    Box(
                        Modifier.align(Alignment.BottomEnd).size(15.dp)
                            .clip(CircleShape)
                            .background(if (u.officialType == 0) Color(0xFFFFB027) else Color(0xFF7BAFF0))
                            .border(1.5.dp, c.cardBg, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        SvgPath("M9 16.2l-3.5-3.5L4 14l5 5 11-11-1.5-1.4z", Color.White,
                            Modifier.size(8.dp))
                    }
                }
            }
            Column(Modifier.weight(1f)) {
                Text(u.uname, color = c.fgBright, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 2.dp))
                Text("UID: ${u.mid}", color = c.fgDim, fontSize = 11.5.sp, fontFamily = MonoFamily,
                    maxLines = 1, modifier = Modifier.padding(bottom = 2.dp))
                Text(
                    u.sign.ifEmpty { "这个UP主很懒，什么都没写" },
                    color = c.fgDim, fontSize = 12.sp, lineHeight = 16.8.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("粉丝 ${fmtCount(u.fans)}", color = c.fgDim, fontSize = 11.sp, maxLines = 1)
                    Text("投稿 ${u.videoCount} 个", color = c.fgDim, fontSize = 11.sp, maxLines = 1)
                }
            }
            // .uc-arrow{flex:0 0 auto;opacity:.5} 18px，fill var(--fg-dim)
            SvgPath("M9 6l6 6-6 6", c.fgDim.copy(alpha = 0.5f), Modifier.size(18.dp))
        }
    }
}

@Composable
private fun VideoResultList(vm: AppViewModel) {
    // 原版空态「未找到相关视频」（wv17_app.js:1837），非空态 <p class="lead">找到 N 个视频</p>
    if (vm.videoResults.isEmpty()) {
        EmptyState("未找到相关视频")
    } else LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Style.Lead("找到 ${vm.videoResults.size} 个视频") }
        itemsIndexed(vm.videoResults, key = { i, v -> "${v.bvid}@$i" }) { i, v ->
            StaggeredItem(i) {
                VideoCard(v) { vm.navigateToAddTaskWith(v.bvid) }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

/** UP 主投稿视频列表（带分页） */
@Composable
private fun UpperVideoList(vm: AppViewModel, upper: UpperItem) {
    val c = AppTheme.colors
    val state = vm.upperVideos
    Column(Modifier.fillMaxSize().page()) {
        // 顶部返回头已上移到 .tabs 常驻条（原版 subHeader 写入 #tabs）
        // 选择模式工具条 / 普通提示行（原版 renderUpperVideoList）
        // 原版 renderUpperVideoList（wv17_app.js:1985-1995）
        val totalText = if (state.total > 0) "${state.total} 个投稿" else "${state.items.size} 个投稿"
        if (vm.upperSelectMode) {
            // .compact-row{gap:8px;margin-bottom:10px;flex-wrap:wrap}
            Row(
                Modifier.fillMaxWidth().padding(bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("已选 ${vm.upperSelected.size} 个", color = c.fgDim, fontSize = 12.sp)
                Spacer(Modifier.weight(1f))
                Style.Button("全选本页", { vm.selectAllUpper(true) }, fontSize = 11.sp, padV = 5.dp, padH = 10.dp)
                Style.Button("取消全选", { vm.selectAllUpper(false) }, fontSize = 11.sp, padV = 5.dp, padH = 10.dp)
                Style.Button("下载选中 (${vm.upperSelected.size})", { vm.submitUpperDownload() },
                    kind = Style.Kind.Primary, fontSize = 11.sp, padV = 5.dp, padH = 12.dp)
                Style.Button("退出", { vm.toggleUpperSelectMode() }, fontSize = 11.sp, padV = 5.dp, padH = 10.dp)
            }
            Style.Lead("$totalText · 点击卡片勾选，可跨页选择")
        } else {
            Style.Lead("$totalText · 长按视频可批量选择")
        }

        when {
            state.loading && state.items.isEmpty() -> LoadingRow("正在加载投稿视频…")
            state.error != null && state.items.isEmpty() -> ErrorRow(state.error, { vm.loadUpperVideos(1) })
            state.items.isEmpty() -> EmptyState("该UP主暂无投稿视频")
            else -> {
                // .vc-list{display:flex;flex-direction:column;gap:10px}
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(state.items, key = { i, v -> "${v.bvid}@${v.title}@$i" }) { i, v ->
                        StaggeredItem(i) {
                            VideoCard(
                                v,
                                checked = if (vm.upperSelectMode) vm.upperSelected.contains(v.bvid) else null,
                                onLongClick = { if (!vm.upperSelectMode) { vm.toggleUpperSelectMode(); vm.toggleUpperItem(v.bvid) } },
                            ) {
                                if (vm.upperSelectMode) vm.toggleUpperItem(v.bvid)
                                else vm.navigateToAddTaskWith(v.bvid)
                            }
                        }
                    }
                    // 原版 <div class="fav-pagination">：该类在 CSS 中未定义（无间距、无居中，
                    // 由 inline 流排布），.page-info 继承 body 的 14px/var(--fg)。
                    item {
                        val totalPages = state.totalPages.coerceAtLeast(1)
                        if (totalPages > 1) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (state.page > 1) {
                                    Style.Button("上一页", { vm.loadUpperVideos(state.page - 1) },
                                        fontSize = 12.sp, enabled = !state.loading)
                                    Spacer(Modifier.width(4.dp))
                                }
                                Text("第 ${state.page} / $totalPages 页", color = c.fg, fontSize = 14.sp)
                                if (state.page < totalPages) {
                                    Spacer(Modifier.width(4.dp))
                                    Style.Button("下一页", { vm.loadUpperVideos(state.page + 1) },
                                        fontSize = 12.sp, enabled = !state.loading)
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}

/** 分页条：上一页 / 第 X / Y 页 / 下一页 */
@Composable
internal fun PaginationBar(
    page: Int,
    totalPages: Int,
    loading: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
) {
    val c = AppTheme.colors
    // CSS .fav-pagination{ gap:10px; margin-top:14px; justify-content:center }
    //     .page-info{ font-size:12px; color:var(--fg-dim) }
    Row(
        Modifier.fillMaxWidth().padding(top = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (page > 1) Style.Button("上一页", onPrev, fontSize = 12.sp, enabled = !loading)
        Text("第 $page / $totalPages 页", color = c.fgDim, fontSize = 12.sp)
        if (page < totalPages) Style.Button("下一页", onNext, fontSize = 12.sp, enabled = !loading)
    }
}

/**
 * 视频卡片（投稿/收藏夹/搜索结果共用）。严格对照 `videoCardHTML`（wv17_app.js:2203）
 * 与 `.vc-item` CSS（wv17_app.css:1008-1075）：
 *   .vc-item{ display:flex; gap:12px; padding:10px; card-bg; border 1px; radius 10 }
 *   .vc-item .vc-cover-wrap{ width:120px; height:72px; radius 8; overflow:hidden; bg-active }
 *   .vc-item .vc-duration{ absolute right 4 bottom 4; 10px; #fff; rgba(0,0,0,.75);
 *                          padding 1px 5px; radius 3; mono }
 *   .vc-item .vc-body{ flex:1; min-width:0; column; padding-right:2px }
 *   .vc-item .vc-title{ 13px; 500; fg-bright; line-height:1.3; white-space:nowrap;
 *                       ellipsis; margin-bottom:3px }
 *   .vc-item .vc-upper{ flex; gap 5px; margin-bottom:2px }  avatar 18x18 / name 11.5px 500 fg
 *   .vc-item .vc-date{ 11px; fg-dim; margin-bottom:2px }
 *   .vc-item .vc-meta{ flex; gap 8px; 11px; fg-dim }       弹幕无条件显示，播放仅在 >0 时
 *   .vc-item .vc-actions{ flex:0 0 auto; padding-left:2px } checkbox 16x16 border 1.5px
 *   .vc-item.vc-checked{ border-color accent; background bg-active }
 */
@Composable
internal fun VideoCard(
    v: VideoItem,
    checked: Boolean? = null,
    onLongClick: () -> Unit = {},
    onClick: () -> Unit,
) {
    val c = AppTheme.colors
    PressableBox(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(Spec.VcItem.radius))
            .background(if (checked == true) c.bgActive else c.cardBg)
            .border(
                1.dp, if (checked == true) c.accent else c.cardBorder,
                RoundedCornerShape(Spec.VcItem.radius),
            )
            .padding(Spec.VcItem.padding),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spec.VcItem.gap)) {
            // .vc-cover-wrap{width:120px;height:72px}（不是 16:9）
            Box(
                Modifier.width(120.dp).height(72.dp)
                    .clip(RoundedCornerShape(Dimens.radiusSm)).background(c.bgActive),
            ) {
                if (v.pic.isNotEmpty()) {
                    AsyncImage(
                        model = normalizePic(v.pic), contentDescription = null,
                        contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                    )
                }
                if (v.duration.isNotEmpty()) {
                    // .vc-duration{right 4 bottom 4; 10px; rgba(0,0,0,.75); padding 1px 5px; radius 3; mono}
                    Text(
                        v.duration, color = Color.White, fontSize = 10.sp, fontFamily = MonoFamily,
                        maxLines = 1,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color.Black.copy(alpha = 0.75f))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
            Column(Modifier.weight(1f).padding(end = 2.dp)) {
                // .vc-title{13px;500;line-height:1.3;white-space:nowrap;ellipsis;margin-bottom:3px}
                Text(
                    v.title, color = c.fgBright, fontSize = Spec.VcItem.titleSize,
                    fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    lineHeight = Spec.VcItem.titleSize * Spec.VcItem.titleLineHeight,
                )
                Spacer(Modifier.height(3.dp))
                if (v.ownerName.isNotEmpty()) {
                    // .vc-upper{gap:5px;margin-bottom:2px}，头像 18x18
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(v.ownerFace, v.ownerName, 18.dp)
                        Spacer(Modifier.width(5.dp))
                        Text(
                            v.ownerName, color = c.fg, fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium, maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                }
                // .vc-date{font-size:11px;color:fg-dim;margin-bottom:2px}
                val pub = v.pubdate.takeIf { it > 0 } ?: v.created.takeIf { it > 0 }
                    ?: v.favTime.takeIf { it > 0 } ?: 0L
                if (pub > 0) {
                    Text(
                        SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
                            .format(Date(pub * 1000)),
                        color = c.fgDim, fontSize = 11.sp, maxLines = 1,
                    )
                    Spacer(Modifier.height(2.dp))
                }
                // .vc-meta{display:flex;gap:8px;font-size:11px}：弹幕无条件显示
                Row(horizontalArrangement = Arrangement.spacedBy(Spec.VcItem.metaGap)) {
                    if (v.play > 0) {
                        Text("播放 ${fmtCount(v.play)}", color = c.fgDim,
                            fontSize = Spec.VcItem.metaSize, maxLines = 1)
                    }
                    Text("弹幕 ${fmtCount(v.danmaku)}", color = c.fgDim,
                        fontSize = Spec.VcItem.metaSize, maxLines = 1)
                }
            }
            // .vc-actions{flex:0 0 auto;padding:0 0 0 2px} + .checkbox{16x16;border 1.5px}
            if (checked != null) {
                Spacer(Modifier.width(2.dp))
                Box(
                    // .vc-actions{display:flex;align-items:center;justify-content:center} 且父级
                    // .vc-item 默认 stretch → 勾选框在卡片内容区垂直居中
                    Modifier.align(Alignment.CenterVertically).size(16.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (checked) c.accent else c.bgInput)
                        .border(1.5.dp, if (checked) c.accent else c.borderLight, RoundedCornerShape(4.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (checked) {
                        SvgPath("M5 10.5L8.5 14L15 7", Color.White, Modifier.size(10.dp))
                    }
                }
            }
        }
    }
}

/** 头像：无图时用首字占位，避免空白方块 */
@Composable
internal fun Avatar(face: String, name: String, size: androidx.compose.ui.unit.Dp) {
    val c = AppTheme.colors
    Box(
        Modifier.size(size).clip(CircleShape).background(c.bgInput),
        contentAlignment = Alignment.Center,
    ) {
        if (face.isNotEmpty()) {
            AsyncImage(
                model = normalizePic(face), contentDescription = null,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(CircleShape),
            )
        } else {
            Text(
                name.take(1).ifEmpty { "?" },
                color = c.fgDim, fontSize = (size.value / 2.2f).sp, fontWeight = FontWeight.Medium,
            )
        }
    }
}

/** 数字格式化：1.2万 / 1.5亿 */
internal fun fmtCount(n: Int): String = when {
    n <= 0 -> "0"
    n >= 100_000_000 -> String.format("%.1f亿", n / 100_000_000.0)
    n >= 10_000 -> String.format("%.1f万", n / 10_000.0)
    else -> n.toString()
}
