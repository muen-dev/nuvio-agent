package com.nuvio.tv.core.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentKeysTest {
    @Test fun `keys are long, readable and never repeat`() {
        val keys = List(200) { AgentKeys.generate() }
        assertTrue(keys.all { Regex("([A-HJKMNP-Z2-9]{4}-){4}[A-HJKMNP-Z2-9]{4}").matches(it) })
        assertEquals(200, keys.toSet().size)
    }

    @Test fun `a typed key works without dashes and in lower case`() {
        val key = "ABCD-EFGH-JKMN-PQRS-2345"
        assertTrue(AgentKeys.matches("abcdefghjkmnpqrs2345", key))
        assertTrue(AgentKeys.matches(key, key))
        assertFalse(AgentKeys.matches("ABCD-EFGH-JKMN-PQRS-2346", key))
    }

    @Test fun `a blank key never opens the API`() {
        assertFalse(AgentKeys.matches("", ""))
        assertFalse(AgentKeys.matches("---", "---"))
        assertFalse(AgentKeys.same("", ""))
        assertFalse(AgentKeys.same("anything", ""))
    }

    @Test fun `the pairing page holds no key and keeps it out of requests`() {
        val key = "ABCD-EFGH-JKMN-PQRS-2345"
        assertFalse(AgentPairPage.HTML.contains(key))
        // Browsers never send what follows the "#".
        assertEquals("http://192.0.2.1:8899/pair", AgentPairPage.url("192.0.2.1", 8899, key).substringBefore('#'))
    }
}
