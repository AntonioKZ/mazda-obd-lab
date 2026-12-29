# Log completo di sessione · Sky-D Cockpit 1.5.2

All’apertura dell’app parte automaticamente una sessione log persistente. Non viene avviata alcuna connessione Bluetooth o all’auto.

## Cosa fare
1. Apri Sky-D Cockpit.
2. Fai la prova (simulatore, Live, viaggio, ECU HS/MS).
3. Premi **Esporta tutto per Giacomina**.
4. Salva e invia lo ZIP `SkyD-Sessione-YYYYMMDD-HHmm.zip`.

Se l’app si chiude o va in crash, riaprila e usa **Esporta ultima sessione precedente**.

## Contenuto ZIP
- `manifest.json`: sessione, app/build, Android, conteggi, presenza RAW/viaggio/ECU, privacy e SHA-256 dei file elencati.
- `riepilogo.txt`: sintesi leggibile.
- `eventi.jsonl`: eventi strutturati con schema, sequenza, timestamp wall/elapsed, azioni UI/lifecycle, comandi e risposte RAW, errori, latenze, PID supportati, snapshot decodificati, DPF, DTC ed ECU.
- `raw/*.jsonl`: RAW connessione collegato alla sessione, se presente.
- `viaggio/*.csv` e `viaggio/*.json`: viaggio collegato, senza coordinate GPS, se presente.
- `ecu/*.json`: scansioni ECU collegate, se presenti.

Gli export singoli esistenti restano disponibili.

## Privacy e limiti
Niente GPS, VIN, MAC Bluetooth completo, credenziali o percorsi personali nello ZIP. Il RAW contiene dati diagnostici del veicolo e va condiviso solo con chi deve analizzarli. Retention massima 10 sessioni o 100 MB; sessione attiva e precedente protette. Limite 25 MB per sessione: al raggiungimento viene scritto `log_truncated` e gli eventi successivi non sono registrati. Nessuna scrittura ECU, cancellazione DTC, attuazione o scansione arbitraria.

## Aggiornamento 1.5.2
- Viaggio registrato a segmenti (`segment_index`, schema 6): disconnessione/cambio sorgente/background chiude il segmento con `trip_stopped` e motivo; se la registrazione era armata, alla riconnessione parte automaticamente un nuovo segmento. Stop manuale disarma.
- Export: manifest `trip_coverage` con file registrati/intervalli/campioni/distanze, snapshot totali/coperti/mancanti, percentuale e segmenti generati. I tratti snapshot non coperti sono generati in `viaggio/tratti-snapshot-mancanti.csv/json` senza duplicare il registrato; se nessun viaggio registrato, resta `viaggio-sessione.csv/json`.
- Tutti i pulsanti ZIP usano controllo duplicati su nuovi dati rilevanti e avviso procedura incompleta. Baseline selezionata/ultima/riferimento iniziale è allegata automaticamente; `baseline_origin` e dati baseline sono nel manifest.
- Snapshot includono marcia letta/stimata e riepilogo consumi sessione; `consumption_summary` è registrato prima di export/reset.
