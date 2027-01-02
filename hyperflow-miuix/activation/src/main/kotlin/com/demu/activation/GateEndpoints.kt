package com.demu.activation

import android.content.Context

/**
 * 闸门入口。
 *
 * 为什么不是写死一个域名：国内手机连香港的 443 会被干扰，有的网络下连一条请求都发不出去
 * （香港那头访问日志一片空白），而同样的地址从机房就完全正常。这种差别只有手机自己知道，
 * 所以这里带上几组候选，按顺序试，谁先给出正常响应就把谁记住，下次优先走它。
 */
object GateEndpoints {

    private const val PREF = "demu_gate"
    private const val KEY = "working_base"

    /**
     * 顺序 = 尝试顺序。
     * 1. 443 主入口：一直用的那个，能用就走它，最快最稳；
     * 2. 2053：同一台香港机器、同一张证书，只是换了非标端口，绕开 443 上那层干扰
     *    （实测从两个不同网络都能通，比 443 更抗干扰）；
     * 3. 上海非标端口：纯 IP 直连，不经过香港，链路最短（需要在安全组放行该端口）。
     */
    val CANDIDATES = listOf(
        "https://bypass.handemu.com",
        "https://bypass.handemu.com:2053",
        "http://122.51.16.195:8101",
    )

    @Volatile
    private var ctx: Context? = null

    /** 最后一次失败的原始原因，出错时直接摆到弹窗里，免得只看到"不可用"三个字 */
    @Volatile
    private var lastError: String? = null

    fun attach(context: Context) {
        ctx = context.applicationContext
    }

    fun order(): List<String> {
        val saved = runCatching {
            ctx?.getSharedPreferences(PREF, Context.MODE_PRIVATE)?.getString(KEY, null)
        }.getOrNull()
        return (listOfNotNull(saved?.takeIf { it.isNotBlank() }) + CANDIDATES).distinct()
    }

    /** 当前生效的入口（还没试出来时就是主入口） */
    fun current(): String = order().first()

    fun remember(base: String) {
        if (base.isBlank()) return
        runCatching {
            ctx?.getSharedPreferences(PREF, Context.MODE_PRIVATE)?.edit()?.putString(KEY, base)?.apply()
        }
    }

    fun noteError(text: String?) {
        if (!text.isNullOrBlank()) lastError = text.take(120)
    }

    /** 一句话的原因，给弹窗用；成功过就不留旧痕迹 */
    fun errorLine(): String? = lastError

    /** 把完整 url 拆成 path（带 query），换入口时只需要换前缀 */
    fun pathOf(url: String): String {
        val u = url.trim()
        val m = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://[^/]+").find(u) ?: return u
        val rest = u.removePrefix(m.value)
        return if (rest.isBlank()) "/" else rest
    }
}
