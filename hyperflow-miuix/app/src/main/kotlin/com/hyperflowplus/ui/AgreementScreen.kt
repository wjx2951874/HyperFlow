package com.hyperflowplus.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.delay
import com.hyperflowplus.demu.DemuActivation
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyperflowplus.demu.AgreementDoc
import com.hyperflowplus.demu.AgreementRemote
import com.hyperflowplus.demu.HyperFlowAgreement
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.icon.symbol.More

/**
 * 用户协议与隐私政策 · 全文页。
 *
 * 同一份文本用在两处：引导页里点「查看完整协议」，以及「设置 → 关于 → 用户协议」随时回看。
 * 文本唯一来源是 [HyperFlowAgreement.doc]，本页只负责排版。
 *
 * beta25 排版重做（用户反馈"感觉有点别扭"）：
 * 老版把 12 章全部塞进**同一个 item 的 Column** 里，结果是：
 *  - 整页在视觉上是一坨连续长文，章与章之间只有 20dp 空白，眼睛找不到落点；
 *  - 只有一个 item，大标题的滚动进度到章尾会直接跳 1f；
 *  - 正文没给行高，中文默认行距偏挤。
 * 现在：一章 = 一个 item + 卡外 `SmallTitle` + 卡内正文，行高 22sp，段间 10dp。
 * 章节在滚动时逐个出现，"一页一页"的感觉才对。
 */
@Composable
fun AgreementScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** 显式传一份文本（测试/预览用）；不传就用"后台发的那份，或者内置的" */
    docOverride: AgreementDoc? = null,
    /** 能不能撤回同意。引导页里看协议只是为了同意，还没同意就不该有"撤回"这个动作 */
    allowWithdraw: Boolean = true,
    /**
     * 朴素模式：不套玻璃顶栏。引导流程里打开它时用 ——
     * 玻璃顶栏靠采样页面内容成形，首帧没内容可采，看起来就是从右上角冒出一块再铺开。
     */
    plain: Boolean = false,
) {
    BackHandler { onBack() }

    val ctx = LocalContext.current
    // 正文优先用后台发的那份；拉不到就用内置。拉失败不动已有缓存，页面上照样是完整协议
    var remoteDoc by remember { mutableStateOf<AgreementDoc?>(null) }
    LaunchedEffect(Unit) {
        val d = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            AgreementRemote.refresh(ctx)
        }
        if (d != null) remoteDoc = d
    }
    val doc = docOverride ?: remoteDoc ?: AgreementRemote.current(ctx)
    var agreed by remember { mutableStateOf(DemuActivation.hasAgreed(ctx)) }
    /* 远程文本拉下来之后指纹可能变了（后台刚改过），这里跟着重算一次，
       免得"已经同意过"的判断停在打开页面那一刻 */
    LaunchedEffect(doc.version) { agreed = DemuActivation.hasAgreed(ctx) }
    /* 撤回同意的确认弹窗：用 ConfirmDialog（HyperDialog 系统覆盖层），
       和功能页关开关那些弹窗同一套外壳 —— 之前手写的遮罩卡片不是 MIUI X 的样子
       （beta128 用户实测截图指出）。危险动作用 confirmDanger 的红，倒计时交给 countdownSec。 */
    var asking by remember { mutableStateOf(false) }

    if (plain) {
        /* 引导流程里的协议页：不套玻璃顶栏、不挂菜单层。
           顶栏那一层玻璃在首帧没有内容可采样，表现为"从右上角冒出一块再铺开"，
           引导流程里不需要这个效果，改成干净的返回条 + 大标题。 */
        Column(
            Modifier
                .fillMaxSize()
                .background(MiuixTheme.colorScheme.surface)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 8.dp, end = 16.dp, top = 6.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MiuixBackButton(onClick = onBack)
                Spacer(Modifier.width(6.dp))
                Text(
                    "用户协议",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            }
            LazyColumn(Modifier.fillMaxSize()) {
                item(key = "bigTitle") {
                    Column(Modifier.padding(horizontal = 20.dp)) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            doc.title,
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Bold,
                            color = MiuixTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            doc.date + " 发布",
                            fontSize = 14.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                        Spacer(Modifier.height(16.dp))
                    }
                }
                agreementItems(doc)
            }
        }
        return
    }

    /* 菜单要一层整页宿主，否则 GlassTransformPopup 退化成局部 Box，
       面板位置按窗口坐标算就跑到左上角、还被裁成一小块（beta122 的真机现象）。 */
    HfGlassMenuHost {
    Box(Modifier.fillMaxSize()) {
    KsuPage(
        title = "用户协议",
        onBack = onBack,
        modifier = modifier,
        largeTitle = doc.title,
        // 协议不标版本号：就直接写发布时间，用户只关心"这版什么时候发的"
        subtitle = doc.date + " 发布",
        actions = {
            /* 撤回只对"确实同意过"的人有意义：没同意过就没有可撤回的东西，
               三点菜单整个不出现，而不是留一条灰的「本机没有同意记录」（beta128 用户指出）。
               同意过的才给这一项，点开是 HfGlassMenu 的玻璃面板。 */
            if (allowWithdraw && agreed) {
                HfGlassMenu(
                    icon = rememberSymbolPainter(MiuixIcons.Symbol.More, defaultSize = 22.dp),
                    contentDescription = "更多",
                    backdrop = LocalPageBackdrop.current,
                    entries = listOf(
                        DropdownItem(text = "撤回同意", onClick = { asking = true })
                    )
                )
            }
        },
    ) {
        agreementItems(doc)
    }
    }
    }

    ConfirmDialog(
        show = asking,
        title = "撤回同意？",
        content = "撤回后协议同意记录和绑定账号一起清空，App 退回引导页；" +
                "要重新读一遍协议、再重新激活才能继续用。\n\n" +
                "本机操作记录会留着（撤回这件事本身也留痕）；" +
                "服务端已上传的历史要删，请在「作者与反馈」里提一条。",
        cancelText = "算了",
        confirmText = "确认撤回",
        confirmDanger = true,
        countdownSec = 5,
        onConfirm = {
            asking = false
            DemuActivation.withdraw(ctx)
            onBack()
            MainHolder.onReopenOnboarding()
        },
        onDismiss = { asking = false }
    )
}

/** 协议正文的排版：一章一个 item，卡外小标题、卡内正文，两处（玻璃顶栏页 / 朴素页）共用一份 */
private fun LazyListScope.agreementItems(doc: AgreementDoc) {
        item(key = "intro") {
            Text(
                "请在使用前完整读一遍。下面这几条决定了我能拿到什么数据、拿到之后怎么用。",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 6.dp)
            )
        }

        itemsIndexed(
            doc.sections,
            key = { index, _ -> "section_$index" },
        ) { _, section ->
            Column(Modifier.fillMaxWidth()) {
                SmallTitle(section.heading)
                Card(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        section.body.split("\n")
                            .filter { it.isNotBlank() }
                            .forEachIndexed { i, para ->
                                if (i > 0) Spacer(Modifier.height(10.dp))
                                Text(
                                    para.trim(),
                                    style = MiuixTheme.textStyles.body1.copy(lineHeight = 22.sp),
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                            }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }

        item(key = "footer") {
            Column(Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(18.dp))
                Text(
                    "有疑问或要求删除数据，可在「作者与反馈」里提一条。",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.7f),
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
                Spacer(Modifier.height(32.dp))
            }
        }
}
