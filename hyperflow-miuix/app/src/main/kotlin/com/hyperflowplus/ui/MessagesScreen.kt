package com.hyperflowplus.ui

import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyperflowplus.Config
import com.hyperflowplus.HFState
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.RadioButton
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TextFieldDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 消息页：短信 App 风格的会话列表。
 * 每条 = 发送人（加粗） + 最新正文预览 + 右侧时间；点击进入会话详情。
 * App 内消息未开启时：大提示 + 「立即开始」按钮（点击弹开启确认窗）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessagesScreen(state: HFState, modifier: Modifier = Modifier) {
    // App 内消息归档关闭：大提示 + 立即开始按钮
    if (!state.archiveApp) {
        var showStartDialog by remember { mutableStateOf(false) }
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "还没开启 App 内消息",
                style = MiuixTheme.textStyles.title1,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 120.dp)
            )
            Text(
                "开启以后，从另一台设备转过来的短信会按发送人排在这里，存下来就不会丢",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp)
            )
            Button(
                onClick = { showStartDialog = true },
                colors = ButtonDefaults.buttonColorsPrimary(),
                modifier = Modifier
                    .padding(top = 24.dp)
                    .width(160.dp)
            ) {
                Text("立即开始")
            }
        }
        ConfirmDialog(
            show = showStartDialog,
            
            title = "开启 App 内消息？",
            content = "开启后，其他设备通过小米互联流转到本设备的短信会显示在本 App 的消息页面。开启期间会实时读取短信并保存到本机，历史短信可长久查看。关闭本功能时，可自由选择是否保留已存储在本地的短信记录。",
            onConfirm = { state.set(Config.KEY_ARCHIVE_APP, true); showStartDialog = false },
            onDismiss = { showStartDialog = false }
        )
        return
    }
    val convos = remember(state.flow, state.localFlow, state.archiveSort, state.sortVersion, state.msgMode, state.deletedVersion) {
        // V0.6.15 删除防回写：已删消息（小米端还能实时搜到的）过滤掉 → 本地隐藏不再出现
        val raw = state.flow.lines()
            .filterNot { line -> state.isDeletedFlowLine(line) }
            .joinToString("\n")
        val parsed = parseFlow(raw, state.archiveSort)
        when (state.msgMode) {
            // 仅显示实时：本地存档隐藏（不删除）
            "live" -> parsed.map { (s, rows) -> s to rows.filter { it.getOrNull(3) != "local" } }
                .filter { it.second.isNotEmpty() }
            // V0.6.15.1：仅显示本地 → 直接解析本地历史文件（localFlow），
            // 不再从合并后的 flow 过滤（否则小米端实时记录还在时同 id 被 live 行覆盖 → 显示为空）
            "local" -> {
                val lRaw = state.localFlow.lines()
                    .filterNot { line -> state.isDeletedFlowLine(line) }
                    .joinToString("\n")
                parseFlow(lRaw, state.archiveSort)
                    .filter { it.second.isNotEmpty() }
            }
            // 默认：实时与本地合并显示
            else -> parsed
        }
    }
    if (convos.isEmpty()) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("还没有转过来的消息", style = MiuixTheme.textStyles.body1)
            Text(
                "另一台手机或平板收到的短信、通知，转过来就会出现在这里",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.6f)
            )
        }
        return
    }
    // 会话删除确认（菜单里选删除后进入）
    var delTarget by remember { mutableStateOf<Pair<String, List<Array<String>>>?>(null) }
    // 1.2.0：长按会话 → 弹出玻璃菜单（不再直接进多选），菜单里选操作
    var menuFor by remember { mutableStateOf<String?>(null) }
    // beta21：长按菜单改为页面级自绘小浮层，需要记下被长按那一行的窗口矩形
    var menuAnchor by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    // v0.5.15：会话多选模式（长按进入，学小米短信 ActionMode：勾选 + 底部操作栏）
    var selMode by remember { mutableStateOf(false) }
    // beta29：多选时底栏那 4 个 tab 要让位给删除操作条 —— 底栏在 MainActivity 渲染，
    // 这里把状态桥接出去；离开页面时复位，避免"退出去底栏还没回来"
    LaunchedEffect(selMode) { MainHolder.messagesSelecting = selMode }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { MainHolder.messagesSelecting = false }
    }
    var selConvos by remember { mutableStateOf(setOf<String>()) }
    var batchDel by remember { mutableStateOf(false) }
    // 1.1.0 M9：页内搜索（小米原版）—— 常驻输入条，输入实时过滤；取消=清空
    var searchStatus by remember { mutableStateOf(SearchStatus("搜索消息", current = SearchStatus.Status.EXPANDED)) }
    val q = searchStatus.searchText.trim()
    val shownConvos = if (q.isEmpty()) convos
    else convos.filter { (s, rows) ->
        s.contains(q, ignoreCase = true) ||
            rows.any { it.getOrElse(2) { "" }.contains(q, ignoreCase = true) }
    }
    // 小米端读不到数据：当前显示的是本地保存的历史记录（避免误以为小米互联还有数据）
    val localOnly = convos.isNotEmpty() && !state.liveAvailable
    val pageCtx = androidx.compose.ui.platform.LocalContext.current
    // v0.5.12：滚动 → 全局 tick（驱动玻璃 backdrop 重录）
    val mList = rememberLazyListState()
    LaunchedEffect(mList) {
        androidx.compose.runtime.snapshotFlow { mList.firstVisibleItemIndex to mList.firstVisibleItemScrollOffset }
            .collect { MainHolder.scrollTick++ }
    }
    Box(modifier.fillMaxSize()) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = mList,
        // v0.5.12：悬浮胶囊避让 —— 列表滚到底最后一行停在胶囊上沿（不遮挡）
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            bottom = if (selMode) 76.dp
            else if (MainHolder.bottomPad == androidx.compose.ui.unit.Dp.Unspecified) 0.dp
            else MainHolder.bottomPad
        )
    ) {
        // 1.1.0 M9：搜索改小米原版页内效果 —— 常驻输入条（自动聚焦弹键盘），输入实时过滤下方列表
        item(key = "searchBar") {
            SearchBar(searchStatus, { searchStatus = it })
        }
        // 多选 ActionMode：照小米短信官方 —— 左「取消」、中「已选 N 个会话」、右「全选」。
        // 删除移到屏幕底部的操作条（和小米一样在下边），不再挤在这一行。
        if (selMode) {
            val allSel = shownConvos.isNotEmpty() && selConvos.size == shownConvos.size
            stickyHeader(key = "actionMode") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(MiuixTheme.colorScheme.surface)
                        .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "取消",
                        style = MiuixTheme.textStyles.body1,
                        color = MiuixTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selMode = false; selConvos = emptySet() }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                    Text(
                        "已选 ${selConvos.size} 个会话",
                        style = MiuixTheme.textStyles.body1,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        if (allSel) "取消全选" else "全选",
                        style = MiuixTheme.textStyles.body1,
                        color = MiuixTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                selConvos = if (allSel) emptySet() else shownConvos.map { it.first }.toSet()
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
            }
        }
        // V0.6.16.6：搜索功能整体移除（用户决策），列表常驻完整显示
        if (localOnly) {
            item(key = "localOnly") {
                Text(
                    "现在读不到小米那边的实时数据，下面是本机存下来的记录",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.primary.copy(alpha = 0.9f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
        // 1.1.0 M9：页内搜索过滤结果（q 为空 = 完整会话列表）；M15：行间细分隔线（小米短信列表样式）
        if (shownConvos.isEmpty() && q.isNotEmpty()) {
            item(key = "noMatch") {
                Text(
                    "没找到短信",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    textAlign = TextAlign.Center
                )
            }
        }
        items(shownConvos, key = { it.first }) { (sender, rows) ->
            val rowCtx = androidx.compose.ui.platform.LocalContext.current
            Box {
            ConversationRow(
                state, sender, rows, q,
                isSel = selMode && selConvos.contains(sender),
                selectionMode = selMode,
                onOpen = {
                    if (selMode) {
                        selConvos = if (selConvos.contains(sender)) selConvos - sender else selConvos + sender
                    } else {
                        state.currentConversation = sender to rows
                    }
                },
                // 1.2.0：长按改为弹出菜单（小米短信那种），操作都在菜单里选，
                // 不用先被拽进多选模式再一个个点。
                onLongClick = { rect ->
                    menuAnchor = rect
                    menuFor = sender
                },
                onDelete = { delTarget = sender to rows }
            )

            }
            // 行间细分隔线（1.1.0 M15：除最后一行外，消息页会话行之间留 16dp 左缩进）
            if (rows.isNotEmpty()) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = 16.dp),
                    thickness = 0.5.dp,
                    color = MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.7f)
                )
            }
        }
    }

    // 底部操作条：多选时顶掉那 4 个 tab（MainHolder.messagesSelecting 已桥接出去），
    // 这里换成按钮式的「删除」。未勾选时置灰不可点，和小米短信一致。
    if (selMode) {
        val hasSel = selConvos.isNotEmpty()
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(MiuixTheme.colorScheme.surface)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        if (hasSel) MiuixTheme.colorScheme.error.copy(alpha = 0.12f)
                        else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                    )
                    .clickable(enabled = hasSel) {
                        if (hasSel) batchDel = true
                    }
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "删除",
                    tint = if (hasSel) MiuixTheme.colorScheme.error
                    else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "删除",
                    style = MiuixTheme.textStyles.body1,
                    fontWeight = FontWeight.SemiBold,
                    color = if (hasSel) MiuixTheme.colorScheme.error
                    else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                "已选 ${selConvos.size} 个会话",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.5f)
            )
        }
    }

    // 长按浮层：贴被长按的那一行弹出的小卡片（小米短信同款），页面级单实例
    val curMenuSender = menuFor
    if (curMenuSender != null) {
        val curRows = shownConvos.firstOrNull { it.first == curMenuSender }?.second ?: emptyList()
        HfBubbleMenu(
            show = true,
            anchor = menuAnchor,
            onDismiss = {
                menuFor = null
                menuAnchor = null
            },
            entries = listOf(
                DropdownItem(
                    text = "打开会话",
                    onClick = {
                        menuFor = null
                        state.currentConversation = curMenuSender to curRows
                    }
                ),
                DropdownItem(
                    text = "多选",
                    onClick = {
                        menuFor = null
                        selMode = true
                        selConvos = selConvos + curMenuSender
                    }
                ),
                DropdownItem(
                    text = "复制发送人",
                    onClick = {
                        menuFor = null
                        val cm = pageCtx.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                            as android.content.ClipboardManager
                        cm.setPrimaryClip(
                            android.content.ClipData.newPlainText("HyperFlow发送人", curMenuSender)
                        )
                    }
                ),
                DropdownItem(
                    text = "删除本地存档",
                    onClick = {
                        menuFor = null
                        delTarget = curMenuSender to curRows
                    }
                ),
            )
        )
    }
    }

    // 会话删除确认（长按会话 → 删除该会话本地存档；小米端实时消息不允许删除）
    delTarget?.let { (sender, rows) ->
        val localRows = rows.filter { it.getOrNull(3) == "local" }
        val liveCount = rows.size - localRows.size
        if (localRows.isEmpty()) {
            // 全是小米端实时消息：一条都删不掉 → 只说明情况 + "知道了"，不给删除按钮
            CannotDeleteDialog(show = true, onDismiss = { delTarget = null })
        } else {
            ConfirmDialog(
                show = true,
                
                title = "删除",
                content = buildString {
                    append("确定要删除与「$sender」的 ${localRows.size} 条信息吗？")
                    if (liveCount > 0) append("\n其中 $liveCount 条是小米实时读到的，删不掉。")
                },
                confirmText = "删除",
                confirmDanger = true,
                onConfirm = {
                    state.deleteFlowRows(localRows)
                    // 删完立刻报结果：删了几条、还有几条在小米端删不掉
                    Toast.makeText(
                        pageCtx,
                        if (liveCount > 0) "已删除 ${localRows.size} 条，另有 $liveCount 条实时消息删不掉"
                        else "已删除 ${localRows.size} 条",
                        Toast.LENGTH_SHORT
                    ).show()
                    delTarget = null
                },
                onDismiss = { delTarget = null }
            )
        }
    }
    // v0.5.15：会话多选批量删除确认
    if (batchDel) {
        val selRows = convos.filter { selConvos.contains(it.first) }
        val selLocal = selRows.flatMap { it.second }.filter { it.getOrNull(3) == "local" }
        val selLive = selRows.map { it.second }.flatten().size - selLocal.size
        if (selLocal.isEmpty()) {
            // 同上：选中的一条都删不掉，别走删除确认
            CannotDeleteDialog(
                show = true,
                onDismiss = {
                    batchDel = false
                    // 退出多选：留着多选状态没意义，什么都删不了
                    selMode = false
                    selConvos = emptySet()
                }
            )
        } else {
            ConfirmDialog(
                show = true,
                
                title = "删除",
                content = buildString {
                    append("确定要删除选中的 ${selLocal.size} 条信息吗？")
                    if (selLive > 0) append("\n其中 $selLive 条是小米实时读到的，删不掉。")
                },
                confirmText = "删除",
                confirmDanger = true,
                onConfirm = {
                    state.deleteFlowRows(selLocal)
                    Toast.makeText(
                        pageCtx,
                        if (selLive > 0) "已删除 ${selLocal.size} 条，另有 $selLive 条实时消息删不掉"
                        else "已删除 ${selLocal.size} 条",
                        Toast.LENGTH_SHORT
                    ).show()
                    batchDel = false
                    selMode = false
                    selConvos = emptySet()
                },
                onDismiss = { batchDel = false }
            )
        }
    }
}

/** 会话行（1.2.0 重做：小米短信列表观感 —— 左头像圈 + 名称/预览 + 右侧只留时间）
 *  长按进入多选（任何显示模式下都可用；可删除的仍只有本地存档） */
@Composable
private fun ConversationRow(
    state: HFState,
    sender: String,
    rows: List<Array<String>>,
    q: String = "",
    isSel: Boolean,
    selectionMode: Boolean,
    onOpen: () -> Unit,
    onLongClick: (androidx.compose.ui.geometry.Rect) -> Unit,
    onDelete: () -> Unit
) {
    val latest = rows.maxByOrNull { timeToEpoch(it[0]) } ?: return
    var rowRect by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    val initial = remember(sender) { avatarInitial(sender) }
    val avatarColor = remember(sender) { avatarColor(sender) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isSel) MiuixTheme.colorScheme.primary.copy(alpha = 0.10f)
                else androidx.compose.ui.graphics.Color.Transparent
            )
            .onGloballyPositioned { rowRect = it.boundsInWindow() }
            .combinedClickable(
                onClick = onOpen,
                onLongClick = { onLongClick(rowRect) }
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 头像圈：名称首字（纯号码取后 4 位），底色按名称散列，浅色底 + 同色字。
        // 多选时头像照常显示——小米短信是把复选框放右边，不是把左边换成单选圈。
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(avatarColor.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                initial,
                style = MiuixTheme.textStyles.body1,
                fontWeight = FontWeight.SemiBold,
                color = avatarColor
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            // 行 1：发送人（加粗）+ 时间（右，灰字；不再拼"来自设备"，避免一行挤成麻花）
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    sender,
                    style = MiuixTheme.textStyles.body1,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 21.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    fmtTime(latest[0]),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.45f),
                    maxLines = 1,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
            // 行 2：正文预览（灰字，最多一行）+ 条数/本地标记
            val flat = latest[2].replace(Regex("\\s+"), " ").trim()
            val preview = if (q.isNotEmpty() && flat.contains(q, ignoreCase = true))
                highlightText(flat, q, MiuixTheme.colorScheme.primary)
            else androidx.compose.ui.text.AnnotatedString(flat.ifEmpty { "（无正文）" })
            Text(
                preview,
                style = MiuixTheme.textStyles.body2,
                lineHeight = 19.sp,
                color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        // 右侧：条数（>1 才显示）
        if (rows.size > 1) {
            Spacer(Modifier.width(8.dp))
            Text(
                "${rows.size}",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.35f)
            )
        }
        // 右侧复选框（小米短信 ActionMode 同款位置）。
        // onClick 必须给：Miuix 的 Checkbox 内部是 toggleable，传 null 仍然会吃掉触摸，
        // 事件到不了整行的 combinedClickable —— 表现就是"点勾选框没反应，只能点正文"。
        if (selectionMode) {
            Spacer(Modifier.width(10.dp))
            Checkbox(
                state = if (isSel) ToggleableState.On else ToggleableState.Off,
                onClick = onOpen
            )
        }
    }
}

/** 头像文字：纯数字取后 4 位，其余取首字 */
private fun avatarInitial(sender: String): String {
    val digits = sender.filter { it.isDigit() }
    return if (digits.length >= 4 && sender.all { it.isDigit() || it == '+' || it == ' ' }) {
        digits.takeLast(4)
    } else {
        sender.trim().take(1).ifEmpty { "?" }
    }
}

/** 头像底色：按名称散列到一组柔和高饱和色 */
private fun avatarColor(sender: String): androidx.compose.ui.graphics.Color {
    val palette = listOf(
        androidx.compose.ui.graphics.Color(0xFF3B82F6),
        androidx.compose.ui.graphics.Color(0xFF10B981),
        androidx.compose.ui.graphics.Color(0xFFF59E0B),
        androidx.compose.ui.graphics.Color(0xFFEF4444),
        androidx.compose.ui.graphics.Color(0xFF8B5CF6),
        androidx.compose.ui.graphics.Color(0xFF06B6D4),
    )
    val idx = ((sender.hashCode() % palette.size) + palette.size) % palette.size
    return palette[idx]
}

/**
 * 解析 flow provider 输出。
 * 每行是 ", " 分隔的键值对：content_notification_ui_id=.., content_title=.., content_description=..,
 * content_time=20260930T155344, time_stamp=.., notification_ref=xiaomi15
 * 正文可能含逗号，用"下一个已知字段"做边界。
 * 列表排序：name_asc/name_desc（按发送人名称）、time_asc/time_desc（按最近接收时间，兼容 asc/desc）
 */
fun parseFlow(raw: String, sort: String): List<Pair<String, List<Array<String>>>> {
    val groups = LinkedHashMap<String, MutableList<Array<String>>>()
    for (line in raw.lines()) {
        if (line.isBlank()) continue
        val title = field(line, "content_title")
        // V0.6.16.4：去掉小米验证码聚合标记前缀（"[2条]...xxx"），flow 表原文保留不覆盖
        val body = HFState.sanitizeFlowBody(field(line, "content_description"))
        // V1.1.0-beta72：content_time 解不出有效时间时，回退 flow 表另一时间列 time_stamp
        // （小米 flow provider 每行形如 ... content_time=20260930T155344, time_stamp=.., ...）
        val timeRaw = field(line, "content_time")
        val time = if (timeToEpoch(timeRaw) > 0L) timeRaw else {
            val ts = field(line, "time_stamp")
            if (timeToEpoch(ts) > 0L) ts else timeRaw
        }
        // 机型：只取 provider 的 content_device_name 原样显示（英文机型名），
        // 截断到第一个逗号并清除不可见/替换字符，避免解析把后续字段拼进来
        val device = field(line, "content_device_name")
            .substringBefore(",")
            .replace(Regex("[\\uFFFD\\u0000-\\u001F]"), "")
            .trim()
        // 来源标记：hf_source=live（小米端实时）/ local（本地历史），无标记默认小米端
        val src = field(line, "hf_source").ifEmpty { "live" }
        if (title.isEmpty() && body.isEmpty()) continue
        // 按发送人分组：同一服务商/联系人的消息（即使来自不同设备）合并成一个会话；
        // 标题为空时回退到设备名，避免全部挤进"未知"分组
        // 分组 key：去掉开头【...】标识前缀（双开/自定义/旧"分身"通用）再分组 ——
        // 带前缀与不带前缀的同一双开消息必须进同一会话，否则跨会话不去重会显示两条
        val key = title.replace(Regex("^【[^】]*】"), "").ifEmpty { device.ifEmpty { "未知" } }
        groups.getOrPut(key) { mutableListOf() }.add(arrayOf(time, device, body, src, title))
    }
    // 去重：本地归档与小米端（云端）同一条短信重复显示 → 云端优先，本地隐藏；
    // 同会话内以「时间窗+正文」为唯一键（2 分钟窗口：本地归档与小米流转的时间戳
    // 可能相差几十秒/几分钟，原 1 分钟键会导致同一消息不去重而重复显示）。
    // 先收集全部 live 键再过滤 local，顺序无关（原实现 local 先出现、live 后到时两者都会保留）。
    for ((_, rows) in groups) {
        fun keyOf(r: Array<String>): String {
            val t = timeToEpoch(r[0])
            // V1.1.0-beta72：时间戳不可信时退化成「纯正文」键。
            // 旧实现用 (0/120000)+正文 做键，本地归档那条的时间一旦解析失败就永远匹配不上
            // 云端那条 → 同一条短信被显示两遍，且多出来那条钉在列表一端，看着就是"排序乱了"
            return if (t <= 0L) "t0|" + r[2] else (t / 120000).toString() + "|" + r[2]
        }
        val liveKeys = HashSet<String>()
        val prefer = HashSet<String>()
        for (r in rows) {
            if (r.getOrNull(3) != "local") {
                liveKeys.add(keyOf(r))
                if (r.getOrNull(4)?.matches(Regex("^【[^】]*】.*")) == true) prefer.add(keyOf(r))
            }
        }
        rows.removeAll { r ->
            if (r.getOrNull(3) == "local") {
                // 本地遇小米端同内容 → 隐藏本地（不加（本地）括号）；小米端缺失时本地保留并带标记
                liveKeys.contains(keyOf(r))
            } else {
                // live 有带【标识】前缀版本时隐藏不带前缀的
                val prefixed = r.getOrNull(4)?.matches(Regex("^【[^】]*】.*")) == true
                prefer.contains(keyOf(r)) && !prefixed
            }
        }
    }
    val list = groups.map { it.key to it.value }.toMutableList()
    val timeDesc = sort == "time_desc" || sort == "desc"
    val nameDesc = sort == "name_desc"
    val byName = sort.startsWith("name")
    for ((_, rows) in list) {
        // 时间排序：统一解析成时间戳再比较。
        // V1.1.0-beta71 排序乱序根因修复：旧实现 (timeToEpoch(a) - timeToEpoch(b)).toInt()，
        // 两个毫秒时间戳只要相隔超过 Int.MAX_VALUE（2^31 ms ≈ 24.86 天）就会 Int 溢出翻成负数，
        // 「本地历史（几个月累积）+ 实时（刚收到）」混排时必然触发 → 顺序整个乱掉。
        // 改用 java.lang.Long.compare 全量比较，永不溢出。
        if (timeDesc) {
            rows.sortWith { a, b -> java.lang.Long.compare(timeToEpoch(b[0]), timeToEpoch(a[0])) }
        } else {
            rows.sortWith { a, b -> java.lang.Long.compare(timeToEpoch(a[0]), timeToEpoch(b[0])) }
        }
    }
    list.sortWith { a, b ->
        if (byName) {
            if (nameDesc) b.first.compareTo(a.first) else a.first.compareTo(b.first)
        } else {
            val ta = timeToEpoch(a.second.firstOrNull()?.get(0) ?: "")
            val tb = timeToEpoch(b.second.firstOrNull()?.get(0) ?: "")
            if (timeDesc) java.lang.Long.compare(tb, ta) else java.lang.Long.compare(ta, tb)
        }
    }
    return list
}

/** 时间解析结果缓存：排序比较会调用 O(n log n) 次，避免反复创建 SimpleDateFormat */
private val TIME_EPOCH_CACHE = java.util.concurrent.ConcurrentHashMap<String, Long>(512)

/** flow 时间字符串 → 时间戳（排序与显示统一走这里，口径一致）。
 *  支持：20260930T155344（小米流转）/ 2026-09-30 15:53 / 10-30 15:53（旧归档）/ 秒或毫秒时间戳。
 *  V1.1.0-beta71：旧实现只认前两种，其余一律返回 0（1970 年），这些短信在列表里被乱排
 *  （用户反馈"其他时候也有点儿乱"）。解析失败仍返回 0，但下游用 Long 比较不会拖垮整体顺序。 */
private fun timeToEpoch(raw: String): Long {
    if (raw.isBlank()) return 0L
    val cached = TIME_EPOCH_CACHE[raw]
    if (cached != null) return cached
    val v = parseTimeToEpoch(raw)
    TIME_EPOCH_CACHE[raw] = v
    return v
}

private fun parseTimeToEpoch(raw: String): Long {
    val s = raw.trim()
    val v: Long
    if (s.isNotEmpty() && s.all { it.isDigit() }) {
        // 纯数字：10 位=秒级时间戳、13 位=毫秒时间戳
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
    // V1.1.0-beta72 合理性闸门：明显不可能的时间一律判为无效（返回 0），
    // 让它们统一归到列表一端，而不是凭一个错误时间插在正常消息中间。
    //  - 早于 2000-01-01：典型是秒级时间戳被当成毫秒（1970 年）
    //  - 晚于「现在 +1 天」：设备时钟错乱 / 字段语义不符
    if (v <= 0L) return 0L
    if (v < 946_684_800_000L || v > System.currentTimeMillis() + 86_400_000L) return 0L
    return v
}

/** 取键值对中某字段值；结束边界 = 下一个已知字段（含 ", " 前缀），避免正文内逗号干扰 */
private fun field(line: String, key: String): String {
    val start = line.indexOf("$key=")
    if (start < 0) return ""
    val vStart = start + key.length + 1
    var end = line.length
    for (next in arrayOf(
        ", content_title=", ", content_description=", ", content_time=",
        ", time_stamp=", ", notification_ref=", ", content_device_name=", ", hf_source="
    )) {
        val i = line.indexOf(next, vStart)
        if (i >= 0 && i < end) end = i
    }
    return line.substring(vStart, end).trim().removePrefix(",").trim()
}

/**
 * 时间格式：content_time=20260930T155344（紧凑）或 yyyy-MM-dd HH:mm。
 * 层级：今天 HH:mm / 昨天 昨天 HH:mm / 一周内 周X HH:mm / 一年内 MM-dd HH:mm / 跨年 yyyy-MM-dd HH:mm
 */
fun fmtTime(raw: String): String {
    if (raw.isBlank()) return ""
    // V1.1.0-beta71：与排序共用 timeToEpoch，显示与排序口径一致（旧实现单独解析，
    // 旧归档格式解析失败时直接把原始字符串显示出来，看着就像"日期不准"）
    val ms = timeToEpoch(raw)
    if (ms <= 0L) return raw
    val hm = java.text.SimpleDateFormat("HH:mm", java.util.Locale.CHINA).format(java.util.Date(ms))
    fun startOfDay(c: java.util.Calendar): Long {
        val x = c.clone() as java.util.Calendar
        x.set(java.util.Calendar.HOUR_OF_DAY, 0)
        x.set(java.util.Calendar.MINUTE, 0)
        x.set(java.util.Calendar.SECOND, 0)
        x.set(java.util.Calendar.MILLISECOND, 0)
        return x.timeInMillis
    }
    val now = java.util.Calendar.getInstance()
    val tc = java.util.Calendar.getInstance().apply { timeInMillis = ms }
    val days = ((startOfDay(now) - startOfDay(tc)) / 86400000L).toInt()
    return when {
        days == 0 -> hm
        days == 1 -> "昨天 $hm"
        days in 2..6 -> {
            val week = arrayOf("日", "一", "二", "三", "四", "五", "六")
            "周${week[tc.get(java.util.Calendar.DAY_OF_WEEK) - 1]} $hm"
        }
        tc.get(java.util.Calendar.YEAR) == now.get(java.util.Calendar.YEAR) ->
            java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA).format(java.util.Date(ms))
        else -> java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.CHINA).format(java.util.Date(ms))
    }
}

// ===== V0.6.16.6：KSU 同款搜索结果（分组 + 匹配高亮），由 MainActivity 全屏覆盖层调用 =====

/** 搜索结果正文高亮：命中的关键词段标主色加粗（短信搜索同款视觉） */
internal fun highlightText(
    text: String,
    q: String,
    primaryColor: androidx.compose.ui.graphics.Color
): androidx.compose.ui.text.AnnotatedString {
    val builder = androidx.compose.ui.text.AnnotatedString.Builder()
    if (q.isBlank()) {
        builder.append(text)
        return builder.toAnnotatedString()
    }
    var start = 0
    while (true) {
        val idx = text.indexOf(q, start, ignoreCase = true)
        if (idx < 0) {
            builder.append(text.substring(start))
            break
        }
        builder.append(text.substring(start, idx))
        // 命中段：主色加粗高亮（AnnotatedString 直接带 spanStyle 构造，无扩展依赖）
        builder.append(
            androidx.compose.ui.text.AnnotatedString(
                text = text.substring(idx, idx + q.length),
                spanStyle = androidx.compose.ui.text.SpanStyle(
                    color = primaryColor,
                    fontWeight = FontWeight.SemiBold
                )
            )
        )
        start = idx + q.length
    }
    return builder.toAnnotatedString()
}
