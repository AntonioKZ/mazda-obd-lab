# Catalogo PID · Mazda CX-3 1.8 Skyactiv-D 2018

Nessuna misura è stata validata sul veicolo. Le voci standard sono riferimenti OBD-II generici. Il simulatore produce dati sintetici. Le formule usano byte A, B, C, D in ordine di ricezione e interi senza segno salvo indicazione esplicita.

| Richiesta | Byte | Misura | Calcolo | Stato |
|---|---:|---|---|---|
| 0100…01E0, passo 20 hex | 4 | supporto PID | bit 31 = base+1, bit 0 = pagina successiva | standard |
| 0104 | 1 | carico % | 100 A / 255 | standard |
| 0105 | 1 | refrigerante °C | A − 40 | standard |
| 010C | 2 | giri/min | (256 A + B) / 4 | standard |
| 010D | 1 | velocità km/h | A | standard |
| 012F | 1 | livello carburante % | 100 A / 255 | standard |
| 015E | 2 | portata carburante L/h | (256 A + B) / 20 | standard |
| 017A | 7 | Δp DPF kPa | se A bit 0, int16(BC) / 100 | **ipotesi sperimentale** |
| 017C | 9 | temperatura DPF °C | se A bit 0, (256 B + C) / 10 − 40 | sperimentale |
| 01A6 | 4 | odometro km | uint32(ABCD) / 10, escluso FFFFFFFF | standard |
| 03, 07, 0A | variabile | DTC memorizzati, pendenti, permanenti | prefissi 43, 47, 4A e coppie di byte, conteggio CAN se presente | standard |
| 220434, 220432 | ignoti | candidati Mazda dal prototipo 1f2018b | ignoto | disabilitati, senza fonte tecnica |

La scansione aggrega le maschere di più centraline. Con intestazioni disattivate non identifica il modulo sorgente. Valori discordanti per lo stesso PID restano indisponibili. Un PID annunciato va confermato con una risposta valida. Un odometro mancante resta sconosciuto. Le distanze da cancellazione guasti o con spia accesa non rappresentano il totale.

## Verifica su strada

Confrontare 01A6 con il quadro a veicolo fermo prima e dopo un tragitto noto. Per 017A e 017C confrontare a freddo e a caldo con strumentazione Mazda, annotando ECU, versione software, unità, segno e scarto. Affidare le osservazioni a un passeggero. Nessuna inferenza su saturazione o rigenerazione dai due sensori. Per abilitare un DID proprietario occorrono documentazione del modulo e riscontri ripetibili. Conservare tracce prive di identificativi fuori dal repository pubblico.

## Riferimenti consultati

- [Tabella OBD-II PID](https://en.wikipedia.org/wiki/OBD-II_PIDs) per lunghezze e grandezze.
- [CSS Electronics, tabella J1979](https://www.csselectronics.com/pages/obd2-pid-table-on-board-diagnostics-j1979) per la temperatura 7C. La tabella lascia vuoti i parametri di conversione di 7A. Scala e segno della pressione richiedono conferma indipendente.
