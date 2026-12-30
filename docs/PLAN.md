## Sky-D Cockpit 1.5.8 · Accelerazioni leggibile
Criteri dallo screenshot HONOR 1.5.7: barra fullscreen tutta visibile, sicurezza una riga completa, controlli/preset/ARMA senza tagli, metriche 3x2 portrait, split/grafici/leggende/parametri/qualità/migliore completi, auto-fit senza ellissi essenziali, no scroll portrait/landscape/font grande. Funzioni/tooltip/report invariati; prova HONOR resta verdetto.

## Sky-D Cockpit 1.5.7 · Accelerazioni
Obiettivo: misurare accelerazioni ripetibili senza interazione in movimento e senza incoraggiare prove su strada. Scheda fullscreen/no-scroll con avviso permanente area chiusa/legale/passeggero; intervalli a passi 10 km/h da fermo e rolling, armamento validato, partenza automatica interpolata da timestamp 010D, split ogni 10 km/h, distanza/accelerazione g, marcia/cambi, potenza/coppia stimate, parametri motore/DPF, qualità campionamento/incertezza, quattro grafici inclusa caratteristica potenza–giri, report automatico, storico/migliore, export ZIP JSON/CSV senza GPS/VIN, annulla/ripeti e tooltip. Core rapido automatico solo offline; nessun cambio profilo/ricollegamento in movimento. Accettazione: test motore/split/interpolazione/incompleti/report/storico/export/layout/tooltip/simulatore, JVM/Python, APK stessa firma audit completo, commit/push/CI se osservabile, mock dichiarato, prova HONOR/simulatore e veicolo solo in area chiusa/legale come verdetto.

## Sky-D Cockpit 1.5.6 · Tooltip indicatori e leggende Grafici
Tooltip dettagliati su Sport/Consumi/Grafici e leggende a griglia senza sovrapposizioni; fullscreen/no-scroll preservato. Prova HONOR resta verdetto.

## Sky-D Cockpit 1.5.5 · Potenza, grafici, icona
- Modello potenza fuel-LHV/rendimento variabile con controlli aria/dinamica, incertezza e calibrazione; Grafici temporali fullscreen; adaptive icon. Prova HONOR/veicolo resta verdetto.

## Sky-D Cockpit 1.5.4 · Sport motorsport colorata
Obiettivo: grafica tachimetri più bella/colorata ispirata dashboard motorsport senza perdere fullscreen senza scroll/tagli. Gauge Compose Canvas: arco spesso con zone normale verde/ciano, attenzione giallo/arancio, limite rosso, blu freddo temperature, tacche/numeri scala, lancetta luminosa, mozzo, digitale grande, glow sobrio, carbonio scuro; marcia racing/shift-light; barre segmentate MAP/rail/pedale/EGT/DPF e Consumi coerente. Soglie prudenti dichiarate visive indicative, non limiti ufficiali/diagnosi; leggibilità sole/notte, età/qualità, niente animazioni pesanti. Accettazione: mock verticale/orizzontale, test layout/soglie/JVM/Python, APK stessa firma audit/packaging, commit/CI, prova HONOR verdetto.

## Sky-D Cockpit 1.5.3 · Sport/Consumi fullscreen senza scroll
Causa screenshot HONOR 936×2048: Sport/Consumi erano dentro header+guida+tab+titoli+scroll verticale; gauge fissi 168dp e, in verticale, Row velocità/giri e card marcia erano figli multipli di BoxWithConstraints quindi sovrapposti, tagliando gli indicatori. Obiettivo: entrando in Sport o Consumi, modalità immersiva automatica con sole barra minima 36dp (uscita, cambio Sport/Consumi, stato connessione, export), safe-area/cutout, nessun header/log/guida/tab/titolo lungo e nessuno scroll. Griglie BoxWithConstraints con pesi riga somma 1 in verticale/orizzontale; gauge dimensionati dalla cella e completi; font sistema grande con dettagli nascosti e fattori ridotti. Sport mostra marcia, velocità, giri, acqua, olio, MAP/boost, rail, pedale, EGT, consumo istantaneo, tensioni, trigger/PM/distanza/contatore DPF e rapporto giri/velocità. Consumi mostra istantaneo/portata/livello/autonomia, sessione/viaggio/rifornimento completi, DPF/baseline/precedente; reset/prezzo/capacità in dialogo secondario. Registrazione viaggio resta composta con movableContent e continua in fullscreen. Accettazione: test layout HONOR verticale/orizzontale/font grande, JVM/Python, mock dichiarato, APK stessa firma audit/packaging, commit/CI, prova HONOR come verdetto.

## Sky-D Cockpit 1.5.2 · sessione 2048 + Sport/Consumi
Obiettivo: correggere bug reali sessione 2048 e aggiungere quadro Sport e Viaggio/Consumi senza distrarre alla guida. Viaggio segmentato/ripresa automatica, copertura manifest e tratti snapshot mancanti senza duplicati; export unico con duplicati/procedura/baseline automatica su tutti i pulsanti; DTC UDS NRC78, stati flag, MS cluster candidato, P1140 PCM; Core rapido senza rotanti mantenendo DPF 20 s; statistiche fresh-only. Sport: tachimetri velocità/giri/acqua/olio, marcia 01A4 letta o stima giri/velocità calibrata/incerta, MAP/boost/rail/pedale/EGT/tensioni/DPF con età/qualità. Consumi: sessione/viaggio/rifornimento persistenti, stime dichiarate, prezzo/capacità, autonomia/costo/soste/confronti/reset separati, log/export. Accettazione: 92 JVM+5 Python, APK stessa firma audit classi/packaging, commit/CI, mock layout dichiarato, poi prova HONOR/veicolo come verdetto.

## Sky-D Cockpit 1.5.1 · correzione 018B e diagnostica temporale
Obiettivo: usare il report ChatGPT sui log 29/12/2026 solo per migliorie verificate. Antonio conferma cali di spinta solo ipotizzati, non avvertiti. Correggere trigger `018B` byte×100/255 con raw byte e migrazione baseline schema1→2; profilo Diagnostico rapido sequenza 0170/0187/016D/010C/0149/010D/0105 + rotazione ridotta, timestamp per risposta, interpolazione/errori sostenuti turbo-rail; marker preventivo generico sicuro con nota successiva; baseline condizioni confrontabili, minimo caldo mediane/percentili, curve Δp/MAF-temp; DTC permanenti già presenti, freeze frame Mode02 whitelist read-only e P1140 evidenziato. Accettazione: 81 JVM+5 Python, APK completo stessa firma 1.5.0 audit classi, poi prova HONOR a fermo/minimo caldo e breve viaggio passeggero.

## Sky-D Cockpit 1.5.0 · guida, ECU separate, baseline, filtro gasolio
Obiettivo: Antonio non deve decidere ogni volta che log fare/cosa inviare. Scheda Guida con procedure A controllo completo a fermo/baseline, B viaggio, C solo invio log, checklist automatica e unico ZIP finale con avviso duplicati. ECU separabili PCM/HS/MS/singola/tutte in sola lettura (`22F188/F180/F187`, DTC `1902FF`, DPF PCM), EPB/CMU known_not_addressed senza indirizzi inventati. Baseline etichettabili con RAW, storico/export/import e confronto a soglie trasparenti per anomalie/degrado nel tempo; riferimento iniziale 29/12/2026 dai log 1.4.1. Filtro gasolio: sedimentor switch on/off, P1140:00/spia chiave, DID non verificato dichiarato, checklist scarico/ml e registro manuale. Accettazione: test JVM/Python, APK completo stessa firma 1.4.1 verificato classe per classe, poi prova HONOR a fermo (procedura A) come verdetto.

## Sky-D Cockpit 1.4.1 · correzione crash avvio
Obiettivo: correggere apertura/chiusura immediata 1.4.0 su HONOR senza perdere UI compatta/correzioni 1.4. Causa dimostrata da confronto DEX: 1.298 classi della 1.3.2 funzionante assenti nella 1.4.0 (AndroidX Core/Lifecycle Compose/ViewModel/Emoji2/Graphics Path), mentre manifest/UI le richiedevano. Accettazione: ricompilazione con dipendenze runtime complete, zero classi dipendenza 1.3.2 mancanti, zero duplicati, test JVM/Python, packaging/firma verificati, stessa firma 1.4.0, poi prova HONOR installazione/apertura come verdetto.

## Sky-D Cockpit 1.4.0 · dashboard densa e correzioni dati
Obiettivo: liberare la Live dal grande pannello export/log, vedere più valori su HONOR verticale/orizzontale e correggere limiti osservati nella sessione 1.3.2. Header compatto, export sempre raggiungibile, dettagli log espandibili chiusi di default, toggle Più dati, griglia 2/3/4 colonne, preset arricchiti, Registra viaggio evidente ma compatto. Qualità FRESH/STALE reale, ATRV ogni 30 s, 01A4 non chiamato marcia, EGR saturo marcato, 018B zero non disponibile, viaggio schema 5 generato dagli snapshot se registrazione esplicita assente. Accettazione: test JVM/Python/CI, APK packaging verificato, poi prova HONOR verticale/orizzontale e ZIP reale.

## Sky-D Cockpit 1.3.2 · correzione packaging/installazione
Causa: manifest `extractNativeLibs=false` ma native library compresse nell’APK manuale 1.3.1; la 1.1.0 funzionante le aveva STORED. Accettazione: APK con `.so` STORED e page-aligned, `resources.arsc` STORED, zipalign/apksigner/aapt2 verificati, installazione e apertura su HONOR, poi Live/ECU a veicolo fermo ed export unico ZIP.

## Sky-D Cockpit 1.3.1 · correzione avvio
Causa individuata negli APK manuali 1.2.0/1.3.0 incompleti (risorse/`R`/manifest fuso/native mancanti), non nel solo log. La 1.3.1 impacchetta l’APK completo e rende lo startup fail-safe: errore log visibile e fallback in memoria esportabile, app utilizzabile. Accettazione: apertura su HONOR, poi Live/ECU a veicolo fermo ed export unico ZIP.

## Sky-D Cockpit 1.3.0 · log completo ed export unico
Obiettivo approvato da Antonio: log automatico dall’apertura app, senza connessione automatica, e pulsante unico “Esporta tutto per Giacomina”. Sessione persistente append-only con coda writer, eventi JSONL sequenziati, RAW/valori/DTC/ECU/viaggio collegati, ZIP con manifest/riepilogo/checksum, privacy senza GPS/VIN/MAC completo, retention 10 sessioni/100 MB e limite 25 MB/sessione. Export singoli mantenuti. Accettazione software: test ZIP/redazione/retention/riapertura/troncamento e simulazione completa; accettazione fisica: prova a veicolo fermo, export ZIP e analisi del contenuto reale.

## Sky-D Cockpit 1.2.0 · CAF e PID supportati
Obiettivo: recuperare i canali standard già presenti ma scartati dal parser CAF (EGR, boost comandato, VGT, EGT, Δp DPF, MAF), accettare `220380` a 4 byte senza inventare semantica, decodificare i PID supportati osservati con formule SAE certe e lasciare RAW-only `018C`/`0192`. Schema viaggio 4 additivo, polling a livelli, simulatore nel formato multi-frame reale, dashboard con canali raggruppati ed età. ECU sola lettura: inventario HS/MS candidati fissi, EPB/CMU noti ma non indirizzati finché indirizzi non accertati; nessuna scansione arbitraria, scrittura, DTC clear o attuazione. Prossimi dati fisici utili: export ECU HS/MS a veicolo fermo (Antonio li farà successivamente), screenshot Diesel/DPF 1.2.0, eventuale confronto DPF con strumento di riferimento e log durante rigenerazione senza guardare il telefono alla guida. Odometro PCM 127864 km già confermato corretto il 2026-12-29.

## Sky-D Cockpit 1.1.0 · Live Mazda DPF
Obiettivo: portare in Live/registrazione viaggio i DID DPF Mazda già presenti nella sessione ECU (`22042C`, `22042D`, `22F47A`, `220432`, `220434`, `220380`, `22DD01`) senza scritture ECU, DTC clear o rigenerazioni. Batch lento ogni 20 secondi, header ELM temporaneo `7E0` con filtro `7E8`, ripristino standard sempre tentato e sessione fermata se il ripristino è incerto. Dashboard Diesel/DPF basata sui valori Mazda; schema viaggio 3 con colonne esplicite solo al batch fresco; RAW JSONL con fase `mazda_dpf_live`.

Accettazione software: test JVM negativi su NO DATA, NRC, header errato, setup/trasporto/ripristino falliti; simulatore coerente; MAP `010B` solo se in bitmap; nessun EGT/turbo/EGR proprietario inventato e `22F469` fuori finché non documentato e confrontato fisicamente. Accettazione fisica ancora aperta: veicolo fermo, poi breve viaggio da passeggero, verifica che dopo ogni batch i PID standard riprendano e confronto scale con riferimento indipendente.

## 2.4.2 · Prova Mazda
[Verifiche previste](SKYACTIV.md). Controllare scarto dell’odometro e ripetibilità a due soste sulla stessa vettura. Accettare ogni DID solo dopo il confronto con un riferimento. Preservare i canali CSV senza promuoverli automaticamente a misure proprie.

## 2.4.1 · ECU Explorer
La scheda ECU implementa il profilo di lettura documentato in [EXPLORER.md](EXPLORER.md). Confrontare i software di ogni indirizzo con Car Scanner, verificare gli esiti DTC e salvare lo stato di compatibilità delle due reti. EPB e CMU solo da report.

# Sviluppo e collaudo

[Versioni previste, obiettivi e stato effettivo](ROADMAP.md)

## 2.4.0 · Analisi offline
Aprire file locali senza importazione permanente e senza inviare dati all’esterno. Obiettivo di parità dei riepiloghi sullo stesso export CSV e JSON. Verificare su telefono il selettore Android, il cursore su file con campioni mancanti e le categorie DTC del testo incollato. La scheda non aggiunge una scansione multicanale alla lettura OBD standard.
Il passo successivo è confrontare i frame grezzi reali con i canali supportati e decidere se l’intervallo di acquisizione è sufficiente. Nessun PID proprietario attivo.

## 2.3.0 · Acquisizione su strada
Il profilo Completo richiede i PID decodificabili dichiarati più una voce dell’esploratore a rotazione. Ripresa mantiene la priorità a regime, velocità, pedale D, coppie, turbo, geometria, rail, MAF, portata e tensione, più un PID a rotazione. Pausa rispettivamente 500 o 200 ms dopo il ciclo senza ripetizioni immediate per NO DATA. L’intervallo mostrato è quello misurato tra due cicli. Il tempo dei singoli PID differisce entro il ciclo. Per il dettaglio usare il JSONL.
Accettazione da completare con il veicolo in sosta e la verifica dei frame multiriga. Sessioni in primo piano e comandi di sola lettura. Resta aperto il confronto con strumento di riferimento.

## Piano storico · obiettivo 2.0 Complete Edition
La baseline non definiva pacchetti di lavoro. Questa ripartizione segue le dipendenze tecniche. Il rilascio rimane candidato fino al collaudo.

| WP | Risultato nel codice | Criterio ancora aperto |
|---|---|---|
| 0 | Audit 1f2018b, verifica repository pubblico | chiuso |
| 1 | Kotlin, Compose, wrapper 8.9, separazione UI e protocollo | verifica su Android 8 e 15 |
| 2 | SPP, limiti di frame e timeout, lista comandi ammessi | connessione e recupero dopo perdita segnale |
| 3 | Bitmap 01, catalogo, ricerca A6 | confronto quadro ed eventuale documentazione Mazda |
| 4 | Dashboard adattiva e selezione persistente | leggibilità su telefono |
| 5 | DTC 03/07/0A e due sensori DPF | confronto con strumento di riferimento |
| 6 | Viaggi, stime, GPS e file locali | percorso campione e selettore documenti Android |
| 7 | Simulatore, test JVM e controlli di sicurezza | collaudo integrato |
| 8 | CI e pacchetto Android | installazione, firma stabile e accettazione fisica |
| 9 | Contratto di scambio proposto | concordare importatore AutoCare Manager |

## Architettura e vincoli
MainActivity coordina una sessione alla volta. Elm serializza le richieste su RFCOMM e applica Obd.allowed prima di scrivere. Simulator sostituisce la funzione di interrogazione. Obd gestisce maschere, unità e codici. La UI riceve una mappa a fine ciclo con intervallo aggiuntivo di 500 ms su ELM. Il periodo dipende dall'adattatore. I PID nascosti continuano ad alimentare il viaggio. TripStats integra velocità e portata con trapezi, scarta intervalli oltre 15 secondi e calcola L/100 km solo su campioni abbinati dopo 100 m.

## Roadmap di rilascio
Prima verificare installazione e simulazione con la procedura di collaudo. Poi eseguire il banco fisico, registrare le differenze e ripetere i test dopo ogni correzione. Pubblicare una versione stabile solo con esito documentato e chiave di distribuzione custodita dal proprietario. Mantenere disabilitati i DID privi di evidenza. Avviare WP9 con campioni SIM e consenso esplicito per eventuali dati reali.
