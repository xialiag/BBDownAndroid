package com.bbdown.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.with
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.layout.ContentScale
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bbdown.app.core.DownloadTask
import com.bbdown.app.ui.icons.BBIcons
import com.bbdown.app.ui.components.ActivityIconButton
import com.bbdown.app.ui.components.AppToast
import com.bbdown.app.ui.components.BBDownLogo
import com.bbdown.app.ui.components.SmoothProgressBar
import com.bbdown.app.ui.screens.AccountScreen
import com.bbdown.app.ui.screens.AddTaskScreen
import com.bbdown.app.ui.screens.ExplorerScreen
import com.bbdown.app.ui.screens.HelpScreen
import com.bbdown.app.ui.screens.SearchScreen
import com.bbdown.app.ui.screens.SettingsScreen
import com.bbdown.app.ui.components.PressableBox
import com.bbdown.app.ui.theme.AppTheme
import com.bbdown.app.ui.theme.Spec
import com.bbdown.app.ui.theme.Dimens

private data class NavItem(val view: View, val icon: ImageVector, val label: String)

// 图标统一用原版 SVG（BBIcons），不用 Material Icons —— 后者描边粗细与原版不一致
private val NAV_ITEMS = listOf(
    NavItem(View.Explorer, BBIcons.Explorer, "任务列表"),
    NavItem(View.AddTask, BBIcons.AddTask, "新建下载"),
    NavItem(View.Search, BBIcons.Search, "搜索UP主"),
    NavItem(View.Account, BBIcons.Account, "账号"),
)

private val NAV_BOTTOM = listOf(
    NavItem(View.Help, BBIcons.Help, "说明"),
    NavItem(View.Settings, BBIcons.Settings, "设置"),
)

/**
 * 主界面骨架：标题栏 / 活动图标栏 / 侧栏 / 编辑区 / 状态栏。
 *
 * 动效说明：
 *  - 视图切换：AnimatedContent 做「横向滑入 + 淡入」，方向由导航顺序决定（往下走从右进，往上走从左进）
 *  - 侧栏：仅任务列表页展开，宽度变化用动画插值，避免突兀
 *  - 状态栏：粉底，进度摘要
 *  - Toast：底部滑入
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun AppRoot(
    vm: AppViewModel,
    onRequestAllFilesAccess: () -> Unit = {},
    onRequestBatteryExempt: () -> Unit = {},
) {
    val c = AppTheme.colors
    // 原版 JS: const narrow = window.innerWidth < 768 → layout-narrow
    val narrow = LocalConfiguration.current.screenWidthDp < Spec.Layout.narrowBreakpoint
    // 原版：.ab-btn 一律 switchView()（wv17_app.js L4535），switchView 内 remove('show-sidebar')，
    // 而全库没有任何 add('show-sidebar') 调用 → .layout-narrow.show-sidebar 是死规则，
    // 窄屏下侧栏永不显示；任务列表即 explorer 视图的编辑区内容。
    val sidebarVisible = !narrow

    Box(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize()) {
            TitleBar()
            Row(Modifier.weight(1f)) {
                ActivityBar(vm)

                // 侧栏：#sidebar flex-basis 动画（窄屏 0↔100%，宽屏 240dp）
                val frac by animateFloatAsState(if (sidebarVisible) 1f else 0f, tween(200), label = "sidebarFrac")
                if (frac > 0.01f) {
                    val w = if (narrow) Spec.Layout.sidebarWidthNarrow else Spec.Layout.sidebarWidthWide
                    Box(
                        Modifier
                            .width(if (narrow) w * frac else w)
                            .fillMaxHeight()
                            .background(c.bgSidebar)
                            .alpha(frac),
                    ) { SidebarContent(vm) }
                }

                run {
                    // #editor{display:flex;flex-direction:column}：.tabs 常驻条在滚动区之外，
                    // 空态也占位（.tabs{height:35px;background:var(--bg);border-bottom:1px solid var(--border)}）
                    Column(Modifier.weight(1f).fillMaxHeight().background(c.bg)) {
                        TabsBar(vm)
                        AnimatedContent(
                            targetState = vm.currentView,
                            transitionSpec = {
                                val forward = orderOf(targetState) >= orderOf(initialState)
                                val dir = if (forward) 1 else -1
                                (slideInHorizontally(tween(260)) { dir * it / 6 } + fadeIn(tween(200))) with
                                    (slideOutHorizontally(tween(220)) { -dir * it / 8 } + fadeOut(tween(150)))
                            },
                            label = "viewSwitch",
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        ) { view ->
                            // 原版 .editor-body::-webkit-scrollbar{width:8px} 占布局宽度，
                            // 内容右界因此内缩到 1064px（实测）。用 Row 让滚动条真正占位。
                            Row(Modifier.fillMaxSize()) {
                                Box(Modifier.weight(1f).fillMaxHeight()) {
                                    when (view) {
                                        View.Explorer -> ExplorerScreen(vm)
                                        View.AddTask -> AddTaskScreen(vm)
                                        View.Search -> SearchScreen(vm)
                                        View.Account -> AccountScreen(vm)
                                        View.Settings -> SettingsScreen(vm, onRequestAllFilesAccess, onRequestBatteryExempt)
                                        View.Help -> HelpScreen(vm)
                                    }
                                }
                                EditorScrollbar(Modifier.fillMaxHeight())
                            }
                        }
                    }
                }
            }
            StatusBar(vm)
        }
        AppToast(vm.statusMessage, vm.statusIsError) { vm.consumeToast() }
    }
}

private fun orderOf(v: View): Int = when (v) {
    View.Explorer -> 0
    View.AddTask -> 1
    View.Search -> 2
    View.Account -> 3
    View.Help -> 4
    View.Settings -> 5
}

/**
 * `#editor` 顶部的 `.tabs` 常驻条：`.tabs{flex:0 0 auto;height:35px;background:var(--bg);
 * border-bottom:1px solid var(--border)}`。
 *
 * 原版把四类内容塞进这一条（不清空就占位为 35px 深色带）：
 *  - 任务列表：`.task-filter-tabs.in-tabs` 分类筛选（全部/进行中/已完成/失败 + 计数）
 *  - 任务管理：`.sn-back` 退出 + `已选 N 项` + 暂停/继续/全选/删除图标组
 *  - 二级页面：`.sn-back` + 返回按钮 + `.sn-title` 标题（subHeader）
 *  - 空态/主页面：空条
 */
@Composable
private fun TabsBar(vm: AppViewModel) {
    val c = AppTheme.colors
    // box-sizing:border-box → .tabs 的 35px 含 1px 底边框，故内容区 34dp + 边框 1dp
    Column(Modifier.fillMaxWidth().background(c.bg)) {
        Box(Modifier.fillMaxWidth().height(Spec.Layout.tabsHeight - 1.dp)) {
            if (vm.currentView == View.Explorer) {
                val selected = vm.tasks.find { it.taskId == vm.selectedTaskId }
                when {
                    selected != null -> SubNavRow("任务详情", { vm.selectedTaskId = null })
                    vm.manageMode -> TaskManageRow(vm)
                    vm.tasks.isNotEmpty() -> TaskFilterRow(vm)
                }
            } else if (vm.currentView == View.Account) {
                val anyLogin = vm.webLogin || vm.tvLogin
                val fav = vm.currentFavFolder
                when {
                    // 原版 subHeader 写入 #tabs：auth 视图标题为该方式名，返回主视图
                    vm.loginView == "auth" -> SubNavRow(
                        if (vm.loginMode == "web") "网页版登录" else "TV版授权",
                        { vm.changeLoginView("main") },
                    )
                    vm.loginView == "manage" && anyLogin -> SubNavRow("授权管理", { vm.changeLoginView("main") })
                    // 原版收藏夹页的 subHeader 只有标题，sn-actions 为空：
                    // 全选/下载选中/已选计数都在页内 .compact-row（renderFavListView）
                    fav != null -> SubNavRow(fav.title, { vm.backFromFavFolder() })
                }
            } else if (vm.currentView == View.AddTask) {
                // 原版：只有「解析后」的 renderEditor_ParseFlow 才有 subHeader；
                // 空表单 renderAddTask 的 tabs 条是空的（实测 base 02_addtask 无返回头）
                // 原版 renderCollectionSelection 是独立视图，subHeader 写入 #tabs；
                // 此时编辑器整页被合集选择页替换
                if (vm.collectionPanelOpen && vm.collectionInfo != null) {
                    SubNavRow("选择合集视频", { vm.collectionPanelOpen = false })
                } else if (vm.videoInfo != null || vm.batchResults.isNotEmpty()) {
                    SubNavRow("新建下载任务", { vm.resetAddTask() })
                }
            } else if (vm.currentView == View.Settings) {
                // 原版 showDebugLogs / showCacheManage / showCrashLogs 都是独立子页，
                // subHeader 写入 #tabs（wv17_app.js:3717 / 3963 / 1306 附近）
                when {
                    vm.debugLogView -> SubNavRow("调试日志", { vm.debugLogView = false })
                    vm.cacheView -> SubNavRow("缓存管理", { vm.cacheView = false })
                    vm.crashLogView -> SubNavRow("崩溃日志", { vm.crashLogView = false })
                }
            } else if (vm.currentView == View.Search) {
                val up = vm.currentUpper
                if (up != null) SubNavRow(up.uname + "的投稿", { vm.backFromUpper() })
            }
        }
        // border-bottom:1px solid var(--border)
        Spacer(Modifier.fillMaxWidth().height(1.dp).background(c.border))
    }
}

/** `.sn-back`（当前色箭头 + 返回，右侧 1px 分隔）+ `.sn-title`（flex:1，12px 500 fg-bright） */
@Composable
private fun SubNavRow(title: String, onBack: () -> Unit) {
    val c = AppTheme.colors
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .fillMaxHeight()
                .clickable { onBack() }
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ArrowBack(Modifier.size(14.dp), c.accent)
            Text("返回", color = c.accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.width(1.dp).fillMaxHeight().background(c.border))
        Text(
            title, color = c.fgBright, fontSize = 12.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = 8.dp).wrapContentHeight(Alignment.CenterVertically),
        )
    }
}

/** `.sn-back` + `.sn-title` + 右侧 `.sn-actions` 动作槽（如收藏夹「下载全部」） */
@Composable
private fun SubNavActionRow(title: String, onBack: () -> Unit, actions: @Composable () -> Unit) {
    val c = AppTheme.colors
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .fillMaxHeight()
                .clickable { onBack() }
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ArrowBack(Modifier.size(14.dp), c.accent)
            Text("返回", color = c.accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.width(1.dp).fillMaxHeight().background(c.border))
        Text(
            title, color = c.fgBright, fontSize = 12.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = 8.dp).wrapContentHeight(Alignment.CenterVertically),
        )
        Row(
            Modifier.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { actions() }
    }
}

/** `.task-filter-tabs.in-tabs`：flex:1、无边框，`.tft-btn{flex:1;height:100%;font-size:11px}` */
@Composable
private fun TaskFilterRow(vm: AppViewModel) {
    val c = AppTheme.colors
    val tasks = vm.tasks
    val counts = mapOf(
        "all" to tasks.size,
        // 原版：running: t.isRunning||t.status===0||t.status===7
        "running" to tasks.count {
            it.isRunning || it.status == DownloadTask.STATUS_PENDING || it.status == DownloadTask.STATUS_PAUSED
        },
        "done" to tasks.count { it.status == DownloadTask.STATUS_DONE },
        // 原版：failed: t.status===5||t.status===6
        "failed" to tasks.count {
            it.status == DownloadTask.STATUS_FAILED || it.status == DownloadTask.STATUS_CANCELED
        },
    )
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        listOf("all" to "全部", "running" to "进行中", "done" to "已完成", "failed" to "失败").forEach { (k, label) ->
            val active = vm.taskFilter == k
            val n = counts[k] ?: 0
            Row(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(if (active) c.bgActive else Color.Transparent)
                    .clickable { vm.changeTaskFilter(k) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    label,
                    color = if (active) c.accent else c.fgDim,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
                if (n > 0) {
                    Spacer(Modifier.width(3.dp))
                    // .tft-count{font-size:9px;font-weight:700;border-radius:8px;padding:1px 5px}
                    Text(
                        "$n",
                        color = if (active) Color.White else c.bg,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .background(if (active) c.accent else c.fgDim, RoundedCornerShape(8.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
        }
    }
}

/** 管理模式：`.sn-back` 退出 + `已选 N 项` + `.sn-actions` 四图标按钮 */
@Composable
private fun TaskManageRow(vm: AppViewModel) {
    val c = AppTheme.colors
    val selCount = vm.taskSelected.size
    val selTasks = vm.tasks.filter { vm.taskSelected.contains(it.taskId) }
    val canPause = selTasks.any { it.isRunning || it.status == DownloadTask.STATUS_PENDING }
    val canResume = selTasks.any {
        it.status == DownloadTask.STATUS_PAUSED || it.status == DownloadTask.STATUS_FAILED || it.status == DownloadTask.STATUS_CANCELED
    }
    val canDelete = selCount > 0
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .fillMaxHeight()
                .clickable { vm.manageMode = false; vm.taskSelected.clear() }
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) { ArrowBack(Modifier.size(14.dp), c.accent) }
        Spacer(Modifier.width(1.dp).fillMaxHeight().background(c.border))
        Text(
            "已选 $selCount 项", color = c.fgBright, fontSize = 12.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        )
        Row(
            Modifier.padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ManageIconButton({ vm.pauseSelectedTasks() }, canPause) { PauseGlyph(Modifier.size(16.dp), it) }
            ManageIconButton({ vm.resumeOrRetrySelectedTasks() }, canResume, ManageBtnStyle.Primary) {
                PlayGlyph(Modifier.size(16.dp), it)
            }
            ManageIconButton({ vm.toggleSelectAllTasks() }, true) { SelectAllGlyph(Modifier.size(16.dp), it) }
            ManageIconButton({ vm.deleteSelectedTasks() }, canDelete, ManageBtnStyle.Danger) {
                TrashGlyph(Modifier.size(16.dp), it)
            }
        }
    }
}

/** `.sn-btn-icon` 的三种外观（wv17_app.css:146-155）：
 *   常规  {32x32;radius 8;border 1px borderLight;color fg-dim}
 *   primary{color:#fff;background:accent-btn;border-color:accent-btn}
 *   danger {color:error;border-color:error}
 *   .disabled{opacity:.35;pointer-events:none}
 */
private enum class ManageBtnStyle { Normal, Primary, Danger }

@Composable
private fun ManageIconButton(
    onClick: () -> Unit,
    enabled: Boolean,
    style: ManageBtnStyle = ManageBtnStyle.Normal,
    glyph: @Composable (Color) -> Unit,
) {
    val c = AppTheme.colors
    val fg = when (style) {
        ManageBtnStyle.Primary -> Color.White
        ManageBtnStyle.Danger -> c.error
        ManageBtnStyle.Normal -> c.fgDim
    }
    val bg = if (style == ManageBtnStyle.Primary) c.accentBtn else Color.Transparent
    val bd = when (style) {
        ManageBtnStyle.Primary -> c.accentBtn
        ManageBtnStyle.Danger -> c.error
        ManageBtnStyle.Normal -> c.borderLight
    }
    Box(
        Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, bd, RoundedCornerShape(8.dp))
            .then(if (enabled) Modifier.clickable { onClick() } else Modifier)
            .alpha(if (enabled) 1f else 0.35f),
        contentAlignment = Alignment.Center,
    ) { glyph(fg) }
}

/** 原版 `<path d="M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20z"/>` */
@Composable
private fun ArrowBack(modifier: Modifier = Modifier, color: Color) {
    SvgPath(TABS_BACK_PATH, color, modifier)
}

@Composable
private fun PauseGlyph(modifier: Modifier = Modifier, color: Color) { SvgPath("M6 4h4v16H6zM14 4h4v16h-4z", color, modifier) }

@Composable
private fun PlayGlyph(modifier: Modifier = Modifier, color: Color) { SvgPath("M8 5v14l11-7z", color, modifier) }

@Composable
private fun SelectAllGlyph(modifier: Modifier = Modifier, color: Color) {
    SvgPath("M19 3H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm-9 14l-5-5 1.41-1.41L10 14.17l7.59-7.59L19 8l-9 9z", color, modifier)
}

@Composable
private fun TrashGlyph(modifier: Modifier = Modifier, color: Color) {
    SvgPath("M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z", color, modifier)
}

/** 原版图标 path 是 24-viewBox：用 addPathNodes 构建 ImageVector，tint 上色（与 BBIcons 同法） */
@Composable
fun SvgPath(d: String, color: Color, modifier: Modifier = Modifier) {
    Icon(
        modifier = modifier,
        imageVector = remember(d) {
            ImageVector.Builder(
                name = d, defaultWidth = 24.dp, defaultHeight = 24.dp,
                viewportWidth = 24f, viewportHeight = 24f,
            ).addPath(pathData = addPathNodes(d), fill = SolidColor(Color.White)).build()
        },
        contentDescription = null, tint = color,
    )
}

/**
 * 原版 `.editor-body::-webkit-scrollbar{width:8px}` + thumb `border-light` 圆角轨道的常驻滚动条。
 * WebView 里它占布局宽度，使内容右边界内缩；Compose 的 verticalScroll 是覆盖式，
 * 故这里用一个固定宽度条占位复刻视觉（也顺带把内容右界对齐原版）。
 */
@Composable
private fun EditorScrollbar(modifier: Modifier = Modifier) {
    val c = AppTheme.colors
    // 实测原版滚动条占 18px ≈ 6.5dp，轨道居中
    Box(modifier.width(7.dp), contentAlignment = Alignment.TopCenter) {
        Box(
            Modifier
                .padding(top = 8.dp)
                .width(4.dp)
                .fillMaxHeight(0.45f)
                .clip(RoundedCornerShape(4.dp))
                .background(c.borderLight),
        )
    }
}

private const val TABS_BACK_PATH = "M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20z"

@Composable
private fun TitleBar() {
    val c = AppTheme.colors
    // #titlebar{ height:38px; padding:0 10px; border-bottom:1px solid var(--border) }
    Row(
        Modifier
            .fillMaxWidth()
            .height(Spec.Layout.titlebarHeight)
            .background(c.bgTitlebar)
            .drawBehind {
                val t = 1.dp.toPx()
                drawLine(c.border, Offset(0f, size.height - t / 2), Offset(size.width, size.height - t / 2), t)
            }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // .logo{ width:24px } 容器，内联 SVG 实际 22×22（与 hero .logo-big 同款图）
        Box(Modifier.size(Spec.Layout.titleLogo), contentAlignment = Alignment.Center) {
            BBDownLogo(Modifier.size(Spec.Layout.titleLogoSvg))
        }
        Spacer(Modifier.width(8.dp))
        // .title-text{ font-size:12px; letter-spacing:.3px; color:var(--fg-bright); font-weight:500 }
        Text(
            "BBDown — 视频下载器",
            color = c.fgBright,
            fontSize = Spec.Layout.titleFontSize,
            letterSpacing = Spec.Layout.titleLetterSpacing,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ActivityBar(vm: AppViewModel) {
    val c = AppTheme.colors
    Column(
        Modifier
            .width(Spec.Layout.activitybarWidth)
            .fillMaxHeight()
            .background(c.bgActivity)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            NAV_ITEMS.forEach { item ->
                ActivityIconButton(
                    selected = vm.currentView == item.view,
                    // 原版 wv17_app.js L4535: .ab-btn 一律 onclick=()=>switchView(view)，
                    // switchView 内部 remove('show-sidebar') —— 没有 sidebar toggle 逻辑
                    onClick = { vm.navigate(item.view) },
                ) { color -> Icon(item.icon, item.label, tint = color, modifier = Modifier.size(22.dp)) }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            NAV_BOTTOM.forEach { item ->
                ActivityIconButton(
                    selected = vm.currentView == item.view,
                    // 原版 wv17_app.js L4535: .ab-btn 一律 onclick=()=>switchView(view)，
                    // switchView 内部 remove('show-sidebar') —— 没有 sidebar toggle 逻辑
                    onClick = { vm.navigate(item.view) },
                ) { color -> Icon(item.icon, item.label, tint = color, modifier = Modifier.size(22.dp)) }
            }
        }
    }
}

/** 侧栏：任务列表摘要（对应 WebView 版 sidebar 的任务列表） */
@Composable
private fun SidebarContent(vm: AppViewModel) {
    val c = AppTheme.colors
    Column(Modifier.fillMaxSize()) {
        // .sidebar-header{ height:35px; padding:0 16px; font-size:11px; font-weight:600;
        //                  letter-spacing:.6px; text-transform:uppercase; color:var(--fg-title) }
        Row(
            Modifier.fillMaxWidth().height(35.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "任务列表",
                color = c.fgTitle, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp, modifier = Modifier.weight(1f),
            )
            Text("${vm.tasks.size}", color = c.fgDim, fontSize = 11.sp)
        }
        // .sidebar-body{ padding:4px 0 } + 任务卡片列表（与原版 explorer 完全相同的卡片）
        if (vm.tasks.isEmpty()) {
            // .sb-empty{padding:24px 16px;font-size:12px;text-align:center;line-height:1.7}
            //   文案两行：暂无下载任务<br>点击左侧「新建下载」开始
            Box(
                Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 24.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                Text(
                    "暂无下载任务\n点击左侧「新建下载」开始",
                    color = c.fgDim, fontSize = 12.sp, textAlign = TextAlign.Center,
                    lineHeight = 20.4.sp,
                )
            }
        } else {
            // .sidebar-body{padding:4px 0} + .task-item{margin:0 4px}
            // → 容器上下 4dp、左右 0（卡片自身留 4dp 外边距）；相邻卡片间距 = 4+4 = 8dp
            androidx.compose.foundation.lazy.LazyColumn(
                Modifier.fillMaxSize().padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 4.dp),
            ) {
                items(vm.tasks.size) { i ->
                    val t = vm.tasks[i]
                    SidebarTaskCard(t, i + 1, vm.selectedTaskId == t.taskId) { vm.selectedTaskId = t.taskId }
                }
            }
        }
    }
}

/**
 * 侧栏任务卡片。与原版 explorer 的任务卡同构（封面背景 + #序号 + 标题 + 状态），
 * 只是尺寸更紧凑（侧栏 220dp 宽）。
 */
@Composable
private fun SidebarTaskCard(t: DownloadTask, index: Int, selected: Boolean, onClick: () -> Unit) {
    val c = AppTheme.colors
    val hasCover = t.pic.isNotEmpty()
    Box(
        // 原版 .task-item{min-height:92px} —— 侧栏与编辑区共用同一卡片类
        Modifier.fillMaxWidth().heightIn(min = 92.dp)
            .clip(RoundedCornerShape(12.dp))
            .then(
                if (hasCover) Modifier
                else Modifier.background(if (selected) c.bgListActive else c.cardBg)
                    .border(1.dp, c.cardBorder, RoundedCornerShape(12.dp))
            )
            .clickable { onClick() },
    ) {
        if (hasCover) {
            coil.compose.AsyncImage(
                model = com.bbdown.app.ui.screens.normalizePic(t.pic),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.42f)))
        }
        Box(Modifier.matchParentSize().padding(10.dp)) {
            Text("#$index", color = c.accent.copy(alpha = 0.6f), fontSize = 11.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.TopStart))
            Column(Modifier.align(Alignment.BottomStart)) {
                Text(t.title, color = if (hasCover) Color.White else c.fg, fontSize = 12.sp,
                    fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
                Text(
                    statusLabel(t.status) + if (t.isRunning) " · ${(t.progress * 100).roundToInt()}%" else "",
                    color = if (hasCover) Color.White.copy(alpha = 0.8f) else c.fgDim,
                    fontSize = 10.sp,
                )
            }
        }
    }
}

private fun statusLabel(s: Int): String = when (s) {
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

@Composable
private fun SidebarTaskItem(task: DownloadTask, selected: Boolean, onClick: () -> Unit) {
    val c = AppTheme.colors
    val bg by androidx.compose.animation.animateColorAsState(
        targetValue = if (selected) c.bgListActive else Color.Transparent,
        animationSpec = tween(180), label = "sideItemBg",
    )
    PressableBox(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().background(bg).padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text(
                task.title,
                color = if (selected) c.fgBright else c.fg,
                fontSize = 11.5.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            if (task.isRunning) {
                SmoothProgressBar(task.progress, height = 2.dp)
            } else {
                Text(
                    when (task.status) {
                        DownloadTask.STATUS_DONE -> "已完成"
                        DownloadTask.STATUS_FAILED -> "失败"
                        DownloadTask.STATUS_CANCELED -> "已取消"
                        DownloadTask.STATUS_PAUSED -> "已暂停"
                        else -> "等待中"
                    },
                    color = c.fgDim, fontSize = 9.5.sp,
                )
            }
        }
    }
}

@Composable
private fun StatusBar(vm: AppViewModel) {
    val c = AppTheme.colors
    val running = vm.tasks.count { it.isRunning }
    val done = vm.tasks.count { it.status == DownloadTask.STATUS_DONE }
    Row(
        Modifier
            .fillMaxWidth()
            // 原版 #statusbar{flex:0 0 24px;height:24px}，无手势区额外内边距
            .height(Spec.Layout.statusbarHeight)
            .background(c.bgStatusbar)
            // CSS #statusbar{ padding:0 10px; gap:14px; font-size:11.5px }
            //            .sb-right{ margin-left:auto; opacity:.85 }
            .padding(horizontal = Spec.Layout.statusbarPadH),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spec.Layout.statusbarGap),
    ) {
        // .sb-item{ display:flex; align-items:center; gap:5px }
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(
                Modifier.size(5.dp).clip(CircleShape)
                    .background(Color.White.copy(alpha = if (vm.webLogin || vm.tvLogin) 1f else 0.45f))
            )
            Text(
                vm.userName.ifEmpty { if (vm.webLogin || vm.tvLogin) "已登录" else "未登录" },
                color = Color.White, fontSize = Spec.Layout.statusbarFontSize,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Text("$running 运行中 · $done 已完成", color = Color.White,
            fontSize = Spec.Layout.statusbarFontSize, maxLines = 1)
        Text("BBDown Android v${com.bbdown.app.BuildConfig.VERSION_NAME}",
            color = Color.White.copy(alpha = 0.85f), fontSize = Spec.Layout.statusbarFontSize,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false))
    }
}
