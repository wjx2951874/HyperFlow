package com.hyperflowplus.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.glass.GlassIconButton
import androidx.compose.foundation.layout.size
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme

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

    /* 1.2.0：顶栏玻璃化 —— 本页走 Nav 路由/引导页，不在 MainActivity 的 LocalGlassBackdrop
     * provider 范围内，所以自建一层录制（先铺 surface 底色再录内容），供顶栏采样。
     * 这样滚动到顶栏下面时是渐进模糊 + 圆形按钮玻璃底，而不是一块死白。 */
    // 采样层底色用 background（与正文背景一致）——之前用 surface，浅/深色下与页面底色
    // 有细微色差，顶栏那条带会显成一块"白框"。
    val glassSurface = MiuixTheme.colorScheme.background
    val glassBackdrop = rememberLayerBackdrop {
        drawRect(glassSurface)
        drawContent()
    }
    // 关键：backdrop 是离线录制的纹理，内容滚动后不会自动重录。
    // MainActivity/消息页都是靠 scrollTick 驱动重录，这页之前没接，顶栏采样到的永远是
    // 滚动前那张（空白的）纹理 —— 于是"白框一直在"。这里补上同一套驱动。
    val pageScroll = rememberScrollState()
    androidx.compose.runtime.LaunchedEffect(pageScroll) {
        androidx.compose.runtime.snapshotFlow { pageScroll.value }
            .collect { MainHolder.scrollTick++ }
    }

    /* 背景跟随 App 主题（AMOLED 即纯黑）。长文页不再用大色块卡片包全文：
     * 一块浅灰/深灰压在纯色底上，无论浅色还是纯黑下都显得突兀，正文直接排在背景上更干净 */
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            /* 顶栏不再写「用户协议」：正文第一行就是完整标题，再挂一个短标题等于同一句话说两遍，
             * 而且 Miuix 顶栏是粗体大字，压在正文上很突兀。这里只留返回键。 */
            GlassTopAppBar(
                title = "",
                backdrop = glassBackdrop,
                progressiveBlur = true,
                // 1.2.0-beta5：官方文档写明 navigationIcon 必须用 GlassIconButton 包才有玻璃底，
                // 之前传的是普通 IconButton → 只有一根裸箭头、没有圆底。
                // 图标也从细线 MiuixIcons.Back 换成 Material 圆角箭头（视觉更接近系统返回键）。
                navigationIcon = {
                    GlassIconButton(onClick = onBack) {
                        top.yukonga.miuix.kmp.basic.Icon(
                            imageVector = androidx.compose.material.icons.Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "返回",
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            )
        }
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(glassBackdrop)   // 顶栏采样这一层（含滚动内容）
                .background(MiuixTheme.colorScheme.background)
                .padding(inner)
                .verticalScroll(pageScroll)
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

            /* 全文直接排版，章与章之间靠留白分节 */
            Column {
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
