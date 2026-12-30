# Golf — l'autoradio diventa lo schermo del telefono

<p align="center">
  <img src="docs/schermate/home-scuro.png" width="420" alt="Home con l'ultimo viaggio">
  <img src="docs/schermate/maps-chiaro.png" width="420" alt="Google Maps del telefono sulla radio">
</p>

**Golf** è un'app per **autoradio Android** che prende il posto di Android Auto. La radio diventa un secondo schermo del telefono: Google Maps, Waze, Spotify, YouTube e le altre app
**sono quelle del telefono**, mostrate e toccate sulla radio, col telefono bloccato in tasca. In più ci sono gli strumenti del motore, i viaggi e, se vuoi, la casa.

Da sola non fa nulla: lavora in coppia con l'app del telefono [**Auto OBD**](https://github.com/PaoloPrandoniTechnology/auto-obd). Il nome viene dall'auto per cui è nata, una Volkswagen Golf 7.

**Indice:** [Cosa fa](#cosa-fa) · [Confronto con Android Auto](#confronto-con-android-auto) · [Cosa serve](#cosa-serve) · [Installarla](#installarla-passo-per-passo) ·
[Prima accensione](#prima-accensione) · [Schermate](#schermate) · [Problemi](#se-qualcosa-non-va) · [Sicurezza](#sicurezza-e-privacy) · [Per chi programma](#per-chi-programma)

## Cosa fa

- **Le app del telefono sulla radio.** Scegli quali; si toccano e si scrive sulla radio, a tutto schermo.
- **Home.** Il navigatore dal vivo, oppure il viaggio in corso: percorso che cresce, spesa, km, consumo.
- **Musica.** Brano, copertina, comandi e volume di qualunque app. Riparte da sola quando accendi l'auto.
- **Auto.** Strumenti del motore presi dal dongle OBD, elenco dei viaggi, guasti delle centraline.
- **Casa** *(facoltativa)*. Una pagina di Home Assistant e il tasto del cancello.
- **Internet automatico.** La radio usa la rete del telefono, che si accende da sola.
- **Tema chiaro e scuro**, anche automatico col sole.
- **Si aggiorna dal telefono** con un tasto.

## Confronto con Android Auto

| | **Golf + Auto OBD** | Android Auto | App che copiano lo schermo |
|---|---|---|---|
| **App sulla radio** | quelle che scegli tu, a misura della radio | solo quelle approvate per l'auto | una copia del telefono, in verticale |
| **Telefono** | bloccato in tasca, schermo spento | libero | acceso e sbloccato |
| **Dati dell'auto** | giri, temperature, consumo, guasti, viaggi | nessuno | nessuno |
| **Casa** | Home Assistant e cancello | no | no |
| **Installazione** | va preparata da un computer | già pronta | di solito facile |

**Limiti:** Netflix, Prime Video e Disney+ restano nere, perché vietano di essere mostrate fuori dal telefono. L'app usa parti nascoste di Android che un aggiornamento del telefono può
cambiare. È provata con una sola radio (1280×720) e con un telefono Samsung.

## Cosa serve

- Un'**autoradio Android** con Wi-Fi. Provata con Android 9; l'app si installa da Android 7. Le radio che hanno *solo* Android Auto o CarPlay, senza Android dentro, **non vanno bene**.
- Un telefono con **Android 13 o più nuovo** e [**Auto OBD**](https://github.com/PaoloPrandoniTechnology/auto-obd).
- Un **computer** con Android Studio, per preparare le due app, e una **chiavetta USB**.
- *Facoltativi:* un dongle OBD per i dati del motore; Home Assistant, raggiungibile in `https`, per la pagina Casa.

## Installarla, passo per passo

1. Installa **Android Studio** dal [sito ufficiale](https://developer.android.com/studio).
2. Scarica **tutte e due** le repository (tasto verde **Code → Download ZIP**), estraile e mettile una accanto all'altra con questi nomi esatti:

   ```
   progetti/
   ├── auto-obd/
   └── golf-autoradio/
   ```

   Servono entrambe perché usano del codice in comune.
3. In Android Studio apri `golf-autoradio` con **File → Open** e aspetta che finisca di caricare. In basso apri **Terminal** e scrivi (su Windows `.\gradlew.bat`):

   ```bash
   ./gradlew assembleRelease
   ```

   L'app è `app/build/outputs/apk/release/app-release.apk`.
4. Copia quel file sulla **chiavetta**, inseriscila nella radio e aprilo dal gestore dei file. Se Android avvisa delle «origini sconosciute», consenti l'installazione.
5. Ora prepara e installa **Auto OBD** sul telefono, seguendo [la sua guida](https://github.com/PaoloPrandoniTechnology/auto-obd#installarla-passo-per-passo). Fatta in quest'ordine, porta con sé l'app della radio: i prossimi
   aggiornamenti arriveranno dal telefono.

## Prima accensione

Con l'auto ferma e il quadro acceso:

1. **Rete:** accendi l'hotspot del telefono e collega la radio al suo Wi-Fi, facendole ricordare la password.
2. **Radio:** apri Golf e segui **«Prepariamo la Golf»**. Chiede di stare sopra le altre app, di restare attiva e di ripartire dopo una sosta: servono per non perdere il collegamento.
3. **Abbinamento:** sul telefono Auto OBD → Impostazioni → **App dell'autoradio → Abbina la radio**; sulla radio **Abbina**. Compare un numero di sei cifre: dev'essere **uguale** sui due schermi.
4. **Permessi del telefono:** stessa pagina, **Abbina il debug wireless**, e segui le indicazioni ([spiegazione](https://github.com/PaoloPrandoniTechnology/auto-obd/blob/main/docs/manuale.md#permessi-della-radio-senza-shizuku-dalla-242)).
   Si fa una volta sola. Senza, funzionano strumenti e musica ma non le app del telefono.
5. **Scegli le app** da mostrare sulla radio.
6. *(Facoltativo)* **Casa:** sulla radio Impostazioni → Casa, scrivi l'indirizzo di Home Assistant ed entra con un utente **non amministratore**.

Da qui in poi basta salire: il telefono accende la rete, la radio si collega e la musica riparte.

Il funzionamento di ogni pagina è nel [**manuale**](docs/manuale.md).

## Schermate

Fatte con radio e telefono simulati e due viaggi finti a Roma: senza un'auto vera gli strumenti segnano «–».

<table>
<tr><th>Tema scuro</th><th>Tema chiaro</th></tr>
<tr><td colspan="2"><b>Home</b>: l'ultimo viaggio; mentre guidi, il percorso che cresce e la spesa</td></tr>
<tr><td><img src="docs/schermate/home-scuro.png" width="400" alt="Home, tema scuro"></td><td><img src="docs/schermate/home-chiaro.png" width="400" alt="Home, tema chiaro"></td></tr>
<tr><td colspan="2"><b>Un'app del telefono sulla radio</b>: Google Maps, coi tasti Viaggio, Intero e Cancello</td></tr>
<tr><td><img src="docs/schermate/maps-scuro.png" width="400" alt="Un'app del telefono sulla radio, tema scuro"></td><td><img src="docs/schermate/maps-chiaro.png" width="400" alt="Un'app del telefono sulla radio, tema chiaro"></td></tr>
<tr><td colspan="2"><b>Musica</b>: brano, copertina, comandi, volume e app musicali</td></tr>
<tr><td><img src="docs/schermate/musica-scuro.png" width="400" alt="Musica, tema scuro"></td><td><img src="docs/schermate/musica-chiaro.png" width="400" alt="Musica, tema chiaro"></td></tr>
<tr><td colspan="2"><b>Auto → Plancia</b>: gli strumenti, da modificare e mettere a tutto schermo</td></tr>
<tr><td><img src="docs/schermate/plancia-scuro.png" width="400" alt="Auto → Plancia, tema scuro"></td><td><img src="docs/schermate/plancia-chiaro.png" width="400" alt="Auto → Plancia, tema chiaro"></td></tr>
<tr><td colspan="2"><b>Auto → Viaggi</b>: l'elenco dei viaggi</td></tr>
<tr><td><img src="docs/schermate/viaggi-scuro.png" width="400" alt="Auto → Viaggi, tema scuro"></td><td><img src="docs/schermate/viaggi-chiaro.png" width="400" alt="Auto → Viaggi, tema chiaro"></td></tr>
<tr><td colspan="2"><b>Un viaggio</b>: percorso, distanza, consumo, durata, velocità</td></tr>
<tr><td><img src="docs/schermate/viaggio-scuro.png" width="400" alt="Un viaggio, tema scuro"></td><td><img src="docs/schermate/viaggio-chiaro.png" width="400" alt="Un viaggio, tema chiaro"></td></tr>
<tr><td colspan="2"><b>Auto → Stato</b>: guasti delle centraline e batteria del telefono</td></tr>
<tr><td><img src="docs/schermate/stato-scuro.png" width="400" alt="Auto → Stato, tema scuro"></td><td><img src="docs/schermate/stato-chiaro.png" width="400" alt="Auto → Stato, tema chiaro"></td></tr>
<tr><td colspan="2"><b>App</b>: le app del telefono che hai scelto</td></tr>
<tr><td><img src="docs/schermate/app-scuro.png" width="400" alt="App, tema scuro"></td><td><img src="docs/schermate/app-chiaro.png" width="400" alt="App, tema chiaro"></td></tr>
<tr><td colspan="2"><b>Impostazioni</b>: telefono, accensione, aspetto, avvisi, casa, esame</td></tr>
<tr><td><img src="docs/schermate/impostazioni-scuro.png" width="400" alt="Impostazioni, tema scuro"></td><td><img src="docs/schermate/impostazioni-chiaro.png" width="400" alt="Impostazioni, tema chiaro"></td></tr>
</table>

## Se qualcosa non va

| Problema | Cosa fare |
|---|---|
| «Cerco il telefono» e non lo trova | Apri Auto OBD sul telefono e controlla che la radio sia sul suo Wi-Fi |
| «La radio non ha internet» | L'hotspot del telefono è spento, o la radio non si è collegata |
| Le app del telefono non si aprono | Auto OBD → App dell'autoradio, riga **Permessi della radio**: tocca **Riprova adesso** |
| L'audio salta | Impostazioni → Esame, riga Wi-Fi: deve dire più di 5000 MHz. Se dice 24xx spegni e riaccendi l'hotspot |
| Un'app resta nera | Netflix, Prime Video e Disney+: è normale. Le altre: Indietro e riapri |
| Musica doppia o con l'eco | Auto OBD → App dell'autoradio: spegni «Audio tramite l'app» |
| Dopo una sosta non riparte da sola | Impostazioni → Esame: «Riparte da sola dopo una sosta» deve dire sì |
| Pagine vuote o rotte in Casa | Aggiorna *Android System WebView* sulla radio |
| Il cancello non fa nulla | Serve un [server](https://github.com/PaoloPrandoniTechnology/auto-obd/blob/main/docs/server.md) che accetti il comando |
| «Manca Auto OBD» durante la preparazione | La cartella `auto-obd` non è accanto a `golf-autoradio`, o ha un altro nome |
| Vuoi tornare ad Android Auto | Auto OBD → App dell'autoradio: spegni «Usa l'app Golf in auto» |

Altri casi nel [manuale](docs/manuale.md#se-qualcosa-non-va).

## Sicurezza e privacy

- **L'app non blocca nulla mentre guidi:** la responsabilità è di chi guida. Niente video e niente tastiera in marcia.
- Il collegamento tra radio e telefono è cifrato e vale solo per la radio abbinata.
- L'app non ha un server suo e non raccoglie statistiche. La rete la usano le app del telefono, le mappe e, se la imposti, la tua Home Assistant.
- Chi ha in mano la radio può aprire la pagina Casa: usa un utente limitato. Se la radio viene rubata: Auto OBD → **Dimentica la radio**, e in Home Assistant elimina la sua sessione.

## Per chi programma

Kotlin e Jetpack Compose, JDK 17. Funzionamento interno e file: [`docs/manuale.md`](docs/manuale.md#come-funziona). Test: `./gradlew testReleaseUnitTest`.

Il codice in comune (`comune/`: canale cifrato, plancia, strumenti) si trova in [`auto-obd`](https://github.com/PaoloPrandoniTechnology/auto-obd). Impostazioni facoltative, fuori da git: `casa.url` in `local.properties`
(l'indirizzo di Home Assistant già pronto nell'app) e la propria chiave di firma in `../chiavi/`, la stessa per le due app.

## Progetti collegati

- [`auto-obd`](https://github.com/PaoloPrandoniTechnology/auto-obd): l'app del telefono che legge l'auto e fa funzionare l'autoradio.
- [`orologio-t-watch`](https://github.com/PaoloPrandoniTechnology/orologio-t-watch): un orologio da polso programmabile che riceve notifiche e dati tramite Auto OBD.

## Licenza e crediti

© 2026 Paolo Prandoni, [licenza MIT](LICENSE): puoi usarlo, modificarlo e ridistribuirlo, anche per lavoro, lasciando la nota di copyright. È fornito così com'è, senza garanzie.

Le parti di altri restano con la loro licenza:

- Carattere [Inter](https://github.com/rsms/inter), licenza SIL OFL 1.1 ([testo](LICENZA-INTER.txt)).
- Mappe: © [OpenStreetMap](https://www.openstreetmap.org/copyright) contributors.

Volkswagen, Golf, Android Auto, Google Maps, Waze, Spotify e YouTube sono marchi dei rispettivi proprietari: questo progetto non ha legami con loro.
