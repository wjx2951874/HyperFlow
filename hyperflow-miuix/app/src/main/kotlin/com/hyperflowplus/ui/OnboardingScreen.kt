package com.hyperflowplus.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyperflowplus.HFState
import com.hyperflowplus.demu.DemuActivation
import com.hyperflowplus.demu.HyperFlowAgreement
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 首次启动引导（全屏大卡片版，1.2.0 重做）。
 *
 * 结构与 Demu 系列其他应用保持一致：整屏渐变底 + 大标题 + Miuix 大卡片 + 底部主按钮，
 * 一步一步来，不再用之前那个挤在底部的半屏小弹窗。
 *
 * 四步：欢迎 → 协议与说明 → Demu 激活 → 准备完成。
 * 已同意过协议从第 2 步开始，已激活过直接从完成页收尾，升级用户不会被重复打扰。
 */
@Composable
fun OnboardingScreen(state: HFState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var step by remember {
        mutableIntStateOf(
            when {
                !DemuActivation.hasAgreed(ctx) -> 0
                !DemuActivation.isActivated(ctx) -> 2
                else -> 3
            }
        )
    }
    var agreed by remember { mutableStateOf(DemuActivation.hasAgreed(ctx)) }
    var nick by remember { mutableStateOf(DemuActivation.coolapkName(ctx) ?: "") }
    var busy by remember { mutableStateOf(false) }
    var tip by remember { mutableStateOf("") }
    /* 点「查看完整协议」时整屏切到协议页，返回回到当前步骤 */
    var showAgreement by remember { mutableStateOf(false) }

    if (showAgreement) {
        AgreementScreen(onBack = { showAgreement = false })
        return
    }

    val pageTop = MiuixTheme.colorScheme.background
    val pageBottom = MiuixTheme.colorScheme.surfaceVariant

    fun finish() {
        state.markFirstRunDone()
        state.showOnboarding = false
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(pageTop, pageBottom)))
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(if (step == 0) 96.dp else 48.dp))

            when (step) {
                // ------------------------------------------------------------ 欢迎
                0 -> {
                    Text(
                        "HyperFlow",
                        fontSize = 34.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "澎湃 OS 互联通知流转增强。",
                        fontSize = 15.sp,
                        color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "让本该流转到另一台设备的通知、来电、短信，真正流转过去。",
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                    )
                    Spacer(Modifier.height(28.dp))
                    OB_FEATURES.forEach { f ->
                        FeatureCard(f)
                        Spacer(Modifier.height(10.dp))
                    }
                }

                // ------------------------------------------------------------ 协议
                1 -> {
                    SectionTitle("开始之前")
                    Text(
                        "先看清楚三件事：它能做什么、会上传什么、不会碰什么。其余条款在完整协议里，建议顺手翻一遍。",
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.55f),
                        modifier = Modifier.padding(top = 8.dp, bottom = 16.dp)
                    )

                    HyperFlowAgreement.highlights.forEachIndexed { i, (head, body) ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp)) {
                                Text(
                                    head,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (i == 1) MiuixTheme.colorScheme.primary
                                    else MiuixTheme.colorScheme.onBackground
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    body,
                                    fontSize = 12.sp,
                                    lineHeight = 19.sp,
                                    color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.65f)
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }

                    BulletCard("使用前需要", OB_REQUIREMENTS)
                    Spacer(Modifier.height(12.dp))

                    TextButton(
                        text = "查看完整协议（v${HyperFlowAgreement.VERSION}）",
                        onClick = { showAgreement = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))

                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { agreed = !agreed }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            state = if (agreed) ToggleableState.On else ToggleableState.Off,
                            onClick = { agreed = !agreed }
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "我已阅读并同意《用户协议与隐私政策》",
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.8f)
                        )
                    }
                }

                // ------------------------------------------------------------ 激活
                2 -> {
                    SectionTitle("激活")
                    Text(
                        "关注酷安 @翰德姆 后，填入你的酷安昵称或 UID。服务端会核对粉丝列表，确认后即为激活。",
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.55f),
                        modifier = Modifier.padding(top = 8.dp, bottom = 16.dp)
                    )

                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text(
                                "激活后可以",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onBackground
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "· 使用全部功能，并收到版本更新与兼容性修复\n" +
                                        "· 每个账号可激活，换机后重新填一次即可\n" +
                                        "· 断网时先放行，联网后自动复核",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))

                    TextField(
                        value = nick,
                        onValueChange = {
                            nick = it
                            tip = ""
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = "酷安昵称或 UID",
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Done
                        )
                    )
                    if (tip.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            tip,
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.error
                        )
                    }
                    if (busy) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "正在核对关注，请稍候…",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    TextButton(
                        text = "去酷安关注作者",
                        onClick = { openAuthor(ctx) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // ------------------------------------------------------------ 完成
                else -> {
                    Spacer(Modifier.height(40.dp))
                    Text(
                        "准备完成",
                        fontSize = 30.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        if (DemuActivation.isActivated(ctx))
                            "已激活：" + (DemuActivation.coolapkName(ctx) ?: "") +
                                    "，接下来在 Xposed 管理器里勾选作用域就能用了。"
                        else
                            "接下来在 Xposed 管理器里启用本模块并勾选作用域即可。",
                        fontSize = 14.sp,
                        color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                    )
                    Spacer(Modifier.height(20.dp))
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text(
                                "还差一步：作用域",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onBackground
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "在 LSPosed / Vector 里启用 HyperFlow，勾选 6 项作用域（App 首页可以一键复制清单），" +
                                        "然后重启手机。首页检测全绿就说明装好了。",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(140.dp))
        }

        // 底部固定主按钮
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp)
        ) {
            when (step) {
                0 -> TextButton(
                    text = "开始",
                    onClick = { step = 1 },
                    modifier = Modifier.fillMaxWidth()
                )
                1 -> {
                    TextButton(
                        text = if (agreed) "继续" else "请先勾选同意",
                        enabled = agreed,
                        onClick = {
                            if (!agreed) return@TextButton
                            DemuActivation.recordAgreement(ctx)
                            step = if (DemuActivation.isActivated(ctx)) 3 else 2
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        text = "退出",
                        onClick = {
                            finish()
                            (ctx as? android.app.Activity)?.finish()
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                2 -> {
                    TextButton(
                        text = if (busy) "校验中…" else "校验并激活",
                        enabled = !busy,
                        onClick = {
                            if (busy) return@TextButton
                            val who = nick.trim()
                            if (who.isEmpty()) {
                                tip = "请先填写酷安昵称或 UID"
                                return@TextButton
                            }
                            busy = true
                            tip = ""
                            scope.launch {
                                val r = withContext(Dispatchers.IO) { DemuActivation.verify(ctx, who) }
                                busy = false
                                when (r.state) {
                                    DemuActivation.FollowState.FOLLOWING -> {
                                        DemuActivation.activate(ctx, r.name ?: who, r.uid)
                                        DemuActivation.event(ctx, "activation_ok")
                                        step = 3
                                    }
                                    DemuActivation.FollowState.NOT_FOLLOWING -> {
                                        tip = r.message
                                            ?: "没有在这个账号的粉丝里找到你，关注后再试一次。"
                                        DemuActivation.event(ctx, "activation_denied")
                                    }
                                    DemuActivation.FollowState.UNKNOWN -> {
                                        /* 网络/服务端异常：先放行，下次联网复核，别把用户挡死 */
                                        DemuActivation.activate(ctx, who, null)
                                        DemuActivation.markPending(ctx, who)
                                        DemuActivation.event(ctx, "activation_pending")
                                        step = 3
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        text = "稍后再说",
                        onClick = {
                            DemuActivation.event(ctx, "activation_skipped")
                            step = 3
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                else -> TextButton(
                    text = "开始使用",
                    onClick = { finish() },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

// ---------------------------------------------------------------- 内容数据

private data class ObFeature(
    val title: String,
    val desc: String,
)

/** 功能清单（欢迎页大卡片；新增功能往这里加一项即可） */
private val OB_FEATURES = listOf(
    ObFeature(
        "解锁时流转",
        "解锁状态下被系统拦截的通知与来电，强制流转到其他设备"
    ),
    ObFeature(
        "双开流转",
        "分身应用通知独立流转，标题前缀可自定义"
    ),
    ObFeature(
        "点击只开分身",
        "点分身通知只拉起分身，不会连带把主应用拽起来"
    ),
    ObFeature(
        "妙享直通免密",
        "自动填入锁屏凭证完成验证，通过后自动关闭授权界面"
    ),
    ObFeature(
        "短信持久化",
        "流转短信存入消息页，可排序、搜索、删除；可选写入系统短信"
    ),
)

/** 使用前需要（环境要求） */
private val OB_REQUIREMENTS = listOf(
    "已 Root 的设备（KernelSU / APatch / Magisk），并授予本应用超级用户权限",
    "Xposed 框架：LSPosed 2.2+，或 Vector / JingMatrix 分支",
    "小米澎湃 OS（HyperOS），并在系统设置中开启「互联互通 / 小米互联」",
    "在 Xposed 管理器中启用 HyperFlow 并勾选 6 项作用域（App 内可一键复制）",
    "一个已关注作者（酷安 @翰德姆）的酷安账号，用于激活",
)

// ---------------------------------------------------------------- 组件

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        fontSize = 26.sp,
        fontWeight = FontWeight.SemiBold,
        color = MiuixTheme.colorScheme.onBackground
    )
}

/** 欢迎页功能大卡片 */
@Composable
private fun FeatureCard(f: ObFeature) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(
                f.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(6.dp))
            Text(
                f.desc,
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.6f)
            )
        }
    }
}

/** 协议页条目卡片：标题 + 若干条 */
@Composable
private fun BulletCard(title: String, items: List<String>) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(
                title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(8.dp))
            items.forEach { line ->
                Row(Modifier.padding(bottom = 6.dp)) {
                    Box(
                        Modifier
                            .padding(top = 7.dp)
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(MiuixTheme.colorScheme.onBackground.copy(alpha = 0.3f))
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        line,
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.65f)
                    )
                }
            }
        }
    }
}

/** 拉起酷安打开作者主页；没有酷安就用浏览器。 */
private fun openAuthor(ctx: Context) {
    val url = DemuActivation.AUTHOR_COOLAPK
    val toCoolapk = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        setPackage("com.coolapk.market")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val ok = runCatching { ctx.startActivity(toCoolapk) }.isSuccess
    if (!ok) {
        runCatching {
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
