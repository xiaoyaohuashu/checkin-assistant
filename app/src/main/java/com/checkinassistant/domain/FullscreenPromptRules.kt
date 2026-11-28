package com.checkinassistant.domain

/**
 * v2.2.31：「全屏提醒」被关时要不要弹提醒，以及是不是 ColorOS（OPPO / 一加）。纯函数，JVM 单测。
 *
 * 规则：没开就提醒；用户在这一版点过「以后再说」（记下的版本号 == 当前版本号）就不再弹。
 * 用 != 而不是 <：回滚到旧版本时也重新提醒。
 */
internal object FullscreenPromptRules {
    fun shouldPrompt(granted: Boolean, snoozedVersionCode: Long, currentVersionCode: Long): Boolean =
        !granted && snoozedVersionCode != currentVersionCode

    /** 和权限页原有判断同一口径（manufacturer + brand 小写后包含 oppo / oneplus），不含 realme。 */
    fun isColorOs(manufacturer: String?, brand: String?): Boolean {
        val v = (manufacturer.orEmpty() + brand.orEmpty()).lowercase()
        return v.contains("oppo") || v.contains("oneplus")
    }
}
