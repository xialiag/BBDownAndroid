package com.bbdown.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bbdown.app.ui.AppViewModel
import com.bbdown.app.ui.SvgPath
import com.bbdown.app.ui.formatDuration
import com.bbdown.app.ui.style.page
import com.bbdown.app.ui.style.Style
import com.bbdown.app.ui.theme.AppTheme
import com.bbdown.app.ui.theme.MonoFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 缓存管理子页。严格对照 showCacheManage（wv17_app.js:3713-3772）与
 * `.cache-list`/`.cache-item` CSS（wv17_app.css:796-805）：
 *   <p class="lead">缓存总计 X</p>
 *   .cache-list{gap:8px;margin-top:8px}
 *   .cache-item{padding:12px 14px;card-bg;border 1px;radius 10;space-between;gap 12}
 *     .ci-info > .ci-name{13px;fg;500} + .ci-desc{11px;fg-dim;margin-top:3px;line-height:1.5}（两行）
 *     .cache-clear-btn{11px;padding 6px 14px}（无内容时 opacity .4 不可点）
 *   .btn-row{margin-top:16px}：全部清理(primary) / 刷新(sec)
 *   失败：<p class="lead" style="color:error">获取缓存信息失败：X</p> + btn-row 重试
 */
@Composable
fun CacheManagePage(vm: AppViewModel) {
    val c = AppTheme.colors
    LaunchedEffect(Unit) { vm.loadCacheSizes() }
    val sizes = vm.cacheSizes
    val total = sizes["cache"] ?: 0L

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).page()) {
        if (sizes.isEmpty()) {
            Text("正在扫描缓存…", color = c.fgDim, fontSize = 13.sp)
        } else {
            Style.Lead("缓存总计 ${fmtBytes(total)}")
        Column(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val items = listOf(
                Triple("下载临时文件", "tempFiles",
                    "${sizes["tempCount"] ?: 0L} 个文件 · ${fmtBytes(sizes["tempFiles"] ?: 0L)}\n" +
                        ".dl / .vpart / .apart / .meta 断点续传与混流临时文件"),
                Triple("崩溃日志", "crashLogs",
                    "${sizes["crashLogCount"] ?: 0L} 个文件 · ${fmtBytes(sizes["crashLogs"] ?: 0L)}\n" +
                        "crash_*.txt 崩溃记录文件"),
                Triple("调试日志", "debugLogs",
                    "${sizes["debugLogCount"] ?: 0L} 个文件 · ${fmtBytes(sizes["debugLogs"] ?: 0L)}\n" +
                        "bbdown_log_*.txt 调试日志文件"),
                Triple("WebView 缓存", "webCache",
                    "${fmtBytes(sizes["webCache"] ?: 0L)}\n网页资源缓存，清理后首次加载稍慢"),
            )
            items.forEach { (name, key, desc) ->
                val size = sizes[key] ?: 0L
                CacheRow(name, desc, enabled = size > 0) { vm.clearCache(key) }
            }
        }
            Style.ButtonRow(Modifier.padding(top = 16.dp)) {
                Style.Button("全部清理", { vm.clearCache("all") }, kind = Style.Kind.Primary)
                Style.Button("刷新", { vm.loadCacheSizes() })
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun CacheRow(name: String, desc: String, enabled: Boolean, onClear: () -> Unit) {
    val c = AppTheme.colors
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(c.cardBg)
            .border(1.dp, c.cardBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, color = c.fg, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(desc, color = c.fgDim, fontSize = 11.sp, lineHeight = 16.5.sp,
                modifier = Modifier.padding(top = 3.dp))
        }
        // .cache-clear-btn{flex:0 0 auto;font-size:11px;padding:6px 14px}
        //   .disabled{opacity:.4;pointer-events:none}
        Style.Button("清理", onClear, fontSize = 11.sp, padV = 6.dp, padH = 14.dp,
            enabled = enabled, modifier = Modifier.width(60.dp))
    }
}

/**
 * 崩溃日志子页。对照 showCrashLogs（wv17_app.js:3959-3990）与
 * `.crash-log-item` CSS（wv17_app.css:757-780）：
 *   .crash-log-item{card-bg;border 1px;radius 10;margin-bottom:8px;overflow:hidden}
 *   .cli-header{gap 6px;padding:12px 14px;cursor:pointer}
 *     .cli-title{12px;600;fg-bright;flex:1;ellipsis} .cli-meta{11px;fg-dim}
 *     .cli-share{10px;accent;border 1px accent;radius 4;padding 2px 8px}
 *     .cli-delete{10px;warn;border 1px warn;...} .cli-toggle{10px;fg-dim}
 *   .cli-content{padding:12px 14px;mono;10.5px;line-height:1.6;pre-wrap;max-height:50vh}
 *   空：<div class="empty-state">暂无崩溃日志</div>
 */
@Composable
fun CrashLogPage(vm: AppViewModel) {
    val c = AppTheme.colors
    LaunchedEffect(Unit) { vm.loadCrashLogs() }
    var expanded by remember { mutableStateOf<Set<String>>(emptySet()) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).page()) {
        if (vm.crashLogs.isEmpty()) {
            Text("暂无崩溃日志", color = c.fgDim, fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp))
        } else vm.crashLogs.forEach { (name, size, mtime) ->
            val open = expanded.contains(name)
            Column(
                Modifier.fillMaxWidth().padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.cardBg)
                    .border(1.dp, c.cardBorder, RoundedCornerShape(10.dp)),
            ) {
                Row(
                    Modifier.fillMaxWidth()
                        .clickable {
                            expanded = if (open) expanded - name else expanded + name
                            if (!open) vm.expandCrashLog(name)
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(name, color = c.fgBright, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f))
                    Text(
                        SimpleDateFormat("yyyy/M/d HH:mm:ss", Locale.getDefault())
                            .format(Date(mtime)) + " · ${String.format("%.1f", size / 1024.0)}KB",
                        color = c.fgDim, fontSize = 11.sp, maxLines = 1,
                    )
                    // .cli-delete{font-size:10px;color:warn;border:1px solid warn;radius 4;padding 2px 8px}
                    TinyOutlineButton("删除", c.warn) { vm.deleteCrashLog(name) }
                    Text(if (open) "▲" else "▼", color = c.fgDim, fontSize = 10.sp)
                }
                if (open) {
                    Text(
                        vm.crashLogContent[name] ?: "加载中…",
                        color = c.fg, fontSize = 10.5.sp, fontFamily = MonoFamily,
                        lineHeight = 16.8.sp,
                        modifier = Modifier.fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** `.cli-share` / `.cli-delete` 这类小描边按钮：10px、padding 2px 8px、radius 4 */
@Composable
private fun TinyOutlineButton(text: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(4.dp))
            .border(1.dp, color, RoundedCornerShape(4.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(text, color = color, fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}
