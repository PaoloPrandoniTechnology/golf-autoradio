package org.prandoni.autoradio

import org.junit.Assert.*
import org.junit.Test

class VideoTest {
    private fun blocco(vararg nal: Int) = byteArrayOf(1, 0) + nal.flatMap { listOf<Byte>(0, 0, 0, 1, it.toByte(), 0x55, 0x66) }

    @Test fun `si riconosce il fotogramma da cui ripartire`() {
        assertTrue(chiave(blocco(0x67, 0x68, 0x65)))        // SPS, PPS, IDR: con i parametri davanti
        assertTrue(chiave(blocco(0x09, 0x65)))              // delimitatore, poi IDR
        assertFalse(chiave(blocco(0x41)))                   // fotogramma che dipende dal precedente
        assertFalse(chiave(blocco(0x06, 0x41, 0x65)))       // la prima fetta non è IDR
        assertFalse(chiave(byteArrayOf(1, 0, 0, 0)))
    }
}
