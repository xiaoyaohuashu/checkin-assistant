package com.checkinassistant.domain

import org.junit.Assert.assertEquals
import org.junit.Test

/** v2.2.31：全屏提醒被关时的提示规则 + ColorOS 判断。 */
class FullscreenPromptRulesTest {
    @Test fun granted_neverPrompts() {
        assertEquals(false, FullscreenPromptRules.shouldPrompt(granted = true, snoozedVersionCode = 0L, currentVersionCode = 54L))
        assertEquals(false, FullscreenPromptRules.shouldPrompt(granted = true, snoozedVersionCode = 54L, currentVersionCode = 54L))
    }

    @Test fun notGranted_neverSnoozed_prompts() {
        assertEquals(true, FullscreenPromptRules.shouldPrompt(granted = false, snoozedVersionCode = 0L, currentVersionCode = 54L))
    }

    @Test fun notGranted_snoozedThisVersion_doesNotPrompt() {
        assertEquals(false, FullscreenPromptRules.shouldPrompt(granted = false, snoozedVersionCode = 54L, currentVersionCode = 54L))
    }

    @Test fun notGranted_snoozedOlderVersion_promptsAgain() {
        assertEquals(true, FullscreenPromptRules.shouldPrompt(granted = false, snoozedVersionCode = 53L, currentVersionCode = 54L))
    }

    @Test fun notGranted_rolledBack_promptsAgain() {
        assertEquals(true, FullscreenPromptRules.shouldPrompt(granted = false, snoozedVersionCode = 55L, currentVersionCode = 54L))
    }

    @Test fun colorOs_oppoAndOnePlusOnly() {
        assertEquals(true, FullscreenPromptRules.isColorOs("OPPO", "OPPO"))
        assertEquals(true, FullscreenPromptRules.isColorOs("OnePlus", "OnePlus"))
        assertEquals(true, FullscreenPromptRules.isColorOs("OnePlus", "oneplus"))
        assertEquals(false, FullscreenPromptRules.isColorOs("realme", "realme"))
        assertEquals(false, FullscreenPromptRules.isColorOs("Xiaomi", "Redmi"))
        assertEquals(false, FullscreenPromptRules.isColorOs(null, null))
    }
}
