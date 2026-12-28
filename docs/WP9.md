# AutoCare Manager · bozza di importazione v1
Un file per viaggio. Importazione manuale offline, nessuna sincronizzazione attiva. Codifica UTF-8. CSV con intestazione e punto decimale oppure array JSON di oggetti. Campi assenti come cella vuota o null.

- utc_ms è il tempo Unix in millisecondi. elapsed_ms è il tempo monotono dalla partenza. Ordinare per quest'ultimo.
- source vale SIM o OBD. Rifiutare origini miste ed escludere SIM dallo storico manutenzione.
- latitude, longitude in gradi WGS84 e accuracy_m in metri sono facoltativi. Scartarli per impostazione predefinita.
- Le chiavi 0104, 0105, 010C, 010D, 012F, 015E, 017A, 017C, 01A6 seguono docs/PIDS.md. Preservare i valori mancanti. Non aggiornare automaticamente il chilometraggio o la manutenzione DPF.
- Proposta per il ricevente: deduplicare copie identiche tramite SHA-256, mostrare anteprima e chiedere associazione locale al veicolo. Verificare anche la duplicazione dello stesso viaggio nei due formati.

Prima dell'integrazione concordare schema versionato e prova di importazione con il gestore AutoCare Manager. ExportTest copre solo il lato produttore.

## Esportazione schema 2
Conserva in testa le 26 colonne della serie 2.2 e il formato JSON a oggetti per riga in un array. Seguono schema_version=2, session_utc_ms (corrisponde al nome RAW), focus (0 completo, 1 ripresa), event_ms (segnalibro relativo all’avvio della registrazione, salvato sul primo campione successivo) e le 16 misure di Powertrain.signals. Campi vuoti o null in assenza della lettura in quel ciclo, anche per rotazione. Il file storico mantiene il proprio header. Usare il nome delle colonne, mai la posizione, per importare. SIM resta escluso dalla manutenzione.

### Riapertura 2.4
Il lettore locale usa nomi delle colonne e accetta solo sorgenti OBD o SIM omogenee. Si limita a 20.000 campioni e 8 Mi caratteri per export dell’app. Le coordinate non fanno parte del modello di analisi. Intervalli non positivi respinti, oltre 15 s esclusi dalle aree. Le stime di chilometri e litri hanno ciascuna la propria base temporale, i L/100 km usano solo le coppie complete e almeno 100 m. La copertura è il tempo con entrambe le letture agli estremi diviso per il tempo fra primo e ultimo campione. Una soglia del pedale è solo un filtro di navigazione. Non ci sono aggiornamenti di odometro né scritture ECU.

## Esportazione schema 3 · Sky-D Cockpit 1.1.0
Aggiunge `010B` tra le metriche Mode 01 quando dichiarato e, in coda, le colonne Mazda esplicite `mazda_pm_acc_g_l`, `mazda_pm_gen_g_l`, `mazda_dpf_dp_kpa`, `mazda_regen_count`, `mazda_regen_distance_km`, `mazda_regen_flag`, `mazda_pcm_odometer_km`, `mazda_dpf_poll_ok`, `mazda_dpf_values_count`. Le colonne Mazda sono valorizzate solo nella riga del batch lento fresco; nelle altre righe restano vuote/null. Importare sempre per nome colonna, non per posizione. Gli schemi storici restano leggibili dal loro header.
