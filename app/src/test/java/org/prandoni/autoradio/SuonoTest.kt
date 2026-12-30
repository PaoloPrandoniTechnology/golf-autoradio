package org.prandoni.autoradio

import org.junit.Assert.*
import org.junit.Test

class SuonoTest {
    @Test fun `la scorta cresce a ogni salto, fino a poco piu di un secondo`() {
        val s = Scorta(); val p = s.pezzi
        s.salto(); assertEquals(p + 8, s.pezzi); repeat(50) { s.salto() }; assertEquals(56, s.pezzi); assertEquals(51, s.salti)
    }

    @Test fun `si salta solo quello che non e mai servito`() {
        val s = Scorta(16)
        repeat(469) { assertEquals(0, s.troppi(if (it == 100) 20 else 60)) }
        assertEquals(4, s.troppi(60))                                   // il minimo e 20: ne bastano 16
        repeat(469) { assertEquals(0, s.troppi(10)) }; assertEquals(0, s.troppi(10))
    }

    @Test fun `il registro conta, tiene il peggio e riparte`() {
        Registro.eco(10.0); Registro.eco(90.0); Registro.fotogramma(16.0); Registro.fotogramma(80.0)
        val v = Registro.javaClass.getDeclaredField("v").apply { isAccessible = true }.get(null) as Map<*, *>
        assertEquals(mapOf("eco_n" to 2.0, "eco_somma" to 100.0, "eco_max" to 90.0, "ui_n" to 2.0, "ui_lenti" to 1.0, "ui_max" to 80.0), v)
    }

    @Test fun `la sfumatura parte dal primo e arriva al secondo`() {
        val b = ShortArray(2048) { -1000 }; sfuma(ShortArray(2048) { 1000 }, b)
        assertEquals(1000, b[0].toInt()); assertTrue(b[2047] < -990); for (i in 2 until 2048) assertTrue(b[i] <= b[i - 2])
    }
}
