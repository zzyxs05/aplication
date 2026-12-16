package com.app.treasuremap

import com.app.treasuremap.contract.UserIdRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class UserIdRulesTest {

    @Test
    fun validIds_pass() {
        assertNull(UserIdRules.validate("abc123"))
        assertNull(UserIdRules.validate("a12345"))
        assertNull(UserIdRules.validate("abc-12_3"))
        assertNull(UserIdRules.validate("z9_-0a"))
    }

    @Test
    fun surroundingWhitespace_isTrimmed() {
        assertNull(UserIdRules.validate("  abc123  "))
    }

    @Test
    fun lengthBoundaries_areSixToTwentyFive() {
        assertNull(UserIdRules.validate("a" + "b".repeat(5)))       // 6: ok
        assertNull(UserIdRules.validate("a" + "b".repeat(24)))      // 25: ok
        assertNotNull(UserIdRules.validate("a" + "b".repeat(4)))    // 5: too short
        assertNotNull(UserIdRules.validate("a" + "b".repeat(25)))   // 26: too long
    }

    @Test
    fun mustStartWithLowercaseLetter() {
        assertNotNull(UserIdRules.validate("Abc123"))
        assertNotNull(UserIdRules.validate("1abcde"))
        assertNotNull(UserIdRules.validate("-abcde"))
    }

    @Test
    fun rejectsSpacesOrUnsupportedSymbols() {
        assertNotNull(UserIdRules.validate("abc 123"))
        assertNotNull(UserIdRules.validate("abc@123"))
        assertNotNull(UserIdRules.validate("abc中文12"))
    }

    @Test
    fun blank_isRejected() {
        assertNotNull(UserIdRules.validate(""))
        assertNotNull(UserIdRules.validate("   "))
    }

    @Test
    fun lengthErrorMessages_matchConstants() {
        assertEquals("ID 至少 ${UserIdRules.MIN_LEN} 个字符", UserIdRules.validate("ab"))
        assertEquals("ID 最多 ${UserIdRules.MAX_LEN} 个字符", UserIdRules.validate("a" + "b".repeat(25)))
    }
}
