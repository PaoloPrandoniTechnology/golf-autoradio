package org.prandoni.autoradio

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class MessaggiTest {
    @Test fun `valori vivi, anche con campi vuoti`() {
        val x = Messaggi.vivo(JSONObject("""{"viaggio":true,"v":{"velocita":52.0},"allarmi":["Benzina"],"lim":50,"batt":80,"svolta":{"dir":"LEGG_DESTRA","metri":300}}"""))
        assertEquals(52.0, x.v["velocita"]!!, 0.0); assertEquals(50, x.limite); assertEquals(listOf("Benzina"), x.allarmi); assertEquals(Svolta("LEGG_DESTRA", 300), x.svolta)
        val y = Messaggi.vivo(JSONObject("""{"v":{},"lim":null,"batt":-1,"svolta":{"dir":"ROTONDA","metri":null}}"""))
        assertNull(y.limite); assertNull(y.batteria); assertNull(y.svolta!!.metri); assertFalse(y.viaggio)
        assertNull(Messaggi.vivo(JSONObject("""{"svolta":null}""")).svolta)
        val z = Messaggi.vivo(JSONObject("""{"carica":true,"segnale":3}""")); assertEquals(true, z.carica); assertEquals(3, z.segnale)
        assertNull(y.carica); assertNull(y.segnale)      // telefono con un'app vecchia: niente icone
        assertNull(Messaggi.vivo(JSONObject("""{"segnale":9}""")).segnale)
    }

    @Test fun `la posizione nel brano cammina da sola e si ferma alla fine`() {
        val b = Messaggi.brano(JSONObject("""{"suona":true,"durata":10000,"pos":8000}"""), 1000)
        assertEquals(9000, b.posizione(2000)); assertEquals(10000, b.posizione(9000)); assertEquals(8000, b.copy(suona = false).posizione(9000))
    }

    @Test fun `un elenco negato è diverso da uno vuoto`() {
        assertNull(Messaggi.elenco(JSONObject("""{"p":"a","ok":false,"l":[]}""")).voci)
        assertEquals(0, Messaggi.elenco(JSONObject("""{"p":"a","ok":true,"l":[]}""")).voci!!.size)
    }

    @Test fun `app aperte, e il tempo del viaggio come si legge`() {
        assertEquals(listOf(Aperta(812, "com.waze", "Waze")), Messaggi.aperte(JSONObject("""{"l":[{"id":812,"p":"com.waze","n":"Waze"}]}""")))
        assertEquals("18 min", org.prandoni.autoradio.ui.durata(18.9)); assertEquals("1 h 05", org.prandoni.autoradio.ui.durata(65.0)); assertEquals("–", org.prandoni.autoradio.ui.durata(null))
    }

    @Test fun `il sole è alto a mezzogiorno d'estate e sotto di notte`() {
        assertEquals(71.5, Sole.altezza(1782040320000, 41.9, 12.5), 1.0)      // 21/6/2026 11:12 UTC, mezzogiorno solare a 12,5° est
        assertTrue(Sole.altezza(1797807600000, 41.9, 12.5) < -10)              // 20/12/2026 23:00 UTC
    }

    @Test fun `messaggi incompleti o di un'altra versione non fanno eccezioni`() {
        val vuoto = JSONObject("{}")
        Messaggi.vivo(vuoto); Messaggi.brano(vuoto, 0); Messaggi.elenco(vuoto); Messaggi.info(vuoto); Messaggi.dati(vuoto); Messaggi.rifornimenti(vuoto)
        assertEquals(emptyList<AppTelefono>(), Messaggi.app(JSONObject("""{"l":[{"n":"senza pacchetto"},5]}""")))
        assertEquals(emptyList<Aperta>(), Messaggi.aperte(JSONObject("""{"l":[{"id":3}]}""")))
        assertEquals(listOf(Triple(45.1, 8.2, 0.0)), Messaggi.punti(JSONObject("""{"p":[45.1,8.2,"a",45.2,"b",3]}""")))
        assertEquals(listOf(5L), Messaggi.info(JSONObject("""{"viaggi":[{"fine":1},{"inizio":5,"km":"x"}]}""")).viaggi.map { it.inizio })
        val v = Messaggi.vivo(JSONObject("""{"svolta":"no","allarmi":["Benzina"],"allarmiId":["carburante"]}"""))
        assertNull(v.svolta); assertEquals(setOf("carburante"), v.allarmiId)
        assertEquals(listOf(Pieno(7, 30.5, null, null, null, true, "", false)), Messaggi.rifornimenti(JSONObject("""{"l":[{"litri":2},{"quando":7,"litri":30.5,"euro":null,"pieno":true}]}""")))
    }

    @Test fun `i dati del telefono si aggiungono al saluto senza perderne pezzi`() {
        val d = Messaggi.dati(JSONObject("""{"letti":1000,"guasti":[{"dove":"ABS","codice":"16401","testo":"Sensore","presente":true,"effetto":"ESP spento","cosa":"Officina"}],
            "scadenze":[{"nome":"Bollo","data":"2026-11-20","giorni":-31},{"nome":"Tagliando","km":1200}],"riepilogo":{"settimana":{"km":45.5,"litri":3.2,"euro":12.4}}}"""), Info(app = "2.52", apk = 15))
        assertEquals("2.52", d.app); assertEquals(1000L, d.letti); assertEquals(-31, d.scadenze[0].giorni); assertEquals(1200.0, d.scadenze[1].km!!, 0.0)
        assertEquals(45.5, d.settimana!!.km, 0.0); assertNull(d.mese)
        // il saluto dopo un viaggio non porta la spiegazione dei guasti: resta quella di prima
        val i = Messaggi.info(JSONObject("""{"app":"2.52","apk":15,"guasti":[{"dove":"ABS","codice":"16401","testo":"Sensore","presente":true}]}"""), d)
        assertEquals("ESP spento", i.guasti.single().effetto); assertEquals(2, i.scadenze.size); assertEquals(1000L, i.letti)
    }
}
