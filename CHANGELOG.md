## 1.5.8 (17)
- Ottimizzazione grafica **Accelerazioni** dallo screenshot HONOR 1.5.7 verticale (~1080x2400): barra fullscreen compatta a pesi con ‹/Sport/Cons./Grafici/Accel./stato/⇪ sempre visibili; avviso sicurezza in una riga breve completa; controlli portrait su righe dedicate inizio/finale, preset 0–60/0–100/40–100/60–120 completi e ARMA TEST/RIPETI senza tagli; metriche principali 3x2 portrait (6x1 landscape) con tempo/velocità/giri-marcia/distanza/accelerazione/potenza interi; split leggibile; quattro grafici con titoli e leggende complete su due righe; parametri secondari compatti, qualità/migliore completi. Auto-fit controllato per etichette/valori essenziali, niente ellissi su valori/etichette essenziali, bordi/densità ridotti, fullscreen senza scroll portrait/landscape/font grande preservato. Funzioni, tooltip, report/storico/export invariati.
- Test locali: 118 JVM + 5 Python superati, inclusi layout 393x836/836x393 dp, font grande, preset/valori lunghi e auto-fit. Audit APK finale commit e4a61ed: 152 voci, 7.276.109 byte, SHA-256 3a2903d473bf820ffb28e2586a88ce2bb04077c32c5628c5196b01ddc1613a5d, resources.arsc/.so STORED, zipalign/apksigner v2+v3 stessa firma 1.5.7, aapt2 1.5.8/17 icona dedicata senza INTERNET, DEX 13.792 classi uniche/0 duplicati, sole classi sintetiche rinumerate mancanti vs 1.5.7. CI/prova HONOR da confermare separatamente; mock non screenshot.

## 1.5.7 (16)
- Nuova scheda **Accelerazioni** fullscreen immersiva senza scroll principale in verticale/orizzontale, barra minima con Sport/Consumi/Grafici/Accel./stato/export e schermo acceso durante test armato/in corso. Avviso sicurezza sempre visibile: solo area chiusa/legale, passeggero, nessuna interazione in movimento, non usare strada pubblica come pista.
- Intervallo iniziale/finale a passi di 10 km/h: da fermo 0–30…0–200, rolling es. 40–100/60–120, preset 0–60/0–100/40–100/60–120. Armamento validato da fermo o rolling; partenza automatica da timestamp risposta velocità 010D con interpolazione (rolling alla soglia scelta; da fermo primo movimento sostenuto/soglia 1 km/h, metodo dichiarato). Annulla/ripeti; timeout, rallentamento materiale e disconnessione producono stato incompleto senza tempi inventati.
- Misure/report automatico al traguardo: split ogni 10 km/h con cumulativo/tratto/distanza/giri/marcia/potenza, tempo totale, distanza integrata trapezoidale, accelerazione media/massima filtrata m/s² e g, velocità/giri/marcia/cambi, potenza motore/ruote kW/CV e coppia stimate picco/media, MAP/boost richiesto/rail/pedale/MAF/EGT/acqua/olio/tensioni ECU/adattatore/DPF, statistiche canali, campioni/Hz/intervallo/latenza/incertezza temporale, sorgente/profilo/metodo partenza.
- Grafici Canvas senza scroll: tempo–velocità+giri, tempo–potenza/coppia, giri–velocità, caratteristica potenza/coppia–giri con punti e inviluppo; marker split/cambi, legende dentro celle, dati mancanti come interruzioni. Tooltip dettagliati coerenti su sicurezza, intervallo, tempo, split, distanza, g, qualità, curve, storico e parametri (55 spiegazioni uniche complessive; inventario Accelerazioni 30 voci).
- Storico locale ultimi 100 report completati, migliore separato per intervallo e sorgente OBD/SIM, dialogo dettagli/storico. Export sessione ZIP con `accelerazioni/*.json` e `*.csv`, manifest presence/count, riepilogo ed eventi arm/start/complete/cancel/incomplete/report; niente GPS/VIN. Fallback memoria dichiara file accelerazioni non inclusi, eventi conservati.
- Core rapido consigliato: entrando in Accelerazioni da offline viene impostato automaticamente per la prossima connessione; se già collegati con altro profilo non viene cambiato in movimento e l'app chiede disconnessione/ricollegamento da fermo. Simulatore esteso con profilo deterministico di partenza 0–~125 km/h, pedale/giri/marcia dinamici, mantenimento e decelerazione.
- Test locali: 117 JVM + 5 Python superati. APK locale commit remoto 75a8b23: 152 voci, 7.263.821 byte, resources.arsc/.so STORED, zipalign -c -p OK, apksigner v2+v3 stessa firma 1.5.6 (`306b968a…`), aapt2 1.5.7/16 minSdk 26 targetSdk 35 icona dedicata senza INTERNET, 13.781 classi DEX uniche/0 duplicati, nessuna classe non sintetica 1.5.6 mancante, classi Accelerazioni presenti. CI non confermata dal connettore (Actions non esposto); prova HONOR/veicolo resta il verdetto, simulatore non equivale a prova reale.

## 1.5.6 (15)
- Tooltip dettagliati in **Sport, Consumi e Grafici**: ogni gauge, marcia, barra, card, campo accumulatore, legenda/serie, pannello grafico, riepilogo potenza, modello e impostazioni è toccabile e apre una spiegazione leggibile con valore corrente, unità, cosa misura, sorgente PID/DID/calcolo, significato pratico, valori tipici solo indicativi, età/qualità o statistiche finestra e avvertenze stima/non diagnosi. Target semantici accessibili, chiusura facile, fullscreen/no-scroll principale preservato; uso solo da fermo o da passeggero.
- Corrette leggende Grafici sovrapposte: niente riga legende a scroll orizzontale né massimi scala disegnati tutti nello stesso angolo Canvas; legende a griglia calcolata 2 colonne su HONOR verticale/orizzontale e font grande, celle uguali con ultimo valore, min/media/max compatti e intervallo scala, ellissi dentro cella. Marker temporali sfalsati verticalmente. Controlli finestra/preset senza scroll orizzontale.
- Inventario tooltip testato: 18 indicatori Sport, 20 voci Consumi e 19 serie Grafici, 43 spiegazioni uniche condivise tra schede. Test locali: 109 JVM + 5 Python superati. APK locale commit 2f21a34: 152 voci, resources.arsc/.so STORED, zipalign/apksigner v2+v3/aapt2 OK, stessa firma 1.5.5, 13.647 classi DEX uniche senza duplicati, icona dedicata, nessun INTERNET. CI non confermata dal connettore; prova HONOR resta il verdetto.

## 1.5.5 (14)
- Potenza stimata trasparente in kW/CV (motore e ruote), coppia e incertezza: modello primario portata gasolio 019D/015E × potere calorifico inferiore diesel 42,5 MJ/kg × rendimento termico variabile con carico/giri/temperatura; controllo/fallback MAF/AFR e controllo/fallback dinamica veicolo con massa impostabile, accelerazione, resistenze rotolamento/aerodinamica e rendimento trasmissione assunto 88%. Smoothing, picchi sessione/viaggio, calibrazione fattore/massa in Consumi, input/modello nel log/export. Stima stradale, non banco prova.
- Nuova scheda **Grafici** fullscreen senza scroll principale: serie temporali con asse X tempo, preset Potenza/Motore/Temperature-DPF, pannelli separati normalizzati, finestre 30 s/2 min/10 min/sessione, pausa/live, legende con ultimo/min/media/max, marker evento e rigenerazione, downsampling min/max e interruzioni per dati mancanti senza interpolazione falsa; verticale/orizzontale.
- Icona launcher dedicata Sky-D Cockpit: adaptive icon tachimetro con zone verde/giallo/rosso, lancetta e badge marcia, foreground/background e PNG legacy mdpi–xxxhdpi; manifest icon/roundIcon.
- Sport/Consumi fullscreen preservati, potenza visibile in entrambe.
- Test locali: 104 JVM + 5 Python superati (scenari potenza noti, fallback aria/dinamica, smoothing/picchi, finestre/statistiche/gap/downsampling grafici, layout, risorse icona/manifest). APK locale commit f411c75: audit aapt2 1.5.5/14 icona adaptive, nessun INTERNET, resources.arsc e .so STORED, zipalign ok, apksigner v2/v3 stessa firma 1.5.4, DEX 13.586 classi uniche senza duplicati e classi critiche/R librerie presenti. CI non confermata dal connettore; prova HONOR resta il verdetto. PNG legacy inclusi nell’APK locale; nel repo GitHub sono presenti foreground/background adaptive vettoriali (snapshot connettore solo UTF-8).

## 1.5.4 (13)
- Sport ridisegnata in stile motorsport mantenendo fullscreen immersivo senza scroll/tagli: gauge Canvas con arco spesso a zone colorate, tacche minori/maggiori, numeri di scala, lancetta luminosa con coda, mozzo, valore digitale grande, glow sobrio e fondo carbonio scuro.
- Zone visive indicative (non limiti ufficiali né diagnosi): velocità verde/giallo/rosso, giri diesel giallo da 3500 e rosso da 4200 rpm, acqua/olio blu a freddo, verde normale, giallo/rosso a caldo; marcia centrale racing con shift-light.
- Barre segmentate colorate per MAP/boost/rail/pedale/EGT/consumo/tensioni/DPF e, in Consumi, istantaneo/portata/livello/autonomia/DPF/baseline/precedente; età/qualità preservate, nessuna animazione pesante.
- Test locali: 98 JVM + 5 Python superati, inclusi layout fullscreen e nuove soglie/zone; APK stessa firma 1.5.3, audit classi/packaging superato. CI non confermata dal connettore; prova HONOR resta il verdetto.

## 1.5.3 (12)
- Sport e Consumi si aprono automaticamente a tutto schermo immersivo: nascosti header/log/guida/tab/titoli lunghi, resta una barra minima 36dp con uscita, cambio Sport/Consumi, stato connessione/profilo e export; safe-area rispettata e barre sistema ripristinate uscendo.
- Corretta causa indicatori tagliati in verticale: gauge non più fissi a 168dp e rimossa sovrapposizione dei figli in `BoxWithConstraints`; griglie calcolate da larghezza/altezza reali con pesi somma 1, nessun scroll verticale/orizzontale in verticale e orizzontale. Font sistema grande: dettagli qualità nascosti e caratteri ridotti in modo controllato.
- Sport in una schermata: marcia, velocità, giri, acqua, olio, rapporto giri/velocità, MAP, boost richiesto, rail, pedale, EGT1, consumo istantaneo stimato, tensioni ECU/adattatore, trigger/PM_ACC/distanza/contatore DPF. Gauge completi dimensionati dalla cella.
- Consumi in una schermata: istantaneo/portata/livello/autonomia, card sessione/viaggio/rifornimento con km, consumo medio, litri, costo, tempo, movimento, velocità media/max e soste, più DPF/baseline/precedente. Reset, prezzo gasolio e capacità serbatoio spostati in dialogo secondario.
- Registrazione viaggio preservata entrando/uscendo dal fullscreen tramite `movableContentOf`; dialoghi export duplicato/procedura incompleta disponibili anche in fullscreen.

# Sky-D Cockpit
- Test locali: 95 JVM + 5 Python superati; CI GitHub build 81 su commit `1f00796` riuscita. APK stessa firma 1.5.2, audit classi/packaging superato; prova HONOR resta il verdetto finale.

## 1.5.2 (11)
- Sessione 2048: viaggio a segmenti con ripresa automatica dopo disconnessione/cambio sorgente/background se registrazione armata, `trip_stopped` con motivo/campioni/segmento, schema viaggio 6 con `segment_index`; export genera solo tratti snapshot mancanti senza duplicati e manifest/riepilogo dichiarano copertura, distanze, segmenti e `trip_source`.
- Export unico vincolante: tutti i pulsanti ZIP (header, Guida, dettagli log, memoria, sessione precedente) passano dallo stesso controllo duplicati basato su nuovi dati rilevanti, non eventi UI; avviso procedura A/B incompleta o non scelta con azione primaria “Continua procedura”; stato procedura sempre visibile; baseline selezionata/ultima salvata/riferimento iniziale allegata automaticamente con origine dichiarata.
- DTC UDS: parser salta frame NRC `7F 19 78` responsePending prima della risposta positiva PCM/SRS (causa reale “Lunghezza non valida”); stati flag chiari attivo/confermato/pendente/storico/solo test incompleto con flag hex e conteggi; P1140 evidenziato solo PCM; quadro MS `720→728` candidato non confermato escluso da MS/Tutte, interrogabile solo singolarmente con avviso.
- Profilo **Core rapido**: solo `0170→0187→016D→010C→0149→010D`, refrigerante ogni 10 cicli, niente PID rotanti in marcia, DPF Mazda ogni 20 s mantenuto; misura simulatore/latenza mediana reale 56 ms stimata <500 ms/ciclo (>2 Hz core). Statistiche interpolazione/minimo caldo/curve Δp contano solo risposte fresche, senza duplicati di contesto.
- Nuova scheda **Sport**: tachimetri velocità/giri/acqua/olio, marcia grande, MAP/boost/rail/pedale/EGT/tensioni/DPF essenziale con età/qualità, layout verticale/orizzontale. Marcia letta da `01A4` nibble alto 0–6 validata sui log reali (rapporti 3,700/1,947/1,300/0,916/0,717/0,580); se vecchia/assente stima trasparente giri/velocità con calibrazione appresa solo da marce lette stabili e stato incerto/folle/frizione.
- Nuova scheda **Viaggio/Consumi**: sessione/viaggio/rifornimento separati e persistenti, km/tempo/media/max, consumo istantaneo/medio stimato, litri/costo con prezzo impostabile, livello/autonomia stimata con capacità impostabile, soste, DPF, confronto viaggio precedente/baseline; reset separati e riepilogo nel log/export. Stime dichiarate, non misure alla pompa.
- Build/commit reali incorporati da CI o variabili `SKYD_BUILD_NUMBER`/`SKYD_COMMIT`, niente più “locale” nell’APK consegnato. Test locali: 92 JVM + 5 Python; stessa firma 1.5.1 prevista. Prova HONOR/veicolo resta verdetto.

## 1.5.1 (10)
- Correzione verificata dal report esterno sui log 29/12/2026: PID `018B` byte C è trigger normalizzato SAE 0..255 → 0..100%; ora `018B_regen_trigger_pct = byte×100/255` (45 → 17,65%) e byte grezzo conservato in `018B_regen_trigger_raw_byte`, RAW invariato. Baseline schema 2; import schema 1 migra automaticamente trigger percentuali legacy e aggiunge byte grezzo. Riferimento iniziale corretto.
- Profilo **Diagnostico rapido** (ex Ripresa): sequenza ogni ciclo `0170→0187→016D→010C→0149→010D→0105` se dichiarati, altri PID supportati due per ciclo a rotazione per non perdere dashboard/log completo. Timestamp monotonic/UTC per singola risposta negli snapshot; analisi turbo/MAP e rail con interpolazione senza estrapolazione e durata scarto sostenuto, soglie descrittive non diagnostiche.
- Marker preventivo generico evento/sintomo con pulsante grande in Live/Viaggi, un tap solo a fermo o da passeggero, timestamp nel log/viaggio e nota aggiungibile dopo a fermo. Antonio ha confermato che i cali di spinta citati nel report erano solo ipotizzati e non avvertiti: nessuna attribuzione di sintomo reale.
- Baseline più confrontabili: avvisi condizioni termiche/refrigerante/distanza rigenerazione/SIM, statistiche minimo caldo mediane/p10/p90 per MAF/rail/MAP/EGR/VGT e curve Δp DPF mediane per fascia MAF con EGT/refrigerante, salvate come metriche baseline.
- DTC standard 03/07/0A mantenuti; aggiunti freeze frame Mode 02 read-only con whitelist fissa (`020200` + carico/refrigerante/regime/velocità/farfalla/rail solo se DTC freeze presente) ed evidenziazione P1140 acqua filtro. NO DATA su permanenti/freeze non prova assenza.
- Audit gate maschere raggruppate: corretti gate `018B` trigger/tempo/distanza (bit 4/5/6), aggiunti tipo rigenerazione e stati NOx; `0170` maschera Mazda 0x05 interpretata come turbo A richiesto + stato A, senza inventare rilevato/B; gate B corretti anche per VGT `0171`.
- Test locali: 82 JVM + 5 Python superati. Stessa firma 1.5.0 prevista per aggiornamento diretto; prova HONOR resta verdetto.

## 1.5.0 (9)
- Nuova scheda **Guida** all'avvio, "Cosa devo fare?": procedure A Controllo completo a fermo (baseline), B Viaggio, C Solo invio log, con checklist e stato automatico (collegato, ECU HS/MS, DTC, Live fermo, viaggio, baseline, export), pulsanti "Vai" e istruzione finale "Invia a Giacomina solo questo ZIP" con nome file. Export duplicato senza nuovi dati avvisato con conferma esplicita.
- Lettura ECU separata: **Motore PCM**, **HS**, **MS**, **Singola centralina**, **Tutte** (PCM/DPF + HS, MS per ultima). Per modulo: bus, indirizzo TX→RX, stato, identificazione read-only `22F188`/`22F180`/`22F187`, DTC `1902FF`, RAW ed errori distinti (NO DATA/NRC/timeout non significano modulo assente). EPB/CMU restano `known_not_addressed`: nessuna fonte solida CX-3 per indirizzi, nessuna scansione arbitraria, scrittura, cancellazione DTC o attuazione.
- Baseline/riferimenti locali etichettabili (es. "Dopo tagliando/meccanico", data, odometro, condizioni freddo/caldo, note) con metriche PID/DPF, moduli, DTC e RAW scansioni; storico, export/import JSON/ZIP, confronto baseline vs attuale con differenze/percentuali, soglie 10/20/30% trasparenti e avvisi prudenti (variazione oltre soglia, non diagnosi). Riferimento iniziale importabile dai log reali 1.4.1 del 29/12/2026 (127.935 km, caldo fine viaggio), dichiarato non ancora baseline post-meccanico. Baseline incluse nello ZIP unico sotto `baseline/`, senza GPS/VIN.
- Acqua filtro gasolio: sezione dedicata. Galleggiante on/off "sedimentor switch", non livello percentuale; soglia acqua → DTC Mazda **P1140:00** e spia chiave inglese (spia motore normalmente spenta). DID stato galleggiante non verificato: nessun comando inventato, stato OBD dichiarato non disponibile. Checklist spia/DTC/scarico campione in contenitore graduato, quantità in ml, cause di acqua ripetuta e registro manuale eventi (data/km/acqua/filtro sostituito/note) nello storico e nel log sessione.
- Mantenuti dashboard compatta, log automatico, export unico, privacy no GPS/VIN e sola lettura. Test locali: 76 JVM + 5 Python superati. APK con manifest fuso 1.4.1 patchato solo in versione (componenti AndroidX/permessi preservati, nessun INTERNET), stessa firma 1.4.1 (`306b968a…`) per aggiornamento diretto, apksigner v2/v3, zipalign -p, `resources.arsc`/`.so` STORED. Prova HONOR resta il verdetto finale.

## 1.4.1 (8)
- Correzione crash avvio 1.4.0 segnalato su HONOR (apertura e chiusura immediata): confronto DEX con la 1.3.2 funzionante ha mostrato 1.298 classi presenti nella 1.3.2 e assenti nella 1.4.0, tra cui AndroidX Core view/util/widget, Lifecycle Compose/ViewModel, Emoji2 e Graphics Path; il manifest 1.4.0 dichiarava comunque `EmojiCompatInitializer` e la UI usava `LifecycleStartEffect`. La 1.4.1 ricompila i sorgenti 1.4 con l’intero set dipendenze runtime (58 jar: AAR trasformati + jar puri, inclusi arch-core-common e JSR-305) e verifica le classi definite: 12.882 uniche, zero duplicati, nessuna classe dipendenza della 1.3.2 mancante (solo 37 sintetiche app rinominate dalla nuova UI), 1.262 delle 1.298 classi assenti nella 1.4.0 ripristinate (le altre 36 sono sintetiche app della vecchia UI).
- Fail-safe avvio UI: se `setContent` fallisce in modo sincrono, l’app mostra una schermata nativa con versione ed eccezione invece di chiudersi, e registra `startup_ui_error` se possibile. Non può intercettare errori di caricamento della superclasse Activity o crash asincroni Compose: la correzione reale è il set completo di dipendenze.
- Mantenute UI compatta/dashboard densa e correzioni dati 1.4.0. Test locali: 71 JVM + 5 Python superati. APK verificato aapt2 (1.4.1/8, minSdk 26, targetSdk 35, nessun INTERNET), apksigner v2/v3, zipalign -p, `resources.arsc` e `.so` STORED. Stessa firma della 1.4.0 per aggiornamento diretto; diversa dalla 1.3.2. Prova HONOR resta il verdetto finale.

## 1.4.0 (7)
- Dashboard densa: header compatto con export sempre visibile, dettagli log chiusi di default, controlli connessione/profilo compatti, barra stato sottile e toggle **Più dati** attivo di default. Griglia adattiva 2/3/4 colonne secondo larghezza e scala font; preset Guida/Motore/Diesel-DPF/Tutti con più canali scalari e raggruppati visibili, card piccole con valore/unità/età-qualità.
- Qualità reale FRESH/STALE secondo età; ATRV aggiornato al massimo ogni 30 s durante Live senza retry a ogni ciclo in caso di risposta non valida. `01A4` rinominato onestamente “Stato trasmissione raw” (non marcia) mantenendo il rapporto; errori EGR saturi/non coerenti marcati “saturo · non affidabile” con RAW invariato; `018B` tempo/distanza media 0 trattati come non disponibili.
- Export unico: se **Registra viaggio** non era attivo, genera automaticamente `viaggio/viaggio-sessione.csv/json` dagli snapshot decodificati, schema viaggio 5, `trip_source=generated_from_session_snapshots`, senza GPS/VIN; manifest dichiara origine viaggio. ECU resta scansione esplicita a veicolo fermo. Pulsante Registra viaggio compatto ed evidente nella Live.
- Test locali: 71 JVM + 5 Python superati, incluso layout colonne e viaggio generato. CI/prova HONOR da confermare separatamente; simulatore/anteprima non equivalgono al veicolo.

## 1.3.2 (6)
- Correzione installazione HONOR: la 1.3.1 manuale aveva manifest con `extractNativeLibs=false`, ma le quattro `libandroidx.graphics.path.so` erano compresse DEFLATE nel ZIP; Android richiede librerie native non compresse e allineate a pagina in questa modalità. La 1.1.0 funzionante le aveva memorizzate (STORED). La 1.3.2 ripristina packaging equivalente a Gradle: native library STORED/page-aligned, `resources.arsc` STORED, zipalign prima della firma e verifica apksigner/aapt2/zipalign.
- Nessuna modifica funzionale rispetto alla 1.3.1 oltre versione e packaging. CI GitHub build 73 su commit `ffec032` completata con successo (testDebugUnitTest + assembleDebug); 5 test Python locali superati. APK locale verificato: 1.3.2 (6), `.so` STORED/page-aligned, `resources.arsc` STORED, apksigner v2+v3, zipalign -c -p, nessun permesso INTERNET. Prova installazione/apertura su HONOR ancora da confermare.

## 1.3.1 (5)
- Correzione avvio dopo segnalazione HONOR “si apre e si chiude immediatamente”: gli APK 1.2.0/1.3.0 assemblati manualmente contenevano solo 7 file, `resources.arsc` vuoto (40 byte), nessuna classe `R` AndroidX, manifest non fuso senza componenti AndroidX Startup/ProfileInstaller e senza `libandroidx.graphics.path.so`. La 1.3.1 è impacchettata completa (139 file: risorse reali, classi `R`, manifest fuso, Java resources e librerie native per arm64-v8a/armeabi-v7a/x86/x86_64), verificata con aapt2/apksigner/dexdump/zipalign; nessun permesso INTERNET.
- Startup fail-safe: se directory/scrittura del log di sessione fallisce, l’app resta aperta, mostra “Log su file non disponibile” con errore e usa un fallback in memoria esportabile (`manifest.json`, `riepilogo.txt`, `eventi.jsonl`, assenze RAW/viaggio/ECU dichiarate, redazione GPS/VIN/MAC). Errori di writer/flush/chiusura non devono chiudere l’app.
- Test: 68 JVM + 5 Python superati localmente. CI e prova fisica HONOR restano da confermare; non riusare gli APK 1.2.0/1.3.0 manuali.

## 1.3.0 (4)
- Log automatico di sessione dall’apertura app, senza connessione automatica a Bluetooth/auto: eventi JSONL strutturati con schema, sequenza, timestamp wall/elapsed, versione/build, Android non identificativo, lifecycle, schede/azioni, permessi, setup ELM, ogni comando/risposta RAW/errore/latenza, PID supportati, snapshot decodificati con qualità/età, DPF Mazda, DTC e righe ECU.
- Scrittura su coda dedicata con flush per evento e barriera/sync su background/export; sessione precedente esportabile dopo chiusura/crash. RAW, viaggio ed ECU prodotti nella sessione sono collegati; assenze dichiarate nel manifest.
- Pulsante grande **Esporta tutto per Giacomina**: unico ZIP `SkyD-Sessione-YYYYMMDD-HHmm.zip` con manifest, riepilogo leggibile, eventi, RAW, viaggio JSON/CSV ed ECU, conteggi e SHA-256. Export singoli mantenuti.
- Privacy: ZIP senza coordinate GPS, VIN, MAC Bluetooth completo, credenziali o percorsi personali; RAW OBD conservato con avviso che contiene dati veicolo. Nessuna scrittura ECU/DTC clear/attuazione/scansione arbitraria; nessun nuovo permesso Internet.
- Retention: massimo 10 sessioni o 100 MB, sessione attiva e precedente protette; limite 25 MB per sessione con marker `log_truncated`; UI con durata/eventi/spazio e cancellazione log vecchi.
- Test: 66 JVM + 5 Python superati localmente (sequenza eventi, redazione, ZIP/manifest/checksum, assenza viaggio/ECU, riapertura dopo crash simulato, troncamento, retention e regressioni parser/PID). Prova fisica 1.3.0 ancora da eseguire; simulatore/CI non equivalgono al veicolo.

## 1.2.0 (3)
- Corretto il parser ELM multi-frame CAF osservato fisicamente il 2026-12-29 (`009` su riga separata o inline, chunk `0:`/`1:` con padding finale): validati conteggio byte, sequenza e prefisso `41`+PID; risposte incomplete, sequenza errata o prefisso errato restano mancanti. EGR `0169` A/B comando/riscontro/errore, boost `0170` solo canali dichiarati dalla maschera, VGT `0171`, EGT1–4 `0178`, Δp DPF standard `017A` e MAF `0166` ora decodificati secondo maschere SAE J1979.
- `220380` accetta il payload fisico di 4 byte (oltre al formato storico a 1 byte): espone solo i bit 0/1 come indicatore numerico, senza attribuire semantica forzata/automatica non osservata; RAW completo conservato.
- Nuovi decoder/export/dashboard per PID supportati osservati: scalari `013C 0143 0145 0146 014C 015D 018E 019E 01A2`; raggruppati `0167 0168 016B 016C 0173 0177 017F 0183 0187 018B 019D 01A1 01A4` con maschere e sentinelle `FFFF`/no-result trattate come mancanti. `018C` e `0192` interrogati e conservati RAW/catalogo, non decodificati finché layout/scala non sono certi.
- Schema viaggio 4 additivo (nuove colonne scalari e raggruppate, solo valori freschi del ciclo); polling a livelli: canali rapidi ogni ciclo, medi/lenti a rotazione, sconosciuti supportati uno per ciclo, solo PID dichiarati dalla bitmap.
- Simulatore coerente col formato CAF reale con padding e con le nuove bitmap/canali; dashboard Diesel/DPF, Motore e Tutti mostra i canali raggruppati con ultimo valore ed età.
- ECU: export schema 2 con inventario moduli HS/MS candidati fissi ed EPB/CMU esplicitamente `known_not_addressed`; nessuna scansione di indirizzi arbitraria, nessuna scrittura, DTC clear o attuazione. Import schema 1 mantenuto.
- Conferma fisica 2026-12-29: odometro PCM `22DD01` 127864 km confermato corretto da Antonio col contachilometri. Test: 61 JVM + 5 Python superati; CI build 69 su commit `4470700` riuscita. Resta da provare fisicamente la 1.2.0; simulatore/CI non equivalgono alla prova su veicolo.


## 1.1.0 (2)
- Live integra in sola lettura i DID Mazda DPF già documentati per la sessione ECU: `22042C` PM_ACC, `22042D` PM_GEN, `22F47A` Δp DPF, `220432` contatore rigenerazioni, `220434` distanza dall'ultima rigenerazione, `220380` flag e `22DD01` odometro PCM. Batch lento ogni 20 secondi, separato dai PID Mode 01 veloci.
- Commutazione ELM temporanea `ATH1`/`ATD0`/`ATSH7E0`/`ATCRA7E8`, risposte validate su header `7E8`, poi ripristino sempre tentato con `ATAR`/`ATSH7DF`/`ATH0`/`ATD1`. NO DATA, risposta negativa UDS e header errato restano valori mancanti; se il ripristino non è confermato la sessione si ferma invece di continuare con indirizzamento incerto. Ogni comando/risposta/errore/latenza resta nel RAW JSONL con fase `mazda_dpf_live`.
- Dashboard Diesel/DPF mostra le card Mazda invece dei PID standard DPF assenti; i PID standard restano in Tutti/RAW per diagnostica. Ultimo valore, età, qualità e motivo dell'assenza restano visibili.
- Schema viaggio 3 con colonne esplicite `mazda_pm_acc_g_l`, `mazda_pm_gen_g_l`, `mazda_dpf_dp_kpa`, `mazda_regen_count`, `mazda_regen_distance_km`, `mazda_regen_flag`, `mazda_pcm_odometer_km`, `mazda_dpf_poll_ok` e `mazda_dpf_values_count`. I valori Mazda sono scritti solo nella riga del batch fresco, non ripetuti come se fossero nuovi.
- Aggiunto `010B` MAP in kPa solo quando dichiarato dalla bitmap Mode 01. Nessun DID proprietario EGT/turbo/EGR inventato; `22F469` EGR resta fuori finché layout payload e confronto a veicolo fermo non lo documentano.
- Simulatore coerente con indirizzamento Mazda e MAP; test JVM mirati inclusi NO DATA, NRC, header errato, setup fallito, errore trasporto e ripristino fallito. Simulazione/CI non equivalgono alla prova fisica su CX-3 e V-Linker, ancora necessaria.

## 1.0.0 (1)
- Nuova app distinta da Mazda OBD Lab 2.4.2: nome Sky-D Cockpit, package `com.antonio.skydcockpit`, installabile accanto alle versioni precedenti con archivio separato.
- Dashboard: preset Guida (iniziale), Motore, Diesel/DPF, Preferiti e Tutti; primi quattro strumenti in evidenza.
- Ultimo valore valido conservato tra cicli, con età e qualità; NO DATA/errori non azzerano la card.
- Barra collegamento Live: sorgente, ciclo, Hz, richieste, NO DATA, errori, latenza media e tensione adattatore ATRV quando disponibile.
- Pressione rail mostrata in bar in dashboard; valore originale kPa conservato nei dati/RAW.
- Schermo mantenuto acceso solo con sessione Live attiva.
- Test JVM aggiunti per conservazione valore, qualità NO DATA e parsing ATRV. Prova fisica aperta.

---

# Storico Mazda OBD Lab di origine

## 2.4.2 · Sky-D (33)
- Letture PCM sperimentali, confronto con il quadro, stima condizionale dell’intervallo DPF e simulazione a due soste. Registro JSON con riferimento manuale e misure calcolate. Confronto CSV offline limitato a segnali e unità riconosciuti.
- Pacchetto di test indipendente .sky. Test Python e JVM, compilazione, verifica della firma v2 e del manifest superati per la [build 63](https://github.com/AntonioKZ/mazda-obd-lab/actions/runs/52174740087). Verifica fisica ancora necessaria.

## 2.4.1 · ECU Explorer (32)
- Sessione separata HS e MS, controllo velocità, letture UDS del software e degli stati DTC per modulo. Inventario Car Scanner, demo e archivio JSON locale. Test Python, 40 test JVM e compilazione superati nella [build 62](https://github.com/AntonioKZ/mazda-obd-lab/actions/runs/52173626280). Verificate firma v2 e manifest. Aperto il collaudo con auto e telefono.

## 2.4.0 · Drive (31)
- Analisi locale di file CSV/JSON di Mazda OBD Lab. Grafici con cursore, scorrimento tra campioni con pedale D ≥ 80% e segnalibri. Mostra copertura, mancanze e pause senza unire intervalli oltre 15 secondi.
- Classificazione offline del testo DTC in inglese di Car Scanner. Le ripetizioni tra riepilogo OBD e singolo modulo vengono escluse a parità di codice, sottocodice e stato normalizzato.
- Il debug usa com.mazdaobdlab.drive e un archivio distinto per coesistere con le vecchie installazioni. Il pacchetto di rilascio resta invariato. Test Python e JVM, compilazione e verifica della firma v2 superati nella [build 61](https://github.com/AntonioKZ/mazda-obd-lab/actions/runs/52170953559). Restano le prove su telefono e auto.
- 2.3.1 verificata dalla [build 60](https://github.com/AntonioKZ/mazda-obd-lab/actions/runs/52170400916), inclusa verifica locale della firma v2 e del manifest. Nessuna prova fisica.

## 2.3.1 · Simulatore (30)
- Build 59 interrotta da una risposta simulata 016D di 12 byte anziché 11. Rimosso un byte dalla simulazione. Resta attivo il controllo della lunghezza reale. Ripetizione dei test in CI.

## 2.3.0 · Acquisizione motore (29)
- Prosegue dalla 2.2.2.1, build 58. Cinque schede e due profili, intervallo misurato e segnalibro di viaggio al prossimo campione.
- Confronto in lettura di turbo, rail, geometria ed EGR sul canale A. Aggiunti MAF, EGT, pressioni DPF separatamente disponibili, archivio RAW riapribile e simulazione estesa.
- Schema 2 additivo. Ogni canale è valorizzato solo nel proprio ciclo. Identificazione di build e commit nella schermata principale.
- Cinque test Python superati. Test Android e JVM affidati alla build del ramo. Collaudo su auto ancora da eseguire.

## 2.2.2.1 — benchmark error recognition (2026-12-19)
- Recognize BUS BUSY, DATA ERROR and annotated DATA/RX ERROR lines; count at most one error per attempt. NO DATA remains independent. No new ECU traffic. Regression tests added; CI and physical validation pending.

## 2.2.2 — Android benchmark candidate (2026-12-19)
- Passive Mode 01 attempt counters, NO DATA, selected transport errors and mean end-to-end latency; SIM/OBD distinguished. No extra commands. Counters are not validated sample rates or ECU latency. JVM tests added; CI and physical comparison pending.

## 2.2.2 — benchmark tooling (in progress)
- Builds 46–48 failed; corrected escaped carriage-return fixtures in CAF regression tests. CI revalidation passed in [build 50](https://github.com/AntonioKZ/mazda-obd-lab/actions/runs/49177334793) at a1e32c91; Android remains 2.2.1 (26). Physical comparison and Android benchmark integration pending.
- CI passed build 45. Offline CAF numbered replies now distinguish declared byte-count mismatch, invalid sequence/hex and structurally consistent length; no ISO-TP or semantic validation claimed. Regression tests added, CI pending.
- CI passed at e2dda58 (build 42). Added per-PID start interval rates, not validated sample rates; missing timestamps or clock resets suppress affected estimates. New regression tests pending CI.
- Offline JSONL analyzer: per-PID reply classifications and latency; CI passed at dc74fa5.
- Added observed start-to-start polling rate, with missing timestamps and clock resets reported; regression tests added, new CI pending. Not a validated sample rate or full session duration.
- Android APK unchanged; physical adapter comparison pending.

## 2.2.1 — 2026-12-13
- Italian descriptive catalog for 61 observed Mode 01 PIDs, eight categories, category filter and decoded values/units where existing decoder is available.
- Unknown PIDs remain visible; RAW-only entries do not imply validated decoding. No changes to polling, commands or stored trips.
- Catalog regression tests added; CI and vehicle validation pending. Detailed per-PID technical definitions remain to be verified.

## 2.2.0 — 2026-12-13
- PID Explorer for all advertised Mode 01 PIDs, latest RAW reply, attempt/reply counters and latency.
- Reply counters indicate matching prefix, not validated payload. Unknown decoders remain unvalidated. No additional polling or ECU writes.
- Regression tests added; CI and vehicle validation pending.

## 2.1.3 — 2026-12-13
- Dashboard shows all 20 decoded PID cards by default, including unsupported and missing values; live valid/supported counts and PID hex identifiers.
- Optional favorites view; new preference key avoids hiding newly available cards after upgrade.
- Adapter benchmark and per-PID historical reliability remain pending. CI and physical validation pending.

## 2.1.2 — 2026-12-13
- Explicit ATCAF1 / ATCFC1 setup, with adapter replies recorded in RAW logs; unsupported commands remain visible.
- Display Android versionCode 23.
- CI and physical multiframe validation pending; no claim of repaired vehicle communication.

# Changelog
## 2.0 RC1
- Migrazione a Kotlin e Compose. Scansione automatica, dashboard configurabile, DTC e letture sperimentali DPF.
- Trasporto Bluetooth a comandi limitati. Rimossi input libero e interrogazioni proprietarie non documentate.
- Simulatore dinamico, viaggi locali, GPS opzionale, stime ed esportazione CSV/JSON.
- Wrapper Gradle, test JVM e build Actions. Corretto il campione CAN per C1234.
## 1.0 alpha · 1f2018b
- Prototipo Java con lettura manuale, scansione, demo e condivisione log.
