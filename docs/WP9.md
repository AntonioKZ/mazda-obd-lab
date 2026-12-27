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
