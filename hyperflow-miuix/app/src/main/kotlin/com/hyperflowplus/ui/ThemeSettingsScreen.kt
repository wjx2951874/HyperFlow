package com.hyperflowplus.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hyperflowplus.Config
import com.hyperflowplus.HFState
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference

/**
 * 主题与显示设置。
 *
 * beta24：外壳换成 [KsuPage]（KSU AboutMiuix 结构），原来那根自己写的
 * "← + 手搓标题" 返回栏删掉 —— 全 App 的返回键统一成顶栏里那个圆形玻璃箭头。
 * 行一律用官方 preference（ArrowPreference / SwitchPreference）。
 *
 * - 深色模式：跟随系统 / 浅色 / 深色（点一下循环切）
 * - 悬浮导航栏
 * - 液态玻璃（仅悬浮开启时显示）
 */
@Composable
fun ThemeSettingsScreen(state: HFState, onBack: () -> Unit, modifier: Modifier = Modifier) {
    // 深色模式：system/light/dark
    var themeMode by remember { mutableStateOf(state.themeMode) }

    KsuPage(
        title = "主题与显示",
        onBack = onBack,
        modifier = modifier,
        subtitle = "外观、导航栏与玻璃效果",
    ) {
        item(key = "appearanceTitle") { SmallTitle("外观") }
        item(key = "appearance") {
            Card(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Column {
                    ArrowPreference(
                        title = "深色模式",
                        summary = when (themeMode) {
                            "light" -> "浅色"
                            "dark" -> "深色"
                            else -> "跟随系统"
                        },
                        onClick = {
                            // 循环切换：system → light → dark → system
                            themeMode = when (themeMode) {
                                "system" -> "light"
                                "light" -> "dark"
                                else -> "system"
                            }
                            state.setString("theme_mode", themeMode)
                        }
                    )

                    SwitchPreference(
                        title = "悬浮导航栏",
                        summary = if (state.navFloat) "已开启悬浮导航栏" else "关闭后使用系统导航栏",
                        checked = state.navFloat,
                        onCheckedChange = { state.set(Config.KEY_NAV_FLOAT, it) }
                    )

                    if (state.navFloat) {
                        SwitchPreference(
                            title = "液态玻璃",
                            summary = if (state.glassEffect) "已开启系统级液态玻璃" else "关闭后使用系统默认外观",
                            checked = state.glassEffect,
                            onCheckedChange = { state.set(Config.KEY_GLASS, it) }
                        )
                    }
                }
            }
        }
    }
}
