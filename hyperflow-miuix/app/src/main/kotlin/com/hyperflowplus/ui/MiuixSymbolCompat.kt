package com.hyperflowplus.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.toImageVector

/**
 * Miuix 0.9.5-rc03 起图标改为可变字体 [VariableSymbol]，不再直接是 ImageVector。
 * 需要 ImageVector 的 API 统一走这里材料化，并 remember 住，避免每次重组重建 path 数据。
 */
@Composable
fun rememberMiuixIcon(symbol: VariableSymbol): ImageVector =
    remember(symbol) { symbol.toImageVector() }
