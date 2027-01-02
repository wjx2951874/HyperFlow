package com.demu.activation

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import androidx.compose.foundation.shape.CircleShape
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.layout.DialogDefaults
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.glassDialogSurface
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults
import top.yukonga.miuix.kmp.glass.GlassCard
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

/** 三步：选平台 → 填账号 → 去说话再验证 */
private enum class Step { PLATFORM, ACCOUNT, CLAIM }

/**
 * 激活门禁。
 *
 * 三步走，平台由用户自选（酷安 / B站 / 抖音），每个平台只差图标、叫法和关注地址，
 * 其余全部共用同一套流程。待验证状态在 [ClaimStore] 里落盘，退出重进接着走。
 */
@Composable
fun DemuActivationScreen(
    device: String,
    android: String,
    galleryVersion: String = "读取中…",
    rootReady: Boolean = false,
    initialNickname: String = "",
    notice: String = "",
    /** 应用名，用在标题和说明正文里 */
    appName: String = "Demu轻册",
    /** 「为什么要求激活」的正文 */
    whyTitle: String = "为什么要求激活",
    // 传 null 就不显示「为什么要求激活」入口，说明文案交给 App 自己的开机引导去讲
    whyText: String? = DEFAULT_WHY_TEXT,
    /** 可选的平台列表，默认 酷安 → B站 → 抖音 */
    platforms: List<PlatformSpec> = DemuPlatforms.ALL,
    /**
     * 服务条款。传 null（默认）就不显示入口——那时候说明文案交给宿主自己的协议页。
     * 传了就按这里的文本渲染；后台 copy 里给了 agreement_body 的话，以远端为准。
     */
    agreement: AgreementSpec? = null,
    /** 想默认选中哪个（不传就沿用上次选的，没有就选第一个） */
    defaultPlatform: String? = null,
    /** 网关地址 */
    gateway: String = "https://bypass.handemu.com",
    /**
     * 平台开关的地址前缀，一般就是网关。传 null 表示不查，全部当开放。
     * 进页面拉一次：关掉的平台在界面上不再给入口，也不再摆出作者在那个平台的账号和主页。
     */
    switchUrl: String? = gateway,
    /** 演示模式：不查后台，直接造一张十分钟的记录进第三页，只为看界面 */
    preview: Boolean = false,
    onActivate: (nickname: String, uid: String?) -> Unit,
    onReport: (String, Map<String, String>) -> Unit = { _, _ -> },
    /**
     * 宿主想给第一页一个「上一步」时传它（引导流程里退回上一步用）。
     * 传 null 就不显示——独立打开激活页时本来没有可退回的上一层。
     */
    onExit: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val warnBg = if (dark) Color(0xFF3B3117) else Color(0xFFFFF3D1)
    val warnFg = if (dark) Color(0xFFEAD9AB) else Color(0xFF5C4600)

    // 冷启动先看看有没有还没到期的待验证，有就直接接着走
    val restored = remember { ClaimStore.load(context) }
    var pending by remember { mutableStateOf(restored) }
    var step by remember {
        mutableStateOf(if (restored != null) Step.CLAIM else Step.PLATFORM)
    }
    var platform by remember {
        mutableStateOf(
            DemuPlatforms.byId(
                restored?.platform ?: defaultPlatform ?: ClaimStore.lastPlatform(context)
                    ?: platforms.firstOrNull()?.id,
            ) ?: platforms.first()
        )
    }
    // 第一页默认什么都不选：不替用户先点酷安，让他自己挑；宿主显式给了默认平台才预选
    var chosen by remember { mutableStateOf(defaultPlatform != null) }
    var account by remember { mutableStateOf(restored?.account ?: initialNickname) }
    var checking by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    /** 输入停下后问回来的「这个号是谁」，只做展示，帮他确认有没有填错 */
    var whoProfile by remember { mutableStateOf<FanClaim.Profile?>(null) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    /** 普通提示 */
    var message by remember { mutableStateOf("") }
    /** 普通提示的标题，按场景写清楚是什么事 */
    var messageTitle by remember { mutableStateOf("提示") }
    /** 设一条提示：标题 + 正文，弹窗本身用 Miuix 默认样式 */
    fun say(title: String, body: String) {
        messageTitle = title
        message = body
    }
    /** 验证没对上：状态码 + 弹窗开关 */
    var failStatus by remember { mutableStateOf<String?>(null) }
    var showFail by remember { mutableStateOf(false) }
    /** 到点了 */
    var showExpired by remember { mutableStateOf(false) }
    var showWhy by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current

    /**
     * 各平台现在开没开。先吃上次存下来的，进页面再问一次服务端；
     * 问不到就保持原样——不能因为没网就把所有入口都锁死。
     */
    var open by remember { mutableStateOf(ActivationSwitch.cached(context, platforms)) }
    /** 页面文案：内置默认 ⊕ 后台覆盖。后台改一条，这里下一次刷新就换掉。 */
    var copy by remember { mutableStateOf(ActivationCopy.cached(context, platforms)) }
    /** 生效中的条款：接入方传的，或后台覆盖过的 */
    val agreeSpec = remember(copy, agreement) { AgreementSpec.resolve(copy, agreement) }
    var showAgreement by remember { mutableStateOf(false) }
    /** 接口参数（基址/路径）：搬服务器、换域名时老版本也能跟上 */
    var endpoints by remember { mutableStateOf(ActivationApi.cached(context)) }
    val isOpen: (PlatformSpec) -> Boolean = { open[it.id] != false }
    val anyOpen = platforms.any { isOpen(it) }

    /** 这个号的头像昵称，能拿到就摆出来让人自己认 */
    var nickName by remember { mutableStateOf<String?>(null) }
    var avatarUrl by remember { mutableStateOf<String?>(null) }
    /** 这一轮还能换几次号；换号要确认，且次数有限 */
    // 换号次数也能远程定：后台把 switch_times 配成几，这一轮就最多换几次
    var switchLeft by remember {
        mutableStateOf(
            ActivationCopy.number(copy, "switch_times", ClaimStore.switchLeft(context))
                .coerceAtLeast(0),
        )
    }
    var showSwitchConfirm by remember { mutableStateOf(false) }
    var showPlatformConfirm by remember { mutableStateOf(false) }
    /** 同一个号正在另一台设备上验证时，那台设备的设备名 */
    var busyOther by remember { mutableStateOf<String?>(null) }
    var busyLeft by remember { mutableStateOf(0) }
    /** 这次到底查没查过粉丝关系；没查到的平台，第三页会把话说清楚 */
    var fanChecked by remember { mutableStateOf(true) }

    /**
     * 统一上报口：先给宿主（App 自己可能还要记一份），再发给服务器。
     * 宿主那层用 runCatching 兜住——它炸了不该影响我们自己的记录。
     */
    val report: (String, Map<String, String>) -> Unit = { event, extra ->
        runCatching { onReport(event, extra) }
        DemuTelemetry.report(context, event, extra)
    }

    // 协程里万一抛了没接住的异常，默认会直接把进程带走。
    // handler 挂在每次 launch 上（不要自建 CoroutineScope(Dispatchers.Main)，
    // 那个会跟着 DisposableEffect 被 cancel，时序一乱就炸，用 Compose 自己的 scope 最稳）。
    val crashHandler = remember {
        CoroutineExceptionHandler { _, _ ->
            busy = false
            checking = false
            say("出了点问题", "刚才有点小问题，再点一次试试。")
        }
    }
    val scope = rememberCoroutineScope()

    /**
     * 开作者主页：先试 App 深链，打不开（没装那个 App / scheme 变了）再退到网页。
     * 两个都得 runCatching，openUri 找不到 Activity 会直接抛，抛出去就是一次闪退。
     */
    fun openHome(spec: PlatformSpec) {
        report("open_profile", mapOf("platform" to spec.id))
        val appOk = runCatching { uriHandler.openUri(spec.appUri) }.isSuccess
        if (!appOk) runCatching { uriHandler.openUri(spec.webUri) }
    }

    LaunchedEffect(Unit) {
        // 先把 context 交给入口选择器，后面每一次请求它才能记住"哪个地址在你这台机器上是通的"
        GateEndpoints.attach(context)
        report("activation_open", mapOf("gate" to GateEndpoints.current()))
    }

    /*
     * 状态快照：只要人在校验流程里，每变一步就把整份上下文铺进上报器，
     * 之后每一条事件都自动带着它（平台、账号、码、第几步、倒计时、是否核过粉丝……）。
     * 这样服务端拿到的不是零散字段，而是「这一步当时页面长什么样」。
     */
    LaunchedEffect(step, platform.id, pending?.code, checking, busy, fanChecked, account) {
        DemuTelemetry.state(
            mapOf(
                "step" to step.name.lowercase(),
                "platform" to platform.id,
                "account" to account.take(60),
                "code" to (pending?.code ?: ""),
                "checking" to if (checking) "1" else "0",
                "busy" to if (busy) "1" else "0",
                "fanChecked" to if (fanChecked) "1" else "0",
                "os" to android,
                "root" to if (rootReady) "1" else "0",
                "gallery" to galleryVersion,
            ),
        )
    }

    /* 全局兜底：UI 线程上没被接住的异常会直接把进程带走，
     * Compose 合成期抛的错连 LaunchedEffect 都轮不到执行，事件表只能看到「走到哪一步」。
     * 这里装一个 uncaught 钩子，先把堆栈同步发上去，再交回原来的处理器让它照常崩。 */
    DisposableEffect(Unit) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { DemuTelemetry.reportCrash(context, error, "uncaught") }
            previous?.uncaughtException(thread, error)
        }
        onDispose { Thread.setDefaultUncaughtExceptionHandler(previous) }
    }

    // 平台开关：进来先拉一次，之后每 90 秒再问一次。
    // 服务端那边是「人工开关 × 通道健康」，通道恢复后它自己会放开；
    // 人手动关掉的平台，服务端不会替人打开——这里只照着它说的画。
    LaunchedEffect(switchUrl) {
        val url = switchUrl ?: return@LaunchedEffect
        var last: Map<String, Boolean>? = null
        while (true) {
            val remote = withContext(Dispatchers.IO) {
                ActivationSwitch.fetch(url, platforms, endpoints.config)
            }
            if (remote != null) {
                open = remote.platforms
                ActivationSwitch.save(context, remote.platforms)
                // 后台把基址或路径改了，这里立刻跟着改，不用重新装
                remote.api?.let {
                    ActivationApi.save(context, it)
                    endpoints = ActivationApi.cached(context)
                }
                // 文案也一起换：审核到规则改动，老版本不用等发版
                ActivationCopy.save(context, remote.copy)
                copy = ActivationCopy.cached(context, platforms)
                if (remote.platforms != last) {
                    report(
                        "switch_state",
                        remote.platforms.mapValues { if (it.value) "1" else "0" } +
                            mapOf("closed" to remote.platforms.filterValues { !it }.keys.joinToString(",")),
                    )
                    last = remote.platforms
                }
            }
            delay(90_000)
        }
    }

    // 选中的平台被关掉时：已经发过码的照常验完（不打断），其余情况退回第一页换个能用的
    LaunchedEffect(open, platform.id) {
        if (isOpen(platform)) return@LaunchedEffect
        if (step == Step.CLAIM) return@LaunchedEffect
        platforms.firstOrNull { isOpen(it) }?.let { platform = it }
        step = Step.PLATFORM
        message = ""
    }

    // 每换一步发一条：万一后面闪退了，服务端事件表的最后一条就是「崩之前走到哪」
    LaunchedEffect(step) {
        report("step", mapOf("step" to step.name.lowercase(), "platform" to platform.id))
    }

    // 进到第三页就问一次这个号是谁；拿不到就算了，界面会退回显示号本身
    LaunchedEffect(pending?.code) {
        val p = pending ?: return@LaunchedEffect
        nickName = null
        avatarUrl = null
        val profile = runCatching { FanClaim.who(p.platform, p.account, endpoints.base, endpoints.who) }.getOrNull()
        nickName = profile?.nickname
        avatarUrl = profile?.avatar
        if (profile?.nickname != null) {
            report("who_ok", mapOf("platform" to p.platform, "nick" to profile.nickname))
        }
    }

    // 回到第一步说明这一轮结束了，换号次数重置
    LaunchedEffect(step) {
        if (step == Step.PLATFORM) {
            ClaimStore.resetSwitches(context)
            switchLeft = ClaimStore.switchLeft(context)
        }
    }

    /** 发起一次验证。失败不清状态，用户可以一直试到点。 */
    fun doCheck(atDeadline: Boolean = false) {
        val p = pending ?: return
        if (checking) return
        // 到点那一核必须放行：本地已经算过期了，但服务端留了宽限
        if (!atDeadline && p.isExpired()) return
        checking = true
        message = ""
        report("claim_check", mapOf("platform" to p.platform, "code" to p.code))

        // 演示模式：不请求后台，两秒后直接当作验证通过，把流程走完
        if (preview) {
            scope.launch(crashHandler) {
                delay(1200)
                checking = false
                ClaimStore.clear(context)
                report("activate_ok", mapOf("name" to p.account, "preview" to "1"))
                pending = null
                onActivate(p.account, null)
            }
            return
        }

        scope.launch(crashHandler) {
            val t0 = System.currentTimeMillis()
            val result = FanClaim.check(
                code = p.code,
                device = DemuLicense.deviceId(context),
                platform = p.platform,
                baseUrl = endpoints.base,
                path = endpoints.check,
            )
            checking = false
            // 每核一次都留痕：结果状态、扫到多少条、花了多久、服务端给的说明。
            // 「明明发了却说没收到」就是靠这几个字段才能一眼定位。
            report(
                "claim_result",
                mapOf(
                    "status" to (result.status ?: ""),
                    "verified" to if (result.verified) "1" else "0",
                    "scanned" to (result.scanned?.toString() ?: ""),
                    "ms" to (System.currentTimeMillis() - t0).toString(),
                    "atDeadline" to if (atDeadline) "1" else "0",
                    "msg" to (result.message ?: "").take(120),
                    "license" to if (result.license.isNullOrBlank()) "0" else "1",
                ),
            )
            val license = result.license
            if (result.verified && !license.isNullOrBlank()) {
                DemuLicense.store(context, license)
                ClaimStore.clear(context)
                report("activate_ok", mapOf("name" to (result.nickname ?: p.account)))
                onActivate(result.nickname ?: p.account, null)
                return@launch
            }
            if (result.status == "expired" || result.status == "already_used") {
                // 这张券已经没用了，清掉让用户重选
                ClaimStore.clear(context)
                pending = null
                showExpired = true
                return@launch
            }
            if (atDeadline) {
                // 到点这一核还是没对上，就别给他「再看一次」了，直接按超时收
                showExpired = true
                return@launch
            }
            failStatus = result.status
            message = result.message.orEmpty()
            showFail = true
        }
    }

    // 倒计时只负责刷新显示。到点那一刻不直接判失败：先替用户核最后一次，
    // 他可能早就发过、只是没赶上点「验证」，核上就直接过；真没有才弹超时。
    LaunchedEffect(pending?.code) {
        val p = pending ?: return@LaunchedEffect
        while (true) {
            now = System.currentTimeMillis()
            if (p.isExpired(now)) {
                doCheck(atDeadline = true)
                break
            }
            delay(500)
        }
    }

    // 报给服务端的设备标识：名字 + 安装指纹，同型号手机也能分开
    val installId = remember { ClaimStore.installId(context) }
    val devTag = remember(device, installId) {
        if (device.isBlank()) installId else "$device#$installId"
    }

    /** 第一步点「下一步」：先确认是粉丝，再要一张券。
     *
     * takeover=true 是「这个号正被另一台设备占着」时，用户选了「结束那台，用这台」。
     */
    fun startClaim(takeover: Boolean = false) {
        val p = platform
        if (busy) return
        if (account.trim().isEmpty()) {
            say("还没填号", "先把${p.name}号填一下")
            return
        }
        val key = FanClaim.extract(account, p.id)

        // 手上已经有一张没到期、而且就是同一个人同平台的验证：直接回那一页。
        // 以前这里不判断，从第三页返回上来再点一次下一步就会重新发码、把倒计时清零，
        // 等于让人靠「退出再进」无限续时间。
        val exist = pending
        if (exist != null && !exist.isExpired() && exist.platform == p.id && exist.account == key) {
            report("claim_resume", mapOf("code" to exist.code))
            step = Step.CLAIM
            return
        }

        busy = true
        message = ""

        // 演示模式：一个请求都不发，直接进第三页，方便你先看界面
        if (preview) {
            report("preview_claim", mapOf("platform" to p.id, "len" to account.length.toString()))
            // 这一段是「点下一步→进第三页」的整条路径，历史上两次闪退都报在这里。
            // 兜住它：真出事就当场把异常发上去，界面给一句提示，而不是直接退到桌面。
            runCatching {
                val created = ClaimStore.Pending(
                    platform = p.id,
                    code = "PREVIEW",
                    expiresAt = System.currentTimeMillis() + 600_000L,
                    ttlSeconds = 600,
                    oid = "",
                    account = key,
                )
                ClaimStore.save(context, created)
                DemuTelemetry.claim(created.code)
                report("pending_saved", mapOf("code" to created.code))
                fanChecked = false
                pending = created
                now = System.currentTimeMillis()
                step = Step.CLAIM
                report("claim_step_in", mapOf("code" to created.code))
            }.onFailure {
                report("claim_step_fail", mapOf("err" to (it.javaClass.simpleName + ": " + it.message).take(180)))
                DemuTelemetry.reportCrash(context, it, "crash_start_claim")
                message = "进下一步时出了点问题，再点一次试试。"
            }
            busy = false
            return
        }

        report("activate_try", mapOf("key" to key, "platform" to p.id, "raw" to account.take(120)))
        scope.launch(crashHandler) {
            // 第一步永远是「这个号有没有关注我」：是粉丝才往下走。
            // 不是就让他先关注，别让他白跑一趟去留言。
            val result = FanClaim.verify(key, p.id, endpoints.base, endpoints.verify)
            if (result.state == FanClaim.State.NOT_FAN &&
                !ActivationCopy.flag(copy, "require_fan", true)
            ) {
                // 后台把 require_fan 关了：不再拿粉丝身份卡人，靠留言验身份
                report("activate_fan_skip", mapOf("platform" to p.id))
            } else if (result.state == FanClaim.State.NOT_FAN) {
                busy = false
                report("activate_denied", mapOf("key" to key, "platform" to p.id))
                say(
                    "账号不在粉丝名单里",
                    "在${p.name}的粉丝名单里没有查到${key}。先关注作者（${p.authorTag}）再回来验证。" +
                        "刚关注的话名单更新有延迟，稍等一会儿再试；账号填错也会是这个结果，顺手核对一下。",
                )
                return@launch
            }
            // 查了但没查成（通道挂了）：不能放行，让他重试；
            // 没查（这个平台没这条通道）：照实讲，然后靠留言验证那一步过。
            if (result.state == FanClaim.State.UNKNOWN && result.checked) {
                busy = false
                report("activate_offline", mapOf("platform" to p.id))
                if (result.unavailable) {
                    // 服务端明说通道没开：直接写「暂未开放」，别让人反复点
                    say(
                        "暂未开放",
                        "${p.name}这边的验证通道现在没有开放，过一阵子再来试试；" +
                            "其他平台开着的话可以先用那一个。",
                    )
                } else {
                    say("暂时核对不了", result.message ?: "检查一下网络，过一会儿再试。")
                }
                return@launch
            }

            // 昵称会被服务端换成真 UID，之后发码、核对、第三页显示都用它
            val realKey = result.uid?.takeIf { it.isNotBlank() } ?: key
            val outcome = FanClaim.start(realKey, p.id, devTag, takeover, endpoints.base, endpoints.start)
            busy = false
            val started = outcome.started
            if (started == null) {
                if (outcome.status == "busy") {
                    // 别的设备正占着这个号：如实说清是哪台，让他自己选谁留下
                    busyOther = outcome.busyDevice?.substringBefore("#")?.ifBlank { null }
                        ?: "另一台设备"
                    busyLeft = outcome.busyLeft
                    report("claim_busy", mapOf("platform" to p.id, "other" to busyOther.orEmpty().take(40)))
                    return@launch
                }
                report("start_failed", mapOf("status" to (outcome.status ?: ""), "msg" to (outcome.message ?: "").take(120)))
                if (outcome.status == "no_target") {
                    say("${p.name}暂时走不了", "这边还没配好去哪条内容下面找你的留言，先换一个平台，或者等配好再来。")
                } else {
                    say("没能开始", outcome.message ?: "再点一次试试。")
                }
                return@launch
            }
            fanChecked = result.checked
            ClaimStore.savePlatform(context, p.id)
            val created = ClaimStore.Pending(
                platform = p.id,
                code = started.code,
                expiresAt = started.expiresAt,
                ttlSeconds = started.ttlSeconds,
                oid = "",
                account = realKey,
            )
            ClaimStore.save(context, created)
            DemuTelemetry.claim(created.code)
            report("pending_saved", mapOf("code" to created.code))
            pending = created
            now = System.currentTimeMillis()
            step = Step.CLAIM
            report("activate_fan_ok", mapOf("name" to (result.nickname ?: realKey)))
            report("claim_step_in", mapOf("code" to created.code))
        }
    }

    // 输入停下 600ms 去问一下这个号是谁，让人自己认一眼有没有填错。
    // 只做展示，不参与任何判定；问不到就什么都不显示。
    LaunchedEffect(step, account, platform.id) {
        if (step != Step.ACCOUNT) {
            whoProfile = null
            return@LaunchedEffect
        }
        val raw = account.trim()
        if (raw.length < 2) {
            whoProfile = null
            return@LaunchedEffect
        }
        delay(600)
        val id = FanClaim.extractDeep(raw, platform.id)
        if (id.isEmpty()) {
            whoProfile = null
            return@LaunchedEffect
        }
        whoProfile = runCatching { FanClaim.who(platform.id, id, endpoints.base, endpoints.who) }.getOrNull()
    }

    MiuixTheme(colors = if (dark) darkColorScheme() else lightColorScheme()) {
        val behavior = MiuixScrollBehavior()
        // 弹窗的玻璃要采样这一层页面内容：先把内容录一份 backdrop，
        // 弹窗挂在录制层外面，采样时不会把自己也糊进去。
        // backgroundColor 必须给页面底色：不给的话录制层是透明，玻璃采样在透明处取到黑，
        // 弹窗就变成一块蓝黑板子（用户截图里那块）。KsuPage 内部也是这么带的。
        val pageBackdrop = rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.surface)
        // 账号页照 HyperFlow 的二级页（KsuPage）来：大标题在内容里跟着滚，
        // 顶栏只是一条玻璃带，紧凑标题随滚动渐显，返回键是圆形玻璃按钮。
        val accountList = rememberLazyListState()
        val accountProgress by remember {
            derivedStateOf {
                if (accountList.firstVisibleItemIndex > 0) 1f
                else (accountList.firstVisibleItemScrollOffset / 320f).coerceIn(0f, 1f)
            }
        }
        // 第三页同样照 KsuPage 的滚动结构来
        val claimList = rememberLazyListState()
        val claimProgress by remember {
            derivedStateOf {
                if (claimList.firstVisibleItemIndex > 0) 1f
                else (claimList.firstVisibleItemScrollOffset / 320f).coerceIn(0f, 1f)
            }
        }
        Box(Modifier.fillMaxSize()) {
            Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                if (step == Step.PLATFORM) {
                    // navigationIcon 是不可空的 @Composable () -> Unit，传 null 编译不过，
                    // 所以按"有没有上一步"分成两份顶栏：没有就不传这个参数，标题照旧居中，不留空占位
                    if (onExit != null) {
                        TopAppBar(
                            title = "激活",
                            largeTitle = "激活",
                            scrollBehavior = behavior,
                            navigationIcon = {
                                DemuBackButton(backdrop = pageBackdrop) { onExit() }
                            },
                        )
                    } else {
                        TopAppBar(
                            title = "激活",
                            largeTitle = "激活",
                            scrollBehavior = behavior,
                        )
                    }
                } else if (step == Step.ACCOUNT) {
                    GlassTopAppBar(
                        // 紧凑标题与内容里的大标题取同一句，滚动时才不会突然换成另一个名字
                        title = copy["field_title_${platform.id}"] ?: platform.fieldTitle,
                        backdrop = pageBackdrop,
                        progressiveBlur = true,
                        expandable = false,
                        scrollBehavior = behavior,
                        titleAlpha = { ((accountProgress - 0.35f) / 0.65f).coerceIn(0f, 1f) },
                        backgroundAlpha = { if (accountProgress >= 1f) 1f else 0f },
                        isContentScrolled = accountList.canScrollBackward,
                        navigationIcon = {
                            DemuBackButton(backdrop = pageBackdrop) { step = Step.PLATFORM }
                        },
                        actions = { PlatformChip(platform = platform, text = platform.name) },
                    )
                } else if (step == Step.CLAIM) {
                    // 第三页跟第二页一样的玻璃带 + 折叠大标题；状态小胶囊内容里已经有一个，顶栏不再重复
                    GlassTopAppBar(
                        title = ActivationCopy.text(copy, "claim_title", platform = platform),
                        backdrop = pageBackdrop,
                        progressiveBlur = true,
                        expandable = false,
                        scrollBehavior = behavior,
                        titleAlpha = { ((claimProgress - 0.35f) / 0.65f).coerceIn(0f, 1f) },
                        backgroundAlpha = { if (claimProgress >= 1f) 1f else 0f },
                        isContentScrolled = claimList.canScrollBackward,
                        navigationIcon = {
                            // 返回不直接退回第一步：这一轮还在等验证，先问一句换不换
                            DemuBackButton(backdrop = pageBackdrop) { showPlatformConfirm = true }
                        },
                        // 状态胶囊挪到顶栏右上角，跟返回键同一行；内容区顶部就让给大标题
                        actions = { ClaimStatusChip(checking = checking, copy = copy) },
                    )
                }
            },
            bottomBar = {
                // 选平台这一页内容长，按钮老被推到最底下；钉在底部，随时能点。
                if (step == Step.PLATFORM) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MiuixTheme.colorScheme.background)
                            .navigationBarsPadding()
                            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp),
                    ) {
                        Button(
                            onClick = { step = Step.ACCOUNT },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            colors = ButtonDefaults.buttonColorsPrimary(),
                            enabled = anyOpen && chosen,
                        ) {
                            Text(
                                text = if (!chosen) "先选一个平台" else ActivationCopy.text(
                                    copy,
                                    if (anyOpen) "btn_next" else "btn_unavailable",
                                ),
                                fontSize = 16.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            },
        ) { padding ->
            /* 录制层要满足两个条件，和 KsuPage 内部一样：
             * 1) 以屏幕为原点 —— 所以 layerBackdrop 放在 padding 之前，别让系统栏把原点推走；
             * 2) 不含顶栏 —— 顶栏玻璃自己也在采样这份 backdrop，把它录进来会自己糊自己，
             *    整片糊成一块（上一版就是这么翻车的）。Scaffold 的内容槽正好只含正文。 */
            Box(Modifier.fillMaxSize().layerBackdrop(pageBackdrop).padding(padding)) {
                when (step) {
                    Step.PLATFORM -> PlatformStep(
                        copy = copy,
                        modifier = Modifier
                            .nestedScroll(behavior.nestedScrollConnection)
                            .verticalScroll(rememberScrollState()),
                        appName = appName,
                        platforms = platforms,
                        selected = platform,
                        chosen = chosen,
                        onSelect = { sel ->
                            platform = sel
                            chosen = true
                            report("select_platform", mapOf("platform" to sel.id))
                        },
                        whyText = whyText,
                        onOpenWhy = { showWhy = true },
                        agreementTitle = agreeSpec?.title,
                        onOpenAgreement = { showAgreement = true },
                        onOpenHome = { openHome(it) },
                        isOpen = isOpen,
                    )

                    Step.ACCOUNT -> LazyColumn(
                        state = accountList,
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(behavior.nestedScrollConnection),
                        contentPadding = PaddingValues(bottom = 28.dp),
                        overscrollEffect = null,
                    ) {
                        item(key = "account") {
                            AccountStep(
                        copy = copy,
                        modifier = Modifier,
                        chromeBack = true,
                        platform = platform,
                        account = account,
                        onAccountChange = { account = it.trimStart().take(64) },
                        who = whoProfile,
                        busy = busy,
                        onBack = { step = Step.PLATFORM },
                        onFollow = { openHome(platform) },
                        onNext = { startClaim() },
                            )
                        }
                    }

                    Step.CLAIM -> {
                        val p = pending
                        if (p == null) {
                            // 券没了（清过或过期），退回第一步
                            LaunchedEffect(Unit) { step = Step.PLATFORM }
                        } else {
                            LazyColumn(
                                state = claimList,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .nestedScroll(behavior.nestedScrollConnection),
                                contentPadding = PaddingValues(bottom = 24.dp),
                                overscrollEffect = null,
                            ) {
                                item(key = "claim") {
                                    ClaimStep(
                                        copy = copy,
                                        modifier = Modifier,
                                        platform = platform,
                                        pending = p,
                                        now = now,
                                        checking = checking,
                                        failStatus = failStatus,
                                        nickName = nickName,
                                        avatarUrl = avatarUrl,
                                        switchLeft = switchLeft,
                                        fanChecked = fanChecked,
                                        onCheck = { doCheck() },
                                        onSwitchPlatform = { showPlatformConfirm = true },
                                        onOpenAuthor = { openHome(platform) },
                                    )
                                }
                            }
                        }
                    }
                }
                // ---- 阅读层：「为什么要求激活」盖在页面上 ----
                // 这块以前放系统 WindowDialog 里，长文滚动加按钮，HyperOS 上会崩，
                // 所以统一改页面内整屏覆盖。
                val why = whyText
                if (showWhy && why != null) {
                    DemuDialog(
                        show = true,
                        backdrop = pageBackdrop,
                        title = whyTitle,
                        summary = why,
                        scrollBody = true,
                        onDismissRequest = { showWhy = false },
                    ) {
                        DialogButton("知道了", onClick = { showWhy = false })
                    }
                }
            }

            // ---- 阅读层：服务条款（文本来自宿主或后台，库里不写死任何一家软件的条款）----
            val spec = agreeSpec
            if (showAgreement && spec != null) {
                DemuDialog(
                    show = true,
                    backdrop = pageBackdrop,
                    title = spec.title,
                    summary = spec.plainText(),
                    scrollBody = true,
                    onDismissRequest = { showAgreement = false },
                ) {
                    DialogButton("我知道了", onClick = { showAgreement = false })
                }
            }

            // ---- 普通提示：一律用 Miuix 原生弹窗，不自己配尺寸 ----
            if (message.isNotEmpty() && !showFail) {
                DemuDialog(
                    backdrop = pageBackdrop,
                    show = true,
                    title = messageTitle,
                    summary = message,
                    onDismissRequest = { message = "" },
                ) {
                    DialogButton("知道了", onClick = { message = "" })
                }
            }

            // ---- 验证没对上：只算这一次失败，不结束倒计时 ----
            if (showFail) {
                // 用外面那个每秒刷新的 now，别自己取系统时间：
                // 否则弹窗开着的时候数会停在打开那一刻，页面已经走到 00:03 了它还写着 00:07
                val left = pending?.remainingMs(now) ?: 0L
                DemuDialog(
                    backdrop = pageBackdrop,
                    show = true,
                    title = "未检测到你的留言",
                    summary = message.ifBlank { "评论区翻了一遍，还没看见你发的那句。刚发的可能要多等几秒。" },
                    onDismissRequest = {
                        showFail = false
                        message = ""
                    },
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(40.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = ActivationCopy.text(copy, "countdown_hint", platform = platform),
                                fontSize = 12.5.sp,
                                lineHeight = 17.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = formatLeft(left),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = platform.brand,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        DialogButton(
                            "我已发送，立即验证",
                            onClick = {
                                showFail = false
                                message = ""
                                doCheck()
                            },
                        )
                        Spacer(Modifier.height(12.dp))
                        // 次要动作并成一行，跟系统弹窗的「取消」并排一样，别竖着堆三颗大按钮
                        Row(Modifier.fillMaxWidth()) {
                            DialogButton(
                                "重新开始",
                                primary = false,
                                onClick = {
                                    // 认命这一轮不成了：收掉失败弹窗，直接问他还换不换
                                    showFail = false
                                    message = ""
                                    showPlatformConfirm = true
                                },
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(20.dp))
                            DialogButton(
                                "取消",
                                primary = false,
                                onClick = {
                                    // 只是收起这次提示，倒计时和验证机会都还在
                                    showFail = false
                                    message = ""
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // ---- 这个号已经在另一台设备上验证：问一句谁留下 ----
            val other = busyOther
            if (other != null) {
                DemuDialog(
                    backdrop = pageBackdrop,
                    show = true,
                    title = "账号已在其他设备验证",
                    summary = "$other 正在用这个号验证，还剩 ${formatLeft(busyLeft * 1000L)}。" +
                        "同一个账号不能同时在两台设备上验证。要在这台继续，那边这一次就作废了。",
                    onDismissRequest = { busyOther = null },
                ) {
                    DialogActions(
                        leftText = "结束那台，用这台",
                        rightText = "取消",
                        onLeft = {
                            busyOther = null
                            startClaim(takeover = true)
                        },
                        onRight = { busyOther = null },
                    )
                }
            }

            // ---- 换号：先确认，换一次少一次 ----
            if (showSwitchConfirm) {
                val p = pending
                DemuDialog(
                    backdrop = pageBackdrop,
                    show = true,
                    title = "更换账号？",
                    summary = "换掉的话这一轮的验证就作废了，得重新填号、重新拿一次。" +
                        "这一轮还剩 $switchLeft 次可以换。",
                    onDismissRequest = { showSwitchConfirm = false },
                ) {
                    DialogActions(
                        leftText = "换号，重新填",
                        rightText = "算了，还用这个",
                        onLeft = {
                            showSwitchConfirm = false
                            report(
                                "claim_switch_account",
                                mapOf("platform" to (p?.platform ?: platform.id), "left" to switchLeft.toString()),
                            )
                            switchLeft = ClaimStore.consumeSwitch(context)
                            ClaimStore.clear(context)
                            pending = null
                            failStatus = null
                            nickName = null
                            avatarUrl = null
                            account = ""
                            message = ""
                            step = Step.ACCOUNT
                        },
                        onRight = { showSwitchConfirm = false },
                    )
                }
            }

            // ---- 换平台：等于这一轮重新开始，先问一句 ----
            if (showPlatformConfirm) {
                DemuDialog(
                    backdrop = pageBackdrop,
                    show = true,
                    title = "重新开始验证？",
                    summary = "这一轮的验证会作废，回去重新选平台、重新拿一次。",
                    onDismissRequest = { showPlatformConfirm = false },
                ) {
                    DialogActions(
                        leftText = "重新开始",
                        rightText = "取消",
                        onLeft = {
                            showPlatformConfirm = false
                            report("claim_switch_platform", mapOf("platform" to platform.id))
                            ClaimStore.clear(context)
                            pending = null
                            failStatus = null
                            nickName = null
                            avatarUrl = null
                            account = ""
                            message = ""
                            step = Step.PLATFORM
                        },
                        onRight = { showPlatformConfirm = false },
                    )
                }
            }

            // ---- 到点了 ----
            if (showExpired) {
                DemuDialog(
                    backdrop = pageBackdrop,
                    show = true,
                    title = "验证已超时",
                    summary = "10 分钟到了，最后又替你核对了一次，还没看到你那条，这次验证没完成。" +
                        "重新来一次就行。",
                    onDismissRequest = {
                        showExpired = false
                        ClaimStore.clear(context)
                        pending = null
                        step = Step.PLATFORM
                    },
                ) {
                    DialogButton(
                        "重新来",
                        onClick = {
                            showExpired = false
                            ClaimStore.clear(context)
                            pending = null
                            step = Step.PLATFORM
                        },
                    )
                }
            }
            }
        }

    }
}

/* ------------------------------------------------------------------ */
/* 第一步：选平台                                                       */
/* ------------------------------------------------------------------ */

@Composable
private fun PlatformStep(
    modifier: Modifier,
    copy: Map<String, String>,
    appName: String,
    platforms: List<PlatformSpec>,
    selected: PlatformSpec,
    /** 用户自己点过平台没有：没点过就不高亮、不展开三步说明和作者信息 */
    chosen: Boolean,
    onSelect: (PlatformSpec) -> Unit,
    whyText: String?,
    onOpenWhy: () -> Unit,
    /** 服务条款入口的标题：null 就不显示入口 */
    agreementTitle: String?,
    onOpenAgreement: () -> Unit,
    onOpenHome: (PlatformSpec) -> Unit,
    isOpen: (PlatformSpec) -> Boolean,
) {
    // 第一页同样由 page_platform 决定：规则卡、三步、作者卡的顺序和存在与否都能远程定
    val blocks = ActivationPage.blocks(copy, "platform", ActivationPage.DEFAULT_PLATFORM)
    Column(
        modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 28.dp),
    ) {
        blocks.forEachIndexed { index, b ->
            when (b.type) {

                "intro" -> Text(
                    text = b.text.ifBlank {
                        copy["page_hint"]?.takeIf { it.isNotBlank() } ?: when {
                            platforms.none { isOpen(it) } -> "这边今天都没开，过阵子再来看看。"
                            platforms.all { isOpen(it) } -> "酷安、B站、抖音，哪边都行。选错了也没事，随时能换。"
                            else -> "开着的那几边随便挑，标了「暂未开放」的先放着。"
                        }
                    },
                    fontSize = 13.5.sp,
                    lineHeight = 20.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 14.dp),
                )

                "platforms" -> Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    platforms.forEach { spec ->
                        PlatformTile(
                            spec = spec,
                            selected = chosen && spec.id == selected.id,
                            blurb = if (isOpen(spec)) (copy["blurb_${spec.id}"] ?: spec.blurb)
                            else ActivationCopy.text(copy, "btn_unavailable"),
                            enabled = isOpen(spec),
                            modifier = Modifier.weight(1f),
                            onClick = { onSelect(spec) },
                        )
                    }
                }

                "rules" -> {
                    SectionLabel(
                        b.title.ifBlank { ActivationCopy.text(copy, "rules_title") },
                    )
                    Card(
                        colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.errorContainer),
                    ) {
                        Column(
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = b.head.ifBlank { ActivationCopy.text(copy, "rules_head") },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            // 条数不写死：后台把 rules 换成四条，这里就画四条
                            val lines = b.items.ifEmpty { ActivationCopy.list(copy, "rules") }
                            lines.forEach { line ->
                                Text(text = line, fontSize = 13.sp, lineHeight = 19.sp)
                            }
                        }
                    }
                }

                "steps" -> {
                    // 还没选平台：先给一段不依赖平台的通用流程，第一页才站得住
                    if (!chosen) {
                        SectionLabel(
                            b.title.ifBlank { ActivationCopy.text(copy, "start_steps_title") },
                        )
                        Card {
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                                ActivationCopy.list(copy, "start_steps").forEachIndexed { i, line ->
                                    Row(
                                        modifier = Modifier.padding(top = if (i == 0) 0.dp else 9.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(17.dp)
                                                .clip(RoundedCornerShape(50))
                                                .background(
                                                    MiuixTheme.colorScheme.onBackgroundVariant.copy(alpha = 0.10f),
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = "${i + 1}",
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                                            )
                                        }
                                        Spacer(Modifier.width(9.dp))
                                        Text(text = line, fontSize = 12.8.sp, lineHeight = 19.sp)
                                    }
                                }
                            }
                        }
                    }
                    // 关闭的平台：三步说明整块不出现，连账号和主页地址都不留
                    else if (isOpen(selected)) {
                        SectionLabel(
                            b.title.ifBlank {
                                ActivationCopy.text(copy, "steps_title", platform = selected)
                            },
                        )
                        Card {
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                                val lines = b.items.ifEmpty { ActivationCopy.steps(copy, selected) }
                                lines.forEachIndexed { i, line ->
                                    Row(
                                        modifier = Modifier.padding(top = if (i == 0) 0.dp else 9.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(17.dp)
                                                .clip(RoundedCornerShape(50))
                                                .background(
                                                    MiuixTheme.colorScheme.onBackgroundVariant.copy(alpha = 0.10f),
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = "${i + 1}",
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                                            )
                                        }
                                        Spacer(Modifier.width(9.dp))
                                        Text(text = line, fontSize = 12.8.sp, lineHeight = 19.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                "author" -> {
                    if (chosen && isOpen(selected)) {
                        SectionLabel(
                            b.title.ifBlank {
                                ActivationCopy.text(copy, "section_author", platform = selected)
                            },
                        )
                        Card {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = copy["author_name"] ?: "翰德姆",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 16.sp,
                                    )
                                    Text(
                                        text = copy["author_tag_${selected.id}"]
                                            ?: selected.authorTag.removePrefix("翰德姆 · "),
                                        fontSize = 12.5.sp,
                                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                                    )
                                }
                                Spacer(Modifier.size(12.dp))
                                TextButton(
                                    text = ActivationCopy.text(copy, "btn_home"),
                                    onClick = { onOpenHome(selected) },
                                )
                            }
                        }
                    } else {
                        SectionLabel(
                            ActivationCopy.text(copy, "section_platform", platform = selected),
                        )
                        Card {
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
                                Text(
                                    text = "这段时间没开",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "换一个平台就行，别的照常走。这边什么时候开，等下次进来看。",
                                    fontSize = 12.8.sp,
                                    lineHeight = 19.sp,
                                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                        }
                    }
                }

                "why" -> {
                    if (whyText != null) {
                        Spacer(Modifier.height(18.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.padding(start = 4.dp),
                        ) {
                            Text(
                                text = b.text.ifBlank { "为什么要激活" },
                                fontSize = 12.5.sp,
                                color = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.clickable { onOpenWhy() },
                            )
                        }
                    }
                }

                "text" -> Text(
                    text = b.text,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    modifier = Modifier.padding(top = if (index == 0) 0.dp else 10.dp),
                )

                "notice" -> {
                    Spacer(Modifier.height(10.dp))
                    Card(
                        colors = CardDefaults.defaultColors(
                            color = if (b.tone == "error") MiuixTheme.colorScheme.errorContainer
                            else MiuixTheme.colorScheme.secondaryContainer,
                        ),
                    ) {
                        Text(
                            text = b.text,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        )
                    }
                }

                "spacer" -> Spacer(Modifier.height((if (b.height > 0) b.height else 18).dp))
            }
        }

        // 服务条款：只有宿主给了文本（或后台下发）才出现，不凭空摆一份不属于这个应用的条款
        if (agreementTitle != null) {
            Spacer(Modifier.height(20.dp))
            Text(
                text = agreementTitle,
                fontSize = 12.5.sp,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
                modifier = Modifier
                    .padding(start = 4.dp)
                    .clickable { onOpenAgreement() },
            )
        }
    }
}

/** 分组小标题：直接用 Miuix 原生 SmallTitle，字号和颜色跟系统设置页一致。 */
@Composable
private fun SectionLabel(text: String) {
    SmallTitle(
        text = text,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp),
    )
}

@Composable
private fun PlatformTile(
    spec: PlatformSpec,
    selected: Boolean,
    blurb: String,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(
                when {
                    // 关掉的就统一用底色，不给它任何强调
                    !enabled -> MiuixTheme.colorScheme.surface
                    // 选中时用平台自己的颜色打底，一眼能看出挑了谁
                    selected -> lerpColor(MiuixTheme.colorScheme.surface, spec.brand, 0.10f)
                    else -> MiuixTheme.colorScheme.surface
                }
            )
            .border(
                width = if (selected && enabled) 2.dp else 0.dp,
                color = if (selected && enabled) spec.brand else Color.Transparent,
                shape = shape,
            )
            .let { if (enabled) it.clickable { onClick() } else it }
            .padding(vertical = 15.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(spec.logo),
            contentDescription = spec.name,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(13.dp))
                .alpha(if (enabled) 1f else 0.32f),
        )
        Spacer(Modifier.height(9.dp))
        Text(
            text = spec.name,
            // 「哔哩哔哩」四个字，字号要压一点否则挤
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = when {
                !enabled -> MiuixTheme.colorScheme.onBackgroundVariant
                selected -> spec.brand
                else -> MiuixTheme.colorScheme.onSurface
            },
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = blurb,
            fontSize = 9.5.sp,
            color = MiuixTheme.colorScheme.onBackgroundVariant,
        )
    }
}

/* ------------------------------------------------------------------ */
/* 第二步：填账号                                                       */
/* ------------------------------------------------------------------ */

@Composable
private fun AccountStep(
    modifier: Modifier,
    copy: Map<String, String>,
    /** 顶栏自带返回键时，页面里那条 backbar 不再重复 */
    chromeBack: Boolean = false,
    platform: PlatformSpec,
    account: String,
    onAccountChange: (String) -> Unit,
    who: FanClaim.Profile?,
    busy: Boolean,
    onBack: () -> Unit,
    onFollow: () -> Unit,
    onNext: () -> Unit,
) {
    // 这一页也由 page_account 决定：字段说明、关注入口、提示卡、按钮，顺序可换、可增可删
    val blocks = ActivationPage.blocks(copy, "account", ActivationPage.DEFAULT_ACCOUNT)
    Column(
        modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 28.dp),
    ) {
        blocks.forEachIndexed { index, b ->
            when (b.type) {

                "backbar" -> if (!chromeBack) {
                    BackBar(platform = platform, chipText = platform.name, onBack = onBack)
                }

                "field" -> Column {
                    Text(
                        text = b.title.ifBlank {
                            copy["field_title_${platform.id}"] ?: platform.fieldTitle
                        },
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 40.sp,
                    )
                    Spacer(Modifier.height(16.dp))
                    TextField(
                        value = account,
                        onValueChange = onAccountChange,
                        modifier = Modifier.fillMaxWidth(),
                        label = b.text.ifBlank {
                            copy["field_label_${platform.id}"] ?: platform.fieldLabel
                        },
                        useLabelAsPlaceholder = true,
                        singleLine = true,
                    )
                    Text(
                        text = copy["field_help_${platform.id}"] ?: platform.fieldHelp,
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                        modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                    )
                }

                "who" -> {
                    val me = who
                    if (me?.nickname != null) {
                        Row(
                            modifier = Modifier.padding(start = 4.dp, top = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AvatarBadge(
                                url = me.avatar,
                                fallback = me.nickname,
                                brand = platform.brand,
                                size = 32.dp,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(text = me.nickname, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "核对一下是不是你",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                        }
                    }
                }

                "follow" -> {
                    Spacer(Modifier.height(14.dp))
                    Card {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onFollow() }
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = b.title.ifBlank { "还没有关注？" },
                                    fontSize = 13.sp,
                                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = b.text.ifBlank { "前往${platform.name}关注作者" },
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = platform.brand,
                                )
                            }
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronForward, defaultSize = 18.dp),
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.onBackgroundVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                "fansStatus" -> {
                    Spacer(Modifier.height(16.dp))
                    Card(colors = CardDefaults.defaultColors(color = Color(0xFFFFF8E6))) {
                        Column(Modifier.padding(horizontal = 15.dp, vertical = 14.dp)) {
                            Text(
                                text = b.title.ifBlank {
                                    if (platform.fansCheckable) "关于粉丝状态" else "关于身份核对"
                                },
                                fontSize = 12.6.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF5C4600),
                            )
                            Spacer(Modifier.height(5.dp))
                            Text(
                                // 后台想改这段说明，直接配 fans_status 键；没配按平台能力说
                                text = b.text.ifBlank {
                                    copy["fans_status_${platform.id}"]
                                        ?: if (platform.fansCheckable) {
                                            "激活时核对一次关注状态，之后后台持续核对，名单每小时更新一次。\n" +
                                                "还在关注就一直有效；核对到已经不再关注时，激活会自动失效，回来重新验证即可。\n" +
                                                "昵称、头像变化不影响，按账号 UID 认人。核对通道异常时不做判定，不会误取消。"
                                        } else {
                                            "当前通道读不到这个平台的粉丝名单，身份通过你留下的内容核对，不做关注状态判定。"
                                        }
                                },
                                fontSize = 12.2.sp,
                                lineHeight = 19.sp,
                                color = Color(0xFF7A5B00),
                            )
                        }
                    }
                }

                "nextSteps" -> {
                    SectionLabel(b.title.ifBlank { ActivationCopy.text(copy, "next_title", platform = platform) })
                    Column(Modifier.padding(horizontal = 4.dp)) {
                        val lines = b.items.ifEmpty { ActivationCopy.list(copy, "next", platform = platform) }
                        lines.forEachIndexed { i, line ->
                            HowToRow(i + 1, line, platform.brand)
                        }
                    }
                }

                "text" -> Text(
                    text = b.text,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )

                "notice" -> {
                    Spacer(Modifier.height(10.dp))
                    Card(
                        colors = CardDefaults.defaultColors(
                            color = if (b.tone == "error") MiuixTheme.colorScheme.errorContainer
                            else MiuixTheme.colorScheme.secondaryContainer,
                        ),
                    ) {
                        Text(
                            text = b.text,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        )
                    }
                }

                "spacer" -> Spacer(Modifier.height((if (b.height > 0) b.height else 24).dp))

                "button" -> {
                    Spacer(Modifier.height(24.dp))
                    Button(
                        onClick = onNext,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColorsPrimary(),
                        enabled = !busy,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // 那个自绘小圈观感不好，去掉；忙的时候按钮文字本身会变成「正在核对…」
                            Text(
                                text = b.text.ifBlank {
                                    ActivationCopy.text(copy, if (busy) "btn_checking" else "btn_next")
                                },
                                fontSize = 16.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* 第三步：去说话                                                       */
/* ------------------------------------------------------------------ */

@Composable
private fun ClaimStep(
    modifier: Modifier,
    copy: Map<String, String>,
    platform: PlatformSpec,
    pending: ClaimStore.Pending,
    now: Long,
    checking: Boolean,
    failStatus: String?,
    nickName: String?,
    avatarUrl: String?,
    switchLeft: Int,
    fanChecked: Boolean,
    onCheck: () -> Unit,
    onSwitchPlatform: () -> Unit,
    onOpenAuthor: () -> Unit,
) {
    // 这一页的版式由后台的 page_claim 决定：插一段说明、换按钮字样、
    // 把倒计时挪到最上面，都不用发版。没配就是内置这套。
    val blocks = ActivationPage.blocks(copy, "claim", ActivationPage.DEFAULT_CLAIM)
    // 步骤区第一行下面已经画了「用的是这个号」，后台配置里再带一个 account 块就会重复两遍
    val stepsDrawsCard = blocks.any { it.type == "claimSteps" }
    Column(
        modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
    ) {
        blocks.forEachIndexed { index, b ->
            when (b.type) {

                "status" -> Row(
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(Modifier.weight(1f))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(MiuixTheme.colorScheme.surface)
                            .padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(
                            painter = painterResource(platform.logo),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp).clip(RoundedCornerShape(7.dp)),
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = ActivationCopy.text(
                                copy,
                                if (checking) "claim_checking" else "claim_pending",
                                platform = platform,
                            ),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                "claimTitle" -> Text(
                    text = b.title.ifBlank {
                        ActivationCopy.text(copy, "claim_title", platform = platform)
                    },
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 40.sp,
                )

                "claimSteps" -> Column(Modifier.padding(top = 12.dp, bottom = 14.dp)) {
                    // 第 1 步的措辞后台能改；没配就用平台自己的说法
                    HowToRow(
                        index = 1,
                        text = b.items.getOrNull(0) ?: run {
                            // 私信只有抖音读得到，别的平台这么说等于让用户白发一场
                            if (platform.canReadDm) {
                                "用下面这个账号打开${platform.name}，在作者任意一条${platform.talkAt}下随便说句话，或者直接私信作者。"
                            } else {
                                "用下面这个账号打开${platform.name}，在作者任意一条${platform.talkAt}下随便说句话就行。"
                            }
                        },
                        brand = platform.brand,
                    )
                    ClaimAccountCard(platform, pending, nickName, avatarUrl, onOpenAuthor)
                    Spacer(Modifier.height(10.dp))
                    HowToRow(
                        index = 2,
                        text = b.items.getOrNull(1) ?: "写什么都行，不用抄任何东西 —— 只要是在点「下一步」之后发的，这边就认。",
                        brand = platform.brand,
                    )
                    HowToRow(
                        index = 3,
                        text = b.items.getOrNull(2) ?: "发完回到本页，点下方「${ActivationCopy.text(copy, "btn_verify")}」按钮，这边去翻你那条内容。",
                        brand = platform.brand,
                    )
                    if (!fanChecked) {
                        Text(
                            text = ActivationCopy.text(copy, "claim_note", platform = platform),
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant.copy(alpha = 0.75f),
                            modifier = Modifier.padding(start = 27.dp, top = 4.dp),
                        )
                    }
                }

                "account" -> {
                    if (!stepsDrawsCard) {
                        Spacer(Modifier.height(10.dp))
                        ClaimAccountCard(platform, pending, nickName, avatarUrl, onOpenAuthor)
                    }
                }

                "countdown" -> Box(Modifier.padding(top = if (index == 0) 0.dp else 10.dp)) {
                    ClaimCountdownCard(platform, pending, now, failStatus, copy)
                }

                "button" -> {
                    val action = b.action.ifBlank {
                        // 没写 action 就按顺序认：第一个是验证、第二个是重新开始
                        if (blocks.take(index).none { it.type == "button" }) "check" else "restart"
                    }
                    Spacer(Modifier.height(if (action == "check") 18.dp else 10.dp))
                    if (action == "check") {
                        Button(
                            onClick = onCheck,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColorsPrimary(),
                            enabled = !checking,
                        ) {
                            // 核对中给个官方进度环：跟着按钮文字在同一行，尺寸压小，不抢视线。
                            // 不用自绘的那个无限圈——粗细、圆头、转速都由官方默认值决定，省得又调一遍。
                            if (checking) {
                                CircularProgressIndicator(
                                    progress = null,
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    size = 18.dp,
                                    colors = ProgressIndicatorDefaults.progressIndicatorColors(
                                        foregroundColor = MiuixTheme.colorScheme.onPrimary,
                                    ),
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(
                                text = b.text.ifBlank {
                                    ActivationCopy.text(copy, if (checking) "btn_verifying" else "btn_verify")
                                },
                                fontSize = 16.sp,
                            )
                        }
                    } else {
                        Button(
                            onClick = onSwitchPlatform,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = b.text.ifBlank { ActivationCopy.text(copy, "btn_restart") },
                                fontSize = 16.sp,
                            )
                        }
                    }
                }

                "text" -> Text(
                    text = b.text,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = if (b.tone == "muted") {
                        MiuixTheme.colorScheme.onBackgroundVariant.copy(alpha = 0.8f)
                    } else {
                        MiuixTheme.colorScheme.onBackgroundVariant
                    },
                    modifier = Modifier.padding(top = 8.dp),
                )

                "notice" -> {
                    Spacer(Modifier.height(10.dp))
                    Card(
                        colors = CardDefaults.defaultColors(
                            color = if (b.tone == "error") MiuixTheme.colorScheme.errorContainer
                            else MiuixTheme.colorScheme.secondaryContainer,
                        ),
                    ) {
                        Text(
                            text = b.text,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        )
                    }
                }

                "spacer" -> Spacer(Modifier.height((if (b.height > 0) b.height else 12).dp))
            }
        }
    }
}

/** 第三页那张「用的是这个号」的小卡：步骤区和独立块都用它。 */
@Composable
private fun ClaimAccountCard(
    platform: PlatformSpec,
    pending: ClaimStore.Pending,
    nickName: String?,
    avatarUrl: String?,
    onOpenAuthor: () -> Unit,
) {
    Row(
        modifier = Modifier
            .padding(start = 27.dp, top = 8.dp, bottom = 2.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MiuixTheme.colorScheme.surface)
            .clickable(onClick = onOpenAuthor)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AvatarBadge(url = avatarUrl, fallback = nickName ?: pending.account, brand = platform.brand)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = nickName ?: pending.account,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "${platform.name} · ${pending.account}",
                fontSize = 11.5.sp,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        // 点了直接开作者主页：省得他再自己搜一遍
        Text(
            text = "去作者主页",
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = platform.brand,
        )
        Spacer(Modifier.width(2.dp))
        Icon(
            painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronForward, defaultSize = 15.dp),
            contentDescription = null,
            tint = platform.brand,
            modifier = Modifier.size(15.dp),
        )
    }
}

/** 倒计时卡：这一页最要紧的东西，数字做大、条跟着平滑走。 */
/** 顶栏右上角的验证状态胶囊：等待验证 / 验证中。 */
@Composable
private fun ClaimStatusChip(checking: Boolean, copy: Map<String, String>) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(MiuixTheme.colorScheme.surface)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = ActivationCopy.text(copy, if (checking) "claim_checking" else "claim_pending"),
            fontSize = 12.sp,
            color = MiuixTheme.colorScheme.onBackgroundVariant,
        )
    }
}

@Composable
private fun ClaimCountdownCard(
    platform: PlatformSpec,
    pending: ClaimStore.Pending,
    now: Long,
    failStatus: String?,
    copy: Map<String, String>,
) {
    val left = pending.remainingMs(now)
    val ttlMs = pending.ttlSeconds.coerceAtLeast(1) * 1000f
    val ratio = (left.toFloat() / ttlMs).coerceIn(0f, 1f)
    val smooth by animateFloatAsState(ratio, animationSpec = tween(520), label = "left")

    val hintColor = MiuixTheme.colorScheme.onBackgroundVariant.copy(alpha = 0.8f)

    // 官方玻璃卡：卡面本身就带真模糊与描边，不再自己铺色块
    GlassCard(cornerRadius = 28.dp) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 这句话比原来的「还剩」长，塞进环里会把数字挤歪，所以放在环上面当说明
            Text(
                text = ActivationCopy.text(copy, "countdown_hint", platform = platform),
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                textAlign = TextAlign.Center,
                color = hintColor,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
            )
            Box(modifier = Modifier.size(188.dp), contentAlignment = Alignment.Center) {
                // 官方进度环，不再自己 drawArc：粗细、圆头、进度过渡都吃官方默认值
                CircularProgressIndicator(
                    progress = { smooth },
                    modifier = Modifier.size(188.dp),
                    colors = ProgressIndicatorDefaults.progressIndicatorColors(foregroundColor = platform.brand),
                    strokeWidth = 10.dp,
                    size = 188.dp,
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = formatLeft(left),
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Bold,
                        color = platform.brand,
                        lineHeight = 44.sp,
                    )
                }
            }
            if (failStatus != null) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "刚才没对上，可以再留一句，或者等一会儿再点一次。",
                    fontSize = 11.8.sp,
                    lineHeight = 17.sp,
                    color = Color(0xFFB3243F),
                )
            }
        }
    }
}

/**
 * 页面内弹窗：官方玻璃抽屉。
 *
 * 用 Miuix 官方 [GlassBottomSheet]：真模糊、遮罩动画、下滑关闭、返回手势全部由官方实现，
 * 尺寸与圆角也取它的默认值。以前是自己 drawBackdrop 拼一块板，观感终究不是官方的。
 * 宿主 App 里本组件自己带 Miuix Scaffold，所以 overlay 槽位一定存在，不怕嵌进别人页面渲染不出来。
 */
@Composable
private fun DemuDialog(
    show: Boolean,
    backdrop: Backdrop?,
    title: String,
    summary: String,
    onDismissRequest: () -> Unit,
    /** 正文很长时（比如「为什么要求激活」）限高并能滚，别把弹窗撑出屏幕 */
    scrollBody: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 照 HyperFlow 的 HyperDialog：官方 OverlayDialog + glassDialogSurface 采样页面 backdrop。
    // 之前用 GlassDialog 的默认材质，卡面会带一层主题蓝，看着像块蓝玻璃；
    // 换成官方 surface 之后就是背景压暗 + 真模糊，和功能页的开关弹窗一模一样。
    OverlayDialog(
        show = show,
        title = title.ifBlank { null },
        summary = if (scrollBody) null else summary.ifBlank { null },
        onDismissRequest = onDismissRequest,
        /* 官方在手机上默认就是「贴底滑出」。之前这里显式 largeScreen = true 把它改成了居中卡片，
           用户看着别扭（"它不应该在下边吗"），改回默认 —— 从底部滑出，跟系统确认弹窗一个观感。 */
        largeScreen = false,
        surface = glassDialogSurface(backdrop = backdrop),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (scrollBody && summary.isNotEmpty()) {
                Text(
                    text = summary,
                    fontSize = 13.5.sp,
                    lineHeight = 21.sp,
                    color = DialogDefaults.summaryColor(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                        .verticalScroll(rememberScrollState()),
                )
                Spacer(Modifier.height(16.dp))
            }
            content()
        }
    }
}

@Composable
private fun DialogActions(
    leftText: String,
    rightText: String,
    onLeft: () -> Unit,
    onRight: () -> Unit,
) {
    // 系统弹窗的双按钮：左浅灰、右实心蓝，等宽、中间 20dp
    Row(Modifier.fillMaxWidth()) {
        Button(
            onClick = onLeft,
            colors = ButtonDefaults.buttonColors(),
            modifier = Modifier.weight(1f),
        ) {
            Text(leftText)
        }
        Spacer(Modifier.width(20.dp))
        Button(
            onClick = onRight,
            colors = ButtonDefaults.buttonColorsPrimary(),
            modifier = Modifier.weight(1f),
        ) {
            Text(rightText)
        }
    }
}

/** 横跨整行的弹窗动作：primary 实心蓝，否则浅灰实底（危险动作用 error 淡红底） */
@Composable
private fun DialogButton(
    text: String,
    onClick: () -> Unit,
    primary: Boolean = true,
    danger: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        colors = if (danger) {
            ButtonDefaults.buttonColors(
                color = MiuixTheme.colorScheme.error.copy(alpha = 0.15f),
                contentColor = MiuixTheme.colorScheme.error,
            )
        } else if (primary) {
            ButtonDefaults.buttonColorsPrimary()
        } else {
            ButtonDefaults.buttonColors()
        },
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(text)
    }
}

/** 一条「怎么做」的步骤：小圆号 + 一句话 */
@Composable
private fun HowToRow(index: Int, text: String, brand: Color) {
    Row(
        modifier = Modifier.padding(bottom = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        // 官方 Badge：小药丸形状、内边距、字重都吃官方默认值，不再自己开圆角方块
        Badge(
            containerColor = brand.copy(alpha = 0.15f),
            contentColor = brand,
        ) {
            Text(
                text = index.toString(),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.width(9.dp))
        Text(
            text = text,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = MiuixTheme.colorScheme.onBackgroundVariant,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * 头像：拿得到网址就异步下下来，拿不到就用昵称首字加平台色块顶着。
 * 这里不引图片库，一张小图不值得为它加个依赖。
 */
private const val COOLAPK_UA =
    "Dalvik/2.1.0 (Linux; U; Android 14; MI 11; Build/UKQ1; ) +CoolMarket/13.4.0-2305161-universal"
private const val BROWSER_UA =
    "Mozilla/5.0 (Linux; Android 14; MI 11) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

@Composable
private fun AvatarBadge(url: String?, fallback: String, brand: Color, size: Dp = 46.dp) {
    var bmp by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) {
        val u = url?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        bmp = withContext(Dispatchers.IO) {
            runCatching {
                val conn = (URL(u).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 6000
                    readTimeout = 6000
                    // 酷安图床认 App 的 UA：拿浏览器 UA 去要会被挡成一段 HTML。
                    // 别家图床用普通 UA 就行，按域名分开写。
                    setRequestProperty(
                        "User-Agent",
                        if (u.contains("coolapk.com")) COOLAPK_UA else BROWSER_UA,
                    )
                    setRequestProperty("Referer", "https://www.coolapk.com/")
                }
                val stream = runCatching { conn.inputStream }.getOrElse {
                    conn.errorStream ?: return@runCatching null
                }
                stream.use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
            }.getOrNull()
        }
    }
    val shape = RoundedCornerShape(50)
    val img = bmp
    // 官方 Surface 当圆形容器：形状、底色、裁剪都归它，里面只负责放图或首字
    Surface(
        shape = shape,
        color = lerpColor(MiuixTheme.colorScheme.surface, brand, 0.18f),
        modifier = Modifier.size(size),
    ) {
        if (img != null) {
            Image(
                bitmap = img,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size).clip(shape),
            )
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = fallback.trim().take(1).ifBlank { "?" },
                    fontSize = (size.value * 0.39f).sp,
                    fontWeight = FontWeight.Bold,
                    color = brand,
                )
            }
        }
    }
}

/* ------------------------------------------------------------------ */

/**
 * 全站统一返回键：40dp 圆形玻璃底 + 22dp 细箭头，和 HyperFlow 二级页一模一样。
 *
 * 以前这里是裸 IconButton 加一根箭头，没有玻璃底，所以怎么看都不像系统控件。
 * 官方 GlassIconButton 自己会采样 backdrop 做真模糊，没给 backdrop 时退回不透明圆底。
 */
@Composable
private fun DemuBackButton(backdrop: Backdrop?, onClick: () -> Unit) {
    GlassIconButton(
        onClick = onClick,
        backdrop = backdrop,
        surfaceAlpha = 0.85f,
        size = 40.dp,
    ) {
        Icon(
            painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronBackward, defaultSize = 22.dp),
            contentDescription = "返回",
            modifier = Modifier.size(22.dp),
        )
    }
}

/** 平台角标：图标 + 名字，顶栏右侧或页面里都能用。 */
@Composable
private fun PlatformChip(platform: PlatformSpec, text: String) {
    // 官方 Surface 负责形状与底色，卡片圆角/裁剪不用自己 clip
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MiuixTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier.padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(platform.logo),
                contentDescription = null,
                modifier = Modifier.size(22.dp).clip(RoundedCornerShape(7.dp)),
            )
            Spacer(Modifier.width(7.dp))
            Text(text = text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** 二级页顶部的返回条：Miuix 原生返回图标 + 平台角标（顶栏没有返回键时用）。 */
@Composable
private fun BackBar(platform: PlatformSpec, chipText: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DemuBackButton(backdrop = null, onClick = onBack)
        Spacer(Modifier.weight(1f))
        PlatformChip(platform = platform, text = chipText)
    }
}

/**
 * 把毫秒格式化成 mm:ss。
 *
 * 这里踩过一次坑：上一版写的是 "%02d:%02d".format(m, s)，m 是 Long，而 %d 只接受 Int，
 * 于是每次都抛 IllegalFormatConversionException，一进第三页就闪退。所以改成手拼，别用 format。
 */
private fun formatLeft(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L).toInt()
    val m = total / 60
    val s = total % 60
    val mm = if (m < 10) "0$m" else "$m"
    val ss = if (s < 10) "0$s" else "$s"
    return "$mm:$ss"
}

/** 线性混色，用平台色轻轻染一下卡片底，重了会脏 */
private fun lerpColor(base: Color, tint: Color, ratio: Float): Color = Color(
    red = base.red + (tint.red - base.red) * ratio,
    green = base.green + (tint.green - base.green) * ratio,
    blue = base.blue + (tint.blue - base.blue) * ratio,
    alpha = 1f,
)

/** 默认的「为什么要求激活」正文（Demu轻册 现在用的这段）；别的应用接入时传自己的 whyText */
internal val DEFAULT_WHY_TEXT: String = """
    |这个工具会用 root 直接改小米相册的数据库。官方「优化储存空间」的处理对象是照片：已经备份到云端、
    |并且超过 30 天没有打开过的照片，处理后本地只保留一张缩略图，原图留在云端、不再占本地空间；
    |官方不处理视频，时间门槛也固定为 30 天。本应用按同一套思路实现，但时间门槛可以自己设定，
    |比官方更早或更晚都能处理；处理对象也可以自己选：只处理视频、只处理照片，或者两类一起处理。
    |处理后本地只留索引记录，原文件先移进暂存区，相册里照常看得到条目。
    |要求先激活，是希望把工具交到看得懂风险、愿意为自己设备负责的人手里，
    |同时挡掉那些不清楚后果、只想随手试一下，或者拿去批量转发、倒卖和滥用的人。
""".trimMargin()

/** 完整正式协议。改文案要把 DemuAgreement.VERSION 一起升上去。 */
internal object AgreementText {
    val sections: List<Pair<String, String>> = listOf(
        "一、定义与协议主体" to """
            |1.1 本协议系用户与发布者之间就“Demu轻册”（以下简称“本应用”）的使用所订立的协议。
            |1.2 发布者：指在酷安平台发布本应用，并负责其机型适配、打包、分发与运营的自然人。
            |1.3 本应用：指发布者开发的 Android 应用程序，用于把已同步至小米云端的视频或照片从手机本地移走、数据库只留索引记录；处理的时间门槛可自行设定。
            |1.4 服务端：指发布者用于承载激活核验、版本清单下发与运行统计的在线服务。
            |1.5 激活：指服务端核验用户在酷安的账号是否关注发布者，并在核验通过后向本应用开放相应功能的过程。
            |1.6 用户：指下载、安装并使用本应用的自然人。
            |1.7 本应用与小米、金山、酷安均无隶属关系，非官方产品；小米、Redmi、HyperOS、MIUI 等名称与商标归各自权利人所有。
        """.trimMargin(),
        "二、协议的接受与生效" to """
            |2.1 用户在激活页阅读本协议、勾选确认框并点击“同意”按钮后，本协议即时生效。
            |2.2 用户点击“不同意”的，本协议不生效，此前勾选的确认框同时自动撤销，本机不留同意记录。
            |2.3 协议生效后持续有效，直至用户撤回同意、卸载本应用，或协议修订后重新征求同意之时。
            |2.4 用户不同意本协议任何条款的，应停止使用并卸载本应用。
        """.trimMargin(),
        "三、适用范围与兼容性" to """
            |3.1 已通过实机验证的机型为 Xiaomi 15（型号 24129PN74C），系统为 HyperOS 4（Android 17），需要 KernelSU、Magisk 或 APatch 提供的 root 权限；无 root 无法读取相册数据库。
            |3.2 未列入第 3.1 条的机型与系统版本均属未验证范围，发布者不对其可用性、稳定性及使用后果承担责任。
            |3.3 发布者保留调整适配范围的权利，调整结果以服务端版本清单及本应用内提示为准。
        """.trimMargin(),
        "四、激活机制、账号绑定与核验时间" to """
            |4.1 用户须在激活页提交其在酷安的昵称或数字 UID，由服务端核验该账号是否处于发布者的关注列表。
            |4.2 核验过程不要求用户扫码、登录或提供密码，亦不读取用户的私信、关注流、钱包及登录凭据。
            |4.3 核验通过后，用户需在发布者于该平台发布的内容下留言，或向发布者发送私信，以证明操作者为账号本人；内容不限，但发送时间必须晚于本次核验发起之时。
            |4.4 每次发起核验后可获得一段限时验证时间，默认十分钟；在该时间内验证未通过的，可重复尝试，不影响该段时间继续有效。
            |4.5 用户主动放弃、或该段时间到期后，需重新发起核验。
            |4.6 核验通过后，激活状态与激活时间记录于本机；核验未通过不写入任何激活状态。
            |4.7 此后每次启动本应用，均会发起一次例行核验，正常网络下通常在一至三秒内完成；核验未通过的，应用退回激活页。
            |4.8 用户取消关注后，下一次启动应用时的例行核验（启动后数秒内）即终止其激活资格并退回激活页；该账号或设备可能同时被列入黑名单。
            |4.9 黑名单对发布者采用同一激活方案的全部应用统一生效。被列入黑名单后，重新关注不保证恢复激活资格，是否解除由发布者判断。
            |4.10 激活资格与用户的平台账号及设备摘要绑定，仅限本人使用，不得转让、出借、出售或代为激活。
            |4.11 用户不得使用他人账号激活，不得绕过或篡改激活校验，不得伪造回传数据。
        """.trimMargin(),
        "五、核验频次与超时" to """
            |5.1 同一用户的核验受频次限制：发起核验十分钟内最多五次、一小时内最多十次、一天内最多二十次；在同一段限时验证时间内的重复尝试不重复计入该限制，但两次尝试之间须有短暂间隔。
            |5.2 单次核验的连接超时为八秒、读取超时为二十秒；超时按未通过处理，不计入激活成功，可稍后重试。
            |5.3 用户应保证其提交的昵称或 UID 准确无误；数字 UID 不因昵称变更而失效。
        """.trimMargin(),
        "六、使用规范" to """
            |6.1 用户仅可在其本人所有的设备上使用本应用。
            |6.2 用户不得将本应用用于他人设备，不得用于商业性代操作、批量激活或转售。
            |6.3 用户不得在公开渠道传播可能被滥用的操作细节。
            |6.4 用户不得将本应用用于任何违反中华人民共和国法律法规的用途。
        """.trimMargin(),
        "七、人工智能生成内容说明" to """
            |7.1 本应用的部分代码与文本由人工智能辅助生成，并经发布者在实机逐项验证后发布。
            |7.2 受机型与验证条件限制，发布者不对本应用的完备性作出保证，用户应自行评估后决定是否使用。
        """.trimMargin(),
        "八、信息收集范围与收集时点" to """
            |8.1 设备信息：设备品牌、市场名称与型号编号、设备代号、屏幕分辨率与像素密度、SoC 型号与硬件代号、系统版本、构建编号与标签、安全补丁级别、内核版本、CPU 架构、系统语言与时区、开机时长、内存总量与可用内存、存储总量与可用空间、电池电量与充电状态、是否运行于模拟器、是否检测到 root、Android ID、本应用版本号与版本代码、首次安装与最近更新时间、安装来源。
            |8.2 环境信息：设备是否安装 KernelSU、KernelSU Next、Magisk 或 APatch；仅上传“是否检测到”“检测到哪一种”的结果，不上传已安装应用清单。
            |8.3 使用信息：本应用启动、激活及核验的时间与结果，用户提交的平台昵称或 UID，以及操作事件——开始处理、处理类型、移走的文件条数与总体积、耗时、还原、清空暂存区。
            |8.4 网络信息：请求到达服务端时的 IP 地址、本机网络连接类型及请求时间，由服务端在接收请求时记录。
            |8.5 收集时点：激活核验时、每次启动核验时，以及每一次操作结束或失败时即时上报，本应用不在后台定时采集。
        """.trimMargin(),
        "九、个人信息处理规则" to """
            |9.1 处理目的：核验激活资格、判断设备兼容性、排查故障、统计使用情况、防止滥用。
            |9.2 处理方式：第 8.1 条至第 8.4 条所列信息于第 8.5 条所列时点经 HTTPS 上传至服务端。
            |9.3 保留期限：运行明细自最后一次使用起不超过两年；账号标识与设备摘要保留至用户撤回同意或请求删除之日；黑名单记录于名单存续期间保留。
            |9.4 存储地域与跨境传输：服务端位于中华人民共和国境外，信息上传即构成个人信息出境；用户不同意的，需联网核验的功能不可用。
            |9.5 安全措施：记录存储于境外云计算平台的键值存储与对象存储，传输全程采用 HTTPS；访问须持密钥，仅发布者本人及校验服务可读取。
            |9.6 对外提供：除为提供上述服务所必需的基础设施服务商外，发布者不向任何第三方提供用户个人信息。
        """.trimMargin(),
        "十、设备标识信息" to """
            |10.1 本应用不申请读取 IMEI，也不要求电话权限；为识别设备同一性，读取 Android ID 并仅上传其哈希摘要，无法还原为原始值。
            |10.2 相册数据库中的媒体标识仅在本机用于定位需要移走的内容，不上传。
        """.trimMargin(),
        "十一、不予收集的信息" to """
            |11.1 本应用不申请定位权限，不采集精确位置、Wi-Fi 名称或 BSSID。
            |11.2 本应用不采集通讯录、短信、通话记录、麦克风、摄像头及剪贴板内容。
            |11.3 本应用不上传相册内容本身——照片与视频文件、文件名、文件路径、缩略图、EXIF 信息均不外传。
            |11.4 本应用仅在本机范围内读取已安装应用列表，用于识别 KernelSU、Magisk、APatch 等权限管理工具是否存在；该列表不上传。
            |11.5 本应用不读取用户在平台的私信、关注流及钱包；关注凭据仅在服务端用于核验关注关系，不下发至终端，不写入日志。用户主动发送的私信内容仅用于判断“是否在本次核验之后发出”，不保存正文。
        """.trimMargin(),
        "十二、用户权利" to """
            |12.1 用户可随时卸载本应用以停止信息上报；清除应用数据将删除本机记录与激活状态。
            |12.2 用户可通过平台私信向发布者查阅、更正或删除与其账号、设备相关的记录，或撤回同意。
            |12.3 撤回同意后，需联网核验的功能不可用；用户可重新同意后恢复。
            |12.4 发布者应在收到上述请求后十五个工作日内答复。
        """.trimMargin(),
        "十三、未成年人保护" to """
            |13.1 未满十四周岁的未成年人不得使用本应用。
            |13.2 已满十四周岁未满十八周岁的未成年人，应在监护人同意及指导下使用。
        """.trimMargin(),
        "十四、知识产权与开源声明" to """
            |14.1 本应用参考小米相册官方「优化储存空间」对照片的处理思路实现，相关名称与商标归小米公司所有，本应用不使用其代码与资源。
            |14.2 本应用的适配、界面、激活校验、分发与运营相关权利归发布者所有。
            |14.3 用户不得移除或隐藏本应用中的权利声明与来源标识。
        """.trimMargin(),
        "十五、免责与责任限制" to """
            |15.1 本应用会直接改动相册数据库，可能导致相册显示异常、云端与本地状态不一致、需要重新同步，极端情况下数据丢失；上述风险由用户自行承担。
            |15.2 原文件会先移入 /sdcard/DemuSlim/moved/；清理该目录或清除应用数据后无法恢复，使用前请自行备份重要数据。
            |15.3 本应用按现状提供，发布者不对特定用途的适用性、无中断或无错误作出保证。
            |15.4 本应用免费提供，用户未支付任何费用；在法律允许的范围内，发布者的赔偿责任以用户实际支付的费用为限。
        """.trimMargin(),
        "十六、协议变更、法律适用与争议解决" to """
            |16.1 发布者可修订本协议，修订后将在本应用内重新征求同意；用户不同意的，相应功能不可用。
            |16.2 本协议适用中华人民共和国法律（不含香港特别行政区、澳门特别行政区及台湾地区法律）。
            |16.3 因本协议产生的争议，双方应友好协商；协商不成的，任一方可向发布者经常居所地有管辖权的人民法院提起诉讼。
            |16.4 本协议部分条款无效，不影响其余条款的效力。
        """.trimMargin(),
    )
}
