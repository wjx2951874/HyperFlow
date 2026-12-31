package com.hyperflowplus.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyperflowplus.demu.AgreementDoc
import com.hyperflowplus.demu.HyperFlowAgreement
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

/**
 * 用户协议与隐私政策 · 全文页。
 *
 * 同一份文本用在两处：引导页里点「查看完整协议」，以及「设置 → 关于 → 用户协议」随时回看。
 * 文本唯一来源是 [HyperFlowAgreement.doc]，本页只负责排版。
 *
 * 排版口径（1.2.0 修订）：
 *  - 顶栏只放短标题「用户协议」。Miuix 顶栏是大标题样式，把完整协议名塞进去在系统字号放大后
 *    会折成两行、占掉半屏，之前就是这个观感。
 *  - 全文文档头（完整标题 + 版本 + 生效日期）画在正文里，字号收在 22sp，一行放得下。
 *  - 章节合并进同一张卡，章与章之间用留白分隔，而不是一章一张卡碎成一堆方块。
 *  - 正文按 \n 拆段逐段渲染，1.1/1.2/1.3 这种编号条目才会彼此分开、读得下去。
 */
@Composable
fun AgreementScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    doc: AgreementDoc = HyperFlowAgreement.doc,
) {
    BackHandler { onBack() }

    /* 与引导页一致：文档页用标准 Miuix 配色，不吃 App 的 AMOLED 纯黑自定义色，
     * 否则顶栏、卡片都会和纯黑背景糊成一片 */
    MiuixTheme(
        colors = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme(),
    ) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = "用户协议",
                color = MiuixTheme.colorScheme.surface,
                titleColor = MiuixTheme.colorScheme.onSurface,
                navigationIcon = { MiuixBackButton(onClick = onBack) }
            )
        }
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MiuixTheme.colorScheme.background)
                .padding(inner)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(16.dp))

            /* 文档头：完整标题 + 版本，对应"我同意的是哪一版" */
            Text(
                doc.title,
                fontSize = 22.sp,
                lineHeight = 30.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "版本 ${doc.version} · 生效日期 ${doc.date}",
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.5f)
            )
            Spacer(Modifier.height(18.dp))

            /* 全文一张卡，章与章之间靠留白分节 */
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 18.dp)) {
                    doc.sections.forEachIndexed { index, section ->
                        if (index > 0) Spacer(Modifier.height(22.dp))
                        Text(
                            section.heading,
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(8.dp))
                        /* 正文按换行拆段：编号条目各自成段，段间留 8dp */
                        section.body.split("\n")
                            .filter { it.isNotBlank() }
                            .forEachIndexed { i, para ->
                                if (i > 0) Spacer(Modifier.height(8.dp))
                                Text(
                                    para.trim(),
                                    fontSize = 13.sp,
                                    lineHeight = 21.sp,
                                    color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.72f)
                                )
                            }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Text(
                "有疑问或要求删除数据，可在酷安私信 @翰德姆。",
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.5f)
            )
            Spacer(Modifier.height(28.dp))
        }
    }
    }
}
