package id.shinlaunch.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceFormatTest {
    @Test fun smallValuesStayInBytes() {
        assertEquals("0 B", DeviceFormat.bytes(0))
        assertEquals("1023 B", DeviceFormat.bytes(1023))
        assertEquals("0 B", DeviceFormat.bytes(-5))
    }

    @Test fun largerValuesUseOneDecimalWithIndonesianComma() {
        assertEquals("1,0 KB", DeviceFormat.bytes(1024))
        assertEquals("1,5 GB", DeviceFormat.bytes(1536L * 1024 * 1024))
        assertEquals("5,0 TB", DeviceFormat.bytes(5L * 1024 * 1024 * 1024 * 1024))
    }

    @Test fun panelCardsIncludeNewCardsAndOldSavedOrderGainsThem() {
        val saved = PanelCards.defaults().filter { it.id != CardId.DEVICE && it.id != CardId.CALCULATOR }
        val decoded = PanelCards.decode(PanelCards.encode(saved))
        assertEquals(CardId.values().size, decoded.size)
        assertEquals(true, decoded.any { it.id == CardId.DEVICE })
        assertEquals(true, decoded.any { it.id == CardId.CALCULATOR })
    }
}
