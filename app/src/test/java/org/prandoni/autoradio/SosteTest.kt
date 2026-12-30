package org.prandoni.autoradio

import org.junit.Assert.*
import org.junit.Test

class SosteTest {
    @Test fun `le voci si uniscono senza superare la riga e senza perdersi`() {
        assertEquals(listOf("aa | bb", "cc"), Soste.righe(listOf("aa", "bb", "cc"), 8))
        assertEquals(listOf("12345678", "9 | x"), Soste.righe(listOf("123456789", "x"), 8))
        assertTrue(Soste.righe(emptyList()).isEmpty())
    }

    @Test fun `trova chi chiude le app, non tutto il resto`() {
        for (s in listOf("suspend_kill_whitelist.txt", "setting.duraspeed.enabled", "[persist.acc.signal.status]: [1]", "reglink_autorun_whitelist.txt", "ro.mtk_bg_power_saving_support")) assertTrue(s, Soste.PAROLE.containsMatchIn(s))
        for (s in listOf("accelerometer_rotation", "accessibility_enabled", "ro.serialno", "android_id", "bluetooth_address")) assertFalse(s, Soste.PAROLE.containsMatchIn(s))
    }
}
