## Aggiornamento 1.2.0 · evidenza fisica 2026-12-29
La prova fisica 1.1.0 a veicolo fermo ha dimostrato che `0169`, `0170`, `0171`, `0178`, `017A` rispondono in formato ELM CAF multi-frame con conteggio esadecimale, chunk numerati e padding finale; la 1.1.0 li scartava. La 1.2.0 valida conteggio/sequenza/prefisso e tronca al conteggio dichiarato. Maschere osservate: `0169=3F` (EGR A/B comando/riscontro/errore), `0170=05` (solo pressioni comandate A/B dichiarate: nessun riscontro inventato), `0171=03`, `0178=0F` (EGT1–4), `017A=01` (solo Δp), `0166=01` (MAF A). Formule SAE J1979: percentuali byte×100/255, errore EGR (byte−128)×100/128, pressioni boost/MAP word/32 kPa, EGT word/10−40 °C, Δp int16/100 kPa, MAF word/32 g/s.
Nuovi scalari standard: `013C` word/10−40 °C, `0143` word×100/255 %, `0145`/`014C` byte×100/255 %, `0146` byte−40 °C, `015D` word/128−210°, `018E` byte−125 %, `019E` word/5 kg/h, `01A2` word/32 mg/corsa. Nuovi raggruppati con maschera: `0167`/`0168`/`0177` temperature byte−40, `016B` temperature EGR campo normale byte−40 (bit wide-range 4–7 non decodificati), `016C` percentuali farfalla, `0173` pressioni scarico word/100 kPa, `017F` contatori 32 bit secondi→ore, `0183`/`01A1` NOx ppm con bit no-result e `FFFF` = mancante, `0187` MAP A/B word/32 kPa, `018B` stato/trigger/medie rigenerazione: maschera A bit0 stato DPF, bit1 tipo, bit2 NOx regen, bit3 NOx desulf, bit4 trigger, bit5 tempo medio, bit6 distanza media; byte B stati, byte C trigger normalizzato ×100/255 % con byte grezzo esportato separatamente, word DE tempo medio minuti e FG distanza media km (esclusione 0/FFFF = guardia plausibilità app, non sentinella SAE dichiarata), `019D` portata carburante word/50 g/s, `01A4` stato/maricia/rapporto: byte B nibble alto = marcia 0–6 quando nibble basso 0 (validato log reali CX-3: rapporti 3,700/1,947/1,300/0,916/0,717/0,580 per marce 1–6), `01A4_state_raw` conservato, rapporto word/1000 (`FFFF` = mancante); stato con nibble basso non zero = marcia incerta, non inventata. `018C` (O2 wide-range) e `0192` (controllo sistema carburante): layout/scala non certi dalle fonti disponibili, quindi solo RAW/catalogo, nessun valore etichettato.
`220380` risponde fisicamente con 4 byte; la 1.2.0 accetta 1 o 4 byte ed espone i bit 0/1 come indicatore numerico. La semantica esatta (forzata/automatica) resta ipotesi finché non si osserva una rigenerazione o un confronto con strumento di riferimento. Odometro PCM `22DD01` 127864 km confermato corretto col contachilometri da Antonio il 2026-12-29: conferma fisica del valore, non delle altre scale.

# Catalogo PID · Mazda CX-3 1.8 Skyactiv-D 2018

Nessuna misura è stata validata sul veicolo. Le voci standard sono riferimenti OBD-II generici. Il simulatore produce dati sintetici. Le formule usano byte A, B, C, D in ordine di ricezione e interi senza segno salvo indicazione esplicita.

| Richiesta | Byte | Misura | Calcolo | Stato |
|---|---:|---|---|---|
| 0100…01E0, passo 20 hex | 4 | supporto PID | bit 31 = base+1, bit 0 = pagina successiva | standard |
| 0104 | 1 | carico % | 100 A / 255 | standard |
| 0105 | 1 | refrigerante °C | A − 40 | standard |
| 010B | 1 | pressione assoluta collettore MAP kPa | A | standard, solo se dichiarato dalla bitmap |
| 010C | 2 | giri/min | (256 A + B) / 4 | standard |
| 010D | 1 | velocità km/h | A | standard |
| 012F | 1 | livello carburante % | 100 A / 255 | standard |
| 015E | 2 | portata carburante L/h | (256 A + B) / 20 | standard |
| 017A | 7 | Δp DPF kPa | se A bit 0, int16(BC) / 100 | **ipotesi sperimentale** |
| 017C | 9 | temperatura DPF °C | se A bit 0, (256 B + C) / 10 − 40 | sperimentale |
| 01A6 | 4 | odometro km | uint32(ABCD) / 10, escluso FFFFFFFF | standard |
| 03, 07, 0A | variabile | DTC memorizzati, pendenti, permanenti | prefissi 43, 47, 4A e coppie di byte, conteggio CAN se presente | standard |
| 020200 + 020400/020500/020C00/020D00/021100/022300 | variabile | freeze frame DTC e valori fissi | prefisso 42, frame 00; valori solo se DTC freeze presente | standard, whitelist read-only |
| 22042C, 22042D, 22F47A, 220432, 220434, 220380, 22DD01 | variabile | DPF Mazda in Live lenta e sessione ECU | [formule e fonti](SKYACTIV.md) | sperimentali, sola lettura, da confermare sul veicolo |
| 22042B, 220435 | variabile | PM_ACC_DSD, OIL_DIL_CNT | [formule e fonti](SKYACTIV.md) | solo sessione ECU a veicolo fermo, esclusi da Live |

La scansione aggrega le maschere di più centraline. Con intestazioni disattivate non identifica il modulo sorgente. Valori discordanti per lo stesso PID restano indisponibili. Un PID annunciato va confermato con una risposta valida. Un odometro mancante resta sconosciuto. Le distanze da cancellazione guasti o con spia accesa non rappresentano il totale.

## Verifica su strada

Confrontare 01A6 con il quadro a veicolo fermo prima e dopo un tragitto noto. Per 017A e 017C confrontare a freddo e a caldo con strumentazione Mazda, annotando ECU, versione software, unità, segno e scarto. Affidare le osservazioni a un passeggero. Nessuna inferenza su saturazione o rigenerazione dai due sensori. Per abilitare un DID proprietario occorrono documentazione del modulo e riscontri ripetibili. Conservare tracce prive di identificativi fuori dal repository pubblico.

## Riferimenti consultati

- [Tabella OBD-II PID](https://en.wikipedia.org/wiki/OBD-II_PIDs) per lunghezze e grandezze.
- [CSS Electronics, tabella J1979](https://www.csselectronics.com/pages/obd2-pid-table-on-board-diagnostics-j1979) per la temperatura 7C. La tabella lascia vuoti i parametri di conversione di 7A. Scala e segno della pressione richiedono conferma indipendente.

## Canali raggruppati dal formato 2
Riferimento tecnico [SAE J1979, maggio 2007, allegato B](https://www.autonerdz.com/yabbfiles/Attachments/1979v3.pdf). Verifica su risposte simulate, da confrontare con il veicolo. Le richieste restano Mode 01 solo per PID dichiarati. Serve una risposta completa, univoca, con il bit della misura attivo. Gli interi a due byte sono big endian.

| PID, tabella | Byte | Bit di A e canali esportati |
|---|---:|---|
| 66 B82 | 5 | 0 e 1, massa aria A e B da BC e DE / 32 in g/s |
| 69 B85 | 7 | 0 e 1, EGR A comando e riscontro da B e C × 100/255 in % |
| 6D B89 | 11 | 0 e 1, rail A comando e riscontro da BC e DE × 10 in kPa. Il pannello divide per 100 per mostrare bar |
| 70 B92 | 10 | bit0 comando A BC, bit1 riscontro A DE, bit2 stato A, bit3 comando B FG, bit4 riscontro B HI, bit5 stato B; pressioni /32 kPa. Maschera Mazda 05 = comando A + stato A, nessun riscontro/B |
| 71 B93 | 6 | 0 e 1, VGT A comando e riscontro da B e C × 100/255 in % |
| 78 B100 | 9 | 0…3, temperature scarico da BC, DE, FG, HI / 10 − 40 in °C |
| 7A B102 | 7 | bit 0 Δp BC int16 / 100, bit 1 ingresso DE e bit 2 uscita FG uint16 / 100 in kPa. Scala confermata sul riferimento, applicazione sulla vettura da verificare |

Per 70 e 71 si scartano i dati A se il bit 2 è attivo e i bit 0–1 del byte di stato valgono 11 binario. Nessuna sottrazione di pressione atmosferica o sostituzione di 6D con 23. Gli scarti percentuali sono in punti. Nessuna inferenza automatica di avaria.

## Sessioni ECU dal 2.4.1
Comandi, indirizzi documentati e condizioni di arresto in [ECU Explorer](EXPLORER.md).

## Live Mazda DPF dalla 1.1.0
Live non espone invio UDS libero. Ogni 20 secondi esegue solo il batch fisso `22042C`, `22042D`, `22F47A`, `220432`, `220434`, `220380`, `22DD01` dopo `ATH1`, `ATD0`, `ATSH7E0`, `ATCRA7E8`; valida header `7E8`, servizio `62` e DID eco. Poi tenta sempre `ATAR`, `ATSH7DF`, `ATH0`, `ATD1`. NO DATA, NRC e header errato sono dati mancanti, non zero. Se setup o ripristino non sono confermati, il batch non viene promosso a misura affidabile e, in caso di ripristino incerto, la sessione Live si ferma. RAW JSONL conserva comandi, risposte, errori e latenze con fase `mazda_dpf_live`.

`010B` MAP è standard e viene interrogato solo se la bitmap lo dichiara; non implica turbo comandato/rilevato. Nessun DID proprietario EGT/turbo è stato trovato con evidenza sufficiente. Anche `22F469` EGR resta fuori da Live: mancano layout payload documentato per questa CX-3 e confronto a veicolo fermo con strumento di riferimento, quindi promuoverlo sarebbe un'ipotesi non verificata.
