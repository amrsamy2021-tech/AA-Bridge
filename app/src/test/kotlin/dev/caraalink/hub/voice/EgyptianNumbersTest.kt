package dev.caraalink.hub.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EgyptianNumbersTest {

    private fun n(text: String) = EgyptianNumbers.first(text)

    @Test fun digits() {
        assertEquals(500.0, n("ب500")!!, 0.0)
        assertEquals(500.0, n("بـ 500 جنيه")!!, 0.0)
        assertEquals(12.5, n("12.5 لتر")!!, 0.0)
        assertEquals(300.0, n("٣٠٠")!!, 0.0)
    }

    @Test fun words() {
        assertEquals(5.0, n("خمسة")!!, 0.0)
        assertEquals(15.0, n("خمستاشر")!!, 0.0)
        assertEquals(25.0, n("خمسة وعشرين")!!, 0.0)
        assertEquals(500.0, n("خمسميه")!!, 0.0)
        assertEquals(500.0, n("خمس مية")!!, 0.0)
        assertEquals(200.0, n("ميتين")!!, 0.0)
        assertEquals(275.0, n("ميتين وخمسة وسبعين")!!, 0.0)
        assertEquals(350.0, n("بتلتميه وخمسين")!!, 0.0)
        assertEquals(1000.0, n("ألف")!!, 0.0)
        assertEquals(1500.0, n("ألف وخمسميه")!!, 0.0)
        assertEquals(2000.0, n("ألفين")!!, 0.0)
        assertEquals(3000.0, n("تلات تلاف")!!, 0.0)
        assertEquals(20.5, n("عشرين ونص")!!, 0.0)
        assertEquals(100.0, n("مية")!!, 0.0)
    }

    @Test fun none() {
        assertNull(n("سجل بنزين"))
        assertNull(n("ونص"))
    }
}
