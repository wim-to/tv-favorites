package to.wim.tvfavorites.logic

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MembershipTest {
    private class Refused : Exception("PERMISSION_DENIED")

    private val isRefusal: (Throwable) -> Boolean = { it is Refused }

    private fun failure(block: suspend () -> Unit): Throwable? = runBlocking { runCatching { block() }.exceptionOrNull() }

    @Test
    fun `a first join only writes the record`() {
        var asked = false
        val error =
            failure {
                Membership.join(
                    write = {},
                    refused = isRefusal,
                    isMember = {
                        asked = true
                        true
                    },
                )
            }
        assertEquals(null, error)
        assertTrue(!asked)
    }

    @Test
    fun `a join that stopped halfway counts as joined the second time`() {
        val error = failure { Membership.join(write = { throw Refused() }, refused = isRefusal, isMember = { true }) }
        assertEquals(null, error)
    }

    @Test
    fun `a wrong code is still refused`() {
        val refusal = Refused()
        assertSame(refusal, failure { Membership.join(write = { throw refusal }, refused = isRefusal, isMember = { false }) })
        // Someone who is no member can't read the record: the first refusal is the one reported.
        assertSame(refusal, failure { Membership.join(write = { throw refusal }, refused = isRefusal, isMember = { throw Refused() }) })
    }

    @Test
    fun `another error is not taken for a membership`() {
        val offline = IllegalStateException("offline")
        var asked = false
        val error =
            failure {
                Membership.join(
                    write = { throw offline },
                    refused = isRefusal,
                    isMember = {
                        asked = true
                        true
                    },
                )
            }
        assertSame(offline, error)
        assertTrue(!asked)
    }
}
