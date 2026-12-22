package com.bonustrack02.lotterygenerator.notification

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DrawResultMessageTest {
    @Test
    fun acceptsDrawResultData() {
        assertEquals(DrawResultMessage(1250), DrawResultMessage.fromData(mapOf("type" to "draw_result", "round" to "1250")))
    }

    @Test
    fun ignoresOtherMessageTypesAndInvalidRounds() {
        assertNull(DrawResultMessage.fromData(emptyMap()))
        assertNull(DrawResultMessage.fromData(mapOf("type" to "other", "round" to "1250")))
        listOf("0", "-1", "abc", "1.5", "2147483648").forEach { round ->
            assertNull(DrawResultMessage.fromData(mapOf("type" to "draw_result", "round" to round)))
        }
        assertNull(DrawResultMessage.fromData(mapOf("type" to "draw_result")))
    }
}
