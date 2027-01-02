package com.demu.activation

import org.json.JSONArray
import java.security.MessageDigest

/** 协议里的一节：标题 + 正文（正文可以用 \n 分行）。 */
data class AgreementSection(
    val head: String,
    val body: String,
)

/**
 * 一份协议文本。
 *
 * 为什么不在库里写死一份：这套激活页要给 Demu 系列多个应用共用，
 * 而协议是最不可能通用的一环——机型、权限、开源声明、免责范围，每家都不一样。
 * 写死进库，等于每换一个应用都要改库、重编译、重新发版。
 *
 * 所以：文本由接入方传（`DemuActivationScreen(agreement = …)`），
 * 后台可以用 copy 里的 `agreement_title` / `agreement_version` / `agreement_body` 覆盖，
 * 什么都没给就不显示入口——不凭空给别人家的应用摆一份不属于它的条款。
 */
data class AgreementSpec(
    val title: String = "服务条款",
    /** 显式版本：后台/接入方想强制重新确认时才给，平时留空走文本指纹 */
    val declaredVersion: String? = null,
    val sections: List<AgreementSection>,
) {
    /** 文本指纹：改一个字就变，用来判断要不要重新征求同意，省得手改版本号忘掉。 */
    val fingerprint: String = fingerprintOf(title, sections)

    /**
     * 生效版本：显式给了就用显式值（后台/接入方想强制重新确认时用），
     * 否则用文本指纹——文案一改，指纹变了，[DemuAgreement] 就会重新征求同意。
     */
    val version: String = declaredVersion?.takeIf { it.isNotBlank() } ?: fingerprint

    /** 拼成弹窗正文：一节一段，标题单独一行。 */
    fun plainText(): String = sections.joinToString("\n\n") { s ->
        if (s.head.isBlank()) s.body else s.head + "\n" + s.body
    }

    companion object {

        fun fingerprintOf(title: String, sections: List<AgreementSection>): String {
            val raw = buildString {
                append(title)
                sections.forEach {
                    append('\u0001').append(it.head).append('\u0002').append(it.body)
                }
            }
            val d = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
            return d.joinToString("") { "%02x".format(it) }.take(16)
        }

        /**
         * 远端覆盖：copy 里有 `agreement_body` 就用远端的，没有就用接入方传的。
         * 远端格式：`[["一、…","正文"],["二、…","正文"]]`，也兼容 `[{"head":"…","body":"…"}]`。
         */
        fun resolve(copy: Map<String, String>, local: AgreementSpec?): AgreementSpec? {
            val raw = copy["agreement_body"]?.takeIf { it.isNotBlank() } ?: return local
            val parsed = parseSections(raw) ?: return local
            if (parsed.isEmpty()) return local
            val title = copy["agreement_title"]?.takeIf { it.isNotBlank() } ?: local?.title ?: "服务条款"
            val ver = copy["agreement_version"]?.takeIf { it.isNotBlank() }
            return AgreementSpec(title = title, declaredVersion = ver, sections = parsed)
        }

        private fun parseSections(raw: String): List<AgreementSection>? {
            val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return null
            val out = ArrayList<AgreementSection>(arr.length())
            for (i in 0 until arr.length()) {
                val item = arr.optJSONArray(i)
                if (item != null) {
                    val head = item.optString(0).trim()
                    val body = item.optString(1).trim()
                    if (head.isNotEmpty() || body.isNotEmpty()) out.add(AgreementSection(head, body))
                    continue
                }
                val obj = arr.optJSONObject(i) ?: continue
                val head = obj.optString("head").trim().ifBlank { obj.optString("title").trim() }
                val body = obj.optString("body").trim().ifBlank { obj.optString("text").trim() }
                if (head.isNotEmpty() || body.isNotEmpty()) out.add(AgreementSection(head, body))
            }
            return out
        }
    }
}

/**
 * 库内通用模板：只写「激活这件事」本身的共同条款。
 *
 * 刻意不写机型、不写平台名、不写某个具体功能怎么操作——那些是各应用自己的事，
 * 由接入方的 [AgreementSpec] 补上。这里只保证：接入方忘了传、后台也没配时，
 * 页面不会一片空白。
 */
object DefaultAgreement {

    val spec: AgreementSpec = AgreementSpec(
        title = "服务条款",
        sections = listOf(
            AgreementSection(
                "一、定义与协议主体",
                """
                |1.1 本条款系用户与发布者之间，就本应用的使用所订立的协议。
                |1.2 发布者：指通过应用内展示的渠道发布本应用，并负责其适配、打包、分发与运营的自然人。
                |1.3 本应用：指发布者开发并分发的 Android 应用程序，具体功能与适用范围以应用内说明为准。
                |1.4 激活服务：指发布者用于核验账号、签发凭证与下发配置的在线服务。
                |1.5 验证平台：指激活页展示的、用于核验用户身份的第三方平台，具体以一个版本页面展示的为准。
                |1.6 用户：指下载、安装并使用本应用的自然人。
                |1.7 本应用与任何设备厂商、系统厂商、平台方均无隶属关系，非官方产品；相关商标归各自权利人所有。
                """.trimMargin(),
            ),
            AgreementSection(
                "二、条款的接受与生效",
                """
                |2.1 用户在激活页阅读本条款并确认后，本条款即时生效。
                |2.2 用户不接受本条款的，相应功能不可用，本机不留同意记录。
                |2.3 条款生效后持续有效，直至用户撤回同意、卸载本应用，或条款修订后重新征求同意之时。
                """.trimMargin(),
            ),
            AgreementSection(
                "三、适用范围与兼容性",
                """
                |3.1 本应用对机型、系统版本与权限环境有具体要求，具体条件在本应用内说明。
                |3.2 未列入支持范围的机型与系统版本属未验证范围，发布者不对其可用性、稳定性及使用后果承担责任。
                |3.3 发布者可调整适配范围，调整结果以服务端下发的配置及应用内提示为准。
                """.trimMargin(),
            ),
            AgreementSection(
                "四、激活机制与账号绑定",
                """
                |4.1 用户须在激活页提交其在验证平台上的账号，由服务端核验该账号是否满足发布者设定的条件。
                |4.2 用户还须按页面提示，在该账号下完成发布者指定的验证动作（留言或私信），使服务端可核对账号归属。
                |4.3 核验通过后，服务端签发与本人账号及本机设备绑定的凭证；凭证仅限本人使用，不得转借、代激活或转卖。
                |4.4 同一账号同一时间原则上只允许一台设备处于验证流程中，避免多人共用同一账号。
                |4.5 用户应保持其在验证平台上的关注状态与账号状态；不再满足条件时，发布者可依规则停用凭证。
                """.trimMargin(),
            ),
            AgreementSection(
                "五、核验频次与超时",
                """
                |5.1 每次验证有固定的有效时长，超时需重新发起，具体以页面倒计时为准。
                |5.2 为避免滥用，服务端可对验证请求做频率限制；触发限制时需等待一段时间再试。
                |5.3 因验证平台接口异常导致无法核对的，按「暂不可用」处理，不计为用户未通过。
                """.trimMargin(),
            ),
            AgreementSection(
                "六、使用规范",
                """
                |6.1 不得利用本应用从事违反法律法规、侵害他人权益或破坏设备与数据安全的行为。
                |6.2 不得对本应用进行反向工程、二次打包、修改校验逻辑或绕过激活后分发。
                |6.3 不得使用他人账号、购买或出售激活凭证，不得以自动化手段批量完成验证。
                |6.4 违反上述规范的，发布者可停用其凭证，并不再提供后续支持。
                """.trimMargin(),
            ),
            AgreementSection(
                "七、信息收集范围与收集时点",
                """
                |7.1 激活过程中，服务端会记录验证平台账号标识、设备标识、应用版本、请求时间与核验结果。
                |7.2 收集时点限于：发起激活、提交验证、核验结果回写、凭证校验与异常上报。
                |7.3 上述信息用于身份核验、凭证签发、防止共用与滥用、排查故障，不用于与本应用无关的用途。
                """.trimMargin(),
            ),
            AgreementSection(
                "八、个人信息处理规则",
                """
                |8.1 发布者按最小必要原则处理上述信息，不收集与应用功能无关的个人信息。
                |8.2 信息在境内服务器存储与处理，保存期限为实现上述目的所必需的最短时间。
                |8.3 除法律法规要求或用户另行同意外，不向第三方提供上述信息。
                |8.4 用户可要求查询、更正或删除与其账号相关的记录；删除后相应凭证同时失效。
                """.trimMargin(),
            ),
            AgreementSection(
                "九、设备标识信息",
                """
                |9.1 为实现设备绑定与防止共用，服务端会记录应用可获取的设备标识信息。
                |9.2 该信息仅用于绑定校验与风控判断，不与广告、画像或跨应用追踪关联。
                """.trimMargin(),
            ),
            AgreementSection(
                "十、未成年人保护",
                """
                |10.1 未满十八周岁的用户应在监护人陪同与同意下使用本应用。
                |10.2 涉及设备权限或数据操作的功能，监护人应充分了解其影响后再决定是否使用。
                """.trimMargin(),
            ),
            AgreementSection(
                "十一、知识产权与开源声明",
                """
                |11.1 本应用的界面、文案与自有代码的权利归发布者所有。
                |11.2 本应用使用的开源组件遵循各自许可证，具体声明在应用内或项目仓库中列出。
                |11.3 用户不得删除或修改应用内的权利声明与开源声明。
                """.trimMargin(),
            ),
            AgreementSection(
                "十二、免责与责任限制",
                """
                |12.1 本应用按「现状」提供，发布者不对特定用途的适用性作出保证。
                |12.2 因用户操作不当、系统升级、第三方服务变更或不可抗力造成的损失，发布者不承担责任。
                |12.3 涉及数据或设备操作的功能存在风险，用户应在理解风险并自行备份后使用。
                """.trimMargin(),
            ),
            AgreementSection(
                "十三、条款变更、法律适用与争议解决",
                """
                |13.1 发布者可修订本条款，修订后将在本应用内重新征求同意；不同意的，相应功能不可用。
                |13.2 本条款适用中华人民共和国法律（不含香港特别行政区、澳门特别行政区及台湾地区法律）。
                |13.3 因本条款产生的争议，双方应友好协商；协商不成的，任一方可向发布者经常居所地有管辖权的人民法院提起诉讼。
                |13.4 本条款部分条款无效，不影响其余条款的效力。
                """.trimMargin(),
            ),
        ),
    )
}
