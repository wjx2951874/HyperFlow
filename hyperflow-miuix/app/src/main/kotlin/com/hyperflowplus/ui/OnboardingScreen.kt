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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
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

/* 1.2.0-beta55：条款之后先讲功能，讲完再激活（用户定的顺序：先看这东西能干嘛，最后才卡激活）。
 * 图不是找的素材、也不是 AI 画的插画 —— 是按本应用真实界面元素
 * （来电卡片、双开角标、密码点阵、通知条 + 气泡）现场画的矢量示意，
 * 跟随深浅色和 AMOLED 纯黑，缩放不糊，不会出现"图里那个界面根本不存在"。 */
private val FEATURES = listOf(
    Feat(
        art = FeatArt.LOCK,
        title = "亮屏也能流转",
        subtitle = "手机正亮着屏，来电照样转到另一边",
        body = "以前只有锁屏时来电才会流转，解锁状态下另一台设备接不到。现在亮屏也流转，" +
                "平板那边能直接接起来。",
        where = "「功能」→ 通知流转 → 解锁时流转",
    ),
    Feat(
        art = FeatArt.CLONE,
        title = "双开只开分身",
        subtitle = "点分身的通知，不会把主应用一块拽起来",
        body = "在另一台设备上点双开应用的通知，只拉起分身；主应用不会跟着被拉到前台，也不会盖在上面。",
        where = "「功能」→ 通知流转 → 应用双开流转",
    ),
    Feat(
        art = FeatArt.STRAIGHT,
        title = "远控不用输密码",
        subtitle = "平板或电脑上的妙享桌面，锁屏直接过",
        body = "用妙享桌面操控这台手机时，验证这一步由模块自己完成，不用每次手打锁屏密码。" +
                "密码只存在本机。",
        where = "「功能」→ 设备协同 → 妙享直通",
    ),
    Feat(
        art = FeatArt.SMS,
        title = "流转短信留底",
        subtitle = "另一台设备收到的短信，这边也存一份",
        body = "流转过来的短信会归档到「消息」页，翻得到、也搜得到；" +
                "想让系统短信里也有，把「写入系统短信」一并打开就行。",
        where = "「功能」→ 短信持久化 → App 内消息",
    ),
)

private const val STEP_FEAT0 = 2
private const val STEP_ACTIVATE = STEP_FEAT0 + 4   // 功能讲完才到激活
private const val STEP_DONE = STEP_ACTIVATE + 1

@Composable
fun OnboardingScreen(state: HFState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    /* 起点固定为欢迎页：只有"已激活"才直接收尾。
     * 不能拿"已同意过协议"当前置条件 —— 覆盖安装会保留旧 prefs，一进来就跳到激活页。 */
    var step by remember {
        mutableIntStateOf(
            /* 协议升级后，已激活用户也要先看一遍新版本再进主界面（9.1 承诺过） */
            when {
                /* 设置了「启动时显示引导」：从第一页整段放一遍，已激活的人到激活那一步会自动跳过 */
                state.onboardingAlways -> STEP_WELCOME
                DemuActivation.isActivated(context) && !DemuActivation.hasAgreed(context) -> STEP_TERMS
                DemuActivation.isActivated(context) -> STEP_DONE
                else -> STEP_WELCOME
            }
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
        /* 兜底闸门：从没激活过的人，走到完成页也进不去主界面 —— 不管是从哪条路径过来的 */
        if (!DemuActivation.isActivated(context) && !DemuActivation.everActivated(context)) {
            step = STEP_ACTIVATE
            message = "本机没有激活记录，需要先完成激活"
            return
        }
        state.markFirstRunDone()
        state.showOnboarding = false
    }

    /**
     * 用旧的激活记录跳过 —— 只对曾经激活过的机器开放。
     *
     * 这里再验一次，是因为入口的显隐只是界面，真正的闸门得在动作里：
     * 从没激活过的调用进来，一律打回激活页并留痕。
     */
    fun skipActivation() {
        if (!DemuActivation.isActivated(context) && !DemuActivation.everActivated(context)) {
            DemuActivation.event(context, "activation_skip_denied")
            step = STEP_ACTIVATE
            message = "本机没有激活记录，需要先完成激活"
            return
        }
        DemuActivation.logEvent(context, "skip_activation", "用旧激活记录跳过激活", "未绑定账号")
        DemuActivation.event(context, "activation_skipped")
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
                    val r = withContext(Dispatchers.IO) {
                        DemuActivation.verify(context, who, source = "激活时", forceLog = true)
                    }
                    busy = false
                    when (r.state) {
                        DemuActivation.FollowState.FOLLOWING -> {
                            DemuActivation.activate(context, r.name ?: who, r.uid)
                            DemuActivation.event(context, "activation_ok")
                            // 激活是最后一关，过了直接收尾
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
                        subtitle = "同意之前，先看清这三件事",
                    ) {
                        /* beta59：这页原先只有一行勾选，整页空得像个表单残页（用户："很少很突兀"）。
                         * 现在把协议摘要的三条摆上来（HyperFlowAgreement.highlights），
                         * 再给一个带版本号和章节数的全文入口 —— 摘要是摘要、正文是正文，不另编一套说法。 */
                        AppCard {
                            Column(
                                Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp)
                            ) {
                                HyperFlowAgreement.highlights.forEachIndexed { i, (k, v) ->
                                    if (i > 0) Spacer(Modifier.height(12.dp))
                                    Text(
                                        text = k,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MiuixTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = v,
                                        fontSize = 12.5.sp,
                                        lineHeight = 18.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        modifier = Modifier.padding(top = 3.dp),
                                    )
                                }
                                Spacer(Modifier.height(14.dp))
                                /* 全文入口做成一行带箭头的，别让它是句子里孤零零一个蓝色词 */
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { showAgreement = true }
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = "《用户协议与隐私政策》全文",
                                            fontSize = 14.sp,
                                            color = MiuixTheme.colorScheme.primary,
                                        )
                                        Text(
                                            text = "v${HyperFlowAgreement.VERSION} · " +
                                                    "${HyperFlowAgreement.DATE} 生效 · 共 " +
                                                    "${HyperFlowAgreement.doc.sections.size} 章",
                                            fontSize = 11.5.sp,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            modifier = Modifier.padding(top = 2.dp),
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.4f),
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        AppCard {
                            Column(Modifier.padding(vertical = 6.dp)) {
                                AgreementRow(
                                    checked = termsChecked,
                                    onCheckedChange = { termsChecked = it },
                                    onOpenAgreement = { showAgreement = true },
                                )
                            }
                        }
                    }

                    /* 功能介绍：一个功能一页，图在上、话在下。讲完再进激活 */
                    in STEP_FEAT0 until STEP_ACTIVATE -> FeaturePage(FEATURES[step - STEP_FEAT0])

                    STEP_ACTIVATE -> if (state.onboardingAlways && DemuActivation.isActivated(context)) {
                        AlreadyActivatedPage()
                    } else ActivationPage(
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
                        onSkip = if (DemuActivation.isActivated(context) ||
                            DemuActivation.everActivated(context)
                        ) ({ skipActivation() }) else null,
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
                    primaryText = when {
                        step == STEP_TERMS -> "继续"
                        step in STEP_FEAT0 until STEP_ACTIVATE -> "下一个"
                        step == STEP_ACTIVATE && state.onboardingAlways && DemuActivation.isActivated(context) -> "继续"
                        step == STEP_ACTIVATE -> if (busy) "正在校验" else "激活并进入"
                        else -> "开始使用"
                    },
                    primaryLoading = step == STEP_ACTIVATE && busy,
                    onBack = { step -= 1 },
                    onPrimary = {
                        when {
                            step == STEP_TERMS -> {
                                DemuActivation.recordAgreement(context)
                                /* 已激活的人平时可以直接收尾；但"启动时显示引导"模式下要完整走一遍，
                                 * 不然点了继续就跳到完成页，功能展示整段被吃掉（用户："直接就进去了"） */
                                step = if (DemuActivation.isActivated(context) && !state.onboardingAlways)
                                    STEP_DONE else STEP_FEAT0
                            }
                            step == STEP_ACTIVATE && state.onboardingAlways && DemuActivation.isActivated(context) ->
                                step = STEP_DONE
                            step == STEP_ACTIVATE -> doActivate()
                            /* 一律进激活这一步 —— 激活是门槛，不能从功能页直接跳到完成 */
                            step < STEP_ACTIVATE -> step += 1
                            else -> finish()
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
    /** 只有"本机曾经激活过"的人才会拿到非空值；从没激活过的一律 null，页面里连入口都不画。 */
    onSkip: (() -> Unit)?,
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

        /* beta60/61：激活这一步只有"本机曾经激活过"的人能跳过（取消激活、校验失效都算）。
         * 从没激活过的人这里什么都不画 —— 不是灰按钮、不是点了报错，是压根不给入口。 */
        onSkip?.let { skip ->
            Spacer(Modifier.height(20.dp))
            Text(
                text = "用之前的激活记录继续",
                fontSize = 14.sp,
                color = MiuixTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { skip() }
                    .padding(vertical = 10.dp),
            )
            Text(
                text = "这台机器以前激活过，可以直接进主界面；想换绑或补一次校验，" +
                        "之后去「设置」→ 激活状态。",
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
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

// ---------------------------------------------------------------- 功能介绍页

/** 四个功能的示意图类型：都是按本应用真实界面元素画的矢量片段 */
private enum class FeatArt { LOCK, CLONE, STRAIGHT, SMS }

private data class Feat(
    val art: FeatArt,
    val title: String,
    val subtitle: String,
    val body: String,
    val where: String,
)

/**
 * 一个功能一页：图在上（[FeatStage]），标题、说明、以及"去哪打开"在下。
 *
 * 为什么图放最上面：这页就靠图说话，图在顶上第一眼就能读到"这功能长什么样"；
 * 文字只补充图里看不出来的部分（限制、副作用、开关位置）。
 */
@Composable
private fun FeaturePage(f: Feat) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        FeatStage(f.art)
        Spacer(Modifier.height(14.dp))
        Text(
            text = f.title,
            style = MiuixTheme.textStyles.title1,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = f.subtitle,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 460.dp),
        )
        Spacer(Modifier.height(18.dp))
        AppCard {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp)) {
                Text(
                    text = f.body,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = f.where,
                    fontSize = 12.5.sp,
                    color = MiuixTheme.colorScheme.primary,
                )
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

/**
 * 示意图舞台：固定 196dp 高，里面按功能摆真实界面的迷你片段。
 * 所有元素取主题色，深浅色与 AMOLED 纯黑下都成立，不做位图、不用外部素材。
 */
@Composable
private fun FeatStage(kind: FeatArt) {
    Box(
        modifier = Modifier.fillMaxWidth().height(196.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (kind) {
                FeatArt.LOCK -> {
                    CallSlice(dim = true)
                    ArtLink()
                    CallSlice(dim = false, tag = "已转到平板")
                }
                FeatArt.CLONE -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MiniAppCard(title = "微信", sub = "主应用", dim = true)
                    MiniAppCard(title = "微信", sub = "分身 · 只开这一个", dim = false, badge = "双开")
                }
                FeatArt.STRAIGHT -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        "锁屏密码",
                        fontSize = 11.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    PinDots()
                    Text(
                        "已自动填入",
                        fontSize = 10.sp,
                        color = MiuixTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                FeatArt.SMS -> {
                    NoticeSlice()
                    ArtLink()
                    BubbleSlice()
                }
            }
        }
    }
}

/** 来电卡片：dim = 锁屏那张（淡），另一台设备那张带"已转到平板"角标 */
@Composable
private fun CallSlice(dim: Boolean, tag: String? = null) {
    val a = if (dim) 0.4f else 1f
    Row(
        modifier = Modifier
            .width(270.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MiuixTheme.colorScheme.surfaceVariant.copy(alpha = if (dim) 0.45f else 1f))
            .border(
                1.dp,
                MiuixTheme.colorScheme.outline.copy(alpha = if (dim) 0.5f else 1f),
                RoundedCornerShape(18.dp),
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Text("王", fontSize = 12.sp, color = MiuixTheme.colorScheme.primary)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "王小明",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface.copy(alpha = a),
            )
            Text(
                "来电 · 138****6621",
                fontSize = 10.5.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = a),
            )
        }
        if (tag != null) {
            Text(
                tag,
                fontSize = 9.5.sp,
                color = MiuixTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            )
        } else {
            Box(Modifier.size(24.dp).clip(CircleShape).background(MiuixTheme.colorScheme.error.copy(alpha = 0.85f)))
            Spacer(Modifier.width(6.dp))
            Box(Modifier.size(24.dp).clip(CircleShape).background(MiuixTheme.colorScheme.primary))
        }
    }
}

/** 两段之间的竖直连接线（表示"这一条传到了那边"） */
@Composable
private fun ArtLink() {
    Box(
        Modifier
            .width(1.5.dp)
            .height(12.dp)
            .background(MiuixTheme.colorScheme.outline.copy(alpha = 0.8f))
    )
}

/** 应用小卡：主应用淡、分身亮，分身右上角带"双开" */
@Composable
private fun MiniAppCard(title: String, sub: String, dim: Boolean, badge: String? = null) {
    val a = if (dim) 0.4f else 1f
    Column(
        modifier = Modifier
            .width(120.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MiuixTheme.colorScheme.surfaceVariant.copy(alpha = if (dim) 0.45f else 1f))
            .border(
                1.dp,
                MiuixTheme.colorScheme.outline.copy(alpha = if (dim) 0.5f else 1f),
                RoundedCornerShape(16.dp),
            )
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.18f))
            )
            if (badge != null) {
                Spacer(Modifier.width(6.dp))
                Text(
                    badge,
                    fontSize = 9.sp,
                    color = MiuixTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                )
            }
        }
        Text(
            title,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.onSurface.copy(alpha = a),
        )
        Text(
            sub,
            fontSize = 10.5.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = a),
        )
    }
}

/** 密码点阵：前四位填上，表示已经自动补好了 */
@Composable
private fun PinDots() {
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        repeat(3) { r ->
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                repeat(3) { c ->
                    val filled = r * 3 + c < 4
                    Box(
                        Modifier
                            .size(15.dp)
                            .clip(CircleShape)
                            .background(
                                if (filled) MiuixTheme.colorScheme.primary
                                else MiuixTheme.colorScheme.outline.copy(alpha = 0.55f)
                            )
                    )
                }
            }
        }
    }
}

/** 系统通知样式的一条短消息 */
@Composable
private fun NoticeSlice() {
    Row(
        modifier = Modifier
            .width(270.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MiuixTheme.colorScheme.surfaceVariant)
            .border(1.dp, MiuixTheme.colorScheme.outline, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(22.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.18f))
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("信息", fontSize = 12.5.sp, color = MiuixTheme.colorScheme.onSurface)
            Text(
                "另一台设备收到 · 刚刚",
                fontSize = 10.5.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

/** 归档到消息页后的样子：左侧两张接收气泡 */
@Composable
private fun BubbleSlice() {
    Column(
        modifier = Modifier.width(270.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        listOf("【中国移动】您本月流量已用 80%", "【工商银行】尾号 6621 入账 500.00").forEach { t ->
            Text(
                t,
                fontSize = 11.sp,
                color = MiuixTheme.colorScheme.onSurface,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(MiuixTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

/**
 * 「启动时显示引导」模式下已激活用户走到这一步看到的内容。
 *
 * 不给他一张空表单让他重填（重填等于白跑一遍校验），也不把这一步悄悄跳过 ——
 * 激活是门槛，页面得在，只是告诉他"这一步已经满足了"。
 */
@Composable
private fun AlreadyActivatedPage() {
    val ctx = LocalContext.current
    val name = DemuActivation.coolapkName(ctx)
    val uid = DemuActivation.coolapkUid(ctx)
    val at = DemuActivation.activatedAt(ctx)

    StepPage(
        icon = MiuixIcons.Unlock,
        title = "已经激活过了",
        subtitle = "这台机器绑着账号，不用再填一次",
    ) {
        AppCard {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp)) {
                Text(
                    text = name ?: "已激活",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                if (uid != null) {
                    Text(
                        text = "酷安 UID $uid",
                        fontSize = 12.5.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
                if (at != null) {
                    Text(
                        text = "激活时间 " + at.replace("T", " ").take(16),
                        fontSize = 12.5.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "点下面的「继续」直接进主界面。想换号或看激活记录，" +
                            "去「设置」→ 激活状态。",
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}
