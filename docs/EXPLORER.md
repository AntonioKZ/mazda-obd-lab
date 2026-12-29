## Aggiornamento 1.2.0 · inventario moduli
L'export ECU passa a schema 2 (import schema 1 mantenuto) e include `module_inventory`: stazioni candidate fisse HS/MS con bus e indirizzi TX/RX e stato `candidate_fixed`, più EPB (freno di stazionamento elettrico) e CMU (multimedia) con stato `known_not_addressed`. EPB/CMU sono noti dall'inventario Car Scanner ma non vengono interrogati finché i loro indirizzi non sono accertati da evidenza; nessuna scansione di intervalli di indirizzi, nessuna scrittura, cancellazione DTC o attuazione. Servono export HS/MS a veicolo fermo per confermare quali candidate rispondono davvero.

# Verifica ECU · 2.4.1

Da disconnesso apri **ECU**, scegli la rete e premi **Simula** per provare l’intera decodifica senza permessi. **Apri TXT** accetta l’identificazione e i DTC in inglese di Car Scanner. Il testo importato rimane in memoria finché la scheda è aperta. Software, boot ed esiti sono raggruppati per modulo. VIN e seriali non vengono conservati.

Per il test fisico, parcheggia e accendi il quadro, chiudi altre app diagnostiche e lascia la scheda aperta. Inizia da HS. Per MS occorre un adattatore con transceiver dedicato e comandi ST compatibili. Il Bluetooth è Classic SPP per dispositivi già associati. Interrompi in caso di anomalie. La sessione termina al cambio di scheda o in background. Nessuna cancellazione guasti o modifica ai moduli. I risultati della sessione conclusa sono nell’archivio privato e si possono esportare in JSON. Non pubblicare log del veicolo.

## Trasporto

- [ELM327, sezioni AT Commands e CAN](https://www.scantool.net/scantool/downloads/103/elm327dsh.pdf) e [OBDLink FRPM](https://www.scantool.net/scantool/downloads/678/obdlink_frpm_e.pdf). Sessione dedicata. ATTP6 seleziona temporaneamente ISO 15765 a 11 bit e 500 kbit/s. ATDPN deve rispondere 6 o A6. ATH1 mostra l’indirizzo e PCI, ATD0 sopprime il DLC stampato, ATCAF1 e ATCFC1 gestiscono la formattazione e il controllo del flusso. ATSH e ATCRA fissano rispettivamente indirizzo di richiesta e filtro di risposta. ATZ alla fine se la connessione è aperta. Il preambolo di ogni sessione riparte con ATZ.
- [Schema di rete CX-3 2019, INCITEC 2021](https://publicaciones.insteclrg.edu.ec/index.php/INCITEC/article/download/103/17/321), [Vgate FD](https://www.vgatemall.com/products-detail/i-29/) e FRPM §8.6. MS sui pin 3/11 a 125 kbit/s è una possibilità da verificare sulla singola vettura. STP53 seguito da STPR con esito 53 è obbligatorio per i due indirizzi MS. Nessun ripiego sulla rete HS in caso di errore.
- SAE J1979, 010D diretto al PCM come controllo supplementare di velocità a zero prima delle interrogazioni. Il conducente deve mantenere il veicolo in sosta.
- [Riferimento Mazda per i moduli](https://www.scribd.com/document/865866459/Mazda-Module), [OBDb Mazda CX-3](https://github.com/OBDb/Mazda-CX-3) e [OBDb Mazda CX-5](https://github.com/OBDb/Mazda-CX-5), dati OBDb [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). Le associazioni proposte seguono il profilo Mazda a 11 bit con risposta attesa a richiesta + 8. I nomi sono candidati. Nessun tentativo su un intervallo di indirizzi.

| Bus | Richiesta → risposta | Modulo ipotizzato |
| --- | --- | --- |
| HS | 7E0 → 7E8 | PCM |
| HS | 760 → 768 | ABS / DSC |
| HS | 726 → 72E | BCM |
| HS | 730 → 738 | EPS |
| HS | 731 → 739 | SSU |
| HS | 737 → 73F | SRS |
| HS e MS | 720 → 728 | Quadro |
| MS | 733 → 73B | Clima |

EPB e CMU restano nel solo inventario importato in assenza di indirizzi accertati. Una risposta a un indirizzo non certifica il nome del modulo o la compatibilità della funzione.

## Servizi

[ISO 14229-1](https://www.iso.org/standard/72439.html), servizi 22 e 19. Il DID F188 legge il numero software costruttore. 19 02 FF legge i DTC per maschera. La risposta 59 02 contiene la maschera di disponibilità e record di tre byte DTC più uno di stato. Vengono mantenuti i soli bit dichiarati dal modulo. Bit 0 ultimo esito, 1 fallimento nel ciclo, 2 pendente, 3 confermato, 4 non completato da azzeramento, 5 fallito da azzeramento, 6 non completato nel ciclo, 7 indicatore richiesto. Una risposta negativa, un frame ambiguo o troncato e NO DATA non diventano un elenco vuoto. L’indirizzo CAN è obbligatorio. Formati diversi da questo profilo restano da verificare.
