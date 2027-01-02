package com.demu.activation

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest

/**
 * 安装包自检：正式版的签名指纹必须等于调用方传进来的 [expected]。
 *
 * 改包（反编译改代码再重新打包）一定要换一张证书重新签名，指纹随之改变，所以这一步能发现。
 * debug 构建跳过，免得开发时装不上。
 *
 * 每个应用的签名证书不同，所以指纹由宿主调用时传入，
 * 不在库里写死。
 */
object ApkIntegrity {

    fun signatureDigests(context: Context): List<String> {
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val info = pm.getPackageInfo(
            context.packageName,
            if (Build.VERSION.SDK_INT >= 28) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                PackageManager.GET_SIGNATURES
            },
        )
        @Suppress("DEPRECATION")
        val signers: Array<android.content.pm.Signature>? = if (Build.VERSION.SDK_INT >= 28) {
            info.signingInfo?.apkContentsSigners ?: info.signingInfo?.signingCertificateHistory
        } else {
            info.signatures
        }
        return (signers ?: emptyArray()).map { sig ->
            MessageDigest.getInstance("SHA-256")
                .digest(sig.toByteArray())
                .joinToString("") { "%02X".format(it.toInt() and 0xff) }
        }
    }

    fun isRepackaged(context: Context, expected: String): Boolean {
        if (expected.isBlank()) return false
        val debuggable =
            (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (debuggable) return false
        val want = expected.replace(":", "").uppercase()
        return want !in signatureDigests(context)
    }
}
