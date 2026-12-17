package id.shinlaunch.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuickAnswerTest {
    private fun ans(q: String) = QuickAnswer.evaluate(q)?.answer

    @Test fun arithmeticRespectsPrecedenceAndParentheses() {
        assertEquals("14", ans("2+3*4"))
        assertEquals("20", ans("(2+3)*4"))
        assertEquals("1024", ans("2^10"))
        assertEquals("2.5", ans("10/4"))
        assertEquals("3.333333333", ans("10/3"))
        assertEquals("-3", ans("-5+2"))
    }

    @Test fun percentFunctionsAndConstants() {
        assertEquals("20", ans("200*10%"))
        assertEquals("5", ans("sqrt(16)+1"))
        assertEquals("6.283185307", ans("pi*2"))
    }

    @Test fun alternativeSymbolsAndDecimalComma() {
        assertEquals("12", ans("3 x 4"))
        assertEquals("12", ans("3×4"))
        assertEquals("3", ans("1,5*2"))
        assertEquals("0.3", ans("0.1+0.2"))
    }

    @Test fun nonMathAndUnsafeInputGivesNull() {
        assertNull(ans("12"))
        assertNull(ans("abc"))
        assertNull(ans("1/0"))
        assertNull(ans("0812-3456"))
        assertNull(ans("+6281234567"))
        assertNull(ans("2+"))
        assertNull(ans("(2+3"))
        assertNull(ans("sqrt(-4)+1"))
        assertNull(ans("whatsapp"))
    }

    @Test fun unitConversion() {
        assertEquals("3.106855961", ans("5 km to mi"))
        assertEquals("22.04622622", ans("10 kg in lb"))
        assertEquals("1024", ans("1 gb to mb"))
        assertEquals("120", ans("2 jam ke menit"))
        assertEquals("62.13711922", ans("100 km/h to mph"))
    }

    @Test fun temperatureConversion() {
        assertEquals("212", ans("100 c to f"))
        assertEquals("0", ans("32 f ke c"))
        assertEquals("273.15", ans("0 c to k"))
    }

    @Test fun mismatchedUnitsGiveNull() {
        assertNull(ans("5 km to kg"))
        assertNull(ans("5 foo to bar"))
    }

    @Test fun searchEngineBuildsEncodedUrls() {
        assertEquals("https://duckduckgo.com/?q=kopi+susu", SearchEngine.DUCKDUCKGO.urlFor("kopi susu"))
        assertNull(SearchEngine.SYSTEM.urlFor("apa saja"))
    }
}
