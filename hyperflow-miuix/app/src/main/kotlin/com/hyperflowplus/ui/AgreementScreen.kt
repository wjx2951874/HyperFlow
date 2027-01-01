package com.hyperflowplus.ui

import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.glass.GlassIconButton
import androidx.compose.ui.input.nestedscroll.nestedScroll
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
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
import androidx.compose.foundation.layout.size
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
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
    /* 1.2.0-beta10：完全照 KernelSU 二级页（AboutMiuix）的写法重做顶栏。
     *
     * 之前那片"白框"的根因是 GlassTopAppBar 的 backgroundAlpha 默认 1f ——
     * 它在页面没滚动时也会画一条实心色带。KSU 的做法是 backgroundAlpha 随滚动 0→1：
     * 未滚动时色带完全透明（顶栏只剩返回键悬在页面上），滚动后内容钻进顶栏才出现
     * 模糊玻璃。这就是"第二页那种形式"。
     *
     * backdrop 用 rememberLayerBackdrop(backgroundColor = 页面底色)，
     * 与 KSU 的 rememberBlurBackdrop 等价，不需要手动 scrollTick 重录。 */
    val topAppBarScrollBehavior = MiuixScrollBehavior()
    val glassBackdrop = rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.surface)
    val pageScroll = rememberScrollState()
    val isScrolled = pageScroll.canScrollBackward

    /* 背景跟随 App 主题（AMOLED 即纯黑）。长文页不再用大色块卡片包全文：
     * 一块浅灰/深灰压在纯色底上，无论浅色还是纯黑下都显得突兀，正文直接排在背景上更干净 */
    Scaffold(
        modifier = modifier.fillMaxSize(),
        // 底色跟 KSU 二级页一致用 surface（深色下是 #1A1A1A，不是纯黑的 background）
        containerColor = MiuixTheme.colorScheme.surface,
        /* 关键：顶栏（GlassTopAppBar）默认自己加状态栏 padding，Scaffold 若再按默认
         * contentWindowInsets 给内容加一次 systemBars，顶部就会多出一整段空白。
         * KSU 二级页就是这么写的：只保留水平方向，垂直交给顶栏。 */
        contentWindowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal),
        topBar = {
            /* 顶栏必须挂标题：未滚动时顶栏背景是全透明的（KSU 写法），
             * 若标题留空，返回键旁边到正文之间就是一整条空白。挂「用户协议」占位后不再空。 */
            GlassTopAppBar(
                title = "用户协议",
                backdrop = glassBackdrop,
                progressiveBlur = true,
                expandable = false,
                scrollBehavior = topAppBarScrollBehavior,
                // 未滚动 0（无白带），滚动后 1（出现模糊玻璃）—— 与 KSU 一致
                backgroundAlpha = { if (isScrolled) 1f else 0f },
                navigationIcon = {
                    // KSU 二级页同款：圆形玻璃底 + ChevronBackward 尖角箭头（28dp）
                    GlassIconButton(onClick = onBack) {
                        Icon(
                            imageVector = MiuixIcons.ChevronBackward,
                            contentDescription = "返回",
                            modifier = Modifier.size(28.dp)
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
                .background(MiuixTheme.colorScheme.surface)
                .padding(inner)
                .nestedScroll(topAppBarScrollBehavior.nestedScrollConnection)
                .verticalScroll(pageScroll)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(4.dp))

            /* 文档头：完整标题 + 版本，对应"我同意的是哪一版" */
            Text(
                doc.title,
                style = MiuixTheme.textStyles.title2,
                color = MiuixTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "版本 ${doc.version} · 生效日期 ${doc.date}",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.7f)
            )
            Spacer(Modifier.height(18.dp))

            /* 全文直接排版，章与章之间靠留白分节。
             * 字号字重一律走 MiuixTheme.textStyles（之前硬编码 22/15/13sp，
             * 不跟主题字阶，中文读起来发干、也不随系统字体缩放）。
             * 正文用 onSurface 实色而不是压 alpha —— 深色主题下压 alpha 会发灰发闷。 */
            Column {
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
