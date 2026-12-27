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
