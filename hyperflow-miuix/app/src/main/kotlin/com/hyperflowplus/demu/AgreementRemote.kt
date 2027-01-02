package com.hyperflowplus.demu

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * 协议正文的远程版本。
 *
 * 为什么协议不跟着发版走：一句话写错、法规变了、加了个功能要补一句，每次都出一个新包太笨。
 * 正文放到后台，App 拉下来渲染就行。
 *
 * 但"同意过哪一版"不能也跟着远程走 —— 版本号要是后台给的，后台一改就能把所有人悄悄打回未同意、
 * 或者反过来让没读过新文本的人算已同意。所以判定改成**文本指纹**：后台保存时算一份 SHA-256 前 8 字节，
 * 客户端把这串 hash 存成本地"已同意"标记。文本一改 hash 就变，用户自然被要求重读；没改就一直有效。
 *
 * 防线：
 *  - 只认结构完整的文本（至少 3 章、日期形如 2026-01-01），残缺报文一律退回内置文本；
 *  - 拉取失败不覆盖已有缓存，也不清同意标记（不然飞机上打开一次就被打回引导页）；
 *  - 内置文本永远是兜底：远程拿不到时，协议页照样能完整显示。
 */
object AgreementRemote {

    private const val ENDPOINT = "https://admin.handemu.com/api/agreement"
    private const val PREF = "hf_agreement_remote"
    private const val KEY_DOC = "doc"
    private const val KEY_HASH = "hash"

    /** 远程文本的指纹；本地没有远程文本时为空 */
    fun remoteHash(ctx: Context): String =
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY_HASH, "").orEmpty()

    /** 远程正文；没有或坏了返回 null */
    fun cached(ctx: Context): AgreementDoc? {
        val raw = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY_DOC, null)
            ?: return null
        return parse(raw)
    }

    /**
     * 现在该显示、以及该拿来判"同意了没"的那份文本：
     * 有远程就用远程，没有就用内置。
     */
    fun current(ctx: Context): AgreementDoc = cached(ctx) ?: HyperFlowAgreement.doc

    /**
     * 当前这份文本的身份标记。
     * 远程与内置统一成 `h:<hash>`：内置那份的 hash 是 BUNDLED_HASH，
     * 与后台当前文本一致时两边相同，离线装完联网也不会被要求再同意一次。
     * 这里刻意不含版本号语义，只有"这份字"的指纹。
     */
    fun mark(ctx: Context): String {
        val h = remoteHash(ctx)
        return if (h.isNotBlank()) "h:$h" else "h:${HyperFlowAgreement.BUNDLED_HASH}"
    }

    /** 拉一次并落缓存。成功返回解析结果，失败返回 null（不动已有缓存） */
    fun refresh(ctx: Context): AgreementDoc? {
        val raw = runCatching { fetch() }.getOrNull() ?: return null
        val doc = parse(raw) ?: return null
        val hash = runCatching { JSONObject(raw).optString("hash") }.getOrNull().orEmpty()
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
            .putString(KEY_DOC, raw)
            .putString(KEY_HASH, hash)
            .apply()
        return doc
    }

    private fun fetch(): String {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 8000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode !in 200..299) error("http ${conn.responseCode}")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * 解析并校验。任何一条不满足就当没拉到 —— 宁可显示内置文本，也不要半份协议。
     */
    private fun parse(raw: String): AgreementDoc? {
        val o = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        if (!o.optBoolean("ok") || !o.optBoolean("remote")) return null
        val date = o.optString("date").trim()
        if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(date)) return null
        val arr: JSONArray = o.optJSONArray("sections") ?: return null
        if (arr.length() < 3) return null
        val sections = ArrayList<AgreementSection>(arr.length())
        for (i in 0 until arr.length()) {
            val s = arr.optJSONObject(i) ?: continue
            val h = s.optString("heading").trim()
            val b = s.optString("body").trim()
            // 标题和正文都空的一章直接丢；全空了下面会判成不合格
            if (h.isNotEmpty() && b.isNotEmpty()) sections.add(AgreementSection(h, b))
        }
        if (sections.size < 3) return null
        return AgreementDoc(
            // version 字段在这里装的是文本指纹，只用于展示/比对，不是"1.2 版"那种语义
            version = o.optString("hash").trim(),
            date = date,
            title = HyperFlowAgreement.doc.title,
            sections = sections,
        )
    }
}
