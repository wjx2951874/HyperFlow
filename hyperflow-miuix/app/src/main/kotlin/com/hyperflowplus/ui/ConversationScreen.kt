package com.hyperflowplus.ui

import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import com.hyperflowplus.HFState
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.basic.DropdownImpl
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.menu.OverlayIconDropdownMenu
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import com.hyperflowplus.ui.HyperDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.icon.symbol.More

/** 时间解析结果缓存（排序比较会调用 O(n log n) 次） */
private val CONV_TIME_CACHE = java.util.concurrent.ConcurrentHashMap<String, Long>(256)

/** flow 时间字符串 → 时间戳：20260930T155344 / 2026-09-30 15:53 / 10-30 15:53 / 秒或毫秒时间戳。
 *  V1.1.0-beta71：旧实现只认前两种，旧归档格式（M-d HH:mm）全部返回 0 → 排序失效。 */
private fun parseConvTime(raw: String): Long {
    val s = raw.trim()
    val v: Long
    if (s.isNotEmpty() && s.all { it.isDigit() }) {
        val x = s.toLongOrNull() ?: return 0L
        v = if (x < 100_000_000_000L) x * 1000L else x
    } else {
        var out = 0L
        for (p in arrayOf(
            "yyyyMMdd'T'HHmmss", "yyyy-MM-dd HH:mm", "M-d HH:mm",
            "yyyy-MM-dd HH:mm:ss", "yyyy/MM/dd HH:mm"
        )) {
            val t = runCatching {
                val f = java.text.SimpleDateFormat(p, java.util.Locale.CHINA)
                f.isLenient = false
                f.parse(s)?.time
            }.getOrNull()
            if (t != null && t > 0L) {
                out = t
                break
            }
        }
        v = out
    }
    // V1.1.0-beta72：合理性闸门（与消息页同口径）——不可能的时间判为无效，
    // 时间解析失败的短信在会话里被钉在末尾，不会插在正常消息中间打乱顺序
    if (v <= 0L) return 0L
    if (v < 946_684_800_000L || v > System.currentTimeMillis() + 86_400_000L) return 0L
    return v
}

/**
 * 会话详情（短信 App 样式）：标题 = 发送人（大字）+ 来源（小字），
 * 每条消息 = 时间标签（上方小字） + 左对齐圆角气泡（正文原文）。
 * 排序按 detailSort（desc 新在前 / asc 旧在前）。
 *
 * v0.5.5：不再自带 TopAppBar（改由 MainActivity 的 Scaffold topBar 槽提供
 * [ConversationTopBar]，使底部导航栏在会话详情页保留不消失）。
 * @param modifier 由调用方传入 Scaffold 内容区 padding 后的 Modifier。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ConversationScreen(
    state: HFState,
    sender: String,
    rows: List<Array<String>>,
    modifier: Modifier = Modifier
) {
    var showSort by remember { mutableStateOf(false) }
    val desc = state.detailSort != "asc"
    val context = androidx.compose.ui.platform.LocalContext.current
    // 多选模式：长按消息进入，顶部操作栏复制/删除；点击切换选中，空选自动退出
    var selectionMode by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<Int>()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    // 1.2.0-beta3：长按气泡弹菜单（小米短信那种），不再直接进多选
    var menuIndex by remember { mutableStateOf<Int?>(null) }
    // 长按那一刻气泡在窗口里的矩形 —— 菜单贴着这条消息弹（原生短信那种），不是整块底部抽屉
    var anchorRect by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    // 菜单里的「详情」
    var detailRow by remember { mutableStateOf<Array<String>?>(null) }

    /** 时间戳解析（与消息页同规则）：兼容全部历史格式，解析失败返回 0 */
    fun timeToEpoch(raw: String): Long {
        if (raw.isBlank()) return 0L
        val cached = CONV_TIME_CACHE[raw]
        if (cached != null) return cached
        val v = parseConvTime(raw)
        CONV_TIME_CACHE[raw] = v
        return v
    }
    val sorted = remember(rows, desc, state.sortVersion) {
        // V1.1.0-beta71 排序乱序根因修复：旧实现 (tb - ta).toInt()，两条消息相隔超过
        // 2^31 ms（≈24.86 天）就 Int 溢出翻转 → 老消息被排到新消息前面。
        // 改用 java.lang.Long.compare 全量比较，永不溢出。
        rows.sortedWith { a, b ->
            val ta = timeToEpoch(a.getOrElse(0) { "" })
            val tb = timeToEpoch(b.getOrElse(0) { "" })
            if (desc) java.lang.Long.compare(tb, ta) else java.lang.Long.compare(ta, tb)
        }
    }
    val selectedRows = remember(sorted, selected) {
        selected.sorted().map { sorted[it] }
    }
    // 页面底 = 主题 surface（浅 #F7F7F7 / 暗 #000000）＝ 真实短信详情页底色
    Column(modifier.fillMaxSize().background(MiuixTheme.colorScheme.surface)) {
        // 多选 ActionMode：照小米短信官方 —— 左「取消」、中「已选 N 项」、右「全选」。
        // 删除 / 复制不再挤在这一行里，统一挪到列表下方的操作条。
        if (selectionMode) {
            val allSelected = sorted.isNotEmpty() && selected.size == sorted.size
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "取消",
                    style = MiuixTheme.textStyles.body1,
                    color = MiuixTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                        .clickable { selectionMode = false; selected = emptySet() }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
                Text(
                    "已选 ${selected.size} 项",
                    style = MiuixTheme.textStyles.body1,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    if (allSelected) "取消全选" else "全选",
                    style = MiuixTheme.textStyles.body1,
                    color = MiuixTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                        .clickable {
                            // 全选 / 取消全选：取消全选只清空勾选，不退出多选模式
                            selected = if (allSelected) emptySet() else sorted.indices.toSet()
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }
        // v0.5.12：悬浮胶囊避让 —— 列表滚到底最后一行停在胶囊上沿（不遮挡）
        val cList = rememberLazyListState()
        LaunchedEffect(cList) {
            androidx.compose.runtime.snapshotFlow { cList.firstVisibleItemIndex to cList.firstVisibleItemScrollOffset }
                .collect { MainHolder.scrollTick++ }
        }
        // 1.2.0-beta12：把"是否已滚动"桥接给 MainActivity 里的顶栏 ——
        // 未滚动时顶栏背景带 alpha=0（无色带），滚上去才出现模糊玻璃
        LaunchedEffect(cList) {
            androidx.compose.runtime.snapshotFlow { cList.canScrollBackward }
                .collect { MainHolder.convScrolled = it }
        }
        // v0.5.15：最早在前（asc）时打开会话默认定位到最新消息（列表底部，最新一条在导航栏避让区上方）；
        // v0.6.2：切换排序后都重新定位锚点 —— 最新在前滚到顶部（index 0 = 最新消息），
        //         最早在前滚到底部（最后一条 = 最新消息，避让区上方可见）。
        //         修复"切到最新在前列表停在原位、看不到最前面的消息"。
        LaunchedEffect(sorted, desc, state.sortVersion) {
            if (sorted.isNotEmpty()) {
                if (desc) cList.scrollToItem(0)
                else cList.scrollToItem(sorted.lastIndex)
            }
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            state = cList,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                bottom = if (MainHolder.bottomPad == androidx.compose.ui.unit.Dp.Unspecified) 0.dp else MainHolder.bottomPad
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(sorted) { index, row ->
                val isSel = selectionMode && selected.contains(index)
                val time = row.getOrElse(0) { "" }
                val body = row.getOrElse(2) { "" }
                Column(Modifier.fillMaxWidth()) {
                    // 时间标签：时间 + 机型 + 来源（本地历史标记），居中置顶（对齐系统短信时间戳样式）
                    val rowDevice = row.getOrElse(1) { "" }
                    val rowLocal = if (row.getOrElse(3) { "" } == "local") "（本地）" else ""
                    val devTag = if (rowDevice.isNotEmpty()) "｜来自" + rowDevice else ""
                    Text(
                        fmtTime(time) + devTag + rowLocal,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.4f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    // 消息气泡：左对齐接收气泡，样式按真实小米短信 18.0.0.32 反编译结果校准 ——
                    // 圆角 16dp（bubble_corner_radius）、内边距 18.9/13.8dp（bubble_padding_left/right/top_and_bottom）、
                    // 气泡底 = 主题 surfaceVariant（浅 #FFFFFF / 暗 #242424）＝ 真实短信收气泡色、无描边、
                    // 正文 16sp 行距 1.1（bubble_body_line_spacing_multiplier）、最大宽受 57dp 屏边距约束。
                    // 注：分身流转的都是"收到"的通知，无自发消息，故全部渲染为左侧收气泡
                    // （真实短信里的绿色"发"气泡不适用）。
                    // 长按进入多选（系统短信逻辑），多选模式下点击切换选中、选中项描边高亮。
                    // 多选时右侧要放复选框，气泡宽度相应收窄，不然会被挤到屏幕外
                    val maxBubbleWidth =
                        (LocalConfiguration.current.screenWidthDp.dp - if (selectionMode) 112.dp else 72.dp)
                    var bubbleRect by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start,
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            body.ifEmpty { "(无正文)" },
                            style = TextStyle(
                                // 反编译 18.0.0.32 得到的 16sp / 1.1 倍行距是旧版口径，
                                // 在 HyperOS 4 上读起来偏小且行挤成一团，按实际观感提到 17sp / 1.29。
                                fontSize = 17.sp,
                                lineHeight = 22.sp,
                                color = MiuixTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier
                                .widthIn(max = maxBubbleWidth)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MiuixTheme.colorScheme.surfaceVariant)
                                .then(
                                    if (isSel) Modifier.border(
                                        2.dp,
                                        MiuixTheme.colorScheme.primary,
                                        RoundedCornerShape(16.dp)
                                    ) else Modifier
                                )
                                .padding(horizontal = 19.dp, vertical = 14.dp)
                                .onGloballyPositioned { bubbleRect = it.boundsInWindow() }
                                .combinedClickable(
                                    onClick = {
                                        if (selectionMode) {
                                            selected = if (isSel) selected - index else selected + index
                                            if (selected.isEmpty()) selectionMode = false
                                        }
                                    },
                                    // 1.2.0-beta3：长按弹菜单（复制/转发/详情/删除/多选），
                                    // 对齐小米短信在气泡上长按的操作方式
                                    onLongClick = {
                                        anchorRect = bubbleRect
                                        menuIndex = index
                                    }
                                )
                        )
                        // 多选时每行右侧一个官方复选框（小米短信 ActionMode 同款）。
                        // 两处必须都自己处理点击：
                        //  1) 复选框传 null 会吞掉触摸（Miuix 内部 toggleable），
                        //     所以勾选框自己也得切选中状态；
                        //  2) 气泡右侧的空白也要能点 —— 不然只有正文可点，很难用。
                        if (selectionMode) {
                            Box(
                                Modifier
                                    .weight(1f)
                                    // 不能用 fillMaxHeight：行内高度是被子项撑出来的，
                                    // fillMaxHeight 会按 LazyColumn 的宽松约束撑满整屏。
                                    .heightIn(min = 44.dp)
                                    .clickable {
                                        selected = if (isSel) selected - index else selected + index
                                        if (selected.isEmpty()) selectionMode = false
                                    }
                            )
                            Checkbox(
                                state = if (isSel) ToggleableState.On else ToggleableState.Off,
                                onClick = {
                                    selected = if (isSel) selected - index else selected + index
                                    if (selected.isEmpty()) selectionMode = false
                                },
                                modifier = Modifier.padding(start = 10.dp, top = 6.dp)
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        // 底部操作条：就是小米短信多选时下面那条（删除 / 复制）。复制只在单选时给，
        // 符合"哪有一下子复制两条"的直觉。
        if (selectionMode) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp))
                        .background(
                            if (selectedRows.isNotEmpty()) MiuixTheme.colorScheme.error.copy(alpha = 0.12f)
                            else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                        )
                        .clickable(enabled = selectedRows.isNotEmpty()) {
                            if (selectedRows.isEmpty()) return@clickable
                            if (selectedRows.none { it.getOrNull(3) == "local" }) {
                                Toast.makeText(
                                    context,
                                    "小米实时读到的删不掉（小米互联弹窗里的也一样），点取消退出就行",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                showDeleteConfirm = true
                            }
                        }
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "删除",
                        tint = MiuixTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        "删除",
                        style = MiuixTheme.textStyles.body1,
                        color = MiuixTheme.colorScheme.error
                    )
                }
                if (selected.size == 1) {
                    Spacer(Modifier.width(22.dp))
                    Row(
                        modifier = Modifier
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp))
                            .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.10f))
                            .clickable {
                                val body = selectedRows.firstOrNull()?.getOrElse(2) { "" } ?: ""
                                runCatching {
                                    val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                                    cm.setPrimaryClip(android.content.ClipData.newPlainText("HyperFlow消息", body))
                                    Toast.makeText(context, "已复制", Toast.LENGTH_SHORT).show()
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = "复制",
                            tint = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            "复制",
                            style = MiuixTheme.textStyles.body1,
                            color = MiuixTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }

    // 气泡旁操作菜单（页面级单实例：锚点按气泡的窗口坐标算，不绑定任何行对象，滚动回收也不会崩）
    val curIndex = menuIndex
    val cur = curIndex?.let { sorted.getOrNull(it) }
    if (cur != null && curIndex != null) {
        // beta21：原来用 Popup 自定位，真机长按直接闪退。改成页面内自绘小浮层，
        // 尺寸是小米短信那种窄卡片，不再弹整屏大卡。
        HfBubbleMenu(
            show = true,
            anchor = anchorRect,
            onDismiss = {
                menuIndex = null
                anchorRect = null
            },
            entries = listOf(
                        DropdownItem(
                            text = "复制",
                            onClick = {
                                menuIndex = null
                                runCatching {
                                    val cm = context.getSystemService(
                                        android.content.ClipboardManager::class.java
                                    )
                                    cm.setPrimaryClip(
                                        android.content.ClipData.newPlainText(
                                            "HyperFlow消息",
                                            cur.getOrElse(2) { "" }
                                        )
                                    )
                                    Toast.makeText(context, "已复制", Toast.LENGTH_SHORT).show()
                                }
                            }
                        ),
                        DropdownItem(
                            text = "转发",
                            onClick = {
                                menuIndex = null
                                runCatching {
                                    val send = android.content.Intent(
                                        android.content.Intent.ACTION_SEND
                                    ).apply {
                                        type = "text/plain"
                                        putExtra(
                                            android.content.Intent.EXTRA_TEXT,
                                            cur.getOrElse(2) { "" }
                                        )
                                    }
                                    context.startActivity(
                                        android.content.Intent.createChooser(send, "转发")
                                    )
                                }
                            }
                        ),
                        DropdownItem(
                            text = "详情",
                            onClick = {
                                menuIndex = null
                                detailRow = cur
                            }
                        ),
                        DropdownItem(
                            text = "删除",
                            onClick = {
                                menuIndex = null
                                selected = setOf(curIndex)
                                showDeleteConfirm = true
                            }
                        ),
                        DropdownItem(
                            text = "多选",
                            onClick = {
                                menuIndex = null
                                selectionMode = true
                                selected = setOf(curIndex)
                            }
                        )
                    )
        )
    }
    // 消息详情（长按菜单里选「详情」）
    detailRow?.let { r ->
        ConfirmDialog(
            show = true,
            title = "消息详情",
            content = buildString {
                append("时间：").append(fmtTime(r.getOrElse(0) { "" }))
                val dev = r.getOrElse(1) { "" }
                if (dev.isNotEmpty()) append("\n来自设备：").append(dev)
                append("\n来源：")
                append(if (r.getOrElse(3) { "" } == "local") "本地存档（能删）" else "小米实时读到（删不掉）")
                append("\n\n正文：\n").append(r.getOrElse(2) { "" }.ifEmpty { "(无正文)" })
            },
            singleConfirmText = "知道了",
            onDismiss = { detailRow = null }
        )
    }
    // 删除确认（重要信息提前确认，系统短信删除逻辑；小米端实时消息不允许删除）
    if (showDeleteConfirm) {
        val deletable = selectedRows.filter { it.getOrNull(3) == "local" }
        val skipCount = selectedRows.size - deletable.size
        // 一条都删不掉：别再问"确定删除 0 条吗"，直接说删不了，只给"知道了"
        if (deletable.isEmpty()) {
            CannotDeleteDialog(
                show = true,
                onDismiss = { showDeleteConfirm = false }
            )
        } else ConfirmDialog(
            show = showDeleteConfirm,

            title = "删除",
            content = buildString {
                append("确定要删除选中的 ${deletable.size} 条吗？")
                if (skipCount > 0) append("\n其中 $skipCount 条是小米实时读到的，删不掉。")
            },
            confirmText = "删除",
            confirmDanger = true,
            onConfirm = {
                state.deleteFlowRows(deletable)
                Toast.makeText(
                    context,
                    if (skipCount > 0) "已删除 ${deletable.size} 条，另有 $skipCount 条实时消息删不掉"
                    else "已删除 ${deletable.size} 条",
                    Toast.LENGTH_SHORT
                ).show()
                showDeleteConfirm = false
                selectionMode = false
                selected = emptySet()
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }
}

/**
 * 会话详情顶栏：返回键 + 发送人标题 + 排序选择框（与消息页第一层一致，Popup 弹窗，
 * 选项：最新在前 / 最早在前）。
 * v0.5.5 由 MainActivity 的 Scaffold topBar 槽调用（Miuix TopAppBar 自行处理
 * 状态栏 inset），配合内容区渲染的 [ConversationScreen]，底部导航栏保留不消失。
 */
@Composable
fun ConversationTopBar(
    sender: String,
    desc: Boolean,
    onBack: () -> Unit,
    onSetSort: (String) -> Unit
) {
    // 1.2.0：同 KSU —— 玻璃顶栏，返回键/排序按钮带圆形玻璃底
    GlassTopAppBar(
        title = sender,
        subtitle = "",
        backdrop = LocalGlassBackdrop.current,
        progressiveBlur = true,
        expandable = false,
        // 未滚动 0（无色带），滚上去才出模糊玻璃 —— KSU 二级页写法
        backgroundAlpha = { if (MainHolder.convScrolled) 1f else 0f },
        navigationIcon = {
            // V0.6.15：统一 MIUI 返回箭头（MiuixBackButton）
            MiuixBackButton(onClick = onBack)
        },
        actions = {
            // 排序：官方玻璃版下拉（HfGlassMenu 封装），弹层真模糊
            HfGlassMenu(
                icon = rememberSymbolPainter(MiuixIcons.Symbol.More, defaultSize = 22.dp),
                contentDescription = "更多",
                tint = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.75f),
                entries = listOf(
                        DropdownItem(
                            text = "最新在前",
                            selected = desc,
                            onClick = { if (!desc) onSetSort("desc") }
                        ),
                        DropdownItem(
                            text = "最早在前",
                            selected = !desc,
                            onClick = { if (desc) onSetSort("asc") }
                        )
                )
            )
        }
    )
}
