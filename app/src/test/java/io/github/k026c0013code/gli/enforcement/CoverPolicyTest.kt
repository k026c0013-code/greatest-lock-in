package io.github.k026c0013code.gli.enforcement

import io.github.k026c0013code.gli.enforcement.standard.CoverPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverPolicyTest {
    private val allowed = setOf("dialer", "clock", "gli")
    private fun input(
        lock: Boolean = true,
        keyguard: Boolean = false,
        safety: Boolean = false,
        suspended: Boolean = false,
        fg: String? = "browser",
    ) = CoverPolicy.Input(lock, keyguard, safety, suspended, fg, allowed)

    @Test fun `covers a blocked app during a lock`() = assertTrue(CoverPolicy.shouldCover(input()))

    @Test fun `never covers outside a lock`() = assertFalse(CoverPolicy.shouldCover(input(lock = false)))

    @Test fun `never covers allowed apps`() {
        for (a in allowed) assertFalse(a, CoverPolicy.shouldCover(input(fg = a)))
    }

    @Test fun `unknown foreground is covered`() = assertTrue(CoverPolicy.shouldCover(input(fg = null)))

    @Test fun `safety conditions always win`() {
        val bools = listOf(true, false)
        for (k in bools) for (s in bools) for (u in bools) for (fg in listOf(null, "browser", "dialer")) {
            val expected = !k && !s && !u && (fg == null || fg !in allowed)
            assertEquals("k=$k s=$s u=$u fg=$fg", expected, CoverPolicy.shouldCover(input(true, k, s, u, fg)))
        }
    }
}
