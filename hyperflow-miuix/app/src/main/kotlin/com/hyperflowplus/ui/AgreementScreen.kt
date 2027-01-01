package com.hyperflowplus.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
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
}
