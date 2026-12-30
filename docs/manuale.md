# Golf: il manuale

Per installarla e cominciare c'è il [README](../README.md).

## Le pagine

| Pagina | Contenuto |
|---|---|
| **Home** | Mappa dal vivo (Maps o Waze del telefono) o **Viaggio** (mappa che cresce, spesa, grafico), anche a **tutto schermo**; ora, temperatura, spesa; musica, cancello |
| **Musica** | Copertina, comandi, volume, stazioni ed elenchi delle app che li concedono |
| **Auto** | **Plancia** con contachilometri e contagiri, da modificare come quella di Auto OBD; viaggi; stato, guasti e scadenze |
| **Casa** | Plancia HA **Autoradio** (`/auto-radio`), vista **In auto**; **Tutte le plance** per le altre; cancello (tieni premuto) |
| **App** | Le app del telefono scelte in Auto OBD; con Home Assistant, anche TG di Casa e Documentari |
| **Imposta** | Telefono, accensione, aspetto, avvisi, casa, esame, aggiornamento |

- **App del telefono:** a sinistra restano il menu, Indietro e tutto schermo. La tastiera compare sulla radio. Funziona anche col telefono
  bloccato in tasca: al primo tocco il suo schermo si accende, resta bloccato e si rispegne da solo.
- **Plancia:** **Modifica** per aggiungere, togliere, spostare e ridimensionare gli strumenti, cambiare stile e aggiungere pagine; **Intero** per il tutto schermo.
  È separata da quella del telefono.
- **Audio:** musica, video e voce del navigatore passano dall'app (interruttore **Audio tramite l'app** in Auto OBD). Le **telefonate** restano sul
  vivavoce Bluetooth della radio.
- **Tema:** sole o luna in basso a sinistra per cambiare al volo; in Imposta → Aspetto anche automatico col sole.
- **Android Auto:** si disattiva da solo finché "Usa l'app Golf in auto" è acceso, e torna spegnendo quell'interruttore.
- **Avvisi:** messaggi, Home Assistant e allarmi dell'auto compaiono sopra qualunque pagina; **Leggi** li fa leggere alla voce del telefono.
- **Netflix, Prime Video e Disney+ restano nere:** vietano di mostrare i video fuori dal telefono.

La pagina **Casa** apre le viste `casa`, `tg` e `documentari` di una plancia di Home Assistant con indirizzo `auto-radio`: vanno create nella propria. **Tutte le plance** apre quella predefinita.

## Come funziona

```
auto ─OBD─ dongle ~~Bluetooth~~ telefono (Auto OBD) ══Wi-Fi, cifrato══> radio (Golf)
                                  ├─ permessi del terminale: schermo virtuale, tocchi, audio, hotspot
                                  └─ HTTPS (facoltativo) ─> server di casa ─> Home Assistant ─> cancello
```

- Il telefono crea uno schermo in più, grande quanto quello della radio, ci apre le app e ne manda il video (H.264) e l'audio; la radio rimanda i tocchi
  ([`GuscioServizio.kt`](https://github.com/PaoloPrandoniTechnology/auto-obd/blob/main/app/src/main/java/org/prandoni/autoobd/GuscioServizio.kt), [`Proiezione.kt`](../app/src/main/java/org/prandoni/autoradio/Proiezione.kt)).
  Usa parti nascoste di Android: un aggiornamento del telefono può romperle.
- L'audio (AAC, 256 kbit/s) viaggia su un secondo collegamento, sempre cifrato ([`AudioRadio.kt`](https://github.com/PaoloPrandoniTechnology/auto-obd/blob/main/app/src/main/java/org/prandoni/autoobd/AudioRadio.kt), [`Suono.kt`](../app/src/main/java/org/prandoni/autoradio/Suono.kt)).
- Se a 5 GHz la radio non si collega entro due minuti e mezzo, l'hotspot torna a 2,4 GHz.
- La radio chiama il telefono: nell'hotspot è la porta della rete. Se cade, riprova ogni 2–3 secondi.
- Abbinamento una volta sola con scambio di chiavi e numero di 6 cifre; poi tutto è cifrato ([`Canale.kt`](https://github.com/PaoloPrandoniTechnology/auto-obd/blob/main/comune/org/prandoni/comune/Canale.kt), comune alle due app).
- Sulla radio non c'è il token del telefono: il cancello lo chiede al telefono, e il server deve accettare solo i comandi in elenco (`cancello`, `prova`).
  Quel token è lo stesso dei dati e, se compilato nell'app, sta dentro l'APK di Auto OBD: quell'APK non va dato a nessuno, perché apre anche il cancello.
- Sulla radio c'è però l'accesso a Home Assistant della pagina **Casa**: lo tiene la pagina web, e l'app ne tiene una copia cifrata con una chiave
  della cassaforte di Android, che non esce dalla radio. Chi ha la radio in mano entra in Home Assistant
  con quell'utente: per la radio serve un utente **non amministratore**.
- Plancia e strumenti sono lo stesso codice di Auto OBD, nella cartella `comune/` di [`auto-obd`](https://github.com/PaoloPrandoniTechnology/auto-obd).

## Perché è fatta così

- **Schermo del telefono spento.** Dopo 15 secondi senza tocchi il telefono spegne il suo schermo e la radio continua a mostrare le app. Da addormentato, però, Android non le disegna: per questo l'app lo tiene sveglio, bloccato e con la luce al minimo.
- **Hotspot a 5 GHz.** A 2,4 GHz disturba il Bluetooth dell'auto e l'audio salta.
- **Ripartire dopo una sosta.** Molte radio non si spengono: dormono, e nelle soste lunghe chiudono le app a forza senza poi avvisarle. Con l'**accesso alle notifiche** Android ricollega l'app da solo; le notifiche non vengono lette.
- **Misure per chi guida.** Nessuna scritta sotto 20 punti, tutto quello che si tocca è largo almeno 76, lo stesso posto per gli stessi comandi.
- **Casa senza grafica accelerata.** Col browser vecchio di certe radio comparivano rettangoli neri; nelle pagine coi video resta accesa.
- **Niente vista 3D.** Sulla radio pesava troppo: resta sul telefono, in Auto OBD.
- **Versione nuova.** La segnala un pallino su Impostazioni: un riquadro coprirebbe la prossima svolta della mappa.

## Aggiornare

Alza `versionCode`, compila prima `golf-autoradio` e poi `auto-obd`, e installa Auto OBD sul telefono. Appena si collega, sulla radio compare il pallino su **Impostazioni**: tocca **Aggiorna**, poi **Installa**.

## Se qualcosa non va

| Problema | Cosa fare |
|---|---|
| "La radio non ha internet" | L'hotspot è spento, o la radio non si è collegata al Wi-Fi |
| Il Wi-Fi della radio non si accende da solo | Imposta → Telefono: permesso **Accendere il Wi-Fi da sola**. Imposta → Esame dice se c'è |
| Dopo una sosta lunga la Golf non si apre da sola | Imposta → Esame: "Riparte da sola dopo una sosta" deve dire sì, se no Imposta → Accensione. Nel diario le righe "Golf aperta…" dicono chi l'ha aperta |
| L'audio salta | Imposta → Esame, riga Wi-Fi: deve dire più di 5000 MHz. Se dice 24xx l'hotspot è a 2,4 GHz: spegnilo e riaccendilo lontano dal Wi-Fi di casa |
| "Cerco il telefono" e non lo trova | Apri Auto OBD: in auto il collegamento riparte. Altrimenti App dell'autoradio → Prova il collegamento adesso |
| "Non sono più abbinati" | Rifai l'abbinamento: il telefono ricorda una radio sola |
| Le app del telefono non si aprono, o l'hotspot non si accende | Auto OBD → App dell'autoradio, riga Permessi della radio: Riprova adesso |
| "Il telefono non manda l'immagine" | Tocca Riprova; se non basta guarda se sul telefono c'è un messaggio da chiudere |
| Un'app resta nera | Se è Netflix, Prime Video o Disney+ è normale. Le altre: Indietro e riapri |
| Musica doppia o con l'eco | Auto OBD → App dell'autoradio: spegni "Audio tramite l'app", la musica torna sul Bluetooth |
| Parte Android Auto | Controlla i permessi della radio, poi spegni e riaccendi "Usa l'app Golf in auto" |
| La musica non riparte | Diario di Auto OBD, righe "autoradio:"; scegli un'app fissa o allunga l'attesa |
| Dopo un po' la radio perde il telefono | Imposta → Esame: "Sempre attiva" deve dire sì. Alcune radio hanno anche un loro elenco di app protette |
| Pagine web vuote o rotte | Aggiorna *Android System WebView* dal Play Store |
| Casa non si apre | Accedi di nuovo (l'accesso ora si ricorda anche senza la spunta); l'indirizzo è in Imposta → Casa |
| Rettangoli neri o "Unable to connect" in Casa | La pagina riprova da sola fino a 3 volte; se resta, tasto Ricarica. Aggiorna *Android System WebView* |
| Il telefono si è spento ma la radio mostra ancora le app | È voluto: lo schermo del telefono si spegne dopo 15 s, le app restano sulla radio |
| Spotify a tutto schermo resta una colonna stretta | È il disegno di Spotify per schermi larghi; il lettore grande è la pagina Musica |
| Il cancello non risponde | Guarda il registro del server e l'automazione di Home Assistant |
| Vuoi tornare ad Android Auto | Telefono: spegni "Usa l'app Golf in auto": si riattiva da solo |
| La radio è stata rubata | Telefono: **Dimentica la radio**. HA: profilo → Sicurezza → elimina la sessione della radio |
