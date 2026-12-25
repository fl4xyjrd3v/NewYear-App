package com.flaxbytz.newyear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoticesTest {
    private val notices = (0 until Notices.COUNT).map { Notices.notice(it, "Ani", 2027) }

    private fun state(index: Int) = Notices.State(index, "Ani", 2027)

    private fun keys(state: Notices.State) = Notices.visibleActions(state).map { it.key }

    @Test
    fun hasNineteenNoticesWithAtMostThreeButtons() {
        assertEquals(19, notices.size)
        assertTrue(notices.all { it.actions.size <= 3 })
    }

    @Test
    fun everyPressedButtonDisappears() {
        notices.forEachIndexed { index, notice ->
            notice.actions.filter { it.kind != Notices.Kind.REPLY }.forEach { action ->
                val next = Notices.press(state(index), action.key) ?: return@forEach
                assertFalse(action.key, action.key in keys(next))
            }
        }
    }

    @Test
    fun replyButtonDisappearsAfterThreeReplies() {
        notices.forEachIndexed { index, notice ->
            if (notice.actions.none { it.kind == Notices.Kind.REPLY }) return@forEachIndexed
            var current = state(index)
            repeat(Notices.MAX_REPLIES) { number ->
                assertTrue("reply" in keys(current))
                current = Notices.press(current, "reply", "halo $number")!!
            }
            assertEquals(3, current.replies.size)
            assertFalse("reply" in keys(current))
        }
    }

    @Test
    fun blankReplyIsIgnored() {
        assertEquals(state(3), Notices.press(state(3), "reply", "   "))
    }

    @Test
    fun skipAdAnswerDependsOnWatching() {
        assertEquals(listOf("Belum nonton, skip apanya?"), Notices.press(state(11), "yt_skip")!!.lines)
        val watched = Notices.press(state(11), "yt_watch")!!
        assertEquals("Tidak bisa dilewati", Notices.press(watched, "yt_skip")!!.lines.last())
    }

    @Test
    fun rejectingRemovesTheNotification() {
        assertNull(Notices.press(state(8), "fb_reject"))
        assertNull(Notices.press(state(13), "rb_later"))
        assertNull(Notices.press(state(14), "sh_payday"))
    }

    @Test
    fun ntpTimestampConvertsToUnixMillis() {
        // 2_208_988_801,5 detik sejak 1900 = 1,5 detik sejak 1970.
        val seconds = 2_208_988_801L
        val buffer = ByteArray(8)
        for (i in 0 until 4) buffer[i] = (seconds shr (24 - 8 * i)).toByte()
        buffer[4] = 0x80.toByte()
        assertEquals(1_500L, ServerTime.ntpMillis(buffer, 0))
    }
}
