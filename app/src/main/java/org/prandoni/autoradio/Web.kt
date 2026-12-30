package org.prandoni.autoradio

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.graphics.Color
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.flow.MutableStateFlow

/** "Unable to connect" di Home Assistant: invece di aspettare un minuto ricarica subito, al massimo 3 volte di fila. */
/** Nelle plance dell'auto via la barra di Home Assistant: le pagine si scelgono dalla barra dell'app, una sola. */
private const val SENZA_TESTATA = "(function f(n){try{var r=document.querySelector('home-assistant').shadowRoot.querySelector('home-assistant-main').shadowRoot.querySelector('partial-panel-resolver ha-panel-lovelace').shadowRoot.querySelector('hui-root');if(location.pathname.indexOf('/auto-radio')==0&&r&&r.shadowRoot&&!r.shadowRoot.getElementById('golf')){var s=document.createElement('style');s.id='golf';s.textContent='.header{display:none!important}';r.shadowRoot.appendChild(s);r.style.setProperty('--header-height','0px')}}catch(e){}if(n<40)setTimeout(function(){f(n+1)},500)})(0)"
/** Ferma video e audio della pagina, anche dentro le schede di Home Assistant (shadow DOM) e i riquadri della stessa casa. */
private const val PAUSA = "(function p(r){r.querySelectorAll('video,audio').forEach(function(v){v.pause()});r.querySelectorAll('*').forEach(function(e){if(e.shadowRoot)p(e.shadowRoot);if(e.tagName=='IFRAME')try{p(e.contentDocument)}catch(x){}})})(document)"
private const val RIPROVA = "(function f(n){var h=document.querySelector('home-assistant');if(h&&!h.hass&&n>=10){var k=+(sessionStorage.riprova||0);if(k<3){sessionStorage.riprova=k+1;location.reload()}return}if(h&&h.hass){sessionStorage.riprova=0;return}if(n<30)setTimeout(function(){f(n+1)},1000)})(0)"

/** Pagine di casa e video: un browser vero, con schermo pieno per i video e accesso ricordato. */
@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
private val VIDEO = listOf("tg", "documentari")

class Web(private val a: MainActivity) : WebView(a) {
    val errore = MutableStateFlow("")
    private var pieno: View? = null
    private var chiudiPieno: WebChromeClient.CustomViewCallback? = null

    init {
        layoutParams = ViewGroup.LayoutParams(-1, -1)
        setBackgroundColor(Color.BLACK)
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.allowFileAccess = false
        settings.useWideViewPort = true
        CookieManager.getInstance().setAcceptCookie(true)
        webViewClient = object : WebViewClient() {
            override fun onPageStarted(v: WebView, u: String, i: android.graphics.Bitmap?) { errore.value = ""; menuChiuso(u) }
            override fun onPageFinished(v: WebView, u: String) {
                if (rimetti && Uri.parse(u).path == "/manifest.json") { rimetti = false; rimettiAccesso(); return }
                // arrivati dove si voleva: Indietro non deve tornare a pagine tecniche (manifest.json, pagina vuota) o alla pagina di prima
                if (pulisci && u != "about:blank" && !accesso(u)) { pulisci = false; clearHistory() }
                menuChiuso(u)
                if (Uri.parse(u).host == Uri.parse(a.pref.casa).host && !accesso(u)) copiaAccesso()
                // a freddo il primo collegamento a volte non riesce (1 = irraggiungibile): Home Assistant riproverebbe dopo un minuto
                if (Uri.parse(u).host == Uri.parse(a.pref.casa).host) { evaluateJavascript(RIPROVA, null); evaluateJavascript(SENZA_TESTATA, null) }
            }
            /** Il menu laterale di Home Assistant ruberebbe un quarto dello schermo: qui si apre solo col suo pulsante. */
            private fun menuChiuso(u: String) { if (Uri.parse(u).host == Uri.parse(a.pref.casa).host) evaluateJavascript("try{localStorage.setItem('dockedSidebar','\"always_hidden\"')}catch(e){}", null) }
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                // sulla radio "Resta collegato" parte senza spunta: senza, Home Assistant chiede la password a ogni accensione
                if (r.url.getQueryParameter("auth_callback") != null && r.url.getQueryParameter("storeToken") == null) { v.loadUrl(r.url.buildUpon().appendQueryParameter("storeToken", "true").build().toString()); return true }
                if (r.url.scheme == "https" || r.url.scheme == "http") return false
                try { a.startActivity(Intent(Intent.ACTION_VIEW, r.url).addCategory(Intent.CATEGORY_BROWSABLE)) } catch (_: Exception) {}
                return true
            }
            private var entrava = false
            override fun doUpdateVisitedHistory(v: WebView, u: String, r: Boolean) {
                strato(u)
                if (accesso(u)) { entrava = true; if (System.currentTimeMillis() - rimesso > 60_000) riprendi(meta) }
                else if (entrava && "auth_callback" !in u) { entrava = false; if (meta.isNotEmpty() && Uri.parse(u).path != Uri.parse(meta).path) { pulisci = true; loadUrl(meta) } }
            }
            override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) { if (r.isForMainFrame) errore.value = "Pagina non raggiungibile: controlla che il telefono dia internet" }
            override fun onRenderProcessGone(v: WebView, d: RenderProcessGoneDetail): Boolean { a.dimentica(this@Web); return true }
        }
        webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(v: View, c: CustomViewCallback) { pieno = v; chiudiPieno = c; v.setBackgroundColor(Color.BLACK); (a.window.decorView as ViewGroup).addView(v, ViewGroup.LayoutParams(-1, -1)) }
            override fun onHideCustomView() = esciPieno()
        }
    }

    /** Dove andare finito l'accesso a Home Assistant, che di suo torna alla plancia predefinita. */
    private var meta = ""
    /** Caricata dai pulsanti dell'app: finito il caricamento si svuota la cronologia. */
    private var pulisci = false
    private fun accesso(u: String?) = u != null && "/auth/" in u
    /** Apre [u] se non è già lì; mentre si scrive la password non tocca niente. */
    /**
     * La plancia di casa si disegna senza GPU: col browser vecchio della radio la grafica accelerata lasciava rettangoli neri.
     * Ma senza GPU un video si sente e non si vede: le pagine coi video (TG, Documentari) restano accelerate.
     */
    var senzaGpu = false
        set(v) { field = v; strato(url) }
    private fun strato(u: String?) {
        val video = u != null && VIDEO.any { "/auto-radio/$it" in u }
        val tipo = if (senzaGpu && !video) View.LAYER_TYPE_SOFTWARE else View.LAYER_TYPE_HARDWARE
        if (layerType != tipo) setLayerType(tipo, null)
    }

    /** Un'altra pagina della stessa casa senza ricaricare Home Assistant (15 s sul browser della radio): la cambia lui, come i suoi link. */
    fun dentro(u: String) {
        val qui = url?.let(Uri::parse); val la = Uri.parse(u)
        if (qui == null || qui.host != la.host || errore.value.isNotEmpty() || accesso(url)) { pulisci = true; return loadUrl(u) }
        evaluateJavascript("history.pushState(null,'',${org.json.JSONObject.quote(la.path ?: "/")});window.dispatchEvent(new CustomEvent('location-changed',{detail:{replace:false}}))", null)
    }

    fun vai(u: String) { meta = u; if (url == null && riprendi(u)) return; if (!accesso(url) && (url == null || errore.value.isNotEmpty() || Uri.parse(u).let { it.host != Uri.parse(url).host || it.path != Uri.parse(url).path })) dentro(u) }

    // Home Assistant tiene l'accesso nel localStorage, che la radio perde se si spegne di colpo con l'auto: qui se ne tiene una copia scritta subito, cifrata.
    private var rimetti = false
    private var rimesso = 0L
    private fun copiaAccesso() = evaluateJavascript("localStorage.getItem('hassTokens')") { v ->
        val t = try { org.json.JSONArray("[$v]").optString(0, "") } catch (_: Exception) { "" }
        if (t.startsWith("{") && t != Accesso.leggi(a)) Accesso.scrivi(a, t)
    }
    /** Se c'è una copia dell'accesso, la rimette passando da una pagina leggera di Home Assistant e poi apre [u]: niente richiesta di password. */
    private fun riprendi(u: String): Boolean {
        if (Uri.parse(u).host != Uri.parse(a.pref.casa).host || Accesso.leggi(a).isEmpty() || System.currentTimeMillis() - rimesso < 60_000) return false
        rimesso = System.currentTimeMillis(); rimetti = true; meta = u
        loadUrl(a.pref.casa.trimEnd('/') + "/manifest.json"); return true
    }
    private fun rimettiAccesso() {
        val t = org.json.JSONObject.quote(Accesso.leggi(a))
        evaluateJavascript("if(!localStorage.getItem('hassTokens'))localStorage.setItem('hassTokens',$t)") { pulisci = true; loadUrl(meta) }
    }

    /** Il tasto Indietro: prima il video a schermo pieno, poi la pagina precedente; false se non c'è niente da chiudere. */
    fun indietro(): Boolean = if (pieno != null) { esciPieno(); true } else if (canGoBack()) { goBack(); true } else false
    /** La pagina non si vede più: video e audio in pausa, e niente lavoro in sottofondo finché non torna ([torna]). */
    fun ferma() { esciPieno(); evaluateJavascript(PAUSA, null); onPause(); if (a.nessunAltraDavanti(this)) pauseTimers() }
    /** La pagina torna davanti. I timer sono di tutte le viste web dell'app: se ne mostra una alla volta. */
    fun torna() { onResume(); resumeTimers() }
    fun esciPieno() { pieno?.let { (it.parent as? ViewGroup)?.removeView(it) }; pieno = null; chiudiPieno?.onCustomViewHidden(); chiudiPieno = null }
}

/** La copia dell'accesso a Home Assistant della pagina Casa, cifrata (AES-GCM) con una chiave che sta nella cassaforte di Android e non esce dalla radio. */
object Accesso {
    private const val NOME = "accesso_casa"
    @Volatile private var tenuta: String? = null
    private fun chiave(): javax.crypto.SecretKey {
        val ks = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(NOME, null) as? javax.crypto.SecretKey)?.let { return it }
        return javax.crypto.KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(NOME, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    private fun pref(c: Context) = c.getSharedPreferences(NOME, 0)

    /** La copia, "" se non c'è o se la cassaforte non risponde. Quella in chiaro delle versioni fino alla 2.11 passa in cassaforte e si cancella. */
    @Synchronized fun leggi(c: Context): String {
        tenuta?.let { return it }
        val p = pref(c); val vecchia = p.getString("t", null)
        val t = try { vecchia ?: p.getString("c", null)?.let { s ->
            val b = Base64.decode(s, Base64.NO_WRAP)
            String(javax.crypto.Cipher.getInstance("AES/GCM/NoPadding").apply { init(javax.crypto.Cipher.DECRYPT_MODE, chiave(), javax.crypto.spec.GCMParameterSpec(128, b, 0, 12)) }.doFinal(b, 12, b.size - 12))
        } ?: "" } catch (e: Exception) { Servizio.diario("accesso a casa: copia illeggibile, si rientra a mano ($e)"); p.edit().remove("c").commit(); "" }
        tenuta = t
        if (vecchia != null) { p.edit().remove("t").commit(); if (t.isNotEmpty()) scrivi(c, t) }
        return t
    }

    @Synchronized fun scrivi(c: Context, t: String) {
        tenuta = t
        try {
            val x = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding").apply { init(javax.crypto.Cipher.ENCRYPT_MODE, chiave()) }
            pref(c).edit().putString("c", Base64.encodeToString(x.iv + x.doFinal(t.toByteArray()), Base64.NO_WRAP)).commit()
        } catch (e: Exception) { pref(c).edit().remove("c").commit(); Servizio.diario("accesso a casa non copiato: cassaforte di Android non disponibile ($e)") }
    }
}
