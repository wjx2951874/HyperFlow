package com.hyperflowplus.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 贡献者条目。
 *
 * 名单放在这里，加人只改这一个文件：填 name / handle / url / contribution 四段就行，
 * 页面会自动出现在列表里，点进去就是这个人的说明 + 打开主页。
 */
data class Contributor(
    val name: String,
    /** 平台账号，例如 "酷安 @xxxx" */
    val handle: String,
    /** 主页地址，点了直接跳 */
    val url: String,
    /** 具体做了什么：提了哪条问题、推动了哪个改动 */
    val contribution: String,
)

/**
 * 贡献名单。
 *
 * 名单目前是空的 —— 不编人名。列表为空时页面给一条引导 + 一个反馈入口，
 * 往里加人只改 [CONTRIBUTORS]。
 */
val CONTRIBUTORS: List<Contributor> = emptyList()

private const val COOLAPK_URL = "https://www.coolapk.com/u/4112338"

/**
 * 贡献名单页（beta33）。
 *
 * 设置里原来的"开放源代码许可"入口撤掉了（项目准备闭源），换成这一页：
 * 谁帮这个模块挑过毛病、提过建议，点进去能看到他具体做了什么，也能直接去主页。
 */
@Composable
fun ContributorsScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var selected by remember { mutableStateOf<Contributor?>(null) }

    KsuPage(
        title = "贡献名单",
        onBack = onBack,
        modifier = modifier,
        largeTitle = "贡献名单",
        subtitle = "挑过毛病、提过建议的人",
    ) {
        if (CONTRIBUTORS.isEmpty()) {
            item(key = "empty") {
                Card(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "名单还在整理",
                            style = MiuixTheme.textStyles.title4,
                            color = MiuixTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "这个模块的很多细节都是被用出来才改的：说不清哪里别扭、点着没反应、" +
                                "该转的地方不转。有想说的直接来找我，被采纳的会记在这页。",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = {
                                runCatching {
                                    ctx.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(COOLAPK_URL))
                                    )
                                }
                            },
                            colors = ButtonDefaults.buttonColorsPrimary()
                        ) {
                            Text("去酷安找我")
                        }
                    }
                }
            }
        } else {
            item(key = "group") { SmallTitle("这些人") }
            item(key = "list") {
                Card(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Column {
                        CONTRIBUTORS.forEach { c ->
                            ArrowPreference(
                                title = c.name,
                                summary = c.handle,
                                onClick = { selected = c }
                            )
                        }
                    }
                }
            }
            item(key = "tail") {
                Text(
                    "点进去看他具体做了什么，也能直接打开主页。",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.8f),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                )
            }
        }
    }

    selected?.let { c ->
        HyperDialog(
            show = true,
            title = c.name,
            summary = c.handle,
            onDismiss = { selected = null }
        ) {
            Text(
                c.contribution,
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.85f)
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    runCatching {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(c.url)))
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColorsPrimary()
            ) {
                Text("打开主页")
            }
        }
    }
}
