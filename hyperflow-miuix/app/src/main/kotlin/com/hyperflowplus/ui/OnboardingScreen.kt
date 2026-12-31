package com.hyperflowplus.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyperflowplus.BuildConfig
import com.hyperflowplus.HFState
import com.hyperflowplus.R
import com.hyperflowplus.demu.DemuActivation
import com.hyperflowplus.demu.HfSystemInfo
import com.hyperflowplus.demu.HyperFlowAgreement
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.icon.extended.Lock
import top.yukonga.miuix.kmp.icon.extended.Unlock
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 首次启动引导，四步：
 * 0 欢迎 → 1 条款与声明 → 2 激活 → 3 完成。
 *
 * 视觉与交互骨架照搬 Demu 互联（DemuConnect）的 OnboardingScreen：
 *  - 顶部只留一枚返回箭头（[OnboardingHeader]），不放标题。
 *  - 中间步骤统一 [StepPage]：64dp 图标 + title1 居中标题 + body2 副标题 + 卡片区。
 *  - 卡片一律 [AppCard]（Miuix Card），内容用 BasicComponent 或 Column(padding 16/18) 撑起。
 *  - 底部固定 [OnboardingControls]：「上一步 / 继续」两枚等宽按钮，48dp 高。
 *  - 欢迎页是居中图标 + 应用名 + 底部主色胶囊按钮。
 * 激活步骤的表单结构照搬 Demu 提权（dada-cve-build）的 ActivationScreen：
 *  分节标题 [SectionLabel] + 本机信息卡 + 激活规则卡 + 作者卡 + 昵称输入 + 授权勾选。
 *
 * 1.2.0：激活是使用门槛。未激活不会让主界面出现（见 MainActivity 的 showOnboarding 判断），
 * 引导页里也没有跳过入口。
 */
private const val STEP_WELCOME = 0
private const val STEP_TERMS = 1
private const val STEP_ACTIVATE = 2
private const val STEP_DONE = 3

@Composable
fun OnboardingScreen(state: HFState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    /* 起点固定为欢迎页：只有"已激活"才直接收尾。
     * 不能拿"已同意过协议"当前置条件 —— 覆盖安装会保留旧 prefs，一进来就跳到激活页。 */
    var step by remember {
        mutableIntStateOf(
            if (DemuActivation.isActivated(context)) STEP_DONE else STEP_WELCOME
        )
    }
    /* 条款页与激活页各有一个勾选，跟提权项目一致：两处都要用户亲自确认 */
    var termsChecked by remember { mutableStateOf(DemuActivation.hasAgreed(context)) }
    var consent by remember { mutableStateOf(DemuActivation.hasAgreed(context)) }
    var nick by remember { mutableStateOf(DemuActivation.coolapkName(context) ?: "") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var showUidHelp by remember { mutableStateOf(false) }
    var showAgreement by remember { mutableStateOf(false) }

    if (showAgreement) {
        AgreementScreen(onBack = { showAgreement = false })
        return
    }

    /** 进主界面：没有激活一律退回激活步骤，不做"跳过" */
    fun finish() {
        if (!DemuActivation.isActivated(context)) {
            step = STEP_ACTIVATE
            message = "需要先完成激活才能使用"
            return
        }
        state.markFirstRunDone()
        state.showOnboarding = false
    }

    fun doActivate() {
        if (busy) return
        val who = nick.trim()
        when {
            who.isEmpty() -> message = "请先填写酷安昵称或 UID"
            !consent -> message = "请先阅读并同意《用户协议与隐私政策》"
            else -> {
                message = ""
                busy = true
                scope.launch {
                    val r = withContext(Dispatchers.IO) { DemuActivation.verify(context, who) }
                    busy = false
                    when (r.state) {
                        DemuActivation.FollowState.FOLLOWING -> {
                            DemuActivation.activate(context, r.name ?: who, r.uid)
                            DemuActivation.event(context, "activation_ok")
                            step = STEP_DONE
                        }
                        DemuActivation.FollowState.NOT_FOLLOWING -> {
                            DemuActivation.event(context, "activation_denied")
                            message = r.message
                                ?: "粉丝列表里暂时没有「$who」。刚关注可能要等十几秒，再点一次；" +
                                "如果还是没有，确认昵称有没有打错。"
                        }
                        DemuActivation.FollowState.UNKNOWN -> {
                            /* 读不到粉丝列表不等于没关注：先放行并标记，下次联网复核 */
                            DemuActivation.activate(context, who, null)
                            DemuActivation.markPending(context, who)
                            DemuActivation.event(context, "activation_pending")
                            step = STEP_DONE
                        }
                    }
                }
            }
        }
    }

    /* 背景跟随 App 主题：开了 AMOLED 就是纯黑，不再套标准配色（那会把背景变成深灰） */
    Box(Modifier.fillMaxSize().background(MiuixTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            if (step != STEP_WELCOME) {
                OnboardingHeader(onBack = { step -= 1 })
            }

            Box(Modifier.weight(1f)) {
                when (step) {
                    STEP_WELCOME -> WelcomePage(onContinue = { step = STEP_TERMS })

                    STEP_TERMS -> StepPage(
                        icon = MiuixIcons.Lock,
                        title = "条款与声明",
                        subtitle = "请先阅读以下说明，同意后继续",
                    ) {
                        TermsPanel()
                        Spacer(Modifier.height(12.dp))
                        AgreementRow(
                            checked = termsChecked,
                            onCheckedChange = { termsChecked = it },
                            onOpenAgreement = { showAgreement = true },
                        )
                    }

                    STEP_ACTIVATE -> ActivationPage(
                        nick = nick,
                        onNick = { nick = it.trimStart().take(24) },
                        consent = consent,
                        onConsent = { consent = it },
                        showUidHelp = showUidHelp,
                        onToggleUidHelp = { showUidHelp = !showUidHelp },
                        message = message,
                        onOpenAgreement = { showAgreement = true },
                        onOpenAuthor = {
                            DemuActivation.event(context, "activation_open_author")
                            runCatching { uriHandler.openUri(DemuActivation.AUTHOR_COOLAPK) }
                        },
                    )

                    else -> CenteredFinish()
                }
            }

            if (step != STEP_WELCOME) {
                OnboardingControls(
                    primaryEnabled = when (step) {
                        STEP_TERMS -> termsChecked
                        else -> !busy
                    },
                    primaryText = when (step) {
                        STEP_TERMS -> "继续"
                        STEP_ACTIVATE -> if (busy) "正在校验" else "激活并进入"
                        else -> "开始使用"
                    },
                    primaryLoading = step == STEP_ACTIVATE && busy,
                    onBack = { step -= 1 },
                    onPrimary = {
                        when (step) {
                            STEP_TERMS -> {
                                DemuActivation.recordAgreement(context)
                                step = if (DemuActivation.isActivated(context)) STEP_DONE else STEP_ACTIVATE
                            }
                            STEP_ACTIVATE -> doActivate()
                            STEP_DONE -> finish()
                            else -> {}
                        }
                    },
                )
            }
        }
    }
}

// ---------------------------------------------------------------- 骨架组件

/** 顶部条：只留返回箭头。 */
@Composable
private fun OnboardingHeader(onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = MiuixIcons.ChevronBackward,
                contentDescription = "上一步",
                tint = MiuixTheme.colorScheme.onSurface,
            )
        }
    }
}

/** 中间步骤统一布局：图标 + 标题 + 副标题，下面是可滚动卡片区。 */
@Composable
private fun StepPage(
    icon: ImageVector,
    title: String,
    subtitle: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MiuixTheme.colorScheme.primary,
            modifier = Modifier.size(64.dp),
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            style = MiuixTheme.textStyles.title1,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 460.dp),
        )
        Spacer(Modifier.height(20.dp))
        Column(Modifier.fillMaxWidth(), content = content)
        Spacer(Modifier.height(20.dp))
    }
}

/**
 * 统一卡片壳。
 *
 * AMOLED 纯黑主题下 background 与 surface 都是纯黑，默认 Card 会完全看不见，
 * 这里在该模式下改用略亮的中性色，保证卡片边界成立。
 */
private val CARD_CORNER = 16.dp

@Composable
private fun AppCard(
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    /* 卡片与背景同色，只靠一圈 1dp 细描边划出边界：
     * 填色卡片不管取哪一档色阶，浅色下是灰块、纯黑下是亮块，压在纯色底上都显得突兀；
     * 用线条定边界就没有"两层颜色"的问题，形状也还在 */
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = MiuixTheme.colorScheme.outline,
                shape = RoundedCornerShape(CARD_CORNER),
            ),
        cornerRadius = CARD_CORNER,
        onClick = onClick,
        colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surface),
        content = content,
    )
}

/** 分节标题（提权项目同款：13sp Medium，左缩进 4dp）。 */
@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        color = MiuixTheme.colorScheme.onBackgroundVariant,
        modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 6.dp),
    )
}

/** 底部操作区：「上一步 / 继续」两枚等宽按钮，48dp 高。 */
@Composable
private fun OnboardingControls(
    primaryEnabled: Boolean,
    primaryText: String,
    onBack: () -> Unit,
    onPrimary: () -> Unit,
    primaryLoading: Boolean = false,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp)
            .padding(top = 16.dp, bottom = 34.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(
                onClick = onBack,
                modifier = Modifier.weight(1f),
                minHeight = 48.dp,
            ) {
                Text("上一步")
            }
            Button(
                onClick = onPrimary,
                enabled = primaryEnabled,
                colors = ButtonDefaults.buttonColorsPrimary(),
                modifier = Modifier.weight(1f),
                minHeight = 48.dp,
            ) {
                /* 加载态用 Miuix 自带的环形指示器（带环绕小点），与账户登录界面的加载观感一致；
                 * 文案收成四个字，按钮里不会再折成两行 */
                if (primaryLoading) {
                    InfiniteProgressIndicator(
                        color = Color.White,
                        size = 18.dp,
                        strokeWidth = 2.dp,
                        orbitingDotSize = 3.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(primaryText)
            }
        }
    }
}

// ---------------------------------------------------------------- 各步骤

/**
 * 欢迎页：纯色底，图标在上、应用名在下，底部一颗主色胶囊按钮。没有渐变、没有流光。
 */
@Composable
private fun WelcomePage(onContinue: () -> Unit) {
    val icon = rememberAppIcon()
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .align(Alignment.Center)
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (icon != null) {
                Image(
                    bitmap = icon,
                    contentDescription = null,
                    modifier = Modifier
                        .size(96.dp)
                        .clip(RoundedCornerShape(26.dp)),
                )
            }
            Spacer(Modifier.height(22.dp))
            Text(
                text = "HyperFlow",
                fontSize = 30.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "澎湃 OS 互联通知流转增强",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
            )
        }

        Button(
            onClick = onContinue,
            colors = ButtonDefaults.buttonColorsPrimary(),
            cornerRadius = 25.dp,
            minHeight = 50.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 48.dp)
                .fillMaxWidth(),
        ) {
            Text("开始使用")
        }
    }
}

/** 条款与声明：三段说明，跟 Demu 互联同构。 */
@Composable
private fun TermsPanel() {
    AppCard {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Text(
                text = "会上传什么",
                style = MiuixTheme.textStyles.subtitle,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "激活时传你填的酷安昵称或 UID。激活后传机型、系统版本、模块版本、匿名设备 ID，" +
                        "以及激活和最后活跃的时间。",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = "传到哪",
                style = MiuixTheme.textStyles.subtitle,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "都在作者自己的服务器 demu.handemu.com 上，用来核对酷安粉丝身份、看各机型跑起来有没有问题、" +
                        "定位你反馈的故障。",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = "不会碰什么",
                style = MiuixTheme.textStyles.subtitle,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "通知正文、短信正文、通讯录、通话记录、位置、相册、文件、剪贴板、锁屏密码、IMEI、手机号，一律不收集。" +
                        "通知和短信的流转是系统在你自己小米账号下的设备之间完成的，本模块不中转也不留存。",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

/** 同意行：Miuix Checkbox + 一句完整文案，整行可点；协议名做成句中的蓝色可点片段。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AgreementRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onOpenAgreement: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Checkbox) { onCheckedChange(!checked) }
            .padding(horizontal = 6.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            state = if (checked) ToggleableState.On else ToggleableState.Off,
            onClick = { onCheckedChange(!checked) },
        )
        Spacer(Modifier.width(12.dp))
        /* 协议入口不再单占一行：并进这句话里，蓝色片段自己可点，其余部分点哪都是勾选 */
        FlowRow(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "我已阅读并同意",
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Text(
                text = "《用户协议与隐私政策》",
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable { onOpenAgreement() },
            )
        }
    }
}

/**
 * 激活步骤：表单结构照搬 Demu 提权的激活页。
 * 注意这里不用 [StepPage] 的居中图标标题 —— 提权那边就是一张分节表单。
 */
@Composable
private fun ActivationPage(
    nick: String,
    onNick: (String) -> Unit,
    consent: Boolean,
    onConsent: (Boolean) -> Unit,
    showUidHelp: Boolean,
    onToggleUidHelp: () -> Unit,
    message: String,
    onOpenAgreement: () -> Unit,
    onOpenAuthor: () -> Unit,
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
    ) {
        SectionLabel("本机信息")
        DeviceCard(context)
        Spacer(Modifier.height(12.dp))

        SectionLabel("为什么要求激活")
        AppCard {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp)) {
                Text(
                    text = "本模块会改动系统的互联行为，并需要在后台读取通知以决定是否流转，" +
                            "属于需要为设备负责的工具。要求先激活，是希望它落到真正要用、也清楚它在做什么的人手里，" +
                            "同时挡掉批量转发、代激活和倒卖。",
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Text(
                    text = "激活即表示你已阅读并同意下方的《用户协议与隐私政策》：使用风险由你自行承担，" +
                            "作者不对使用后果负责。",
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = MiuixTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Text(
                    text = "查看《用户协议与隐私政策》",
                    fontSize = 14.sp,
                    color = MiuixTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(top = 10.dp)
                        .clickable { onOpenAgreement() },
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        SectionLabel("激活规则（请务必看清）")
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.errorContainer),
        ) {
            Column(
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "激活与账号绑定",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "① 激活与填写的酷安账号绑定，仅限本人使用，不可转借、代激活或转卖。",
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                )
                Text(
                    text = "② 不要用他人的酷安账号激活。激活记录可回溯到账号，查实后取消资格。",
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                )
                Text(
                    text = "③ 激活后不要取消关注。例行核对发现已取关，激活资格会被撤销，模块随即无法继续使用。",
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        SectionLabel("作者")
        AppCard {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("翰德姆", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    Text(
                        "酷安 UID 4112338 · 关注之后才能通过校验",
                        fontSize = 12.5.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                }
                Spacer(Modifier.size(12.dp))
                TextButton(
                    text = "去关注",
                    onClick = onOpenAuthor,
                    minWidth = 72.dp,
                    minHeight = 32.dp,
                    insideMargin = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        SectionLabel("您的酷安昵称或 UID")
        TextField(
            value = nick,
            onValueChange = onNick,
            modifier = Modifier.fillMaxWidth(),
            label = "推荐填 UID",
            useLabelAsPlaceholder = true,
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        )
        Text(
            modifier = Modifier.padding(start = 4.dp, top = 8.dp),
            text = "校验次数有限，超限请稍后再试。提交前请确认昵称或 UID 填写无误。",
            fontSize = 12.5.sp,
            color = MiuixTheme.colorScheme.onBackgroundVariant,
        )
        Text(
            modifier = Modifier
                .padding(start = 4.dp, top = 10.dp)
                .clickable { onToggleUidHelp() },
            text = if (showUidHelp) "怎么找 UID？（点这里收起）" else "不知道 UID 在哪？点这里",
            fontSize = 13.sp,
            color = MiuixTheme.colorScheme.primary,
        )
        if (showUidHelp) {
            Column(
                modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("1. 打开酷安，点右下角「我的」。", fontSize = 12.5.sp)
                Text("2. 点自己的头像，进个人主页。", fontSize = 12.5.sp)
                Text("3. 右上角「···」→「关于」或「资料」，里面写着 UID，7~8 位数字。", fontSize = 12.5.sp)
                Text(
                    "另一种：分享自己的主页，链接 /u/ 后面那串数字就是 UID。",
                    fontSize = 12.5.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        SectionLabel("授权与隐私")
        AppCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    state = if (consent) ToggleableState.On else ToggleableState.Off,
                    onClick = { onConsent(!consent) },
                )
                Spacer(Modifier.size(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "您已阅读并同意《用户协议与隐私政策》",
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        modifier = Modifier.clickable { onOpenAgreement() },
                    )
                }
            }
        }

        if (message.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = message,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = MiuixTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** 本机信息卡：两列排版，跟提权项目的设备卡一致。 */
@Composable
private fun DeviceCard(context: android.content.Context) {
    val os = remember { HfSystemInfo.osVersion(context) ?: "未知" }
    val items = remember {
        listOf(
            "系统" to os,
            "Android" to "${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})",
            "安全补丁" to android.os.Build.VERSION.SECURITY_PATCH.orEmpty().ifEmpty { "未知" },
            "架构" to (android.os.Build.SUPPORTED_ABIS.firstOrNull() ?: "未知"),
        )
    }
    AppCard {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 12.dp)) {
            Text(
                text = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Text(
                text = "${android.os.Build.DEVICE} · v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
                modifier = Modifier.padding(top = 3.dp),
            )
            items.chunked(2).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    row.forEach { (label, value) ->
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                            Text(
                                text = value,
                                fontSize = 13.sp,
                                color = MiuixTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** 完成页：应用图标 + 标题 + 一句说明，居中。 */
@Composable
private fun CenteredFinish() {
    val icon = rememberAppIcon()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = null,
                modifier = Modifier
                    .size(88.dp)
                    .clip(RoundedCornerShape(24.dp)),
            )
        }
        Spacer(Modifier.height(22.dp))
        Text(
            text = "准备完成",
            style = MiuixTheme.textStyles.title1,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "别忘了在 LSPosed / Vector 里启用 HyperFlow 并勾选作用域，然后重启手机。" +
                    "首页检测全绿就说明装好了。",
            style = MiuixTheme.textStyles.body1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * 运行时读取应用图标画到位图。
 *
 * 不能直接 painterResource：Android 8+ 的自适应图标是 XML，Compose 解析不了。
 */
@Composable
private fun rememberAppIcon(): ImageBitmap? {
    val context = LocalContext.current
    val density = LocalDensity.current
    val px = with(density) { 128.dp.roundToPx() }
    return remember(px) {
        val drawable = runCatching { context.getDrawable(R.drawable.ic_launcher_new) }.getOrNull()
            ?: runCatching { context.applicationInfo.loadIcon(context.packageManager) }.getOrNull()
            ?: return@remember null
        runCatching {
            val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, px, px)
            drawable.draw(canvas)
            bitmap.asImageBitmap()
        }.getOrNull()
    }
}
