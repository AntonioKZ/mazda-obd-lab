# Mazda OBD Lab · Piano delle versioni

Aggiornato al 27 dicembre 2026. [2.4.2 Sky-D · build 63](https://github.com/AntonioKZ/mazda-obd-lab/actions/runs/52174740087) include [2.4.1 ECU · build 62](https://github.com/AntonioKZ/mazda-obd-lab/actions/runs/52173626280) e le funzionalità di Drive. Usare una sola delle nuove build per il collaudo. [Procedura](SKYACTIV.md).

La [build 61](https://github.com/AntonioKZ/mazda-obd-lab/actions/runs/52170953559) è la candidata **2.4.0 Drive**. Il suo codice Android è 31. È una build debug separata, da provare accanto alla serie 2.2. L’archivio precedente resta nella vecchia app.

## Piano del 13 e 14 dicembre e stato effettivo

| Versione proposta | Funzione prevista | Stato al 27 dicembre |
|---|---|---|
| 2.2.0 | PID Explorer | Disponibile, esplorazione PID Mode 01 |
| 2.2.1 | Catalogo italiano di 61 PID, categorie e filtri | Disponibile. I PID censiti non sono tutti decodificabili |
| 2.2.2 / 2.2.2.1 | Confronto ELM327 e vLinker FD | Contatori passivi integrati. Confronto fisico da completare |
| 2.3.0 | ECU Explorer su HS-CAN e MS-CAN | Recuperata nella 2.4.1 con indirizzi candidati da verificare. Nella serie Drive il numero è stato usato per acquisizione e confronto motore, poi corretto in 2.3.1 |
| 2.4.0 | Parametri proprietari Mazda e odometro | Profilo sperimentale 2.4.2, da convalidare. Drive 2.4.0 legge i file viaggio dell’app e classifica i report DTC incollati. La lettura standard 01A6 dipende dalla vettura |
| 2.5.0 | Importazione universale e integrazione AutoCare | Aperta. La lettura dei file nativi CSV e JSON è il primo passo |
| 3.0.0 | Storico e statistiche per manutenzione predittiva | Pianificata |
| 3.0.1 | Rilevamento anomalie e degrado nel tempo | Pianificata |
| 3.0.2 | Report con modello linguistico | Pianificata |
| 3.0.3 | Vehicle Health Index, indice di salute del veicolo | Pianificata |
| 3.0.4 | Assistente AI per la manutenzione | Pianificata |
| 3.0.5 | DPF Monitor | Pianificata. Separare dati disponibili, eventi confermati e stime |
| 3.1.0 | Banco dinamometrico virtuale | Pianificata. Stime di potenza e coppia con limiti e incertezza |

## Funzioni sviluppate e prossimi passi

1. **2.4.1 · ECU Explorer.** Separare l’inventario importato da una lettura diretta. Identificare i moduli e i rispettivi indirizzi solo con fonti documentate e un adattatore compatibile. Collaudare prima HS-CAN, poi MS-CAN se disponibile. Conservare il risultato per modulo distinguendo test incompleti, codici storici e confermati. Nessuna scrittura o cancellazione.
2. **2.4.2 · Parametri Mazda.** Confrontare prima l’odometro con il quadro, a veicolo fermo. Esaminare poi fuliggine e ceneri, intervalli e interruzioni di rigenerazione, diluizione olio e correzioni iniettori. Ogni voce richiede fonte, unità, controlli delle risposte errate e confronto con uno strumento di riferimento. Se il dato manca resta indisponibile.
3. **2.5.0 · Universal OBD Data Import & AutoCare Integration.** Riconoscere gli export di Mazda OBD Lab (CSV, JSON, RAW JSONL), Car Scanner, FORScan, Torque Pro e OBD Fusion. Verificare su campioni reali i formati e le unità supportati da ogni versione. Mostrare anteprima, copertura e duplicati prima di storicizzare. Escludere SIM dalla manutenzione e separare i dati GPS. Vedi [contratto AutoCare](WP9.md).

La 2.4.1 include [ECU Explorer](EXPLORER.md) e la 2.4.2 aggiunge [Mazda · DPF](SKYACTIV.md). Per le voci prive di indirizzi affidabili si usano solo file di riferimento. Restano aperti i test fisici. La priorità pratica è controllare nel RAW le maschere dei PID 0170, 0171, 016D e 017A e il tempo tra cicli, conservando i log reali fuori da Git.
