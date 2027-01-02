package com.hyperflowplus.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.delay
import com.hyperflowplus.demu.DemuActivation
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyperflowplus.demu.AgreementDoc
import com.hyperflowplus.demu.HyperFlowAgreement
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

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
    doc: AgreementDoc = HyperFlowAgreement.doc,
) {
    BackHandler { onBack() }

    val ctx = LocalContext.current
    val agreed = remember { DemuActivation.hasAgreed(ctx) }
    /* 撤回同意的确认浮层：和激活页同一套做法 —— 页内遮罩卡片，
       不走 Scaffold 的 popupHost（那玩意在 KsuPage 里是关掉的）。 */
    var asking by remember { mutableStateOf(false) }
    var left by remember { mutableStateOf(0) }

    LaunchedEffect(asking) {
        if (asking) {
            left = 5
            while (left > 0) {
                delay(1000)
                left--
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
    KsuPage(
        title = "用户协议",
        onBack = onBack,
        modifier = modifier,
        largeTitle = doc.title,
        subtitle = "版本 ${doc.version} · 生效日期 ${doc.date}",
    ) {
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

        item(key = "withdraw") {
            Column(Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(16.dp))
                SmallTitle("撤回")
                Card(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "同意是随时可以撤回的。撤回之后这里会清掉协议同意记录和绑定账号，" +
                                    "App 退回引导页，要用就得重新读一遍协议、再重新激活。",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = { if (agreed) asking = true },
                            enabled = agreed,
                            colors = ButtonDefaults.buttonColors(
                                color = MiuixTheme.colorScheme.error.copy(
                                    alpha = if (agreed) 1f else 0.25f
                                ),
                                contentColor = Color.White
                            ),
                            modifier = Modifier.fillMaxWidth(),
                            minHeight = 46.dp
                        ) {
                            Text(if (agreed) "撤回同意" else "本机没有同意记录")
                        }
                    }
                }
            }
        }

        item(key = "footer") {
            Column(Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(18.dp))
                Text(
                    "有疑问或要求删除数据，可在酷安私信 @翰德姆。",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.7f),
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
                Spacer(Modifier.height(32.dp))
            }
        }
    }

    AnimatedVisibility(
        visible = asking,
        enter = fadeIn() + slideInVertically(initialOffsetY = { it / 3 }),
        exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 3 }),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)))
            Card(
                Modifier.fillMaxWidth(0.88f),
                cornerRadius = 28.dp,
                insideMargin = androidx.compose.foundation.layout.PaddingValues(0.dp)
            ) {
                Column(Modifier.padding(horizontal = 22.dp, vertical = 20.dp)) {
                    Text(
                        text = "撤回同意",
                        style = MiuixTheme.textStyles.title3,
                        color = MiuixTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "撤回后协议同意记录和绑定账号一起清空，App 退回引导页；" +
                                "要重新读一遍协议、再重新激活才能继续用。\n" +
                                "本机操作记录会留着（撤回这件事本身也留痕）；" +
                                "服务端已上传的历史要删，请酷安私信 @翰德姆。",
                        style = MiuixTheme.textStyles.body2,
                        lineHeight = 20.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                    if (left > 0) {
                        Text(
                            text = "$left 秒后才能确认，先看清上面的后果",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 10.dp)
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { asking = false },
                            colors = ButtonDefaults.buttonColors(),
                            modifier = Modifier.weight(1f),
                            minHeight = 46.dp
                        ) { Text("算了") }
                        Button(
                            onClick = {
                                asking = false
                                DemuActivation.withdraw(ctx)
                                onBack()
                                MainHolder.onReopenOnboarding()
                            },
                            enabled = left == 0,
                            colors = ButtonDefaults.buttonColors(
                                color = MiuixTheme.colorScheme.error,
                                disabledColor = MiuixTheme.colorScheme.error.copy(alpha = 0.25f),
                                contentColor = Color.White,
                                disabledContentColor = Color.White.copy(alpha = 0.6f)
                            ),
                            modifier = Modifier.weight(1.25f),
                            minHeight = 46.dp
                        ) { Text("确认撤回", fontSize = 14.sp) }
                    }
                }
            }
        }
    }
    }
}
