# Mazda · DPF in Sky-D Cockpit 1.1.0

Questa build include ECU Explorer, il lettore viaggi Drive e una sessione sperimentale supplementare. Le formule di famiglia richiedono verifica sul singolo 1.8. Nessuna calibrazione automatica. Il pacchetto Android di prova com.mazdaobdlab.sky può coesistere con .ecu e .drive. Ogni app ha i suoi file privati. Esportare i viaggi da quella originale per riaprirli in Viaggi.

## Prova senza veicolo

1. Da Live disconnessa aprire **ECU → Mazda · DPF → Simula**. La simulazione passa per la stessa ricomposizione CAN e le stesse formule. Controllare l’origine SIM.
2. Scrivere 100000 come riferimento del quadro e salvare. Premere **Simula dopo 200 km** e salvare 100200. Nel confronto selezionare la prima lettura. Il contatore passa da 320 a 321, la distanza indicata da 150 a 50 km e l’intervallo stimato è 300 km.
3. Riaprire dal registro locale e verificare i campi nel JSON esportato. Provare le schede HS-CAN, MS-CAN e **Apri TXT** seguendo la [guida ECU](EXPLORER.md).

## Verifica su auto

Parcheggiare in sicurezza. Lasciare il veicolo in sosta e chiudere le altre applicazioni diagnostiche. Usare un adattatore già associato, Bluetooth Classic SPP. Con il quadro acceso selezionare la conferma di sosta, quindi Bluetooth e l’adattatore. Restare nella scheda fino al termine. La comunicazione si interrompe se l’app passa in background. Per questa modalità il protocollo HS 11 bit deve essere confermato e la velocità 010D deve valere zero prima della prima lettura e di nuovo prima dei contatori.

1. Annotare i km interi **del quadro alla stessa sosta**. Controllare lo scarto PCM meno quadro, quindi salvare il riferimento prima di esportare il JSON. L’app conserva risposta originale, payload, unità, stato, misura, orario e latenza. Un problema di protocollo o un formato sconosciuto lascia il valore assente.
2. Dopo un tragitto e solo a veicolo nuovamente parcheggiato, ripetere sullo stesso veicolo e selezionare la lettura precedente. L’utente identifica la vettura. Nessuna lettura VIN. Salvare i due JSON separatamente. La stima viene ricalcolata localmente.
3. Verificare i risultati alla stessa condizione con uno strumento indipendente. Se ci sono discrepanze conservare privatamente i dati originali. Non dedurre interventi, saturazione, fine o interruzione di una rigenerazione da una singola misura. La prova non avvia rigenerazioni.

## Canali sperimentali

Il trasporto descritto in [EXPLORER.md](EXPLORER.md) richiede sempre 7E0 → 7E8, quindi risposta 62 e due byte DID identici alla richiesta. I byte seguenti sono A, B, C e D. Interi big endian. I dati interamente FF vengono lasciati senza valore per prudenza.

Dalla 1.1.0 un sottoinsieme è anche in Live, in sola lettura e a cadenza lenta di 20 secondi: `22042C`, `22042D`, `22F47A`, `220432`, `220434`, `220380`, `22DD01`. La sequenza ELM è `ATH1`, `ATD0`, `ATSH7E0`, `ATCRA7E8`, DID fissi, poi ripristino sempre tentato `ATAR`, `ATSH7DF`, `ATH0`, `ATD1`. `22042B` PM_ACC_DSD e `220435` OIL_DIL_CNT restano solo nella sessione ECU a veicolo fermo. Lo schema viaggio 3 scrive le colonne Mazda esplicite solo nella riga del batch fresco, con `mazda_dpf_poll_ok` e conteggio valori; le righe successive restano vuote finché non arriva un nuovo batch.

`22F469` EGR non è incluso: le fonti aperte non bastano a documentare in modo affidabile layout, scala e canali per questa CX-3 1.8, e manca il confronto fisico a veicolo fermo. Lo stesso vale per eventuali DID EGT/turbo proprietari: non vengono inventati.

| Richiesta | Misura | Byte e calcolo | Fonti |
|---|---|---|---|
| 22DD01 | Odometro PCM, km | 3, uint24 ABC | 1, 2 |
| 22042C | PM_ACC, g/L | 2, uint16 AB × 100 / 65536 | 1, 2 |
| 22042D | PM_GEN, g/L | 2, stessa scala | 1 |
| 22042B | PM_ACC_DSD, g/L | 2, stessa scala, interpretazione da confermare | 1 |
| 22F47A | Δp DPF, kPa | 3 o 7, A bit 0 richiesto, int16 BC / 100. Il formato corto ammette solo A = 01 | 1, 3 |
| 220432 | Contatore rigenerazioni | 2, uint16 AB, conservato senza correzioni | 1, 2 |
| 220434 | Distanza in km | 4, A richiesto zero, uint24 BCD × 100 / 65536. BCD tutti FF esclusi | 1, 2 |
| 220380 | Indicatore di rigenerazione | 1, bit 1 di A. Può azzerarsi anche in sosta | 1, 4 |
| 220435 | OIL_DIL_CNT | 1, uint8 A, contatore di famiglia. Nessuna scala di diluizione | 4 |

La stima di un intervallo usa Δ km PCM + distanza precedente − distanza corrente. Serve confrontare due soste complete e ordinate della stessa origine, con km in aumento e scarto entro ±1 km dal quadro in entrambi i punti. Si richiedono un singolo incremento del contatore, flag letto a zero alle due soste e distanze coerenti con i km disponibili. Il margine di 1 km è una regola dell’app per gli arrotondamenti. La stima dipende dall’ipotesi che il contatore e la distanza cambino in corrispondenza dello stesso evento. Nessun uso dei contatori IUPR per ricavare le rigenerazioni.

## Misure da strumento esterno

CSV UTF-8 fino a 4 milioni di caratteri, 100000 righe dati, 256 colonne, una riga fisica per record. Separatore punto e virgola, tabulazione o virgola. Si supportano i decimali italiani in campi distinti dal separatore o racchiusi tra virgolette. I due schemi ammessi sono una colonna per parametro con unità e l’elenco con colonne PID, VALUE, UNITS. Sono previsti solo nomi e unità espliciti del [lettore](../app/src/main/java/com/mazdaobdlab/DieselCsv.kt). Esempio sintetico.

```csv
time;PM_ACC(g/L);DPF_ASH(g);OIL_DIL(%);DPF_REG_INT(count);INJ_CMP_1(mg/str)
0;1,20;2;0,2;1;-0,10
1;1,22;2;0,2;1;0,02
```

Include correzioni INJ_CMP_1…4. Le unità restano separate. Celle vuote, nomi ignoti e valori non numerici vengono ignorati. L’ultimo valore segue l’ordine delle righe, senza sincronizzazione automatica. Lo scarto rispetto al PCM richiede una lettura OBD, unità uguali e conferma della stessa condizione. Le colonne estranee, incluse coordinate, non entrano nelle statistiche. Nulla dal CSV entra nelle richieste o nell’archivio. Ceneri, quantità di diluizione, conteggi di interruzione e correzioni degli iniettori restano solo da file. La verifica con i diversi export reali rientra nella 2.5.0.

## Riferimenti e varianti

1. [Tabella SKYACTIV-D per Torque, Mazda2](https://ykt.sakura.ne.jp/car/dj5fs/torque-pro-pid.html). La scala scelta è 100/65536. OBDb usa 100/65535 su alcune voci. Conservare i byte per confronto. [Implementazione indipendente per Mazda CX-5](https://github.com/BBMBB/mazda-dpf-logger/blob/main/src/pids.rs).
2. [OBDb Mazda CX-3](https://github.com/OBDb/Mazda-CX-3/blob/main/signalsets/v3/default.json). L’anno, il mercato e il software del singolo PCM rimangono da verificare.
3. [SAE J1979, tabella B102](https://www.autonerdz.com/yabbfiles/Attachments/1979v3.pdf) per maschera e segno del canale standard 7A, applicati come ipotesi all’equivalente F47A.
4. [OBDb Mazda 3](https://github.com/OBDb/Mazda-3/blob/main/signalsets/v3/default.json) e [Mazda CX-30](https://github.com/OBDb/Mazda-CX-30/blob/main/signalsets/v3/default.json). Indizi di famiglia per i contatori. Le parti di tabella adattate dai dati dei contributori OBDb sono distribuite secondo [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/), con nomi italiani, verifiche e scale sopra esplicitate.
