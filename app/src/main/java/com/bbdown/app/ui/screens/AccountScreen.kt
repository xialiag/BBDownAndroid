package com.bbdown.app.ui.screens

import com.bbdown.app.ui.components.OfficialBadge

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.with
import coil.compose.AsyncImage
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bbdown.app.ui.AppViewModel
import com.bbdown.app.ui.FavFolderItem
import com.bbdown.app.ui.UpperItem
import com.bbdown.app.ui.components.EmptyState
import com.bbdown.app.ui.components.ErrorRow
import com.bbdown.app.ui.components.LoadingRow
import com.bbdown.app.ui.components.Pill
import com.bbdown.app.ui.components.PressableBox
import com.bbdown.app.ui.components.SectionTitle
import com.bbdown.app.ui.components.StaggeredItem
import com.bbdown.app.ui.components.StatusBadge
import com.bbdown.app.ui.style.Style
import com.bbdown.app.ui.style.page
import com.bbdown.app.ui.theme.AppTheme
import com.bbdown.app.ui.theme.Spec
import com.bbdown.app.ui.theme.Dimens

/**
 * 账号页：双登录态展示、关注列表（分组/排序/分页）、收藏夹列表。
 * 动效：收藏夹 → 视频列表用左右转场；列表逐项淡入。
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun AccountScreen(vm: AppViewModel) {
    val c = AppTheme.colors
    val anyLogin = vm.webLogin || vm.tvLogin

    // 原版三视图：未登录 → 二维码；已登录 → 主视图；manage → 授权管理
    // 注意：Composable 内不能写 return（非局部返回会破坏 Compose slot table 导致
    // ArrayIndexOutOfBoundsException at Stack.pop）。这里用 when 表达式作分支。
    when {
        // 原版 _loginView==='auth'：从「授权管理」点「去授权」进入，只显示目标方式的二维码，
        // H1 用该方式名称，且没有 .login-switch-hint（wv17_app.js:2329-2366）
        vm.loginView == "auth" -> LoginView(
            vm, authTitle = if (vm.loginMode == "web") "网页版登录" else "TV版授权",
        )
        vm.loginView == "manage" && anyLogin -> AuthManageView(vm)
        !anyLogin -> LoginView(vm)
        else -> AccountMainContent(vm)
    }
}

/** 已登录主视图（原 renderAccount 的 main 分支） */
@OptIn(ExperimentalAnimationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun AccountMainContent(vm: AppViewModel) {
    val c = AppTheme.colors
    // 首次进入账号页拉取一次数据（沿用 WebView 版的"进入即加载"语义）
    // 原版 initAccountView：进账号页刷新登录态，再拉关注/收藏夹
    LaunchedEffect(Unit) {
        if (vm.userId.isEmpty()) vm.refreshLogin()
        vm.loadFollowTags()
        if (vm.followings.items.isEmpty()) vm.loadFollowings(1, true)
        if (vm.favFolders.isEmpty()) vm.loadFavFolders()
    }
    // 用户信息补齐后再拉一次（refreshLogin 异步）
    LaunchedEffect(vm.userId) {
        if (vm.userId.isNotEmpty()) {
            if (vm.followings.items.isEmpty()) vm.loadFollowings(1, true)
            if (vm.favFolders.isEmpty()) vm.loadFavFolders()
        }
    }

    AnimatedContent(
        targetState = vm.currentFavFolder != null,
        transitionSpec = {
            if (targetState) {
                (slideInHorizontally(tween(280)) { it / 3 } + fadeIn(tween(200))) with fadeOut(tween(150))
            } else {
                fadeIn(tween(200)) with (slideOutHorizontally(tween(260)) { it / 3 } + fadeOut(tween(150)))
            }
        },
        label = "accountFav",
    ) { inFav ->
        if (inFav) {
            vm.currentFavFolder?.let { FavVideoList(vm, it) }
        } else {
            // 底部预留状态栏高度 + 16dp，避免最后一项被状态栏遮挡
            LazyColumn(
                Modifier.fillMaxSize().page(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 40.dp),
            ) {
                item {
                    // .view h1{margin:0 0 4px} 已由 Style.H1 的 padding(bottom=5.5dp) 实现
                    Style.H1("账号管理")
                }

                // 登录状态卡
                item {
                    Box(
                        Modifier.fillMaxWidth()  // .login-section{margin-bottom:0}
                            // CSS .login-section{ background:card-bg; border:1px solid card-border;
                            //                     border-radius:14px; padding:20px }
                            .clip(RoundedCornerShape(14.dp))
                            .background(c.cardBg)
                            .border(1.dp, c.cardBorder, RoundedCornerShape(14.dp))
                            .padding(20.dp),
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // .uc-avatar-wrap{48x48;radius 50%;cursor:pointer} 点击进「授权管理」
                                Box(
                                    Modifier.size(48.dp).clip(CircleShape)
                                        .clickable { vm.changeLoginView("manage") },
                                ) { Avatar(vm.userFace, vm.userName, 48.dp) }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    // .uc-name-row{ display:flex; align-items:center; gap:6px }
                                    Row(verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            vm.userName.ifEmpty { if (vm.webLogin || vm.tvLogin) "已登录" else "未登录" },
                                            // .vip-name{color:#FB7299 !important}
                                            color = if (vm.userIsVip) Color(0xFFFB7299) else c.fgBright,
                                            fontSize = 15.sp, fontWeight = FontWeight.Medium,
                                        )
                                        // .uc-vip{ font-size:10px; padding:2px 8px; radius:4px;
                                        //          background:#FB7299; color:#fff; font-weight:600 }
                                        if (vm.userIsVip) {
                                            Text(
                                                "大会员",
                                                color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(Color(0xFFFB7299))
                                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                    // .uc-mid{ font-size:11.5px; color:fg-dim; margin-top:3px; font-family:mono }
                                    if (vm.userId.isNotEmpty()) {
                                        Text("UID: ${vm.userId}", color = c.fgDim, fontSize = 11.5.sp,
                                            fontFamily = com.bbdown.app.ui.theme.MonoFamily,
                                            modifier = Modifier.padding(top = 3.dp, bottom = 2.dp))
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        LoginPill("网页版", vm.webLogin)
                                        LoginPill("TV版", vm.tvLogin)
                                    }
                                }
                            }
                            // 原版主视图没有「退出登录」按钮 —— 登出在「授权管理」页的
                            // 「取消授权」（wv17_app.js L2383/L2393 doLogoutWeb/doLogoutTv），
                            // 点击头像进入该页。此处仅保留「登录失效」提示。
                            if (!vm.webLogin && !vm.tvLogin) {
                                Spacer(Modifier.height(12.dp))
                                Text("网页版登录已失效，请到 B站 App 重新扫码后回来刷新",
                                    color = c.warn, fontSize = 11.sp)
                                Spacer(Modifier.height(8.dp))
                                Style.Button("刷新登录态", { vm.refreshLogin() }, kind = Style.Kind.Primary, fontSize = 11.sp)
                            }
                        }
                    }
                }

                // 关注列表
                item {
                    // .login-section-title{margin:0 0 16px 0;padding-bottom:12px;border-bottom} 组件自含
                    // .follow-count-small{font-size:11px;font-weight:400;color:fg-dim;margin-left:6px}
                    // 原版 count 在 <h2> 内联，故作为 trailing 与标题同基线渲染
                    // 原版内联 style="margin-top:24px"（覆盖 .login-section-title 的 margin:0）
                    LoginSectionTitle("我的关注", Modifier.padding(top = 24.dp)) {
                        if (vm.followings.total > 0) {
                            Text(
                                "共 ${vm.followings.total} 个", color = c.fgDim,
                                fontSize = 11.sp, fontWeight = FontWeight.Normal,
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                    }
                }
                // .follow-tag-bar{display:flex;flex-wrap:wrap;gap:6px;margin-bottom:8px}
                if (vm.followTags.isNotEmpty()) {
                    item {
                        // .follow-tag-bar{display:flex;flex-wrap:wrap;gap:6px;margin-bottom:8px}
                        // 原版按内容宽度自然换行；固定 chunked(4) 会让「全部」独占 1/4 行、行数虚增
                        val tagItems = listOf(Triple(0, "全部", 0)) + vm.followTags
                        // FlowRow(1.4.3) 无 spacing 参数：横向用 spacedBy(6dp)，
                        // 纵向间距由每个 FollowTag 的 padding(bottom=6dp) 提供
                        androidx.compose.foundation.layout.FlowRow(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            tagItems.forEach { (id, name, count) ->
                                FollowTag(name, vm.currentFollowTag == id, count) {
                                    vm.changeFollowTag(id)
                                }
                            }
                        }
                    }
                }
                // .follow-order-bar{display:flex;align-items:center;gap:8px;margin-bottom:10px;
                //                   font-size:11px;color:fg-dim}
                //   .follow-order-label「排序：」 + .follow-order-item（active: accent + bg-active + 600）
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("排序：", color = c.fgDim, fontSize = 11.sp)
                        FollowOrderItem("最常访问", vm.followOrder == "attention") { vm.changeFollowOrder("attention") }
                        FollowOrderItem("最近关注", vm.followOrder == "") { vm.changeFollowOrder("") }
                    }
                }
                when {
                    vm.followings.loading && vm.followings.items.isEmpty() -> item { LoadingRow("加载关注列表…") }
                    vm.followings.error != null && vm.followings.items.isEmpty() ->
                        item { vm.followings.error?.let { e -> ErrorRow(e, { vm.loadFollowings(1, true, force = true) }) } }
                    vm.followings.items.isEmpty() -> item { Text("暂无关注", color = c.fgDim, fontSize = 11.5.sp, modifier = Modifier.padding(vertical = 8.dp)) }
                    else -> {
                        itemsIndexed(vm.followings.items, key = { i, u -> "f${u.mid}@$i" }) { i, u ->
                            StaggeredItem(i) { FollowItem(u) { vm.openUpper(u); vm.navigate(com.bbdown.app.ui.View.Search) } }
                        }
                        item {
                            Spacer(Modifier.height(6.dp))
                            if (vm.followings.hasMore) {
                                Style.Button(
                                    "加载更多 (${vm.followings.items.size}/${vm.followings.total})",
                                    { vm.loadFollowings(vm.followings.page + 1, false) },
                                    modifier = Modifier.fillMaxWidth(), fontSize = 11.sp,
                                    enabled = !vm.followings.loading,
                                )
                            } else if (vm.followings.total > 0) {
                                Text("已全部加载 (${vm.followings.total}个)", color = c.fgDim, fontSize = 10.5.sp,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
                            }
                        }
                    }
                }

                // 收藏夹
                item { LoginSectionTitle("我的收藏夹", Modifier.padding(top = 24.dp)) }
                when {
                    vm.favFoldersLoading && vm.favFolders.isEmpty() -> item { LoadingRow("加载收藏夹…") }
                    vm.favFoldersError != null && vm.favFolders.isEmpty() ->
                        // 原版：<div style="color:var(--error);font-size:12px;padding:10px 0">加载收藏夹失败：${e}</div>
                        item {
                            Text("加载收藏夹失败：${vm.favFoldersError}", color = c.error, fontSize = 12.sp,
                                modifier = Modifier.padding(vertical = 10.dp))
                        }
                    // 原版：<div style="color:var(--fg-dim);font-size:12px;padding:10px 0">暂无收藏夹</div>
                    vm.favFolders.isEmpty() -> item {
                        Text("暂无收藏夹", color = c.fgDim, fontSize = 12.sp,
                            modifier = Modifier.padding(vertical = 10.dp))
                    }
                    else -> item {
                        // CSS .fav-folder-grid{ display:grid; grid-template-columns:1fr 1fr; gap:8px }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            vm.favFolders.chunked(2).forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    row.forEach { f ->
                                        Box(Modifier.weight(1f)) { FavFolderCard(f) { vm.openFavFolder(f) } }
                                    }
                                    if (row.size == 1) Box(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

/**
 * 关注项。CSS：
 *   .upper-item{ gap:10px; padding:8px 10px; border:1px solid card-border; radius:10px }
 *   .upper-sign{ font-size:11px; color:fg-dim; flex:1 }
 *   .upper-fans{ font-size:10.5px; color:fg-title }
 *   .upper-arrow{ opacity:.4; color:fg-dim }   // 右侧 › 箭头
 *   .vip-name{ color:#FB7299 }                  // 大会员粉色名字
 *   .special-star{ color:#FFB027; font-size:11px; margin-left:2px }
 */
@Composable
private fun FollowItem(u: UpperItem, onClick: () -> Unit) {
    val c = AppTheme.colors
    val isVip = u.vipType > 0 && u.vipStatus == 1
    PressableBox(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(Spec.UpperItem.radius))
            .background(c.cardBg)
            .border(1.dp, c.cardBorder, RoundedCornerShape(Spec.UpperItem.radius))
            .padding(horizontal = Spec.UpperItem.padH, vertical = Spec.UpperItem.padV),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // .upper-avatar-wrap{width:40px;height:40px} + .official-badge（右下角）
            Box(Modifier.size(40.dp)) {
                Avatar(u.face, u.uname, 40.dp)
                Box(Modifier.align(Alignment.BottomEnd)) {
                    OfficialBadge(u.officialType, borderColor = c.cardBg)
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // .upper-name{font-size:12.5px;font-weight:500;color:fg-bright}
                    //   .vip-name{color:#FB7299 !important}
                    Text(
                        u.uname,
                        color = if (isVip) Color(0xFFFB7299) else c.fgBright,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        u.sign.ifEmpty { "" },
                        color = c.fgDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (u.fans > 0) {
                        Text("${fmtCount(u.fans)}粉", color = c.fgTitle, fontSize = 10.5.sp,
                            modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }
            // .upper-arrow{opacity:.4;color:fg-dim} SVG: M9 5l7 7-7 7
            com.bbdown.app.ui.SvgPath("M9 5l7 7-7 7", c.fgDim.copy(alpha = 0.4f),
                Modifier.size(16.dp).padding(start = 0.dp))
        }
    }
}

@Composable
private fun FavFolderCard(f: FavFolderItem, onClick: () -> Unit) {
    val c = AppTheme.colors
    PressableBox(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(c.cardBg).border(1.dp, c.cardBorder, RoundedCornerShape(10.dp))
            .padding(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // .ff-icon 28x28 圆角 8，accent-btn 实底白图标
            // .ff-icon{28x28;radius 8;background accent-btn;color #fff} + 文件夹 SVG 16px
            Box(
                Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(c.accentBtn),
                contentAlignment = Alignment.Center,
            ) {
                com.bbdown.app.ui.SvgPath(
                    "M10 4H4a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-8l-2-2z",
                    Color.White, Modifier.size(16.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                // .ff-title{font-size:12.5px;color:fg-bright;font-weight:500}
                Text(f.title, color = c.fgBright, fontSize = 12.5.sp, fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                // .ff-count{font-size:10.5px;color:fg-dim;margin-top:1px}
                Spacer(Modifier.height(1.dp))
                Text("${f.mediaCount} 个视频", color = c.fgDim, fontSize = 10.5.sp)
            }
        }
    }
}

/** 关注分组标签。CSS `.follow-tag-item{ padding:4px 10px; border-radius:14px; border:1px solid card-border }` */
@Composable
private fun FollowTag(label: String, active: Boolean, count: Int = 0, onClick: () -> Unit) {
    val c = AppTheme.colors
    // FlowRow 1.4.3 无 cross spacing：外层 bottom 6dp 提供行距（对应 .follow-tag-bar{gap:6px}），
    // 内层 pill 自身严格 .follow-tag-item{padding:4px 10px}，不能被行距污染成「上 4 下 10」。
    Box(Modifier.padding(bottom = 6.dp)) {
        Box(
            Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(if (active) c.accent else c.cardBg)
                .border(1.dp, if (active) c.accent else c.cardBorder, RoundedCornerShape(14.dp))
                .clickable { onClick() }
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            // 文字与计数必须在同一 Row 内横向排列；原用 Box 会让两个 Text 层叠于左上角
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = if (active) Color.White else c.fgDim, fontSize = 12.sp)
                // .follow-tag-count{font-size:10px;opacity:.7;margin-left:4px}
                if (count > 0) {
                    Text(
                        "$count",
                        color = (if (active) Color.White else c.fgDim).copy(alpha = 0.7f),
                        fontSize = 10.sp,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
        }
    }
}

/**
 * 收藏夹内视频列表。严格对照 `renderFavListView`（wv17_app.js:3032）：
 *   subHeader(folderTitle)                          → .tabs 常驻条（AppRoot SubNavRow）
 *   <p class="lead">$total 个视频 · 第 $page/$totalPages 页</p>
 *   <div class="compact-row" style="margin-bottom:12px">
 *     全选(btn-sec 11px 5/10) / 下载选中(btn-primary 11px 5/10) / <span>N/M 已选</span>(margin-left:auto)
 *   </div>
 *   <div class="vc-list">                            → gap:10px
 *   <div class="btn-row" style="margin-top:14px"> 上一页 / 下一页（无中间页码文字）
 */
@Composable
private fun FavVideoList(vm: AppViewModel, folder: FavFolderItem) {
    val c = AppTheme.colors
    val state = vm.favList
    Column(Modifier.fillMaxSize().page()) {
        // 返回头与标题已上移到 .tabs 常驻条（原版 subHeader 写入 #tabs），此处不再重复
        when {
            state.loading && state.items.isEmpty() -> {
                // 原版：<p class="lead">${total} 个视频 · 第 ${page} 页</p> + loading-pulse
                Style.Lead("${state.total} 个视频 · 第 ${state.page} 页")
                LoadingRow("加载中…")
            }
            state.error != null && state.items.isEmpty() -> {
                // 原版：<div style="color:var(--error)">加载失败：${e}</div>（无重试按钮）
                Text("加载失败：${state.error}", color = c.error, fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 10.dp))
            }
            state.items.isEmpty() -> EmptyState("收藏夹为空")
            else -> {
                val totalPages = state.totalPages.coerceAtLeast(1)
                // .lead{color:fg-dim;font-size:13px;margin:0 0 8px}
                Style.Lead("${state.total} 个视频 · 第 ${state.page}/$totalPages 页")
                // .compact-row{margin-bottom:12px}：全选 / 下载选中 / N/M 已选
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Style.Button("全选", { vm.toggleFavAll() }, fontSize = 11.sp, padV = 5.dp, padH = 10.dp)
                    Style.Button("下载选中", { vm.downloadSelectedFav() }, kind = Style.Kind.Primary,
                        fontSize = 11.sp, padV = 5.dp, padH = 10.dp)
                    Spacer(Modifier.weight(1f))
                    Text("${vm.favSelected.size}/${state.items.size} 已选",
                        color = c.fgDim, fontSize = 11.sp)
                }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(state.items, key = { i, v -> "${v.bvid}@${v.title}@$i" }) { i, v ->
                        StaggeredItem(i) {
                            VideoCard(
                                v,
                                checked = vm.favSelected.contains(v.bvid),
                                onClick = { vm.toggleFavItem(v.bvid) },
                            )
                        }
                    }
                    // .btn-row{margin-top:14px}：只有上一页/下一页两个按钮
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (state.page > 1) {
                                Style.Button("上一页", { vm.loadFavList(state.page - 1) },
                                    fontSize = 12.sp, enabled = !state.loading)
                            }
                            if (state.page < totalPages) {
                                Style.Button("下一页", { vm.loadFavList(state.page + 1) },
                                    fontSize = 12.sp, enabled = !state.loading)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}

/**
 * 登录态徽标。CSS：
 *   .ls-pill{ display:inline-flex; align-items:center; gap:4px; font-size:11px; font-weight:500;
 *             padding:2px 9px; border-radius:10px; color:fg-dim;
 *             background:pill-bg; border:1px solid pill-border }
 *   .ls-pill .ls-pill-dot{ width:6px; height:6px; border-radius:50%; background:fg-dim; opacity:.5 }
 *   .ls-pill.on{ color:success; background:badge-done-bg; border-color:rgba(137,209,133,.3) }
 */
@Composable
private fun LoginPill(label: String, on: Boolean) {
    val c = AppTheme.colors
    Row(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (on) c.badgeDoneBg else c.pillBg)
            .border(1.dp, if (on) c.success.copy(alpha = 0.3f) else c.pillBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 9.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(6.dp).clip(CircleShape)
                .background(if (on) c.success else c.fgDim.copy(alpha = 0.5f))
        )
        Spacer(Modifier.width(4.dp))
        Text(
            label,
            color = if (on) c.success else c.fgDim,
            fontSize = 11.sp, fontWeight = FontWeight.Medium,
        )
    }
}

// ==================== 登录视图（未登录） ====================

/**
 * 未登录时的二维码登录页。CSS：
 *   .login-section{ background:card-bg; border:1px solid card-border; border-radius:14px; padding:20px }
 *   .qr-login-box{ display:flex; flex-direction:column; align-items:center; padding:20px 16px }
 *   .qr-desc{ font-size:12.5px; color:fg-dim; margin-bottom:20px; text-align:center }
 *   .login-switch-hint{ text-align:center; padding:14px 0 2px; font-size:12px; color:fg-dim }
 *   .login-switch-link{ color:accent; font-weight:500 }
 */
@Composable
private fun LoginView(vm: AppViewModel, authTitle: String? = null) {
    val c = AppTheme.colors
    val mode = vm.loginMode
    // authTitle != null → 原版 _loginView==='auth' 形态：H1 为方式名、无切换提示
    val isAuth = authTitle != null
    LaunchedEffect(mode) { vm.startQrLogin(mode) }

    Column(Modifier.fillMaxSize().page()) {
        Style.H1(authTitle ?: "账号管理")
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(c.cardBg)
                .border(1.dp, c.cardBorder, RoundedCornerShape(14.dp))
                // 双层：.login-section{padding:20px} + .qr-login-box{padding:20px 16px}
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
                if (mode == "web") "使用哔哩哔哩手机APP扫码登录网页版"
                else "使用哔哩哔哩手机APP扫码授权TV版",
                color = c.fgDim, fontSize = 12.5.sp,
                // 原版内联 style="margin-bottom:14px" 覆盖了 CSS 的 20px
                modifier = Modifier.padding(bottom = 14.dp),
            )
            // .qr-wrapper{width:200px;height:200px;background:#fff;border-radius:16px}
            Box(
                Modifier.size(200.dp).clip(RoundedCornerShape(16.dp)).background(Color.White),
                contentAlignment = Alignment.Center,
            ) {
                if (vm.qrImage.isNotEmpty()) {
                    // base64 data URL 在 Coil 里兼容性差（会渲染成白框），
                    // 直接解码成 Bitmap 显示最可靠。
                    val bmp = remember(vm.qrImage) {
                        runCatching {
                            val b64 = vm.qrImage.substringAfter("base64,", vm.qrImage)
                            val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        }.getOrNull()
                    }
                    if (bmp != null) {
                        androidx.compose.foundation.Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "登录二维码",
                            // .qr-wrapper img{width:180px;height:180px} → 200 盒内留 10dp
                            modifier = Modifier.fillMaxSize().padding(10.dp),
                        )
                    } else {
                        Text("二维码解码失败", color = Color(0xFF666666), fontSize = 12.sp)
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = c.accent, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.height(8.dp))
                        Text("生成二维码中…", color = c.fgDim, fontSize = 11.sp)
                    }
                }
            }
            Spacer(Modifier.height(18.dp))   // .qr-status{margin-top:18px}
            Text(vm.qrStatus, color = if (vm.qrStatus.contains("成功")) c.success else c.fgDim, fontSize = 13.sp)
            Spacer(Modifier.height(14.dp))
            // 原版：常驻「跳转B站确认」，仅二维码过期时才显示「刷新二维码」
            // 原版 inline: font-size:13px;padding:9px 22px（水平 22，非默认 18）
            Style.Button("跳转B站确认", { vm.openBiliApp() }, kind = Style.Kind.Primary, padH = 22.dp)
            if (vm.qrStatus.contains("过期")) {
                Spacer(Modifier.height(8.dp))
                Style.Button("刷新二维码", { vm.startQrLogin(vm.loginMode) }, fontSize = 12.sp)
            }
          }
          // .login-switch-hint{text-align:center;padding:14px 0 2px;font-size:12px;line-height:1.6}
          // 原版此块在 .login-section 内部（wv17_app.js L2426），不在卡片外；
          // 且 auth 视图没有该块（L2329-2366）
          if (!isAuth) Row(
            Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.Center,
          ) {
            Text(
                "使用${if (mode == "web") "TV版授权" else "网页版登录"}登录 →",
                color = c.accent, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clickable { vm.switchLoginMode() },
            )
          }
        }
    }
}

// ==================== 授权管理视图 ====================

@Composable
private fun AuthManageView(vm: AppViewModel) {
    val c = AppTheme.colors
    Column(Modifier.fillMaxSize().page()) {
        // 返回头已上移到 .tabs 常驻条（原版 subHeader 写入 #tabs）
        Style.H1("授权管理")
        // .auth-manage-list{display:flex;flex-direction:column;gap:10px;margin-top:4px}
        Spacer(Modifier.height(4.dp))
        AuthManageItem("网页版登录", vm.webLogin, "已登录", "未登录",
            onAuth = { vm.loginMode = "web"; vm.changeLoginView("auth") },
            onCancel = { vm.logout(false) })
        Spacer(Modifier.height(10.dp))
        AuthManageItem("TV版授权", vm.tvLogin, "已授权", "未授权",
            onAuth = { vm.loginMode = "tv"; vm.changeLoginView("auth") },
            onCancel = { vm.logout(true) })
    }
}

@Composable
private fun AuthManageItem(
    title: String, active: Boolean, okText: String, noText: String,
    onAuth: () -> Unit, onCancel: () -> Unit,
) {
    val c = AppTheme.colors
    // .auth-manage-item{padding:14px 16px;card-bg;border card-border;radius 12;gap 12}
    //   .auth-active{border-color:rgba(137,209,133,.4)}
    //   .am-icon{34x34;radius 9;bg-input;color fg-dim} / active{.15绿底+success}
    //   .am-title{13.5px fg-bright 500} / .am-status{11.5px fg-dim} .ok{success}
    //   .am-btn{12px;padding:7px 14px;radius 8}
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.cardBg)
            .border(
                1.dp,
                if (active) Color(0x6689D185) else c.cardBorder,
                RoundedCornerShape(12.dp),
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // .am-icon
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(9.dp))
                .background(if (active) Color(0x2689D185) else c.bgInput),
            contentAlignment = Alignment.Center,
        ) {
            com.bbdown.app.ui.SvgPath(
                "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm-1 17.93C7.05 19.44 4 16.08 4 12c0-.61.08-1.21.21-1.78L9 15v1c0 1.1.9 2 2 2v1.93z",
                if (active) c.success else c.fgDim, Modifier.size(20.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = c.fgBright, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
            Text(
                if (active) okText else noText,
                color = if (active) c.success else c.fgDim,
                fontSize = 11.5.sp, modifier = Modifier.padding(top = 2.dp),
            )
        }
        if (active) Style.Button("取消授权", onCancel, kind = Style.Kind.Danger, fontSize = 12.sp, padV = 7.dp, padH = 14.dp)
        else Style.Button("去授权", onAuth, fontSize = 12.sp, padV = 7.dp, padH = 14.dp)
    }
}

/** `.follow-order-item{padding:2px 8px;border-radius:10px}`
 *  `.active{color:accent;background:bg-active;font-weight:600}` */
@Composable
private fun FollowOrderItem(label: String, active: Boolean, onClick: () -> Unit) {
    val c = AppTheme.colors
    Text(
        label, fontSize = 11.sp,
        color = if (active) c.accent else c.fgDim,
        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) c.bgActive else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/**
 * `.login-section-title{font-size:16px;font-weight:600;color:fg-bright;
 *   margin:0 0 16px 0;padding-bottom:12px;border-bottom:1px solid card-border}`
 * 账号页「我的关注 / 我的收藏夹」用它（带下边框的分区标题）。
 */
@Composable
private fun LoginSectionTitle(
    text: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = AppTheme.colors
    Column(modifier.padding(bottom = 16.dp)) {
        // 原版 count 是 <h2> 内联 <span>，与标题同基线；用 Row 让两者底部对齐
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text, color = c.fgBright, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            trailing?.invoke()
        }
        // CSS padding-bottom:12px 从行盒底算；Compose 16sp 字形下沿留白多 ~3.6dp，
        // 实测标题字形底→线 15.6dp（应为 12dp）→ 取 8dp 补偿
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.cardBorder))
    }
}
