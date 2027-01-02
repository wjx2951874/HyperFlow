package com.hyperflowplus.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.Painter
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
import com.demu.activation.DemuActivationScreen
import com.hyperflowplus.demu.DemuActivation
import com.hyperflowplus.demu.HfSystemInfo
import com.hyperflowplus.demu.HyperFlowAgreement
import com.hyperflowplus.demu.AgreementRemote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.Lock
import top.yukonga.miuix.kmp.icon.symbol.Unlock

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
        title = "解锁状态下也能转",
        subtitle = "锁着屏会转，解锁之后照样转",
        body = "以前只有锁屏时通知、来电才会转到另一台设备，手机一解锁就断了。" +
                "打开这个开关，解锁状态下也照转：通知在这台手机上照常弹出，" +
                "同时也送到另一台手机或平板上。",
        where = "「功能」→ 通知流转 → 解锁时流转",
    ),
    Feat(
        art = FeatArt.CLONE,
        title = "分身通知也能转过去",
        subtitle = "主应用的通知会转，分身的不一定转",
        body = "打开这个开关，999 空间里微信、QQ 分身收到的通知也会流转到另一台手机或平板，" +
                "标题带着【双开】前缀（前缀可以自己改），到那边一眼能分清是哪条。" +
                "顺手还修了一件事：在那台设备上点开这条通知，只进分身，" +
                "主应用不会被顺带拉起、也不会一起被控住。",
        where = "「功能」→ 通知流转 → 应用双开流转",
    ),
    Feat(
        art = FeatArt.STRAIGHT,
        title = "妙享桌面连过来不用输密码",
        subtitle = "要验证锁屏密码这一步，模块替你填",
        body = "平板或电脑上的妙享桌面连这台手机时，会弹一个锁屏密码验证框。" +
                "模块把这层验证的密码替你填进去，走系统真实校验，通过之后框自己关掉。" +
                "密码多数情况是自动从系统读到的，读不到才去「锁屏密码预设置」录一遍" +
                "（4 位或 6 位 PIN、混合密码、图案都行）；AES 加密存在本机，关掉妙享直通就清除。",
        where = "「功能」→ 设备协同 → 妙享直通（开启后才出现「锁屏密码预设置」）",
    ),
    Feat(
        art = FeatArt.SMS,
        title = "流转短信存进消息页",
        subtitle = "另一台设备收到的短信，这台也留一份",
        body = "流转过来的短信会存进「消息」页，能排序、能搜、能删。" +
                "想让系统短信里也有，把「写入系统短信」一起打开——" +
                "但另一台设备没装本模块时，部分短信写进去不显示，所以更稳的是「App 内消息」。",
        where = "「功能」→ 短信持久化 → App 内消息 / 写入系统短信",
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

    /* 起点按「走到哪了」来定，不是每次都从欢迎页重来：
     * 协议签过就直接落到激活页（用户：前面都走过了，别让他再走一遍），
     * 没签过才回欢迎页让他从头看。 */
    var step by remember {
        mutableIntStateOf(
            /* 协议升级后，已激活用户也要先看一遍新版本再进主界面（9.1 承诺过） */
            when {
                /* 设置了「启动时显示引导」：从第一页整段放一遍，已激活的人到激活那一步会自动跳过 */
                state.onboardingAlways -> STEP_WELCOME
                /* 新凭证（DemuLicense）与旧的本地记录都算「已激活」：
                   老用户手里没有凭证，不能因为换了激活方式就把他们拦在门外 */
                (com.demu.activation.DemuLicense.isActivated(context) ||
                    DemuActivation.isActivated(context)) && !DemuActivation.hasAgreed(context) -> STEP_TERMS
                com.demu.activation.DemuLicense.isActivated(context) ||
                    DemuActivation.isActivated(context) -> STEP_DONE
                /* 协议签过了、只是还没激活完：功能页听过一遍就不用再听第二遍，
                   退出再进来直接停在激活页，卡在哪一步就接着弄那一步。
                   协议如果被后台改过，hasAgreed 会因为指纹不匹配变 false，这条就不成立，
                   会老老实实回欢迎页重读新版本 —— 9.1 那份承诺靠这个兜住。 */
                DemuActivation.hasAgreed(context) -> STEP_ACTIVATE
                else -> STEP_WELCOME
            }
        )
    }
    /* 条款页与激活页各有一个勾选，跟提权项目一致：两处都要用户亲自确认 */
    var termsChecked by remember { mutableStateOf(DemuActivation.hasAgreed(context)) }
    /* 个人信息出境要单独同意，不能跟别的条款打包（PIPL 第 39 条）。
       这一项每次都从 false 起，必须用户自己勾。 */
    var overseasAgreed by remember { mutableStateOf(false) }
    var consent by remember { mutableStateOf(DemuActivation.hasAgreed(context)) }
    var nick by remember { mutableStateOf(DemuActivation.coolapkName(context) ?: "") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var showUidHelp by remember { mutableStateOf(false) }
    var showAgreement by remember { mutableStateOf(false) }

    /* 一进引导页就把协议正文拉一次（失败静默）：
       条款页点"同意"时存的是"当前这份文本"的指纹，先在后台把最新那份取到本地，判定才准。 */
    LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.hyperflowplus.demu.AgreementRemote.refresh(context)
        }
    }

    if (showAgreement) {
        // 引导流程里看协议只为同意：不给"撤回同意"（那时候还没有可撤的东西）。
        // 顶栏跟别处一样走 KsuPage 标准二级页，不再另搞一套朴素版
        AgreementScreen(onBack = { showAgreement = false }, allowWithdraw = false)
        return
    }

    /* 正式的激活页（Demu 激活库）整页接管：页面自己有 Scaffold、步骤条和底部按钮，
       套进引导页外壳会和引导页自己的底部按钮打架，所以到这一步直接返回它，不再渲染引导页框架。 */
    if (step == STEP_ACTIVATE &&
        !(state.onboardingAlways && (com.demu.activation.DemuLicense.isActivated(context) ||
            DemuActivation.isActivated(context)))
    ) {
        DemuActivationScreen(
            device = android.os.Build.MODEL.orEmpty(),
            android = "Android ${android.os.Build.VERSION.RELEASE}",
            appName = "HyperFlow",
            whyTitle = "为什么要求激活",
            /* 默认文案是 Demu 轻册的（讲相册数据库），HyperFlow 必须讲自己的风险 */
            whyText = "HyperFlow 通过 LSPosed 改动系统的互联与流转逻辑，装错版本、" +
                "开错开关都可能让手机出问题。要求先激活，是希望把工具交到看得懂风险、" +
                "愿意为自己设备负责的人手里，同时挡掉只想随手试一下、" +
                "或者拿去二次打包转发的人。",
            /* 协议入口留空：HyperFlow 的协议由自己的页面 + 后台远端文本负责，
               库里再挂一份就是两套条款，判定和更新都会打架 */
            agreement = null,
            initialNickname = nick,
            onActivate = { name, _ ->
                /* 凭证已由库里存好，这里只把昵称回填到旧字段，
                   激活状态页/设置页读的还是那几个字段，先不用改一大片 */
                DemuActivation.activate(context, name, null)
                DemuActivation.event(context, "activation_ok")
                nick = name
                step = STEP_DONE
            },
            onReport = { event, _ ->
                DemuActivation.event(context, event)
            },
            /* 引导流程里激活不是"从天上掉下来"的第一屏：给第一页一个上一步，
               退回最后一个功能介绍页，别让人卡在这儿出不去 */
            onExit = { step = STEP_ACTIVATE - 1 },
        )
        return
    }

    /** 进主界面：没有激活一律退回激活步骤，不做"跳过" */
    fun finish() {
        /* 兜底闸门：从没激活过的人，走到完成页也进不去主界面 —— 不管是从哪条路径过来的 */
        // canSkipActivation = 曾经激活过、且没被"取消激活/撤回同意"打回
        if (!com.demu.activation.DemuLicense.isActivated(context) &&
            !DemuActivation.isActivated(context) &&
            !DemuActivation.canSkipActivation(context)
        ) {
            step = STEP_ACTIVATE
            message = if (DemuActivation.mustReactivate(context))
                "这台机器取消过激活或撤回过同意，需要重新激活"
            else
                "本机没有激活记录，需要先完成激活"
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
        if (!com.demu.activation.DemuLicense.isActivated(context) &&
            !DemuActivation.isActivated(context) &&
            !DemuActivation.canSkipActivation(context)
        ) {
            DemuActivation.event(context, "activation_skip_denied")
            step = STEP_ACTIVATE
            message = if (DemuActivation.mustReactivate(context))
                "这台机器取消过激活或撤回过同意，需要重新激活"
            else
                "本机没有激活记录，需要先完成激活"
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
                OnboardingHeader(
                    onBack = { step -= 1 },
                    progress = step.toFloat() / STEP_DONE.toFloat()
                )
            }

            Box(Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        val forward = targetState > initialState
                        (slideInHorizontally { if (forward) it / 5 else -it / 5 } + fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally { if (forward) -it / 5 else it / 5 } + fadeOut(tween(160)))
                    },
                    label = "onboarding",
                ) { s ->
                when (s) {
                    STEP_WELCOME -> WelcomePage(onContinue = { step = STEP_TERMS })

                    STEP_TERMS -> StepPage(
                        icon = rememberSymbolPainter(MiuixIcons.Symbol.Lock, defaultSize = 64.dp),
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
                                            // 日期与章数都按"当前生效的那份"来，后台改过就跟着变
                                            text = "${AgreementRemote.current(context).date} 发布 · 共 " +
                                                    "${AgreementRemote.current(context).sections.size} 章",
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
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 6.dp),
                                    thickness = 0.5.dp,
                                    color = MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.6f),
                                )
                                /* 出境是单独同意项：主后台在香港，个人信息会出境，必须单独勾一次 */
                                PlainConsentRow(
                                    checked = overseasAgreed,
                                    onCheckedChange = { overseasAgreed = it },
                                    text = "我知悉并同意：我的部分个人信息会传至中国大陆以外的地区处理，可能被境外访问",
                                )
                            }
                        }
                    }

                    /* 功能介绍：一个功能一页，图在上、话在下。讲完再进激活 */
                    in STEP_FEAT0 until STEP_ACTIVATE -> FeaturePage(
                        f = FEATURES[s - STEP_FEAT0],
                        index = s - STEP_FEAT0 + 1,
                        total = FEATURES.size,
                    )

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
                        // 跳过口只留给"老用户重装"；取消/撤回过的机器不给这个口子
                        onSkip = if (DemuActivation.isActivated(context) ||
                            DemuActivation.canSkipActivation(context)
                        ) ({ skipActivation() }) else null,
                    )

                    else -> CenteredFinish()
                }
                }
            }

            if (step != STEP_WELCOME) {
                OnboardingControls(
                    primaryEnabled = when (step) {
                        STEP_TERMS -> termsChecked && overseasAgreed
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
private fun OnboardingHeader(onBack: () -> Unit, progress: Float = 0f) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronBackward, defaultSize = 24.dp),
                    contentDescription = "上一步",
                    tint = MiuixTheme.colorScheme.onSurface,
                )
            }
        }
        /* 一条很细的进度：走到第几步不用数页面，抬眼看一眼就知道还剩多少 */
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f))
        ) {
            Box(
                Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MiuixTheme.colorScheme.primary)
            )
        }
        Spacer(Modifier.height(10.dp))
    }
}

/** 中间步骤统一布局：图标 + 标题 + 副标题，下面是可滚动卡片区。 */
@Composable
private fun StepPage(
    icon: Painter,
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
            painter = icon,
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

/** 纯文字勾选行：用于"个人信息出境"这类需要单独同意、不带协议链接的条款 */
@Composable
private fun PlainConsentRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    text: String,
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
        Column(Modifier.weight(1f)) {
            Text(
                text = text,
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Text(
                text = "不勾这一项无法完成激活（协议第六章）",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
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
                    text = "激活即表示你已阅读并同意下方的《用户协议与隐私政策》，并知悉个人信息存储与处理在中国大陆以外的地区（个人信息出境）：" +
                            "使用风险由你自行承担，作者不对使用后果负责。",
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
                    text = "① 激活凭证绑定这台设备，仅限本人使用，不可转借、代激活或转卖。",
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                )
                Text(
                    text = "② 别用别人的账号顶替：服务端只认该账号本人在发码后发出的新评论，代发的过不了。",
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                )
                Text(
                    text = "③ 激活后不要取消关注。例行核对发现已取关，凭证会被收回，模块随即无法继续使用。",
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
                    Text("Demu", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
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
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(28.dp))
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = null,
                modifier = Modifier
                    .size(84.dp)
                    .clip(RoundedCornerShape(24.dp)),
            )
            Spacer(Modifier.height(20.dp))
        }
        Text(
            text = "还差最后三步",
            style = MiuixTheme.textStyles.title1,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "做完这三件就能用了，装没装好首页随时能看",
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))

        AppCard {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 6.dp)) {
                FinishStep(
                    no = 1,
                    title = "在 Xposed 管理器里启用模块",
                    body = "打开 LSPosed 或 Vector，把 HyperFlow 勾上；作用域要全勾。" +
                            "android 和 system 是同一件事的两种标识，拿不准就两个都勾。",
                )
                FinishDivider()
                FinishStep(
                    no = 2,
                    title = "重启手机",
                    body = "注入在开机时才生效，不重启什么都不会变。",
                )
                FinishDivider()
                FinishStep(
                    no = 3,
                    title = "回首页看检测结果",
                    body = "全绿就是装好了；有黄的照那一行写的补，缺作用域就回去补勾。",
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Text(
            text = "以后想再看一遍引导：设置 → 重新引导。" +
                    "激活状态、校验记录在 设置 → 激活状态。",
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))
    }
}

/** 完成页的一步：圆形序号 + 标题 + 一句怎么做 */
@Composable
private fun FinishStep(no: Int, title: String, body: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = no.toString(),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Text(
                text = body,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
    }
}

@Composable
private fun FinishDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = 31.dp)
            .height(0.5.dp)
            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.10f))
    )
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

private const val PKG_WECHAT = "com.tencent.mm"
private const val PKG_QQ = "com.tencent.mobileqq"
private const val PKG_MMS = "com.android.mms"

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
private fun FeaturePage(f: Feat, index: Int = 0, total: Int = 0) {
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
        if (total > 0) {
            Text(
                text = "第 $index / $total 项",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.75f),
                modifier = Modifier.padding(top = 6.dp),
            )
        }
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
 * 示意图：只画「打开这个功能之后」的样子，一帧讲清结果。
 *
 * 图标取本机装着的微信/QQ 真图标（清单里已声明可查询这两个包），
 * 没装或读不到才退回色块 + 首字，不内置素材、也不用网图。
 */
@Composable
private fun FeatStage(kind: FeatArt) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f))
            .padding(horizontal = 12.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BandLabel("打开之后")
        Spacer(Modifier.height(10.dp))
        AfterArt(kind)
    }
}

@Composable
private fun BandLabel(text: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .width(2.5.dp)
                .height(11.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MiuixTheme.colorScheme.primary)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun AfterArt(kind: FeatArt) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        when (kind) {
            FeatArt.LOCK -> {
                /* 一台手机不管锁屏还是亮屏，通知都会弹在自己身上 —— 这个功能改的是
                 * "有没有同时再送一份到另一台设备"，不是让手机不响。
                 * 所以上面那台手机要画出通知就在它屏幕上，下面那台是同一批收到的。 */
                DeviceChip("手机 · 亮着屏", "通知照常弹在这台手机上", dim = false)
                VLink(ok = true, note = "同时再转一份")
                TargetHint("另一台手机 / 平板")
                VoipCallCard()
                Spacer(Modifier.height(7.dp))
                AppNoticeCard(PKG_WECHAT, "微信", "李雷", "在吗？今晚的作业发我一份", null)
            }
            FeatArt.CLONE -> {
                /* 这个开关主要干的事是"把分身那条通知也转过去"，不是"点开之后开哪个应用"。
                 * 所以图按通知走：这台手机分身收到 → 另一台设备上也弹出同一条。
                 * "点开只进分身"是顺带的效果，压成底下一行小字，不占主画面。 */
                DeviceChip("手机 · 微信分身收到通知", "标题带【双开】前缀", dim = false)
                VLink(ok = true, note = "转过去")
                TargetHint("另一台手机 / 平板")
                AppNoticeCard(PKG_WECHAT, "微信", "【双开】李雷", "在吗？今晚的作业发我一份", "分身")
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "点开它只进分身，主应用不会被拉起",
                    fontSize = 10.sp,
                    color = MiuixTheme.colorScheme.primary,
                )
            }
            FeatArt.STRAIGHT -> {
                TargetHint("平板 / 电脑上的妙享桌面，正在连这台手机")
                AuthBox()
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "框自己关掉，直接就能操作这台手机",
                    fontSize = 10.sp,
                    color = MiuixTheme.colorScheme.primary,
                )
            }
            FeatArt.SMS -> {
                /* badge 和正文原来都在说"来自平板"，重复；badge 留给"来源设备"，正文写时间 */
                AppNoticeCard(PKG_MMS, "信息", "【中国移动】流量已用 80%", "刚刚", "另一台设备")
                VLink(ok = true, note = "存进这台手机的消息页")
                TargetHint("这台手机 · 消息页")
                SmsThread()
            }
        }
    }
}

/** 结果落在哪台设备上的一行小注 */
@Composable
private fun TargetHint(text: String) {
    Text(
        text = text,
        fontSize = 9.5.sp,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        modifier = Modifier.padding(bottom = 6.dp),
    )
}

/** 一台设备的标识条：淡的那个表示"这边什么也没发生" */
@Composable
private fun DeviceChip(name: String, sub: String, dim: Boolean) {
    val a = if (dim) 0.45f else 1f
    Row(
        modifier = Modifier
            .widthIn(max = 282.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                MiuixTheme.colorScheme.surface.copy(alpha = if (dim) 0.45f else 1f)
            )
            .border(
                1.dp,
                MiuixTheme.colorScheme.outline.copy(alpha = if (dim) 0.35f else 0.7f),
                RoundedCornerShape(14.dp),
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        /* 原来这里是个纯灰方块，看着像图标没加载出来。改成一个手机轮廓：
         * 圆角外框 + 底部小圆点（Home 键），淡的那格画得更淡。 */
        val phoneColor = MiuixTheme.colorScheme.onSurface.copy(alpha = if (dim) 0.25f else 0.55f)
        Box(
            Modifier
                .size(22.dp)
                .drawBehind {
                    val w = size.width
                    val h = size.height
                    drawRoundRect(
                        color = phoneColor,
                        topLeft = Offset(w * 0.22f, h * 0.06f),
                        size = Size(w * 0.56f, h * 0.88f),
                        cornerRadius = CornerRadius(w * 0.14f),
                        style = Stroke(width = 1.3.dp.toPx()),
                    )
                    drawCircle(
                        color = phoneColor,
                        radius = 0.8.dp.toPx(),
                        center = Offset(w * 0.5f, h * 0.82f),
                    )
                }
        )
        Spacer(Modifier.width(8.dp))
        Column {
            Text(
                name,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface.copy(alpha = a),
            )
            Text(
                sub,
                fontSize = 10.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = a),
            )
        }
    }
}

/**
 * 上下两段之间的连接：ok=true 是实线箭头（真过去了），false 是虚线 + 叉（没过去）。
 * 用 drawBehind 画，不引 Compose 的 Canvas —— 这个文件里 Canvas 这个名字已经被 android.graphics 占着。
 */
@Composable
private fun VLink(ok: Boolean, note: String) {
    val color = if (ok) MiuixTheme.colorScheme.primary
    else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.35f)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .width(14.dp)
                .height(24.dp)
                .drawBehind {
                    val cx = size.width / 2f
                    val endY = size.height - 5.dp.toPx()
                    drawLine(
                        color = color,
                        start = Offset(cx, 0f),
                        end = Offset(cx, endY),
                        strokeWidth = 1.6.dp.toPx(),
                        pathEffect = if (ok) null else PathEffect.dashPathEffect(
                            floatArrayOf(4.dp.toPx(), 3.dp.toPx())
                        ),
                    )
                    if (ok) {
                        val w = 4.dp.toPx()
                        val path = Path().apply {
                            moveTo(cx - w, endY)
                            lineTo(cx + w, endY)
                            lineTo(cx, size.height)
                            close()
                        }
                        drawPath(path, color)
                    } else {
                        val s = 3.6.dp.toPx()
                        val y = size.height - s
                        drawLine(color, Offset(cx - s, y - s), Offset(cx + s, y + s), 1.6.dp.toPx())
                        drawLine(color, Offset(cx + s, y - s), Offset(cx - s, y + s), 1.6.dp.toPx())
                    }
                }
        )
        Text(
            text = note,
            fontSize = 9.5.sp,
            color = color,
            modifier = Modifier.padding(top = 1.dp),
        )
    }
}

/** 另一台设备收到的 VoIP 来电（来电流转走的就是这个形态，不是原生电话响铃） */
@Composable
private fun VoipCallCard() {
    Row(
        modifier = Modifier
            .widthIn(max = 282.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MiuixTheme.colorScheme.surface)
            .border(
                1.dp,
                MiuixTheme.colorScheme.primary.copy(alpha = 0.35f),
                RoundedCornerShape(16.dp),
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Text("王", fontSize = 11.5.sp, color = MiuixTheme.colorScheme.primary)
        }
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "王小明",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Text(
                "VoIP 来电 · 138****6621",
                fontSize = 10.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        CallButton(hangUp = true)
        Spacer(Modifier.width(7.dp))
        CallButton(hangUp = false)
    }
}

/**
 * 来电卡上的挂断 / 接听按钮：红绿圆 + 白色听筒。
 * 之前只画了两个纯色圆，看着像两个色块，不像能按的键。
 */
@Composable
private fun CallButton(hangUp: Boolean) {
    Box(
        Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(
                if (hangUp) MiuixTheme.colorScheme.error.copy(alpha = 0.9f)
                else MiuixTheme.colorScheme.primary
            )
            .drawBehind {
                rotate(if (hangUp) 135f else -45f) {
                    val w = size.width
                    val h = size.height
                    val handle = w * 0.42f
                    val thick = h * 0.12f
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(w / 2f - handle / 2f, h / 2f - thick / 2f),
                        size = Size(handle, thick),
                        cornerRadius = CornerRadius(thick / 2f),
                    )
                    val earW = thick * 0.9f
                    val earH = thick * 1.7f
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(w / 2f - handle / 2f - earW * 0.35f, h / 2f - earH / 2f),
                        size = Size(earW, earH),
                        cornerRadius = CornerRadius(earW / 2f),
                    )
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(w / 2f + handle / 2f - earW * 0.65f, h / 2f - earH / 2f),
                        size = Size(earW, earH),
                        cornerRadius = CornerRadius(earW / 2f),
                    )
                }
            }
    )
}

/** 一条系统通知（微信 / QQ / 短信都走这个），左上角是这台机器上真实的 App 图标 */
@Composable
private fun AppNoticeCard(
    pkg: String,
    app: String,
    title: String,
    body: String,
    badge: String?,
) {
    Row(
        modifier = Modifier
            .widthIn(max = 282.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MiuixTheme.colorScheme.surface)
            .border(
                1.dp,
                MiuixTheme.colorScheme.outline.copy(alpha = 0.55f),
                RoundedCornerShape(16.dp),
            )
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.Top,
    ) {
        AppIcon(pkg, app)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    app,
                    fontSize = 10.5.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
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
                            .padding(horizontal = 5.dp, vertical = 1.5.dp),
                    )
                }
            }
            Text(
                title,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
            Text(
                body,
                fontSize = 10.5.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
    }
}

/** 本机上装着的那个 App 的真实图标；没装或读不到就退回色块 + 首字 */
@Composable
private fun AppIcon(pkg: String, name: String) {
    val bmp = rememberPkgIcon(pkg)
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = null,
            modifier = Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(7.dp)),
        )
    } else {
        Box(
            Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(name.take(1), fontSize = 11.sp, color = MiuixTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun rememberPkgIcon(pkg: String): ImageBitmap? {
    val ctx = LocalContext.current
    return remember(pkg) {
        runCatching {
            val drawable = ctx.packageManager.getApplicationIcon(pkg)
            val px = 96
            val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, px, px)
            drawable.draw(canvas)
            bitmap.asImageBitmap()
        }.getOrNull()
    }
}

/**
 * 妙享桌面连过来时弹的那个验证框（小米互联自己做的那一层，不是系统锁屏）。
 * 原生要手动输；开启之后模块把凭证填进去、走系统真实校验，通过就自动关掉。
 */
@Composable
private fun AuthBox() {
    val ok = true
    Column(
        modifier = Modifier
            .widthIn(max = 282.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MiuixTheme.colorScheme.surface)
            .border(
                1.dp,
                MiuixTheme.colorScheme.outline.copy(alpha = if (ok) 0.7f else 0.45f),
                RoundedCornerShape(16.dp),
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Text(
            "验证锁屏密码",
            fontSize = 12.sp,
            color = MiuixTheme.colorScheme.onSurface,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(4) {
                Box(
                    Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(
                            if (ok) MiuixTheme.colorScheme.primary
                            else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.18f)
                        )
                )
            }
            if (!ok) {
                Box(
                    Modifier
                        .width(1.5.dp)
                        .height(13.dp)
                        .background(MiuixTheme.colorScheme.primary)
                )
            }
        }
        Text(
            text = if (ok) "已自动填入 · 校验通过" else "要手动输入一遍",
            fontSize = 10.5.sp,
            color = if (ok) MiuixTheme.colorScheme.primary
            else MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )

    }
}

/** 归档到消息页后的样子：左侧气泡 + 时间 */
@Composable
private fun SmsThread() {
    Column(
        modifier = Modifier.widthIn(max = 282.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        listOf(
            "【中国移动】您本月流量已用 80%" to "13:09",
            "【工商银行】尾号 6621 入账 500.00" to "13:12",
        ).forEach { (text, time) ->
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text,
                    fontSize = 10.5.sp,
                    color = MiuixTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MiuixTheme.colorScheme.surface)
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                )
                Text(
                    time,
                    fontSize = 9.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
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
        icon = rememberSymbolPainter(MiuixIcons.Symbol.Unlock, defaultSize = 64.dp),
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
                        text = "账号 UID $uid",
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
