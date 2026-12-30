## Sky-D Cockpit 1.5.7 · Accelerazioni
Test aggiunti `AccelerationTest` (8): configurazione passi 10 km/h standing/rolling e split; 0–100 sintetico con interpolazione, distanza, accelerazione/g, potenza/coppia, cambi 1→2→3→4, frequenza/incertezza; rolling 40–100 con attraversamenti esatti; rifiuto armamento a velocità incompatibile; annulla/rallentamento/timeout/disconnessione senza tempi inventati; CSV/JSON/storico/migliore e ZIP sessione `accelerazioni/` con manifest/riepilogo e privacy GPS/VIN; profilo simulatore partenza/cambi/stop; layout pesi somma 1 verticale/orizzontale/font grande. `IndicatorHelpTest` aggiornato: inventario Accelerazioni 30 voci, 55 spiegazioni uniche, avvisi sicurezza/GPS/banco. Esiti locali: 117 JVM + 5 Python superati. Mock accelerazioni è anteprima layout con valori sintetici, non screenshot HONOR; prova HONOR/simulatore e veicolo in area chiusa/legale resta il verdetto.

## Sky-D Cockpit 1.5.6 · tooltip indicatori e leggende Grafici
Test aggiunti `IndicatorHelpTest`: inventario completo Sport/Consumi/serie Grafici, campi tooltip non vuoti e dettagliati, dichiarazioni stima/non diagnosi per marcia/potenza/consumi/DPF, geometria leggende su pannelli conservativi HONOR verticale/orizzontale con fontScale 1/1,5/2 e statistiche compatte. Esiti locali: 109 JVM + 5 Python superati. APK locale commit 2f21a34: 152 voci, resources.arsc/.so STORED, zipalign -c -p OK, apksigner v2/v3 stessa firma 1.5.5, aapt2 1.5.6/15 minSdk 26 targetSdk 35 senza INTERNET, 13.647 classi DEX uniche/0 duplicati e classi critiche/R presenti. CI non confermata dal connettore. Mock tooltip/grafici è anteprima layout, non screenshot HONOR; prova HONOR resta il verdetto.

## Sky-D Cockpit 1.5.5 · Potenza, grafici, icona
- Test modello potenza scenari noti/minimo/fallback/calibrazione, smoothing/picchi, finestre/statistiche/gap/downsampling/layout grafici e risorse icona.

## Sky-D Cockpit 1.5.4 · Sport motorsport colorata
Test aggiunti `SportGaugeZoneTest`: bande giri/temperature ordinate, valori mancanti neutri, frazioni clampate, tensione e copertura scale senza vuoti; layout fullscreen 1.5.3 invariato e riverificato. Esiti locali: 98 JVM + 5 Python superati. APK locale da commit `540f352` (build `local-540f352`): 139 entry come 1.5.3, `resources.arsc`/`.so` STORED, zipalign -c -p OK, apksigner v2/v3 stessa firma 1.5.3 (`306b968a…`), aapt2 1.5.4/13 minSdk 26 targetSdk 35 senza INTERNET. Audit DEX vs 1.5.3: 13.120 classi uniche, zero duplicati, nessuna dipendenza/R mancante (3 differenze solo sintetiche Sport), 12 nuove. Mock verticale/orizzontale è anteprima layout, non screenshot HONOR. CI GitHub non confermata: il connettore non espone lo stato Actions; prova HONOR verticale/orizzontale resta il verdetto.

## Sky-D Cockpit 1.5.3 · Sport/Consumi fullscreen
Causa screenshot HONOR 936×2048: header+guida+tab+titoli+scroll e gauge fissi 168dp; in verticale Row velocità/giri e card marcia erano figli multipli di `BoxWithConstraints`, quindi sovrapposti e tagliati. Test aggiunti `FullscreenSportConsumptionLayoutTest`: griglie Sport/Consumi con pesi somma 1 e altezza totale entro contenuto conservativo HONOR verticale 348×740dp e orizzontale 776×312dp, degradazione fontScale 1.5 (dettagli nascosti, fattore ridotto), diametro gauge mai oltre cella. Esiti locali: 95 JVM + 5 Python superati. APK locale da commit `1f00796` (build `local-1f00796`): 59 jar runtime, R.jar esatto 77 classi, manifest/risorse 1.5.2 patchati solo versione 1.5.3/12, nessun INTERNET, 139 entry, `resources.arsc`/`.so` STORED, zipalign -c -p OK, apksigner v2/v3 stessa firma 1.5.2 (`306b968a…`). Audit DEX vs 1.5.2: 13.111 classi uniche, zero duplicati, nessuna classe dipendenza/R mancante (36 differenze solo sintetiche app), 69 nuove. CI GitHub build 81 su `1f00796` riuscita: https://github.com/AntonioKZ/mazda-obd-lab/actions/runs/52616031427 . Mock fullscreen è anteprima layout, non screenshot HONOR; prova HONOR verticale/orizzontale resta il verdetto.

## Sky-D Cockpit 1.5.2 · sessione 2048 + Sport/Consumi
Test aggiunti `Session2048FixesTest`: NRC78 PCM/SRS e solo-pending, flag incompleto non attivo, MS cluster escluso da MS/Tutte ma singola possibile, Core rapido senza rotanti e ciclo stimato <500 ms a 56 ms/comando, statistiche fresh-only (interpolazione/minimo/curva), copertura viaggio con soli tratti mancanti, duplicati export ignorando eventi UI, baseline auto selected/latest/initial e origine manifest, guida missing, marcia 01A4 letta/neutro/incerta + stima/apprendimento, consumi/soste/autonomia/costo/reset. Esiti locali: 92 JVM (91 puri manuali + DashboardLayout compilato nel build completo) + 5 Python superati. Mock Sport/Consumi è anteprima layout, non screenshot HONOR. CI/prova veicolo distinte.

## Sky-D Cockpit 1.5.1 · report esterno e diagnostica
Test aggiunti `DiagnosticsTest` (interpolazione senza estrapolazione, errore sostenuto, minimo caldo mediane/percentili, curva Δp/MAF, avvisi confrontabilità, freeze frame/whitelist) e aggiornati Powertrain/Baseline/LiveDiesel (018B byte45→17,647% + raw, sequenza diagnostica esatta + 2 rotanti, migrazione baseline schema1→2 senza doppia conversione, MAP 010B in rotazione diagnostica). Esiti locali: 82 JVM + 5 Python superati. Gradle wrapper locale non scaricabile in ambiente; compilazione manuale Kotlin 2.0.21 + Compose plugin embeddable, test JUnit con org.json prima di android.jar. CI/prova HONOR distinte e da confermare. Il calo di spinta nel report era ipotizzato, non avvertito da Antonio.

## Sky-D Cockpit 1.5.0 · guida/ECU/baseline/filtro gasolio
Test aggiunti `BaselineGuideTest`: baseline round-trip/confronto/DTC, store ed eventi filtro gasolio manuali, procedure guida A/B/C, piani ECU PCM/HS/MS/singola/tutte, simulatore ALL/SINGLE, divieti VIN `22F190` e cancellazione DTC. Esiti locali: 76 test JVM e 5 test Python superati. APK locale assemblato con set runtime completo (58 jar) e classi `R` rigenerate da entrambi i DEX 1.4.1 inclusi array `styleable`; manifest fuso 1.4.1 patchato solo versionCode 9/versionName 1.5.0 (componenti AndroidX Startup/Emoji2/ProfileInstaller e permessi preservati, nessun INTERNET). Audit DEX vs 1.4.1: 12.996 classi uniche, zero duplicati; nessuna classe dipendenza/R mancante (65 differenze solo sintetiche app rinominate dalla nuova UI), 179 classi nuove. Entry 136 come 1.4.1, `resources.arsc`/`.so` STORED, zipalign -c -p OK, apksigner v2/v3, stessa firma 1.4.1 (`306b968a…`). CI e prova HONOR da confermare separatamente; simulatore non equivale a centraline reali, EPB/CMU non indirizzati e DID sedimentor switch non verificato.

## Sky-D Cockpit 1.4.0 · dashboard densa
Test aggiunti/aggiornati: colonne dashboard dense/normali e fontScale, STALE dopo soglia, 018B zero assente, 01A4 stato raw/rapporto, EGR saturo unreliable, export con viaggio generato dagli snapshot schema 5 senza latitudine e manifest trip_source. Esiti locali: 71 test JVM e 5 test Python superati. Anteprima grafica generata è un mock coerente, non screenshot HONOR. CI e prova fisica restano distinte.

## Sky-D Cockpit 1.3.2 · packaging native library
Diagnosi confronto 1.1.0/1.3.0/1.3.1: manifest 1.1.0 e 1.3.1 entrambi `extractNativeLibs=false`, minSdk 26, targetSdk 35, debuggable true; firme apksigner valide (1.1.0 v2, 1.3.1 v2+v3). Differenza decisiva: in 1.1.0 le quattro `libandroidx.graphics.path.so` sono ZIP STORED; in 1.3.1 sono DEFLATE. Con estrazione native disabilitata Android le carica direttamente dall’APK e richiede entry non compresse/allineate a pagina, quindi l’installer HONOR rifiuta il pacchetto. Verifica 1.3.2 eseguita: `.so` STORED e page-aligned (`zipalign -c -p -v 4` OK), `resources.arsc` STORED, `apksigner verify --verbose` v2+v3 OK, `aapt2 dump badging/xmltree` 1.3.2 (6) minSdk 26 targetSdk 35 senza INTERNET, dexdump BuildConfig VERSION_CODE 6 / VERSION_NAME 1.3.2 e classi principali/R presenti; differenze di contenuto rispetto alla 1.3.1 limitate a manifest e classes2.dex (versione). CI GitHub build 73 su commit `ffec032` riuscita (testDebugUnitTest + assembleDebug), 5 test Python locali superati. Prova installazione/apertura HONOR da confermare separatamente.

## Sky-D Cockpit 1.3.1 · correzione avvio e log fail-safe
## Sky-D Cockpit 1.4.1 · crash avvio 1.4.0
Diagnosi: Antonio ha riferito 1.4.0 installata ma apertura/chiusura immediata su HONOR. Entrambi gli APK 1.3.2/1.4.0 avevano 136 entry e manifest/risorse/native equivalenti; `classes.dex` identico, `classes2.dex` 5.402.420 → 4.410.036 byte. Confronto classi definite dexdump: 1.3.2 12.858 uniche; 1.4.0 11.612 uniche con 57 duplicati; 1.298 classi presenti nella 1.3.2 assenti nella 1.4.0 (circa 262 androidx/core/view, 118 emoji2, 58 core/util, 54 core/widget, 42 lifecycle/compose, 22 lifecycle/viewmodel, 13 graphics/path, più checker/errorprone/annotazioni). Manifest 1.4.0 dichiarava `androidx.emoji2.text.EmojiCompatInitializer` assente e MainActivity usava `LifecycleStartEffect` assente: crash deterministico di classe mancante all’avvio, eccezione esatta non osservata senza logcat HONOR.
Correzione 1.4.1 (8): sorgenti 1.4 ricompilati kotlinc 2.0.21 + plugin Compose con 58 jar runtime completi (41 AAR trasformati, repackaged Emoji2, 16 jar puri inclusi arch-core-common/JSR-305), d8 su app+R+dipendenze. Classi definite 12.882 uniche, zero duplicati; nessuna classe dipendenza 1.3.2 mancante (37 differenze solo sintetiche app rinominate); ripristinate 1.262/1.298 classi assenti nella 1.4.0 (36 residue sintetiche vecchia UI). Fail-safe sincrono `setContent` con schermata errore nativa. Test locali 71 JVM + 5 Python superati. APK aapt2 1.4.1/8 min26 target35 nessun INTERNET, apksigner v2/v3 stessa firma 1.4.0 (`306b968a…`, diversa da 1.3.2 `ee23c068…`), zipalign -c -p, resources/.so STORED. CI e prova HONOR da confermare separatamente.

Diagnosi APK manuali 1.2.0/1.3.0: 7 file, `resources.arsc` 40 byte, zero classi `R`, manifest non fuso, native `libandroidx.graphics.path.so` assente; la 1.1.0 funzionante ne aveva 139 con risorse complete. Test aggiunti: fallback memoria ZIP/redazione/assenze dichiarate/eventi scartati e failure file-log rilevabile senza crash. Esiti locali: 68 test JVM e 5 test Python superati. APK 1.3.1 completo verificato con aapt2 (1.3.1/5, minSdk 26, targetSdk 35, nessun INTERNET), apksigner v2/v3, zipalign e dexdump (MainActivity/AppSessionLog/MemorySessionLog/BuildConfig e classi `R` presenti). CI e prova fisica HONOR da confermare.

## Sky-D Cockpit 1.3.0 · log sessione
Test aggiunti in `SessionLogTest`: ZIP completo con manifest, riepilogo, eventi, RAW, viaggio JSON/CSV ed ECU; SHA-256 verificati; GPS/VIN/MAC assenti; export senza viaggio/ECU con assenze dichiarate; riapertura sessione precedente dopo crash simulato; marker di troncamento; retention con protezione attiva/precedente; redazione senza perdere RAW OBD. Esiti locali: 66 test JVM e 5 test Python superati; ZIP di sessione completa ispezionato nei test. Gradle locale non usato per il daemon incompatibile: compilazione manuale kotlinc 2.0.21 + plugin Compose, d8/aapt2/apksigner. Prova fisica su CX-3/V-Linker resta distinta e necessaria.

## Sky-D Cockpit 1.2.0 · CAF, PID estesi, ECU inventario
Test aggiunti: fixture anonimizzate derivate dai formati RAW reali 2026-12-29 per CAF con padding (`0169`, `0170`, `0171`, `0178`, `017A`, `0168`), formato conteggio inline, negativi per conteggio/sequenza/prefisso errati e risposta troncata; maschere boost solo canali dichiarati; decoder scalari/raggruppati nuovi inclusi sentinelle NOx/medie rigenerazione e RAW-only `018C`/`0192`; `220380` a 1 e 4 byte e lunghezze invalide; polling a livelli solo su PID dichiarati con rotazione medi/lenti/sconosciuti; schema viaggio 4; simulatore CAF con padding che risponde a tutti i gruppi dichiarati. Nessun dato reale, GPS o VIN nei test.
Esiti: 61 test JVM e 5 test Python superati localmente; CI GitHub build 69 su commit `4470700` completata con successo (testDebugUnitTest + assembleDebug), artifact `Mazda-OBD-Lab-v1.2.0-4470700-b69`. APK locale assemblato manualmente dagli stessi sorgenti (cache Gradle locale non risolveva il plugin offline): pacchetto `com.antonio.skydcockpit`, 1.2.0 (3), minSdk 26, targetSdk 35, nessun permesso INTERNET, firma debug locale diversa da 1.1.0/CI (in caso di conflitto esportare i viaggi e disinstallare la precedente). La prova fisica 1.2.0 su CX-3/V-Linker resta necessaria e distinta da simulatore/CI.

## Sky-D Cockpit 1.1.0 · Live Mazda DPF
Test JVM mirati aggiunti in `LiveDieselTest`: whitelist esatta dei sette DID Live e rifiuto di `22042B`, `220435`, `22F469`, scritture e header arbitrari; sequenza setup → DID → ripristino; NO DATA, risposta negativa UDS NRC e header `7E9` come valori mancanti; setup non confermato senza invio DID; errore di trasporto con ripristino tentato e rilancio; ripristino fallito con letture conservate nell'eccezione e tutti i comandi di restore tentati; simulatore che richiede indirizzamento `7E0`/`7E8` e poi ripristina il polling standard; MAP `010B` solo con bitmap che lo dichiara; analisi schema viaggio 3 con colonne Mazda e righe senza batch vuote.

Build locale e CI: 58 test JVM e 5 test Python superati; [build 67](https://github.com/AntonioKZ/mazda-obd-lab/actions/runs/52398904839) su commit `5ec406c` completata con successo (testDebugUnitTest + assembleDebug), artifact `Mazda-OBD-Lab-v1.1.0-5ec406c-b67`. APK locale verificato: pacchetto `com.antonio.skydcockpit`, versione 1.1.0 (2), minSdk 26, targetSdk 35, nessun permesso INTERNET, firma APK v2 (certificato debug locale, può differire da quello CI: in caso di conflitto firma disinstallare la precedente o usare l artifact CI). Simulazione e CI verificano protocollo software e regressioni, non la compatibilità fisica: resta necessaria prova a veicolo fermo e poi breve viaggio da passeggero con V-Linker, confronto RAW e, se possibile, strumento di riferimento per scale PM/distanza/flag.

## 2.4.2 · Sky-D
Sei prove aggiunte su decodifica, formati errati, liste di richieste e velocità, condizioni per la stima dell’intervallo, due formati CSV. Verifiche su veicolo e telefono aperte. Seguire [procedura e limiti](SKYACTIV.md).

- La [build 63](https://github.com/AntonioKZ/mazda-obd-lab/actions/runs/52174740087) ha completato 5 test Python, testDebugUnitTest (46 test nel codice) e assembleDebug. Verificati digest dell’archivio Actions, firma APK v2, integrità e manifest.
- Mazda-OBD-Lab-v2.4.2-a9b6bc8-b63.apk · SHA-256 `422a7ef05c412e46d431bc5060b3dd2e42d5c3a7a7e103a3eb9910dc64f730ef`.
- Pacchetto com.mazdaobdlab.sky versione 2.4.2 (33), minSdk 26, targetSdk 35, backup disabilitato, permesso INTERNET assente. I certificati debug delle due build differiscono. I due pacchetti sono distinti e gli archivi esistenti restano separati. La versione 2.4.2 include le funzioni della 2.4.1.

## 2.4.1 · ECU
Test aggiunti per filtraggio indirizzo, segmentazione e padding, maschere DTC, comandi esclusi, rifiuto di rete, simulatore, archiviazione e import senza identificativi personali. I test su telefono, vLinker e vettura restano aperti. La [build 62](https://github.com/AntonioKZ/mazda-obd-lab/actions/runs/52173626280) ha superato i 5 test Python, testDebugUnitTest (40 test nel codice) e assembleDebug. Controllati hash dell’archivio Actions, firma APK v2, integrità e manifest. Pacchetto com.mazdaobdlab.ecu versione 2.4.1 (32), minSdk 26, targetSdk 35, backup disabilitato, permesso INTERNET assente.
- Mazda-OBD-Lab-v2.4.1-8523d66-b62.apk · SHA-256 `4b4722922dee02c83fb0adf0efede838fcdbb9b6d7f5efca45ddac0cac72fe8c`.

## 2.4.0 · Drive
- La build 60 di 2.3.1 ha superato i test Python e JVM e creato un APK con firma v2 verificata. I certificati debug delle build 58 e 60 differiscono. La variante debug Drive usa ora un pacchetto distinto. Non disinstallare la serie precedente per provarla.
- Aggiunte prove di compatibilità tra CSV e JSON, conservazione dei null, copertura, intervalli mancanti, origine mista, tempi non ordinati, eventi e classificazione di report sintetici. La [build 61](https://github.com/AntonioKZ/mazda-obd-lab/actions/runs/52170953559) ha superato i cinque test Python, testDebugUnitTest e assembleDebug. La suite contiene 35 test JVM.
- APK di collaudo Mazda-OBD-Lab-v2.4.0-0d99c9f-b61.apk, SHA-256 `794591d03ae35651ba5794f78186fcaa33afa235031d64fd78b098d42a45a0eb`. Verificati il digest dell’archivio Actions, l’integrità dell’APK e la firma v2. Il manifest indica pacchetto com.mazdaobdlab.drive, codice 31, minSdk 26, targetSdk 35, backup disattivato e nessun permesso INTERNET. Nessuna chiave di produzione inclusa.
- Verifiche manuali aperte su telefono e auto. Aprire lo stesso viaggio nei due formati e confrontare km, litri, L/100 km e numero di righe. Verificare che un report con voci incomplete e storiche non le classifichi come guasti del ciclo. Una descrizione DTC senza stato resta da verificare.

## 2.3.0 · Procedura di verifica
- Test automatici aggiunti per risposte multiple, maschere, conflitti, unità, errori, segno DPF e profili. Cinque prove Python locali superate. Test JVM e APK demandati ad Actions. Nessun SDK Android locale.
- Verificare che il simulatore esteso mostri i confronti in Motore e che cambiare scheda durante una registrazione mantenga la raccolta. Dopo la disconnessione verificare l’esportazione del RAW anche al riavvio.
- Con veicolo fermo confrontare i due profili sullo stesso adattatore. Controllare le maschere e il tempo tra cicli, anche in caso di NO DATA. Non attribuire a un guasto una lettura assente. Solo il passeggero può usare il segnalibro durante il viaggio.

# Rapporto di collaudo · 2.0 RC1
Codice app 77c50ed. Android SDK 35, Gradle 8.9, OpenJDK 21 locale. Target Mazda CX-3 1.8 Skyactiv-D 2018.

## Verifiche software
- Build intermedia [c149306](https://github.com/AntonioKZ/mazda-obd-lab/actions/runs/48903181926) riuscita su Actions con l'interfaccia precedente. Il [run f28a246](https://github.com/AntonioKZ/mazda-obd-lab/actions/runs/48903353113) è fallito. Il test locale ha evidenziato una fixture C1134 al posto di C1234, corretta in 77c50ed.
- Durante l'aggiunta del test di export il primo run Gradle locale ha dato 15/16 perché JSONObject.put era uno stub. Ripetuto con la dipendenza JVM org.json caricata, assembleDebug riuscito, testDebugUnitTest 16/16, nessun test saltato.
- Tre prove sui frame ELM, tre sul protocollo, sette sul simulatore e sui limiti dei comandi, due sulle stime, una sui file. Il minuto sintetico con orologio controllato produce circa 0,9 km, 0,05 L e 5,56 L/100 km. Sono valori di prova.
- Il test di conversione file usa una fixture locale. Non esercita il selettore documenti di Android.

## Collaudo fisico da eseguire
Registrare versione Android, modello telefono, adattatore e firmware, data, esito e scarti. Evitare VIN, indirizzi Bluetooth, coordinate e schermate con dati personali nel repository pubblico.

| Passo | Criterio di accettazione | Esito |
|---|---|---|
| Installazione e avvio in modalità aereo | Simulatore senza richieste di accesso, nove strumenti disponibili, DTC P0133 e P2002 | da eseguire |
| Preferenze e archivio | Scelte conservate al riavvio, file SIM leggibili nei due formati, cancellazione locale | da eseguire |
| Permessi | Rifiuto Bluetooth o posizione gestito, GPS opzionale | da eseguire |
| SPP a veicolo fermo | Associazione, inizializzazione, lista PID, disconnessione e riconnessione dopo perdita del collegamento | da eseguire |
| Confronto con strumento diagnostico | Verificare giri, velocità, temperature e DTC senza cancellazioni. Annotare risposte assenti | da eseguire |
| Odometro e DPF | Applicare il protocollo in PIDS.md. Nessuna rigenerazione forzata | da eseguire |
| Percorso con passeggero | Confrontare km e consumi, controllare GPS disattivato e attivato, interruzione in background | da eseguire |

Nessuna installazione Android, prova UI, prova su ECU o connessione GPS reale è attestata da questi test JVM.

## Riscontro indipendente
[GitHub Actions 77c50ed](https://github.com/AntonioKZ/mazda-obd-lab/actions/runs/48903570265) completato con successo su JDK 17. Sul debug locale apksigner ha confermato la firma v2, zipalign l'allineamento a 4 byte e aapt l'assenza del permesso INTERNET.

## APK di collaudo
assembleRelease, lintVitalRelease e testReleaseUnitTest riusciti. Gli stessi 16 test sono passati anche in release, zero saltati. Gradle ha incluso libandroidx.graphics.path.so senza rimuovere i simboli. APK firmato con chiave RC locale separata da Git. Verificate firme v2 e v3, zipalign 4, avvio dichiarato MainActivity, minSdk 26, target 35, assenza di INTERNET e del flag debuggable. Conservare la firma per gli aggiornamenti. L'artefatto debug di Actions ha una firma distinta.

- File Mazda-OBD-Lab-2.0-rc1.apk
- SHA-256 `fd949463677b5bced36a6c22db5393e49d3cf17b49127e5b290f5ca45026cb81`
- Certificato SHA-256 `10445b2338694b70f041077d6b4b40e1d8b9f3020029e09c8597dea3336c318b`

## 2.2.1 — CI e protocollo comparativo adattatori (2.2.2)
- Build 35, commit 84ed229: testDebugUnitTest e assembleDebug completati con successo il 13 dicembre 2026. [Run](https://github.com/AntonioKZ/mazda-obd-lab/actions/runs/49142027176). Collaudo fisico 2.2.1 ancora aperto.
- Usare lo stesso APK per entrambi gli adattatori, una sola sessione alla volta, veicolo fermo in luogo ventilato, condizioni termiche comparabili, senza accelerazioni o rigenerazioni forzate. Registrare modello/firmware, protocollo, risposte ATCAF1/ATCFC1 e durata effettiva. Esportare RAW JSONL e CSV prima di cambiare adattatore. Ripetere almeno due sessioni da 120 secondi per adattatore.
- Per PID: contare tentativi, NO DATA, errori di trasporto, risposte con prefisso corrispondente e payload validati separatamente. Non equiparare prefisso a frame completo. Per decoder assenti riportare validità sconosciuta. Confrontare mediana e p95 latenza, frequenza campioni validi, frame numerati incompleti, PID rilevati e decodificati. Separare setup, bitmap e DTC dalle interrogazioni periodiche.
- Verificare in particolare 7A, 69, 70, 71, 78 e 6D; nessuna nuova interrogazione richiesta. Non attribuire automaticamente i frame incompleti al solo adattatore. Nessun risultato vLinker disponibile fino alla prova fisica.

## 2.2.2.1 — benchmark regression
- Source: ELM327DSL p. 91, https://www.elmelectronics.com/wp-content/uploads/2020/05/ELM327DSL.pdf. Synthetic tests cover BUS BUSY, DATA ERROR, annotated DATA/RX errors, mixed replies and clean response. CI pending; no physical result. Session termination remains open.

Build 59, 28/29 test JVM riusciti. Il decoder ha rifiutato il campione SIM 016D con un byte in eccesso. Correzione del simulatore e identificazione del PID nel test in 2.3.1.
