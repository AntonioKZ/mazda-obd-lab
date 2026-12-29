# Sky-D Cockpit · 1.5.5

Copia distinta e installabile accanto a Mazda OBD Lab, derivata dalla 2.4.2 Sky-D sul ramo `drive-analysis-2.4` (commit di partenza `2184b0f`). Package Android: `com.antonio.skydcockpit`. Archivio e preferenze sono separati; le funzioni restano in sola lettura.

Novità 1.5.5: potenza stimata kW/CV trasparente con incertezza/picchi/calibrazione, scheda Grafici temporale fullscreen e icona launcher dedicata. Novità 1.5.4: Sport motorsport con gauge a zone verde/giallo/rosso (blu a freddo per acqua/olio), scala graduata numerata, lancetta luminosa, marcia racing con shift-light e barre segmentate colorate; soglie solo visive indicative, fullscreen senza scroll preservato. Novità 1.5.3: Sport e Consumi fullscreen immersivi senza scroll in verticale/orizzontale, barra minima uscita/stato/export, gauge completi dimensionati dalla cella e tutti gli indicatori principali in una schermata; impostazioni/reset consumi in dialogo secondario. Novità 1.5.2: correzioni sessione 2048 (viaggio segmentato/ripresa automatica, copertura export senza duplicati, controllo duplicati/procedura su tutti i pulsanti ZIP, baseline automatica con origine, DTC UDS NRC 78 PCM/SRS, quadro MS candidato escluso, Core rapido senza rotanti, statistiche solo risposte fresche) più schede **Sport** (tachimetri e marcia letta/stimata trasparente) e **Viaggio/Consumi** (sessione/viaggio/rifornimento, stime/costo/autonomia/reset separati). Novità 1.5.1: correzione trigger DPF `018B` (byte×100/255, 45→17,65%, byte grezzo conservato, migrazione baseline), profilo Diagnostico rapido con sequenza turbo/MAP/rail/regime/pedale/velocità/refrigerante e timestamp per risposta, analisi interpolata errori sostenuti, marker preventivo generico con nota a fermo, statistiche minimo caldo/curve Δp DPF e freeze frame read-only/P1140 evidenziato. Il calo di spinta nel report esterno era solo ipotizzato, non avvertito da Antonio. Novità 1.5.0: scheda **Guida** "Cosa devo fare?" con procedure A controllo completo a fermo/baseline, B viaggio, C solo invio log e checklist automatica; ECU separabili PCM/HS/MS/singola/tutte in sola lettura con identificazione e DTC; baseline etichettabili con confronto nel tempo; sezione acqua filtro gasolio (sedimentor switch, P1140:00, registro manuale ml/km). Stessa firma 1.4.1. Novità 1.4.1: correzione crash avvio 1.4.0 (DEX manuale senza 1.298 classi dipendenza presenti nella 1.3.2 funzionante, inclusi Lifecycle Compose/Emoji2/Core) ricompilando con set runtime completo verificato classe per classe, più schermata errore nativa se l’avvio UI fallisce in modo sincrono; stessa firma 1.4.0. Novità 1.4.0: dashboard densa con header/export compatti, dettagli log chiusi di default, toggle Più dati, griglia 2/3/4 colonne e più valori nei preset; qualità FRESH/STALE reale, ATRV ogni 30 s, EGR saturo marcato, 01A4 non chiamato marcia, 018B zero non disponibile e viaggio generato dagli snapshot se Registra viaggio non era attivo. Novità 1.3.2: correzione packaging APK: con `extractNativeLibs=false` le librerie native devono essere memorizzate non compresse e allineate a pagina; nella 1.3.1 manuale erano compresse, causando il rifiuto di installazione su HONOR. Novità 1.3.1: correzione avvio (gli APK manuali 1.2.0/1.3.0 erano incompleti: risorse/`R`/native mancanti) e log fail-safe con fallback in memoria ed errore visibile se la scrittura su file fallisce. Novità 1.3.0: all’apertura parte automaticamente un log di sessione persistente, senza collegarsi all’auto. Registra azioni, lifecycle, comandi/risposte RAW, valori decodificati, DTC, viaggio ed ECU collegati alla sessione. Il pulsante grande **Esporta tutto per Giacomina** crea un unico ZIP `SkyD-Sessione-YYYYMMDD-HHmm.zip` con `manifest.json`, `riepilogo.txt`, `eventi.jsonl`, RAW, viaggio JSON/CSV senza GPS ed ECU se presenti, con SHA-256 nel manifest. Restano gli export singoli. Conserva al massimo 10 sessioni/100 MB, proteggendo sessione attiva e precedente; limite 25 MB per sessione con marker di troncamento.

**Uso per Antonio:** apri l’app sulla scheda **Guida**, scegli A (controllo completo a fermo), B (viaggio) o C (solo invio log) e segui la checklist: alla fine invia a Giacomina **solo lo ZIP indicato**. Non servono altri file separati.

Novità 1.2.0: parser ELM CAF multi-frame corretto sul formato reale del V-Linker (EGR A/B, boost comandato, VGT, EGT1–4, Δp DPF standard e MAF ora visibili), `220380` a 4 byte accettato come indicatore bit 0/1 senza semantica inventata, nuovi PID supportati decodificati in dashboard/export (schema viaggio 4), `018C`/`0192` solo RAW, polling a livelli, simulatore CAF con padding, export ECU schema 2 con inventario moduli ed EPB/CMU esplicitamente non indirizzati. Odometro PCM confermato fisicamente; prova 1.2.0 su veicolo ancora da eseguire.

Novità 1.1.0: Live legge anche i DID Mazda DPF `22042C`, `22042D`, `22F47A`, `220432`, `220434`, `220380` e `22DD01` in sola lettura, con batch lento ogni 20 secondi, commutazione temporanea header ELM `7E0`/`ATCRA7E8` e ripristino sicuro della modalità standard. Dashboard Diesel/DPF mostra questi valori Mazda invece dei PID standard assenti; schema viaggio 3 con colonne Mazda esplicite scritte solo al batch fresco. `010B` MAP è usato solo se dichiarato dalla bitmap. Nessun DID EGT/turbo/EGR proprietario è inventato e `22F469` resta fuori senza documentazione payload e confronto fisico. Simulatore e test non sostituiscono la prova su veicolo.

Novità 1.0.0: preset Guida/Motore/Diesel-DPF/Preferiti/Tutti con Guida iniziale, strumenti principali più grandi, ultimo valore conservato tra cicli con età e qualità (fresco, vecchio, NO DATA, errore, non valido), barra collegamento con ciclo/Hz/richieste/NO DATA/errori/tensione adattatore ATRV, pressione rail in bar in dashboard e schermo acceso durante Live. Collaudo fisico su telefono e auto ancora da eseguire; simulatore e CI non equivalgono alla prova sul veicolo.

---

# Mazda OBD Lab · 2.4.2 Sky-D

[Prima prova e formule](docs/SKYACTIV.md) · [Roadmap](docs/ROADMAP.md) · [Collaudo](docs/TESTS.md) · [Build 63](https://github.com/AntonioKZ/mazda-obd-lab/actions/runs/52174740087)

Versione di prova cumulativa con ECU Explorer, confronto odometro e letture del DPF. Installabile accanto alle precedenti con archivio separato. Per iniziare senza Bluetooth aprire **ECU → Mazda · DPF → Simula**. La compatibilità con il singolo veicolo è da verificare.

## 2.4.1 ECU

[Guida alla scheda ECU](docs/EXPLORER.md). La candidata Android ha un archivio separato da Drive. Testare prima il simulatore, poi HS-CAN a veicolo fermo.

## Drive 2.4.0
[Versioni previste e stato](docs/ROADMAP.md) · [Test e firma](docs/TESTS.md) · [APK della build 61](https://github.com/AntonioKZ/mazda-obd-lab/actions/runs/52170953559)

Questa variante debug può essere installata accanto a Mazda OBD Lab 2.2.x. Ha un archivio distinto. Conserva la versione precedente ed esporta da lì i viaggi da analizzare. Le firme di debug possono variare a ogni build.
- **Viaggi → Apri CSV o JSON** da disconnesso. Seleziona un export dell’app. Esamina grafici, intervalli, copertura, segnalibri e campioni con pedale D ≥ 80%. Il cursore mostra il tempo relativo all’avvio della registrazione. Il file esterno viene soltanto letto.
- **Diagnosi → Report Car Scanner** da disconnesso. Incolla il report DTC in inglese e premi Analizza report. Il risultato è riferito a quella scansione, non sostituisce le letture standard 03/07/0A. I test incompleti non bastano per concludere che esista un guasto. [Stati DTC ISO 14229-1, allegato D](https://www.iso.org/standard/72439.html).
- **Live → Diagnostico rapido** per studiare la risposta del motore. Scegli **Completo** per includere tutti i canali decodificabili disponibili in ogni ciclo. Controlla il periodo misurato e le maschere del veicolo prima di interpretare i dati.

## Registrazione
In **Live** scegli Completo o Diagnostico rapido prima di avviare Bluetooth o Simulatore. In **Motore** confronta i valori richiesti e rilevati dalla ECU, quando disponibili. **Viaggi** registra in primo piano anche cambiando scheda. Alla fine usa **Esporta tutto per Giacomina**; gli export singoli RAW/viaggio/ECU restano disponibili. **PID** mostra i dettagli durante il collegamento.
La configurazione del veicolo e i valori dei canali sono da verificare fisicamente. I dati dei viaggi e i log restano privati sul dispositivo. Esporta i viaggi prima di sostituire una build con firma diversa.

## Note della prima versione
Lettore offline per Android 8 o successivo. Veicolo di riferimento Mazda CX-3 1.8 Skyactiv-D 2018. La compatibilità specifica è ancora da verificare.

## Prima sessione
1. Avvia **Simulatore** senza permessi. Verifica gli strumenti, personalizza la selezione, registra un minuto e termina il viaggio. Scegli CSV o JSON nell'archivio. I dati sintetici hanno origine SIM.
2. A veicolo fermo, associa nelle impostazioni Android un adattatore ELM327 Bluetooth Classic SPP affidabile. Accendi il quadro secondo le indicazioni del costruttore. Premi **Bluetooth**, autorizza la connessione e seleziona il dispositivo. La scansione parte automaticamente.
3. Controlla la lista PID e leggi i DTC. Un dato assente non indica zero. In Live l’odometro dipende da 01A6. La scheda ECU offre la prova separata 22DD01. Le letture DPF sono sperimentali. Non prendere decisioni di manutenzione sulla sola base dell'app.
4. Per registrare un percorso mantieni l'app visibile. Il GPS è facoltativo e necessita di posizione precisa. Affida le operazioni a un passeggero. Il passaggio in background o la rotazione che ricrea l'attività interrompono la sessione. Prima di chiudere termina il viaggio.
5. Le registrazioni restano nei dati privati senza backup. Scegli una destinazione locale per l'export offline. Una copia esportata può contenere coordinate e rimane dopo l'eliminazione dall'app.

## Build
Con JDK 17 e Android SDK 35 configurato, eseguire `./gradlew :app:testDebugUnitTest :app:assembleDebug`. Il primo build scarica dipendenze. L'APK è in `app/build/outputs/apk/debug/`. Le firme debug variano tra ambienti. Prima di disinstallare una versione firmata diversamente esportare i viaggi.

[Audit](docs/AUDIT.md) · [Piano e avanzamento](docs/PLAN.md) · [PID](docs/PIDS.md) · [Collaudo](docs/TESTS.md) · [Build 63](https://github.com/AntonioKZ/mazda-obd-lab/actions/runs/52174740087) · [AutoCare](docs/WP9.md) · [Changelog](CHANGELOG.md)

## Candidato di rilascio
Eseguire `./gradlew :app:assembleRelease :app:testReleaseUnitTest`. Per firmare impostare ANDROID_HOME, RC_KEYSTORE e RC_PASSWORD_FILE, quindi eseguire `scripts/sign-rc.sh /percorso/mazda.apk` con Build Tools 35.0.0. La procedura presuppone un keystore con una sola chiave e stessa password. Una firma RC è destinata ai collaudi. Per aggiornare in posizione conservare la stessa chiave.
