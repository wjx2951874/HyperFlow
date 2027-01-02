package com.demu.activation

import android.content.Context

/**
 * 协议同意状态。
 *
 * 版本不再是一个常量：传 [AgreementSpec.version] 进来，它等于「文本指纹」——
 * 文案改一个字指纹就变，自然会重新征求同意，不用谁记得去手改版本号；
 * 后台想强制重签，就给 `agreement_version`，那份显式值会顶掉指纹。
 */
object DemuAgreement {

    private const val PREFS = "demu_activation"
    private const val KEY = "agreement_version"

    fun agreedVersion(context: Context): String? = prefs(context).getString(KEY, null)

    fun hasAgreed(context: Context, version: String): Boolean =
        version.isNotBlank() && agreedVersion(context) == version

    fun record(context: Context, version: String) {
        prefs(context).edit().putString(KEY, version).apply()
    }

    fun clear(context: Context) {
        prefs(context).edit().remove(KEY).apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
