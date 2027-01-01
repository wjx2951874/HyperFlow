package com.hyperflowplus.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hyperflowplus.demu.AgreementDoc
import com.hyperflowplus.demu.HyperFlowAgreement
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 用户协议与隐私政策 · 全文页。
 *
 * 同一份文本用在两处：引导页里点「查看完整协议」，以及「设置 → 关于 → 用户协议」随时回看。
 * 文本唯一来源是 [HyperFlowAgreement.doc]，本页只负责排版。
 *
 * beta24：外壳换成 [KsuPage]（= KSU 的 AboutMiuix 结构）。
 * 之前这页自己拼 Scaffold + verticalScroll + expandable，导致两个老毛病：
 *  - 大标题不会随滚动变小（KSU 的大标题是列表第一个 item，不是顶栏自带的）；
 *  - 不滚动也能看到玻璃带（自造的 backgroundAlpha 判定跟滚动进度对不上）。
 * 现在大标题交给骨架，正文只负责一段段排版。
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
        item(key = "body") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            ) {
                doc.sections.forEachIndexed { index, section ->
                    if (index > 0) Spacer(Modifier.height(20.dp))
                    Text(
                        section.heading,
                        style = MiuixTheme.textStyles.title4,
                        color = MiuixTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(7.dp))
                    /* 正文按换行拆段：编号条目各自成段，段间留 8dp */
                    section.body.split("\n")
                        .filter { it.isNotBlank() }
                        .forEachIndexed { i, para ->
                            if (i > 0) Spacer(Modifier.height(8.dp))
                            Text(
                                para.trim(),
                                style = MiuixTheme.textStyles.body1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                        }
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    "有疑问或要求删除数据，可在酷安私信 @翰德姆。",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.7f)
                )
                Spacer(Modifier.height(28.dp))
            }
        }
    }
}
