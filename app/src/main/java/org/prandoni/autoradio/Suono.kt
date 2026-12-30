package org.prandoni.autoradio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.nio.ByteBuffer
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Quanto audio tenere da parte, in pezzi da 21 ms. Si parte da poco, perché il labiale dei video resti a posto, e si allunga a ogni salto:
 * dopo i primi minuti la scorta è quella che serve a quella radio in quell'auto.
 */
class Scorta(var pezzi: Int = 24) {
    var salti = 0; private set
    private var minimo = Int.MAX_VALUE; private var visti = 0
    fun salto() { salti++; pezzi = minOf(pezzi + 8, 56); minimo = Int.MAX_VALUE; visti = 0 }
    /** Dopo ogni pezzo suonato, con [coda] in attesa: quanti saltarne perché da 10 secondi ce n'è sempre più del necessario (gli orologi dei due apparecchi non vanno uguali). */
    fun troppi(coda: Int): Int {
        minimo = minOf(minimo, coda); if (++visti < 470) return 0
        val via = (minimo - pezzi).coerceAtLeast(0); minimo = Int.MAX_VALUE; visti = 0
        return via
    }
}

/** Passa da [a] a [b] senza scoppio, quando in mezzo si è saltato qualcosa; campioni a 16 bit, stereo. Il risultato è in [b]. */
fun sfuma(a: ShortArray, b: ShortArray) {
    val n = minOf(a.size, b.size)
    for (i in 0 until n) { val k = (i / 2) * 2f / n; b[i] = (a[i] * (1 - k) + b[i] * k).toInt().toShort() }
}

/** L'audio del telefono, suonato dalla radio. Durante le telefonate il telefono non lo manda: passano dal vivavoce Bluetooth. */
class Suono(c: Context) {
    private val am = c.getSystemService(AudioManager::class.java)
    private val h = Handler(Looper.getMainLooper())
    private val coda = LinkedBlockingQueue<ByteArray>(190)           // 4 secondi: oltre, si butta il più vecchio
    private val uso = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private val nato = adesso()
    @Volatile private var fine = false
    @Volatile private var volume = 1f
    private var mio = false
    private var tentativi = 0

    private val cambia = AudioManager.OnAudioFocusChangeListener { f ->
        when (f) {
            AudioManager.AUDIOFOCUS_GAIN -> { mio = true; volume = 1f }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> volume = 0.3f
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> volume = 0f
            AudioManager.AUDIOFOCUS_LOSS -> {
                mio = false; volume = 0f
                h.postDelayed({ ceduto() }, 1500)        // il tempo di sapere se è una telefonata
            }
        }
    }

    private fun ceduto(telefonata: Boolean = false) {
        if (mio || fine) return
        when {
            Stato.chiamata -> h.postDelayed({ ceduto(true) }, 2000)
            telefonata -> { prendi(); h.postDelayed({ ceduto(true) }, 2000) }        // finita: si riprende, anche se il vivavoce ci mette un attimo a lasciare
            // appena saliti, la musica Bluetooth della radio prende l'audio da sola: si riprende. Dopo, l'ha voluto chi guida (radio FM): pausa
            adesso() - nato < 60_000 && tentativi++ < 3 -> prendi()
            else -> { Servizio.diario("audio ceduto a un'altra app della radio"); Servizio.musica("pausa") }
        }
    }

    /** Chiede di essere chi suona: al primo suono, e quando si ripreme Play. */
    fun prendi() {
        if (mio || fine) return
        @Suppress("DEPRECATION") val r = if (Build.VERSION.SDK_INT >= 26)
            am.requestAudioFocus(AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(uso).setOnAudioFocusChangeListener(cambia, h).build())
            else am.requestAudioFocus(cambia, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
        if (r == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) { mio = true; volume = 1f }
    }

    fun audio(b: ByteArray) { while (!coda.offer(b)) coda.poll() }
    fun chiudi() { fine = true; @Suppress("DEPRECATION") am.abandonAudioFocus(cambia) }

    private val suona = Thread({
        while (!fine) try { suona() } catch (e: Exception) { if (!fine) { Servizio.diario("audio: $e, riparte"); Thread.sleep(500) } }
    }, "suono").apply { start() }

    private fun suona() {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
        val f = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(48_000).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()
        val t = AudioTrack(uso, f, maxOf(AudioTrack.getMinBufferSize(48_000, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT), 4096 * 5), AudioTrack.MODE_STREAM, AudioManager.AUDIO_SESSION_ID_GENERATE)
        val d = try { MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_AUDIO_AAC) } catch (e: Exception) { t.release(); throw e }
        try {
            // i due byte dicono AAC-LC, 48 kHz, stereo
            d.configure(MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, 48_000, 2).apply { setByteBuffer("csd-0", ByteBuffer.wrap(byteArrayOf(0x11, 0x90.toByte()))) }, null, null, 0)
            d.start(); t.play()
            val info = MediaCodec.BufferInfo(); var messo = 1f; var sentito = false; var detto = adesso()
            var daSaltare = 0; var prima: ShortArray? = null; var fermo = true
            while (!fine) {
                val b = (if (fermo) null else coda.poll(60, TimeUnit.MILLISECONDS)) ?: run {
                    if (!fermo) { scorta.salto(); Registro.conta("audio_salti"); fermo = true }
                    while (!fine && coda.size < scorta.pezzi) { if (coda.peek()?.size == 1) coda.poll(); Thread.sleep(10) }
                    fermo = false; coda.poll()
                } ?: continue
                if (b.size == 1) { fermo = true; continue }            // il telefono ha smesso apposta: non è un salto
                val n = d.dequeueInputBuffer(200_000); if (n < 0) throw IllegalStateException("decodificatore audio fermo")
                d.getInputBuffer(n)!!.put(b, 1, b.size - 1); d.queueInputBuffer(n, 0, b.size - 1, 0, 0)
                if (daSaltare == 0) daSaltare = scorta.troppi(coda.size)
                if (messo != volume) { messo = volume; t.setVolume(messo) }
                var o = d.dequeueOutputBuffer(info, 0)
                while (o >= 0 || o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED || @Suppress("DEPRECATION") (o == MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED)) {
                    if (o >= 0) {
                        val x = ShortArray(info.size / 2)
                        d.getOutputBuffer(o)!!.apply { position(info.offset) }.order(java.nio.ByteOrder.nativeOrder()).asShortBuffer().get(x); d.releaseOutputBuffer(o, false)
                        if (!sentito && x.any { it > 30 || it < -30 }) { sentito = true; h.post(::prendi) }       // solo silenzio: la radio FM resta accesa
                        if (daSaltare > 0) { if (prima == null) prima = x; daSaltare-- }
                        else { prima?.let { sfuma(it, x) }; prima = null; val w = t.write(x, 0, x.size); if (w < 0) throw IllegalStateException("uscita audio persa ($w)") }
                    }
                    o = d.dequeueOutputBuffer(info, 0)
                }
                if (adesso() - detto > 10_000) { detto = adesso(); Registro.metti("audio_scorta", scorta.pezzi * 21.3); Registro.metti("audio_coda", coda.size * 21.3); Registro.metti("audio_mancati", t.underrunCount.toDouble()) }
            }
        } finally { t.release(); d.release() }
    }

    private companion object { val scorta = Scorta() }        // resta imparata anche se il collegamento cade
}
